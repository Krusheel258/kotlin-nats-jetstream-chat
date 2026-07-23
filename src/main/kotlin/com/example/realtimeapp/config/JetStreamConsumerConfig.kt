package com.example.realtimeapp.config

import org.springframework.boot.context.properties.ConfigurationProperties

@ConfigurationProperties(prefix = "app.nats.consumer")
data class JetStreamConsumerConfig(
    val chat: ConsumerSettings = ConsumerSettings(),
    val post: ConsumerSettings = ConsumerSettings(),
    val comment: ConsumerSettings = ConsumerSettings()
) {
    data class ConsumerSettings(
        val name: String = "",
        val ackWaitSeconds: Long = 30,
        val maxDeliveryAttempts: Long = 10,
        val inactiveThresholdMinutes: Long = 5,
        val idleHeartbeatSeconds: Long = 5
    )
}
