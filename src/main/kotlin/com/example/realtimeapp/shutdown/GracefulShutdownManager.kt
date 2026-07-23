package com.example.realtimeapp.shutdown

import com.example.realtimeapp.config.ShutdownConfig
import io.nats.client.Connection
import org.slf4j.LoggerFactory
import org.springframework.boot.health.contributor.Health
import org.springframework.boot.health.contributor.HealthIndicator
import org.springframework.context.ApplicationListener
import org.springframework.context.event.ContextClosedEvent
import org.springframework.stereotype.Component
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Manages graceful shutdown of the application.
 * Ensures clean termination of NATS connections.
 */
@Component
class GracefulShutdownManager(
    private val natsConnection: Connection?,
    private val shutdownCfg: ShutdownConfig
) : ApplicationListener<ContextClosedEvent>, HealthIndicator {

    private val logger = LoggerFactory.getLogger(javaClass)
    private val isShuttingDown = AtomicBoolean(false)

    override fun onApplicationEvent(event: ContextClosedEvent) {
        if (isShuttingDown.compareAndSet(false, true)) {
            logger.info("Starting graceful shutdown...")
            try {
                closeNatsConnection()
                logger.info("Graceful shutdown completed")
            } catch (ex: Exception) {
                logger.error("Error during graceful shutdown", ex)
            }
        }
    }

    /**
     * Close NATS connection gracefully
     */
    private fun closeNatsConnection() {
        try {
            if (natsConnection != null && natsConnection.status != io.nats.client.Connection.Status.CLOSED) {
                logger.info("Closing NATS connection...")
                natsConnection.close()
                logger.info("NATS connection closed")
            }
        } catch (ex: Exception) {
            logger.error("Error closing NATS connection", ex)
        }
    }

    /**
     * Check if application is shutting down
     */
    fun isShuttingDown(): Boolean = isShuttingDown.get()

    /**
     * Health indicator for shutdown state
     */
    override fun health(): Health {
        return if (isShuttingDown.get()) {
            Health.down()
                .withDetail("status", "SHUTTING_DOWN")
                .withDetail("message", "Application is in graceful shutdown phase")
                .build()
        } else {
            Health.up()
                .withDetail("status", "RUNNING")
                .withDetail("message", "Application is running normally")
                .build()
        }
    }
}
