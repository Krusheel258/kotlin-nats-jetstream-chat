package com.example.realtimeapp.config

import org.springframework.boot.context.properties.ConfigurationProperties

@ConfigurationProperties(prefix = "app.shutdown")
data class ShutdownConfig(
    val gracefulWaitSeconds: Int = 30,
    val drainPeriodSeconds: Int = 10
)
