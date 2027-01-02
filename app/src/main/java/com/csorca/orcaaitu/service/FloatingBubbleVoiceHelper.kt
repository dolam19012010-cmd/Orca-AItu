package com.csorca.orcaaitu.service

internal object FloatingBubbleVoiceHelper {
    const val HOLD_THRESHOLD_MS = 1000L
    const val CANCEL_THRESHOLD_DP = 50f
    const val OUTSIDE_HOLD_ABORT_THRESHOLD_MS = 450L

    enum class TouchAction {
        TAP,
        HOLD_START,
        HOLD_RELEASE_COMMIT,
        HOLD_RELEASE_CANCEL,
        IGNORE
    }

    fun resolveTouchAction(
        isHoldTriggered: Boolean,
        isSlideCancelled: Boolean,
        isSlopExceeded: Boolean = false
    ): TouchAction {
        return when {
            !isHoldTriggered && isSlopExceeded -> TouchAction.IGNORE
            !isHoldTriggered -> TouchAction.TAP
            isSlideCancelled -> TouchAction.HOLD_RELEASE_CANCEL
            else -> TouchAction.HOLD_RELEASE_COMMIT
        }
    }

    fun shouldCollapseOnOutsideRelease(
        downStartedOutside: Boolean,
        isReleaseOutside: Boolean,
        pressDurationMs: Long,
        isHoldAborted: Boolean
    ): Boolean {
        if (!downStartedOutside || !isReleaseOutside) return false
        if (isHoldAborted) return false
        if (pressDurationMs >= OUTSIDE_HOLD_ABORT_THRESHOLD_MS) return false
        return true
    }

    fun calculateCancelProgress(downX: Float, currentX: Float, thresholdPx: Float): Float {
        if (thresholdPx <= 0f) return 0f
        val dragLeft = downX - currentX
        if (dragLeft <= 0f) return 0f
        return (dragLeft / thresholdPx).coerceIn(0f, 1f)
    }

    fun isCancelThresholdExceeded(downX: Float, currentX: Float, thresholdPx: Float): Boolean {
        if (thresholdPx <= 0f) return false
        return (downX - currentX) >= thresholdPx
    }

    fun didCrossCancelThreshold(wasExceeded: Boolean, isNowExceeded: Boolean): Boolean {
        return !wasExceeded && isNowExceeded
    }

    fun didRevertFromCancel(wasExceeded: Boolean, isNowExceeded: Boolean): Boolean {
        return wasExceeded && !isNowExceeded
    }

    fun combineTranscribedText(initialText: String, speechDelta: String): String {
        val trimmedDelta = speechDelta.trim()
        if (trimmedDelta.isEmpty()) return initialText
        return if (initialText.isBlank()) trimmedDelta else "${initialText.trim()} $trimmedDelta"
    }

    fun shouldShowThinkingChips(hasFocus: Boolean, text: CharSequence?): Boolean {
        return hasFocus || !text.isNullOrBlank()
    }
}
