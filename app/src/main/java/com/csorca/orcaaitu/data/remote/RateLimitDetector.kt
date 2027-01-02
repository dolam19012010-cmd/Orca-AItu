package com.csorca.orcaaitu.data.remote

import java.io.IOException

class RateLimitException(message: String, cause: Throwable? = null) : IOException(message, cause)

object RateLimitDetector {

    fun isRateLimit(httpCode: Int, responseBody: String = ""): Boolean {
        if (httpCode == 429) return true
        val lower = responseBody.lowercase()
        return lower.contains("resource_exhausted") ||
                lower.contains("quota exceeded") ||
                lower.contains("rate limit") ||
                lower.contains("too many requests") ||
                lower.contains("exhausted your capacity")
    }

    fun isRateLimit(throwable: Throwable?): Boolean {
        if (throwable == null) return false
        var curr: Throwable? = throwable
        while (curr != null) {
            if (curr is RateLimitException) return true
            val msg = curr.message?.lowercase().orEmpty()
            if (msg.contains("429") ||
                msg.contains("resource_exhausted") ||
                msg.contains("quota exceeded") ||
                msg.contains("rate limit") ||
                msg.contains("too many requests")
            ) {
                return true
            }
            curr = curr.cause
        }
        return false
    }
}
