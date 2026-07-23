package com.example.realtimeapp.config

import org.slf4j.LoggerFactory
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.data.redis.connection.RedisPassword
import org.springframework.data.redis.connection.RedisStandaloneConfiguration
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory
import org.springframework.data.redis.core.RedisTemplate
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.data.redis.listener.RedisMessageListenerContainer
import org.springframework.data.redis.serializer.StringRedisSerializer
import java.time.Duration

@Configuration
class RedisConfig(
    private val props: RedisProperties
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    @Bean
    fun redisConnectionFactory(): LettuceConnectionFactory {
        logger.info("Configuring Redis connection: host=${props.host}, port=${props.port}")

        val cfg = RedisStandaloneConfiguration().apply {
            hostName = props.host
            port = props.port
            if (!props.password.isNullOrBlank() && props.password != "null") {
                password = RedisPassword.of(props.password)
                logger.info("Redis authentication: password configured")
            } else {
                logger.info("Redis authentication: no password provided")
            }
            if (!props.username.isNullOrBlank() && props.username != "default") {
                username = props.username
                logger.info("Redis authentication: username set to '${props.username}'")
            }
        }

        val clientCfg = LettuceClientConfiguration.builder()
            .commandTimeout(Duration.ofMillis(props.timeout))
            .shutdownTimeout(Duration.ZERO)
            .build()

        logger.info("LettuceConnectionFactory bean created")
        return LettuceConnectionFactory(cfg, clientCfg)
    }

    @Bean
    fun redisTemplate(factory: LettuceConnectionFactory): RedisTemplate<String, String> {
        val template = RedisTemplate<String, String>()
        template.setConnectionFactory(factory)
        template.keySerializer = StringRedisSerializer()
        template.valueSerializer = StringRedisSerializer()
        template.hashKeySerializer = StringRedisSerializer()
        template.hashValueSerializer = StringRedisSerializer()
        return template
    }

    @Bean
    fun stringRedisTemplate(factory: LettuceConnectionFactory): StringRedisTemplate {
        return StringRedisTemplate(factory)
    }

    @Bean
    fun redisMessageListenerContainer(factory: LettuceConnectionFactory): RedisMessageListenerContainer {
        val container = RedisMessageListenerContainer()
        container.setConnectionFactory(factory)
        return container
    }
}
