package com.csorca.orcaaitu.data.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationBoundedCapacityTest {

    data class MockNotification(
        val id: Long,
        val timestamp: Long,
        var isProcessed: Boolean
    )

    private fun simulateEnforceCapacity(
        list: MutableList<MockNotification>,
        maxCapacity: Int = 200
    ) {
        val total = list.size
        if (total > maxCapacity) {
            val toRemove = total - maxCapacity
            val processed = list.filter { it.isProcessed }.sortedBy { it.timestamp }.take(toRemove)
            val processedIds = processed.map { it.id }.toSet()
            list.removeAll { it.id in processedIds }

            if (list.size > maxCapacity) {
                val excess = list.size - maxCapacity
                val oldestIds = list.sortedBy { it.timestamp }.take(excess).map { it.id }.toSet()
                list.removeAll { it.id in oldestIds }
            }
        }
    }

    @Test
    fun testProcessedMessagesArePrunedFirstToProtectPendingMessages() {
        val items = mutableListOf<MockNotification>()
        for (i in 1..100) {
            items.add(MockNotification(id = i.toLong(), timestamp = i * 1000L, isProcessed = false))
        }
        for (i in 101..240) {
            items.add(MockNotification(id = i.toLong(), timestamp = i * 1000L, isProcessed = true))
        }
        assertEquals(240, items.size)

        simulateEnforceCapacity(items, maxCapacity = 200)

        assertEquals(200, items.size)
        val unprocessedRemaining = items.count { !it.isProcessed }
        assertEquals(100, unprocessedRemaining)
        val processedRemaining = items.count { it.isProcessed }
        assertEquals(100, processedRemaining)
    }

    @Test
    fun testEnforceCapacityDoesNothingWhenUnderLimit() {
        val items = mutableListOf<MockNotification>()
        for (i in 1..50) {
            items.add(MockNotification(id = i.toLong(), timestamp = i * 1000L, isProcessed = false))
        }
        simulateEnforceCapacity(items, maxCapacity = 200)
        assertEquals(50, items.size)
    }
}
