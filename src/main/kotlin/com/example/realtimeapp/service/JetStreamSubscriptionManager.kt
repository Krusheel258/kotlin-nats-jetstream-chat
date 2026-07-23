package com.example.realtimeapp.service

import com.example.realtimeapp.config.JetStreamConsumerConfig
import com.example.realtimeapp.config.NatsConfig
import com.example.realtimeapp.exception.InitializationException
import com.example.realtimeapp.exception.MessageDeliveryException
import com.example.realtimeapp.exception.NatsErrorType
import com.example.realtimeapp.exception.NatsException
import io.nats.client.Connection
import io.nats.client.JetStreamManagement
import io.nats.client.JetStreamSubscription
import io.nats.client.Message
import io.nats.client.api.AckPolicy
import io.nats.client.api.ConsumerConfiguration
import io.nats.client.api.DeliverPolicy
import jakarta.annotation.PostConstruct
import jakarta.annotation.PreDestroy
import org.slf4j.LoggerFactory
import org.springframework.context.annotation.DependsOn
import org.springframework.stereotype.Service
import java.time.Duration
import java.util.*
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

@Service
@DependsOn("natsConnection")
class JetStreamSubscriptionManager(
    private val natsConnection: Connection,
    private val consumerConfig: JetStreamConsumerConfig,
    private val natsConfig: NatsConfig,
    private val wsDeliveryService: WsDeliveryService,
    private val redisEventPublisher: RedisEventPublisher
) {
    private val logger = LoggerFactory.getLogger(javaClass)
    private val subscriptions = ConcurrentLinkedQueue<JetStreamSubscription>()
    private val initialized = AtomicBoolean(false)
    private val messagesProcessed = AtomicLong(0)
    private val messagesFailed = AtomicLong(0)
    private val messagesRedelivered = AtomicLong(0)
    private val instanceId: String =
        System.getenv("APP_INSTANCE_ID")
            ?: System.getenv("HOSTNAME")
            ?: "local-${UUID.randomUUID()}"

    @PostConstruct
    fun initialize() {
        try {
            logger.info("Initializing JetStream consumers for instanceId=$instanceId")
            listOf(
                Triple("chat", consumerConfig.chat, natsConfig.stream.chat),
                Triple("post", consumerConfig.post, natsConfig.stream.post),
                Triple("comment", consumerConfig.comment, natsConfig.stream.comment)
            ).forEach { (type, cfg, streamName) ->
                val subjectFilter = "${natsConfig.subjectPrefix}.$type.>"
                try {
                    subscribeToStream(cfg, streamName, subjectFilter)
                } catch (ex: Exception) {
                    logger.error("Failed to initialize consumer for type=$type", ex)
                    throw InitializationException("Failed to initialize JetStream consumer for type=$type", ex)
                }
            }
            initialized.set(true)
            logger.info("JetStream consumers initialized for instanceId=$instanceId")
        } catch (ex: InitializationException) {
            throw ex
        } catch (ex: Exception) {
            logger.error("JetStream initialization failed", ex)
            throw InitializationException("Failed to initialize JetStream consumers", ex)
        }
    }

    private fun consumerBuilder(cfg: JetStreamConsumerConfig.ConsumerSettings): ConsumerConfiguration.Builder {
        return ConsumerConfiguration.builder()
            .deliverPolicy(DeliverPolicy.New)
            .ackPolicy(AckPolicy.All)
            .ackWait(Duration.ofSeconds(cfg.ackWaitSeconds))
            .maxDeliver(cfg.maxDeliveryAttempts)
            .inactiveThreshold(Duration.ofMinutes(cfg.inactiveThresholdMinutes))
            .idleHeartbeat(Duration.ofSeconds(cfg.idleHeartbeatSeconds))
            .numReplicas(natsConfig.streamReplicas)
    }

    private fun subscribeToStream(
        cfg: JetStreamConsumerConfig.ConsumerSettings,
        streamName: String,
        subjectFilter: String
    ) {
        val durableName = "${cfg.name}-$instanceId"
        try {
            val jsm = natsConnection.jetStreamManagement()
            val js = natsConnection.jetStream()
            val ccBuilder = consumerBuilder(cfg)
                .durable(durableName)
                .filterSubject(subjectFilter)
                .deliverSubject(durableName)
            val consumerConfig = ccBuilder.build()
            createOrUpdateConsumer(jsm, streamName, durableName, consumerConfig)
            val dispatcher = natsConnection.createDispatcher()
            val subscription = js.subscribe(subjectFilter, dispatcher, this::handleJetStreamMessage, false)
            subscriptions.add(subscription)
            logger.info("Subscribed → durable=$durableName, stream=$streamName, filter=$subjectFilter")
        } catch (ex: Exception) {
            logger.error("Failed to setup consumer for durable=${cfg.name}", ex)
            throw NatsException(
                "Failed to subscribe to stream $streamName with filter $subjectFilter",
                ex,
                NatsErrorType.SUBSCRIBE_FAILED
            )
        }
    }

    private fun createOrUpdateConsumer(
        jsm: JetStreamManagement,
        streamName: String,
        durableName: String,
        consumerConfig: ConsumerConfiguration
    ) {
        try {
            jsm.getConsumerInfo(streamName, durableName)
            jsm.updateConsumer(streamName, consumerConfig)
        } catch (ex: Exception) {
            try {
                jsm.addOrUpdateConsumer(streamName, consumerConfig)
            } catch (addEx: Exception) {
                throw NatsException(
                    "Failed to create/update consumer $durableName in stream $streamName",
                    addEx,
                    NatsErrorType.CONSUMER_SETUP_FAILED
                )
            }
        }
    }

    private fun handleJetStreamMessage(msg: Message) {
        try {
            val meta = msg.metaData()
            if (meta != null && meta.deliveredCount() > 1) {
                messagesRedelivered.incrementAndGet()
            }
            try {
                wsDeliveryService.deliverJSMessageBroadCast(msg.subject, msg.data)
            } catch (ex: Exception) {
                throw MessageDeliveryException(
                    "Failed to deliver JetStream message for subject=${msg.subject}",
                    msg.subject,
                    ex
                )
            }
            msg.ack()
            messagesProcessed.incrementAndGet()
        } catch (ex: MessageDeliveryException) {
            messagesFailed.incrementAndGet()
            logger.error("Message delivery failed for subject=${msg.subject}", ex)
        } catch (ex: Exception) {
            messagesFailed.incrementAndGet()
            logger.error("Processing error for subject=${msg.subject}", ex)
            throw NatsException(
                "Error processing JetStream message from subject=${msg.subject}",
                ex,
                NatsErrorType.UNKNOWN
            )
        }
    }

    @PreDestroy
    fun shutdown() {
        logger.info("Shutting down JetStream consumers for instanceId=$instanceId")
        subscriptions.forEach {
            try {
                it.unsubscribe()
                natsConnection.drain(Duration.ofMillis(0))
            } catch (ex: Exception) {
                logger.warn("Failed to close subscription: ${it.subject}", ex)
            }
        }
        logger.info("Shutdown complete for instanceId=$instanceId")
    }

    fun metrics(): Map<String, Any> = mapOf(
        "instanceId" to instanceId,
        "initialized" to initialized.get(),
        "messagesProcessed" to messagesProcessed.get(),
        "messagesFailed" to messagesFailed.get(),
        "messagesRedelivered" to messagesRedelivered.get()
    )
}

