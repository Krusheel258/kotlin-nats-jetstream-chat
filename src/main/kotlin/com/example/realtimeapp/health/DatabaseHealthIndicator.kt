package com.example.realtimeapp.health


import org.springframework.boot.health.contributor.Health
import org.springframework.boot.health.contributor.HealthIndicator
import org.springframework.stereotype.Component
import javax.sql.DataSource

/**
 * Database health indicator
 */
@Component("database")
class DatabaseHealthIndicator(private val dataSource: DataSource?) : HealthIndicator {
    override fun health(): Health {
        return try {
            if (dataSource != null) {
                val connection = dataSource.connection
                if (connection != null) {
                    val metaData = connection.metaData
                    connection.close()
                    Health.up()
                        .withDetail("database", metaData.databaseProductName)
                        .withDetail("version", metaData.databaseProductVersion)
                        .build()
                } else {
                    Health.down()
                        .withDetail("message", "Unable to establish database connection")
                        .build()
                }
            } else {
                Health.down()
                    .withDetail("message", "DataSource is not available")
                    .build()
            }
        } catch (ex: Exception) {
            Health.down()
                .withDetail("message", ex.message ?: "Exception occurred while checking database health")
                .withException(ex)
                .build()
        }
    }
}

