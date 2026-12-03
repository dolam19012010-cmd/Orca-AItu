package com.csorca.orcaaitu.service

import android.content.Intent
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FloatingBubbleUnlockWakeTest {

    @Test
    fun `shouldWakeBubbleOnUnlockEvent wakes on USER_PRESENT when unread summary exists and overlay granted`() {
        assertTrue(
            FloatingBubbleService.shouldWakeBubbleOnUnlockEvent(
                action = Intent.ACTION_USER_PRESENT,
                hasUnreadSummary = true,
                isKeyguardLocked = false,
                isOverlayGranted = true
            )
        )
        // Tolerate momentary keyguard lock flag lag on OEM devices during USER_PRESENT
        assertTrue(
            FloatingBubbleService.shouldWakeBubbleOnUnlockEvent(
                action = Intent.ACTION_USER_PRESENT,
                hasUnreadSummary = true,
                isKeyguardLocked = true,
                isOverlayGranted = true
            )
        )
    }

    @Test
    fun `shouldWakeBubbleOnUnlockEvent wakes on SCREEN_ON only when keyguard is not locked`() {
        assertFalse(
            FloatingBubbleService.shouldWakeBubbleOnUnlockEvent(
                action = Intent.ACTION_SCREEN_ON,
                hasUnreadSummary = true,
                isKeyguardLocked = true,
                isOverlayGranted = true
            )
        )
        assertTrue(
            FloatingBubbleService.shouldWakeBubbleOnUnlockEvent(
                action = Intent.ACTION_SCREEN_ON,
                hasUnreadSummary = true,
                isKeyguardLocked = false,
                isOverlayGranted = true
            )
        )
    }

    @Test
    fun `shouldWakeBubbleOnUnlockEvent returns false when no unread summary or missing overlay permission`() {
        assertFalse(
            FloatingBubbleService.shouldWakeBubbleOnUnlockEvent(
                action = Intent.ACTION_USER_PRESENT,
                hasUnreadSummary = false,
                isKeyguardLocked = false,
                isOverlayGranted = true
            )
        )
        assertFalse(
            FloatingBubbleService.shouldWakeBubbleOnUnlockEvent(
                action = Intent.ACTION_USER_PRESENT,
                hasUnreadSummary = true,
                isKeyguardLocked = false,
                isOverlayGranted = false
            )
        )
        assertFalse(
            FloatingBubbleService.shouldWakeBubbleOnUnlockEvent(
                action = Intent.ACTION_SCREEN_OFF,
                hasUnreadSummary = true,
                isKeyguardLocked = false,
                isOverlayGranted = true
            )
        )
        assertFalse(
            FloatingBubbleService.shouldWakeBubbleOnUnlockEvent(
                action = null,
                hasUnreadSummary = true,
                isKeyguardLocked = false,
                isOverlayGranted = true
            )
        )
    }
}
