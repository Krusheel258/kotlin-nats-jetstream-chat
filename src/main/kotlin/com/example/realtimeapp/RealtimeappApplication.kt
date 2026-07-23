package com.example.realtimeapp

import com.example.realtimeapp.config.*
import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.boot.runApplication
import org.springframework.scheduling.annotation.EnableScheduling

@EnableConfigurationProperties(
    NatsConfig::class,
    JetStreamConsumerConfig::class,
    RedisProperties::class,
    WebSocketProperties::class,
    JwtConfig::class,
    ShutdownConfig::class
)
@EnableScheduling
@SpringBootApplication
class RealtimeappApplication

fun main(args: Array<String>) {
    runApplication<RealtimeappApplication>(*args)
}
