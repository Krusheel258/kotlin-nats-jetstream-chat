package com.example.realtimeapp.config

import io.nats.client.Connection
import io.nats.client.JetStreamManagement
import io.nats.client.Nats
import io.nats.client.Options
import io.nats.client.api.DiscardPolicy
import io.nats.client.api.RetentionPolicy
import io.nats.client.api.StorageType
import io.nats.client.api.StreamConfiguration
import org.slf4j.LoggerFactory
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.context.annotation.Bean
import java.time.Duration

@ConfigurationProperties(prefix = "app.nats")
data class NatsConfig(
    val url: String = "nats://localhost:4222",
    val connectionName: String = "realtimeapp",
    val reconnectWaitMs: Int = 1000,
    val maxReconnects: Int = -1,
    val streamReplicas: Int = 3,
    val subjectPrefix: String = "realtime",
    val stream: StreamNames = StreamNames()
) {
    data class StreamNames(
        val post: String = "post_stream",
        val chat: String = "chat_stream",
        val comment: String = "comment_stream"
    )

    private val logger = LoggerFactory.getLogger(NatsConfig::class.java)

    @Bean
    fun natsConnection(): Connection {
        logger.info("Connecting to NATS at $url...")
        val servers = url.split(",").map { it.trim() }.toTypedArray()
        val options = Options.Builder()
            .servers(servers)
            .connectionName(connectionName)
            .reconnectWait(Duration.ofMillis(reconnectWaitMs.toLong()))
            .maxReconnects(maxReconnects)
            .turnOnAdvancedStats()
            .errorListener(object : io.nats.client.ErrorListener {
                override fun errorOccurred(conn: Connection?, error: String?) {
                    logger.error("NATS Error: {}", error)
                }
            })
            .connectionListener { _, event ->
                when (event) {
                    io.nats.client.ConnectionListener.Events.CONNECTED -> logger.info("Connected to NATS server")
                    io.nats.client.ConnectionListener.Events.RECONNECTED -> logger.warn("Reconnecting to NATS server")
                    io.nats.client.ConnectionListener.Events.DISCONNECTED -> logger.warn("Disconnected from NATS server")
                    else -> logger.debug("NATS event: {}", event)
                }
            }
            .build()

        val connection = Nats.connect(options)
        val jetStreamManager = connection.jetStreamManagement()
        try {
            setupAllStreams(jetStreamManager)
        } catch (ex: io.nats.client.JetStreamApiException) {
            if (ex.apiErrorCode == 10065) {
                logger.warn("Stream subjects overlap with another stream. Skipping stream setup.")
            } else {
                logger.error("JetStream stream setup failed", ex)
                throw ex
            }
        }
        logger.info("NATS connection established and JetStream initialized")
        return connection
    }

    private fun setupAllStreams(jsm: JetStreamManagement) {
        setupOrUpdateStream(
            jsm,
            stream.chat,
            listOf("${subjectPrefix}.chat.>"),
            Duration.ofHours(48),
            "Chat messages stream"
        )
        setupOrUpdateStream(jsm, stream.post, listOf("${subjectPrefix}.post.>"), Duration.ofDays(180), "Posts stream")
        setupOrUpdateStream(
            jsm,
            stream.comment,
            listOf("${subjectPrefix}.comment.>"),
            Duration.ofDays(30),
            "Comments stream"
        )
        logger.info("All JetStream streams initialized successfully")
    }

    private fun streamConfig(
        name: String,
        subjects: List<String>,
        maxAge: Duration,
        description: String
    ): StreamConfiguration {
        return StreamConfiguration.builder()
            .name(name)
            .subjects(subjects)
            .storageType(StorageType.File)
            .replicas(streamReplicas)
            .retentionPolicy(RetentionPolicy.Limits)
            .maxAge(maxAge)
            .maxMessages(-1)
            .maxBytes(-1)
            .discardPolicy(DiscardPolicy.Old)
            .description(description)
            .build()
    }

    private fun setupOrUpdateStream(
        jsm: JetStreamManagement,
        streamName: String,
        subjects: List<String>,
        maxAge: Duration,
        description: String
    ) {
        try {
            val info = jsm.getStreamInfo(streamName)
            val existingSubjects = info.configuration.subjects
            if (existingSubjects != subjects) {
                val updatedConfig = streamConfig(streamName, subjects, maxAge, description)
                jsm.updateStream(updatedConfig)
                logger.info("Stream '$streamName' updated with new configuration")
            } else {
                logger.info("Stream '$streamName' already exists with correct subjects.")
            }
        } catch (_: Exception) {
            val config = streamConfig(streamName, subjects, maxAge, description)
            jsm.addStream(config)
            logger.info("Stream '$streamName' created successfully with max age ${maxAge.seconds}s")
        }
    }
}
