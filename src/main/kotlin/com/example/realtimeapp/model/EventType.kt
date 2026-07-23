package com.example.realtimeapp.model

enum class EventType(val prefix: String) {
    CHAT("chat"),
    POST("post"),
    COMMENT("comment");

    companion object {
        fun fromSubject(subject: String): EventType? {
            val parts = subject.split(".")
            if (parts.size < 3) return null
            val type = parts[1]  // app.chat.room99 → "chat"
            return values().find { it.prefix == type }
        }
    }
}
