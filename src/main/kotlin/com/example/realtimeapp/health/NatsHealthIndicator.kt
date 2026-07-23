package com.example.realtimeapp.health

import io.nats.client.Connection
import org.springframework.boot.health.contributor.Health
import org.springframework.boot.health.contributor.HealthIndicator
import org.springframework.stereotype.Component

/**
 * NATS JetStream health indicator
 */
@Component("nats")
class NatsHealthIndicator(private val natsConnection: Connection?) : HealthIndicator {
    override fun health(): Health {
        return if (natsConnection != null && !natsConnection.status.name.equals("CLOSED")) {
            Health.up()
                .withDetail("status", natsConnection.status)
                .withDetail("message", "NATS connection is healthy")
                .build()
        } else {
            Health.down()
                .withDetail("status", "CLOSED")
                .withDetail("message", "NATS connection is not available")
                .build()
        }
    }
}