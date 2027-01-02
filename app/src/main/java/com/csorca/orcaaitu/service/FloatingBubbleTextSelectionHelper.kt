package com.csorca.orcaaitu.service

internal object FloatingBubbleTextSelectionHelper {

    fun shouldConsumeLongClickForInstantPaste(text: CharSequence?): Boolean {
        return text.isNullOrBlank()
    }

    fun resolveCopyText(text: CharSequence?, selStart: Int, selEnd: Int): String {
        if (text.isNullOrEmpty()) return ""
        val len = text.length
        val rawStart = selStart.coerceAtLeast(0)
        val rawEnd = selEnd.coerceAtLeast(0)
        val start = minOf(rawStart, rawEnd).coerceAtMost(len)
        val end = maxOf(rawStart, rawEnd).coerceAtMost(len)
        return if (start < end) {
            text.substring(start, end)
        } else {
            text.toString()
        }
    }

    fun resolveCutRange(text: CharSequence?, selStart: Int, selEnd: Int): Pair<Int, Int>? {
        if (text.isNullOrEmpty()) return null
        val len = text.length
        val rawStart = selStart.coerceAtLeast(0)
        val rawEnd = selEnd.coerceAtLeast(0)
        val start = minOf(rawStart, rawEnd).coerceAtMost(len)
        val end = maxOf(rawStart, rawEnd).coerceAtMost(len)
        return if (start < end) {
            Pair(start, end)
        } else {
            null
        }
    }

    fun resolvePasteRange(textLength: Int, selStart: Int, selEnd: Int): Pair<Int, Int> {
        val safeLen = textLength.coerceAtLeast(0)
        val rawStart = selStart.coerceAtLeast(0)
        val rawEnd = selEnd.coerceAtLeast(0)
        val start = minOf(rawStart, rawEnd).coerceAtMost(safeLen)
        val end = maxOf(rawStart, rawEnd).coerceAtMost(safeLen)
        return Pair(start, end)
    }

    fun resolveNewCursorPosition(start: Int, insertedLength: Int, totalLength: Int): Int {
        val safeTotal = totalLength.coerceAtLeast(0)
        val safeStart = start.coerceIn(0, safeTotal)
        val safeInserted = insertedLength.coerceAtLeast(0)
        return (safeStart + safeInserted).coerceAtMost(safeTotal)
    }

    data class LifecycleCleanupPlan(
        val clearFocus: Boolean = true,
        val targetSelection: Int? = null,
        val hideToolbar: Boolean = true
    )

    fun planLifecycleCleanup(hasText: Boolean): LifecycleCleanupPlan {
        return LifecycleCleanupPlan(
            clearFocus = true,
            targetSelection = if (hasText) 0 else null,
            hideToolbar = true
        )
    }
}
