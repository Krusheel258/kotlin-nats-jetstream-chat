package com.example.realtimeapp.service.ws

import com.example.realtimeapp.exception.SubscriptionException
import com.example.realtimeapp.exception.UnsubscriptionException
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import java.util.concurrent.ConcurrentHashMap

/**
 * Manages topic subscriptions for users.
 */
@Service
class TopicSubscriptionManager(
    private val sessionManager: SessionManager
) {
    private val logger = LoggerFactory.getLogger(javaClass)
    private val userTopics = ConcurrentHashMap<Long, MutableSet<String>>()
    private val topicSubscribers = ConcurrentHashMap<String, MutableSet<Long>>()

    fun subscribe(userId: Long, topic: String) {
        try {
            if (topic.isBlank()) throw SubscriptionException("Topic cannot be blank", topic)
            if (!sessionManager.hasSession(userId)) {
                logger.warn("Subscribe called for userId=$userId but no session is registered!")
                throw SubscriptionException("No active session for user", topic)
            }
            userTopics.computeIfAbsent(userId) { ConcurrentHashMap.newKeySet() }.add(topic)
            topicSubscribers.computeIfAbsent(topic) { ConcurrentHashMap.newKeySet() }.add(userId)
            logger.debug("Subscribed → userId=$userId topic=$topic")
        } catch (ex: Exception) {
            logger.error("Error subscribing userId=$userId to topic=$topic", ex)
            throw SubscriptionException("Failed to subscribe to topic $topic", topic, ex)
        }
    }

    fun unsubscribe(userId: Long, topic: String) {
        try {
            if (topic.isBlank()) throw UnsubscriptionException("Topic cannot be blank", topic)
            if (!sessionManager.hasSession(userId)) {
                logger.warn("Unsubscribe called for userId=$userId but no session is registered!")
                throw UnsubscriptionException("No active session for user", topic)
            }
            userTopics[userId]?.remove(topic)
            topicSubscribers[topic]?.remove(userId)
            logger.debug("Unsubscribed → userId=$userId topic=$topic")
        } catch (ex: Exception) {
            logger.error("Error unsubscribing userId=$userId from topic=$topic", ex)
            throw UnsubscriptionException("Failed to unsubscribe from topic $topic", topic, ex)
        }
    }

    fun getSubscribersForTopic(topic: String): Set<Long> = topicSubscribers[topic]?.toSet() ?: emptySet()

    fun getTopicsForUser(userId: Long): Set<String> = userTopics[userId]?.toSet() ?: emptySet()

    fun removeAllSubscriptionsForUser(userId: Long) {
        try {
            userTopics[userId]?.forEach { topic ->
                topicSubscribers[topic]?.remove(userId)
            }
            userTopics.remove(userId)
            logger.debug("Removed all subscriptions for userId=$userId")
        } catch (ex: Exception) {
            logger.error("Error removing subscriptions for userId=$userId", ex)
        }
    }

    fun metrics(): Map<String, Any> = mapOf(
        "topics" to topicSubscribers.size,
        "userTopics" to userTopics.size
    )
}

