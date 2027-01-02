package com.csorca.orcaaitu.domain.filter

import com.csorca.orcaaitu.data.local.NotificationEntity
import com.csorca.orcaaitu.data.preferences.ChatFilterMode
import com.csorca.orcaaitu.data.preferences.SummarySessionConfig
import com.csorca.orcaaitu.domain.assistant.MessageCoalescer

object SessionMessageFilter {

    private val UNREAD_COUNTER_SUFFIX_REGEX = Regex("""\s*\(\d+(?:\s+[^)]*)?\)\s*$""")

    fun filter(
        notifications: List<NotificationEntity>,
        session: SummarySessionConfig
    ): List<NotificationEntity> {
        return notifications.filter { entity ->
            isNotificationAllowed(entity, session)
        }
    }

    internal fun extractNormalizedMatchCandidates(entity: NotificationEntity): Set<String> {
        val candidates = linkedSetOf<String>()
        val rawSender = entity.sender.trim()

        fun addIfNotBlank(raw: String) {
            val norm = NotificationFilter.normalize(raw)
            if (norm.isNotBlank()) candidates.add(norm)
        }

        if (rawSender.isNotBlank()) {
            addIfNotBlank(rawSender)
            val convTitle = MessageCoalescer.resolveConversationTitle(entity)
            addIfNotBlank(convTitle)
            addIfNotBlank(MessageCoalescer.resolveSpeaker(entity, convTitle))

            val strippedCounter = UNREAD_COUNTER_SUFFIX_REGEX.replace(rawSender, "").trim()
            addIfNotBlank(strippedCounter)

            if (rawSender.contains(":")) {
                addIfNotBlank(rawSender.substringBefore(":"))
                addIfNotBlank(rawSender.substringAfter(":"))
            }
        }

        addIfNotBlank(entity.appName)
        return candidates
    }

    fun isNotificationAllowed(
        entity: NotificationEntity,
        session: SummarySessionConfig
    ): Boolean {
        val appNameNorm = NotificationFilter.normalize(entity.appName)
        val appPkgLower = entity.appPackage.lowercase()

        if (!session.zaloEnabled && (appNameNorm.contains("zalo") || appPkgLower.contains("zalo"))) {
            return false
        }
        if (!session.telegramEnabled && (appNameNorm.contains("telegram") || appPkgLower.contains("telegram") || appPkgLower.contains("challegram"))) {
            return false
        }
        if (!session.messengerEnabled && (appNameNorm.contains("messenger") || appPkgLower.contains("orca") || appPkgLower.contains("facebook"))) {
            return false
        }

        if (session.whitelist.isEmpty() && session.banlist.isEmpty()) {
            return true
        }

        val candidates = extractNormalizedMatchCandidates(entity)

        if (session.banlist.isNotEmpty() && matchesAnyPattern(session.banlist, candidates)) {
            return false
        }

        return when (session.filterMode) {
            ChatFilterMode.STRICT_WHITELIST -> {
                session.whitelist.isNotEmpty() && matchesAnyPattern(session.whitelist, candidates)
            }
            ChatFilterMode.NORMAL_WITH_BLOCK -> {
                session.whitelist.isEmpty() || matchesAnyPattern(session.whitelist, candidates)
            }
        }
    }

    private fun matchesAnyPattern(patterns: Set<String>, candidates: Set<String>): Boolean {
        return patterns.any { pattern ->
            val normPattern = NotificationFilter.normalize(pattern)
            normPattern.isNotBlank() && candidates.any { candidate ->
                NotificationFilter.matchesGlobPattern(candidate, normPattern)
            }
        }
    }
}
