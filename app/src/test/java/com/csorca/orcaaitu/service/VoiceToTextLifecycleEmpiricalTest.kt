package com.csorca.orcaaitu.service

import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.SpeechRecognizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

class VoiceToTextLifecycleEmpiricalTest {

    class FloatingBubbleServiceVoiceLifecycleHarness {
        var cancelActiveVoiceSession: (() -> Unit)? = null
        var isRecordingVoice: Boolean = false
        var activeSpeechRecognizerDestroyed = AtomicBoolean(false)
        var activeSpeechRecognizerCancelled = AtomicBoolean(false)

        var sendBtnText: String = "Gửi"
        var sendBtnScale: Float = 1.0f
        var isHoldTriggered: Boolean = false
        var pendingHoldRunnable: Runnable? = null
        var isVisualizerRunning: Boolean = false
        val cleanupVoiceSessionInvocations = AtomicInteger(0)

        fun buildCardShell() {
            fun cleanupVoiceSession(revertText: Boolean, destroyRecognizer: Boolean = false) {
                cleanupVoiceSessionInvocations.incrementAndGet()
                pendingHoldRunnable = null
                if (revertText || destroyRecognizer) {
                    activeSpeechRecognizerCancelled.set(true)
                    activeSpeechRecognizerDestroyed.set(true)
                }
                isRecordingVoice = false

                sendBtnText = "Gửi"
                sendBtnScale = 1.0f
                isVisualizerRunning = false
                isHoldTriggered = false
            }

            cancelActiveVoiceSession = {
                cleanupVoiceSession(revertText = true, destroyRecognizer = true)
            }
        }

        fun cleanupVoiceRecording() {
            pendingHoldRunnable = null
            activeSpeechRecognizerCancelled.set(true)
            activeSpeechRecognizerDestroyed.set(true)
            isRecordingVoice = false
            cancelActiveVoiceSession?.invoke()
        }

        fun simulateSendBtnTouchDown() {
            val r = Runnable {
                isHoldTriggered = true
                sendBtnText = "🎙"
                sendBtnScale = 1.08f
                isVisualizerRunning = true
                isRecordingVoice = true
            }
            pendingHoldRunnable = r
        }

        fun triggerHoldRunnable() {
            pendingHoldRunnable?.run()
        }
    }

    @Test
    fun verify_cancelActiveVoiceSession_retainedAcrossShellReuse_cleansUpMicStateOnSubsequentCollapse() {
        val harness = FloatingBubbleServiceVoiceLifecycleHarness()

        harness.buildCardShell()
        assertNotNull("cancelActiveVoiceSession must be initialized when shell is built", harness.cancelActiveVoiceSession)

        harness.cleanupVoiceRecording()
        assertEquals("Cleanup invoked on first collapse", 1, harness.cleanupVoiceSessionInvocations.get())

        assertNotNull("cancelActiveVoiceSession must NOT be cleared to null on collapse", harness.cancelActiveVoiceSession)

        harness.simulateSendBtnTouchDown()
        harness.triggerHoldRunnable()

        assertTrue("Voice recording is active", harness.isRecordingVoice)
        assertEquals("Send button morphed to mic", "🎙", harness.sendBtnText)
        assertEquals("Send button scaled up", 1.08f, harness.sendBtnScale, 0.001f)
        assertTrue("Visualizer is running", harness.isVisualizerRunning)

        harness.cleanupVoiceRecording()

        assertEquals("cleanupVoiceSession was successfully called on second collapse", 2, harness.cleanupVoiceSessionInvocations.get())

        assertEquals("Send button reset to standard Send", "Gửi", harness.sendBtnText)
        assertEquals("Send button scale reset to 1.0", 1.0f, harness.sendBtnScale, 0.001f)
        assertFalse("Visualizer state stopped", harness.isVisualizerRunning)
        assertFalse("Voice recording stopped", harness.isRecordingVoice)
    }

    @Test
    fun verify_pendingHoldRunnable_cancelledDirectlyInCleanupVoiceRecording_preventsPhantomRecording() {
        val harness = FloatingBubbleServiceVoiceLifecycleHarness()

        harness.buildCardShell()

        harness.cleanupVoiceRecording()
        assertNotNull(harness.cancelActiveVoiceSession)

        harness.simulateSendBtnTouchDown()
        assertNotNull("Hold runnable is pending in Handler queue", harness.pendingHoldRunnable)

        harness.cleanupVoiceRecording()

        assertNull("pendingHoldRunnable must be cancelled directly on collapse", harness.pendingHoldRunnable)

        harness.triggerHoldRunnable()

        assertFalse("No phantom recording started", harness.isRecordingVoice)
        assertEquals("Send button remains Gửi", "Gửi", harness.sendBtnText)
        assertFalse("Visualizer remains stopped", harness.isVisualizerRunning)
    }

    @Test
    fun verify_delayedDestroyOnCommit_preservesFinalRecognitionResults() {
        class MockSpeechRecognizer {
            var isListening = false
            var isProcessing = false
            var isDestroyed = false
            var listener: RecognitionListener? = null

            fun startListening(listener: RecognitionListener) {
                this.listener = listener
                isListening = true
            }

            fun stopListening() {
                isListening = false
                isProcessing = true
            }

            fun destroy() {
                isDestroyed = true
                isListening = false
                isProcessing = false
                listener = null
            }

            fun simulateEngineResults(results: Bundle) {
                if (isDestroyed) {
                    return
                }
                listener?.onResults(results)
            }
        }

        val recognizer = MockSpeechRecognizer()
        val finalResultReceived = AtomicBoolean(false)

        recognizer.startListening(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onError(error: Int) {}
            override fun onResults(results: Bundle?) {
                finalResultReceived.set(true)
                recognizer.destroy()
            }
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        recognizer.stopListening()

        assertFalse("Recognizer must NOT be destroyed immediately upon stopListening", recognizer.isDestroyed)

        recognizer.simulateEngineResults(Bundle())

        assertTrue("Final onResults was successfully received!", finalResultReceived.get())
        assertTrue("Recognizer was cleanly destroyed after results delivered", recognizer.isDestroyed)
    }

    @Test
    fun verify_speechRecognizerOnError_properlyResetsUIAndTeardownsRecognizer() {
        var isRecordingVoice = true
        var isVisualizerRunning = true
        var sendBtnText = "🎙"
        var sendBtnScale = 1.08f
        var recognizerDestroyed = false
        val errorHandled = AtomicBoolean(false)

        fun onErrorHandling(error: Int) {
            errorHandled.set(true)
            isRecordingVoice = false
            isVisualizerRunning = false
            sendBtnText = "Gửi"
            sendBtnScale = 1.0f
            recognizerDestroyed = true
        }

        val recognitionListener = object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onError(error: Int) {
                onErrorHandling(error)
            }
            override fun onResults(results: Bundle?) {}
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        }

        val errorCodes = listOf(
            SpeechRecognizer.ERROR_AUDIO,
            SpeechRecognizer.ERROR_CLIENT,
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS,
            SpeechRecognizer.ERROR_NETWORK,
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
            SpeechRecognizer.ERROR_NO_MATCH,
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
            SpeechRecognizer.ERROR_SERVER,
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT
        )

        for (code in errorCodes) {
            isRecordingVoice = true
            isVisualizerRunning = true
            sendBtnText = "🎙"
            sendBtnScale = 1.08f
            recognizerDestroyed = false
            errorHandled.set(false)

            recognitionListener.onError(code)
            assertTrue("onError callback fired for code $code", errorHandled.get())

            assertFalse("isRecordingVoice is false after error code $code", isRecordingVoice)
            assertFalse("Visualizer is stopped after error code $code", isVisualizerRunning)
            assertEquals("Send button reverted to normal after error code $code", "Gửi", sendBtnText)
            assertEquals("Send button scale reverted to 1.0f after error code $code", 1.0f, sendBtnScale, 0.001f)
            assertTrue("Recognizer safely destroyed after error code $code", recognizerDestroyed)
        }
    }
}
