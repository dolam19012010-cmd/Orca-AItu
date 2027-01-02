package com.csorca.orcaaitu.service

import android.Manifest
import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.hardware.SensorManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.os.SystemClock
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.text.InputType
import android.text.Selection
import android.text.TextUtils
import android.text.TextWatcher
import android.util.AttributeSet
import android.util.Log
import android.util.TypedValue
import android.view.ActionMode
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.Menu
import android.view.MenuItem
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.ViewTreeObserver
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.view.animation.PathInterpolator
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.csorca.orcaaitu.R
import com.csorca.orcaaitu.ui.components.SoundWaveVisualizerView
import com.csorca.orcaaitu.data.local.AppDatabase
import com.csorca.orcaaitu.data.local.SharedNoteEntity
import com.csorca.orcaaitu.data.local.SmartAlarmEntity
import com.csorca.orcaaitu.data.local.SmartAlarmStatus
import com.csorca.orcaaitu.data.local.getBestSummaryForSession
import com.csorca.orcaaitu.data.preferences.AssistantThinkingLevel
import com.csorca.orcaaitu.data.preferences.UserPreferences
import com.csorca.orcaaitu.data.remote.ProxyErrorCode
import com.csorca.orcaaitu.data.remote.ProxyServiceException
import com.csorca.orcaaitu.data.remote.RateLimitDetector
import com.csorca.orcaaitu.domain.LiveAiChatHelper
import com.csorca.orcaaitu.domain.alarm.AlarmCascadeMode
import com.csorca.orcaaitu.domain.alarm.SystemAlarmHelper
import com.csorca.orcaaitu.domain.assistant.CommandStripper
import com.csorca.orcaaitu.domain.filter.ParsedSummary
import com.csorca.orcaaitu.domain.filter.SummaryParser
import com.csorca.orcaaitu.domain.filter.TaskItem
import com.csorca.orcaaitu.domain.filter.TaskStatus
import com.csorca.orcaaitu.ui.MainActivity
import com.csorca.orcaaitu.ui.components.AituIconKind
import com.csorca.orcaaitu.ui.theme.BubblePixelStyleHelper
import com.csorca.orcaaitu.BuildConfig
import com.csorca.orcaaitu.data.remote.AiKeySourceMode
import com.csorca.orcaaitu.data.remote.AiProviderType
import com.csorca.orcaaitu.data.remote.ApiDebugLogEntry
import com.csorca.orcaaitu.data.remote.ApiDebugLogManager
import com.csorca.orcaaitu.domain.notes.SharedNoteRepositoryImpl
import com.csorca.orcaaitu.domain.screenagent.ActionOutcome
import com.csorca.orcaaitu.domain.screenagent.AgentStepUpdate
import com.csorca.orcaaitu.domain.screenagent.AgenticEndpointConfig
import com.csorca.orcaaitu.domain.screenagent.AgenticToolLoop
import com.csorca.orcaaitu.domain.screenagent.AituActionBridge
import com.csorca.orcaaitu.domain.screenagent.OkHttpAgenticToolClient
import com.csorca.orcaaitu.domain.screenagent.OrcaVoiceTraceBuffer
import com.csorca.orcaaitu.domain.screenagent.ResolvedAppTarget
import com.csorca.orcaaitu.domain.screenagent.ScreenCaptureResult
import com.csorca.orcaaitu.domain.screenagent.ScreenController
import com.csorca.orcaaitu.domain.screenagent.ScreenIntentHelper
import com.csorca.orcaaitu.domain.screenagent.ScreenSnapshot
import com.csorca.orcaaitu.domain.screenagent.SkydiveSessionMemory
import com.csorca.orcaaitu.domain.screenagent.WakeWordMatcher
import com.csorca.orcaaitu.ui.theme.BubbleThemeColors
import com.csorca.orcaaitu.ui.theme.CollapsedOrbStyle
import com.csorca.orcaaitu.ui.theme.PixelMeadowOrbArt
import com.csorca.orcaaitu.ui.theme.resolveBubbleThemeColors
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.lang.ref.WeakReference
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

open class SelectionAwareEditText @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = android.R.attr.editTextStyle
) : EditText(context, attrs, defStyleAttr) {

    var onSelectionChangedListener: ((selStart: Int, selEnd: Int) -> Unit)? = null

    override fun onSelectionChanged(selStart: Int, selEnd: Int) {
        super.onSelectionChanged(selStart, selEnd)
        onSelectionChangedListener?.invoke(selStart, selEnd)
    }
}

class FloatingBubbleService : Service() {

    private lateinit var windowManager: WindowManager
    private var bubbleRootView: FrameLayout? = null
    private var windowParams: WindowManager.LayoutParams? = null

    private val serviceScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    @Volatile private var isDestroyedService = false
    private var isCallingAi = false
    @Volatile private var isDeferModeInBubble = false
    private val isUserCancelledStream = AtomicBoolean(false)
    private var hasPendingAiErrorInShell = false
    private var activeStreamingJob: Job? = null
    private var activeWatchdogJob: Job? = null
    private var isExpanded = false
    private var latestSummaryText: String = ""
    private var latestModelInfo: String = ""
    private val sessionSummaryCache = ConcurrentHashMap<String, Pair<String, String>>()
    private var activeChatAnswer: String? = null
    private var currentCardLayoutRef: View? = null
    @Volatile private var cachedParsedSummary: ParsedSummary? = null
    private var activeSummaryParseJob: Job? = null
    private val summaryParseGen = AtomicLong(0L)
    private var currentAnimator: ValueAnimator? = null

    private val wallpaperManager by lazy { BubbleWallpaperManager(this, serviceScope) }
    private val dialogRenderer by lazy {
        BubbleDialogRenderer(
            context = this,
            serviceScope = serviceScope,
            rootViewProvider = { bubbleRootView }
        )
    }
    private val taskBoardController by lazy {
        BubbleTaskBoardController(
            context = this,
            serviceScope = serviceScope,
            getBubbleRootView = { bubbleRootView },
            getParsedSummary = { cachedParsedSummary ?: SummaryParser.parse(latestSummaryText).also { cachedParsedSummary = it } },
            hasAdviceProvider = { isCallingAi || !activeChatAnswer.isNullOrBlank() || latestSummaryText.isNotBlank() },
            isExpandedProvider = { isExpanded },
            onCollapseRequested = { root -> (root as? FrameLayout)?.let { collapseExpandedCard(it) } }
        ).also { controller ->
            dialogRenderer.taskBoardController = controller
            controller.dialogRenderer = dialogRenderer
        }
    }
    private var unreadDotView: View? = null
    private var pixelMeadowOrbBitmap: Bitmap? = null
    private var pixelPoppyBadgeBitmap: Bitmap? = null
    private var pixelHaloLogoBitmap: Bitmap? = null
    private var pixelHaloLogoSizePx: Int = 0
    private var lastKnownSummaryId: Long? = null
    private var prewarmedCardShell: CardShellHolder? = null
    private var lastWindowInsets: WindowInsetsCompat? = null
    private var rootGlobalLayoutListener: ViewTreeObserver.OnGlobalLayoutListener? = null
    private val visibleFrameRect = Rect()
    private val rootLocationOnScreen = IntArray(2)
    private var activeSpeechRecognizer: SpeechRecognizer? = null
    private var isRecordingVoice: Boolean = false
    private var activeHoldRunnable: Runnable? = null
    private var activeOutsideHoldRunnable: Runnable? = null
    private var cancelActiveVoiceSession: (() -> Unit)? = null

    private val skydiveOverlay by lazy { SkydiveOverlayController(this, windowManager) }
    private var screenshotHideRefCount: Int = 0
    private var bubbleWasVisibleBeforeScreenshotHide: Boolean = false
    private val skydiveSessionGen = AtomicLong(0L)
    private val skydiveSessionMemory = SkydiveSessionMemory()
    private var wakeSpeechRecognizer: SpeechRecognizer? = null
    private var skydiveAuraView: View? = null
    private var skydiveAuraAnimator: ValueAnimator? = null
    private var micTrampolineFallbackRunnable: Runnable? = null
    @Volatile private var isSkydiveSessionActive: Boolean = false
    private var consecutiveSilenceCount: Int = 0
    private var resumeListenRunnable: Runnable? = null
    private var ttsResumeWatchdogRunnable: Runnable? = null
    private var isWakeWordActive: Boolean = false
    private var isSkydiveListeningActive: Boolean = false
    private var isSkydiveRunningAgent: Boolean = false
    private var wakeWordMatchedInPartial: Boolean = false
    private var didAutoRetrySkydiveCmd: Boolean = false
    private var activeCapturedCommand: String = ""
    private var activeUtteranceStartElapsedMs: Long = 0L
    private var lastRmsExtendElapsedMs: Long = 0L
    private var speechStartedInActiveUtterance: Boolean = false
    @Volatile private var isMicFgsPromoted: Boolean = false
    private var activeSkydiveJob: Job? = null
    private var activeVoiceTrace: OrcaVoiceTraceBuffer? = null
    @Volatile private var lastMicPromoteError: String? = null

    private fun resolveDefaultRecognitionService(): String {
        return try {
            Settings.Secure.getString(contentResolver, "voice_recognition_service")
                ?.takeIf { it.isNotBlank() } ?: "unset"
        } catch (_: Throwable) {
            "unknown"
        }
    }

    private fun speechErrorName(error: Int): String = when (error) {
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "ERROR_NETWORK_TIMEOUT"
        SpeechRecognizer.ERROR_NETWORK -> "ERROR_NETWORK"
        SpeechRecognizer.ERROR_AUDIO -> "ERROR_AUDIO"
        SpeechRecognizer.ERROR_SERVER -> "ERROR_SERVER"
        SpeechRecognizer.ERROR_CLIENT -> "ERROR_CLIENT"
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "ERROR_SPEECH_TIMEOUT"
        SpeechRecognizer.ERROR_NO_MATCH -> "ERROR_NO_MATCH"
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "ERROR_RECOGNIZER_BUSY"
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "ERROR_INSUFFICIENT_PERMISSIONS"
        10 -> "ERROR_TOO_MANY_REQUESTS"
        11 -> "ERROR_SERVER_DISCONNECTED"
        12 -> "ERROR_LANGUAGE_NOT_SUPPORTED"
        13 -> "ERROR_LANGUAGE_UNAVAILABLE"
        else -> "ERROR_$error"
    }

    private fun traceForGen(expectedGen: Long): OrcaVoiceTraceBuffer? =
        activeVoiceTrace?.takeIf { !it.flushed && it.gen == expectedGen }

    private fun beginVoiceTrace(mode: String, gen: Long, wakeWord: String) {
        activeVoiceTrace?.takeIf { !it.flushed }?.let {
            flushVoiceTrace(outcome = "SUPERSEDED", isSuccess = false, errorDetail = "Replaced by $mode gen=$gen")
        }
        val prefs = UserPreferences.getInstance(this)
        val hasEndpoint = try { resolveAgenticEndpointConfig(prefs) != null } catch (_: Throwable) { false }
        val meta = "stt=${resolveDefaultRecognitionService()} | a11y=${AituScreenAccessibilityService.activeInstance != null} | ai=${prefs.getAiSourceMode().code}(ep=$hasEndpoint) | wake=\"$wakeWord\" | api=${Build.VERSION.SDK_INT}"
        val now = SystemClock.elapsedRealtime()
        val trace = OrcaVoiceTraceBuffer(mode = mode, gen = gen, startedElapsedMs = now, headerMeta = meta)
        trace.recordEvent(now, "START", "state=$currentBubbleState fgsMic=$isMicFgsPromoted")
        activeVoiceTrace = trace
    }

    private fun flushVoiceTrace(
        outcome: String,
        isSuccess: Boolean,
        errorCode: Int? = null,
        errorDetail: String? = null
    ) {
        val trace = activeVoiceTrace ?: return
        if (trace.flushed) return
        trace.flushed = true
        activeVoiceTrace = null
        val now = SystemClock.elapsedRealtime()
        val duration = (now - trace.startedElapsedMs).coerceAtLeast(0L)
        try {
            ApiDebugLogManager.init(applicationContext)
            ApiDebugLogManager.log(
                ApiDebugLogEntry(
                    provider = "ORCA_VOICE_TRACE",
                    model = "${trace.mode} gen=${trace.gen}",
                    endpoint = trace.headerMeta,
                    httpCode = errorCode,
                    isSuccess = isSuccess,
                    durationMs = duration,
                    promptPreview = trace.buildSummaryBody(now, outcome, isMicFgsPromoted),
                    errorMessage = errorDetail
                )
            )
        } catch (_: Throwable) {}
    }

    private val wakeTimeoutRunnable = Runnable {
        if (isWakeWordActive && !wakeWordMatchedInPartial) {
            Log.d(TAG, "Hết cửa sổ nghe wake-word Orca — tự tắt mic.")
            activeVoiceTrace?.recordEvent(SystemClock.elapsedRealtime(), "TIMEOUT", "wakeTimeoutRunnable")
            flushVoiceTrace(outcome = "WAKE_TIMEOUT", isSuccess = false)
            cleanupSkydiveAndWakeWord(dismissOverlay = true)
            updateShakeDetectorState()
        }
    }
    private fun extractMergedCandidates(bundle: Bundle?): List<String> {
        if (bundle == null) return emptyList()
        val stable = bundle.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            ?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
        val unstable = bundle.getStringArrayList("android.speech.extra.UNSTABLE_TEXT")
            ?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
        if (unstable.isEmpty()) return stable
        val unstableJoined = unstable.joinToString(" ").trim()
        val out = ArrayList<String>(stable.size + unstable.size + 1)
        if (stable.isNotEmpty()) {
            val firstStable = stable[0]
            if (unstableJoined.isNotEmpty()) {
                when {
                    unstableJoined.startsWith(firstStable, ignoreCase = true) -> out.add(unstableJoined)
                    !firstStable.endsWith(unstableJoined, ignoreCase = true) -> out.add("$firstStable $unstableJoined".trim())
                }
            }
            out.addAll(stable)
        } else if (unstableJoined.isNotEmpty()) {
            out.add(unstableJoined)
        }
        out.addAll(unstable)
        return out.distinct()
    }

    private fun buildSkydiveSpeechIntent(): Intent {
        return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "vi-VN")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "vi-VN")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2000L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1600L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 2500L)
        }
    }

    private fun refreshSkydiveCmdWatchdog(delayMs: Long) {
        val now = SystemClock.elapsedRealtime()
        if (activeUtteranceStartElapsedMs <= 0L) {
            activeUtteranceStartElapsedMs = now
        }
        val remaining = (activeUtteranceStartElapsedMs + MAX_UTTERANCE_CEILING_MS) - now
        if (remaining <= 0L) {
            return
        }
        bubbleLifecycleHandler.removeCallbacks(skydiveCmdTimeoutRunnable)
        bubbleLifecycleHandler.postDelayed(skydiveCmdTimeoutRunnable, delayMs.coerceAtMost(remaining))
    }

    private val skydiveCmdTimeoutRunnable = Runnable {
        if (isSkydiveListeningActive || (isWakeWordActive && wakeWordMatchedInPartial)) {
            Log.d(TAG, "Hết thời gian nghe lệnh Skydive.")
            val rescued = activeCapturedCommand.trim()
            val sessionActive = isSkydiveSessionActive
            activeVoiceTrace?.recordEvent(
                SystemClock.elapsedRealtime(),
                "TIMEOUT",
                "skydiveCmdTimeoutRunnable rescued=\"$rescued\""
            )
            if (rescued.isNotBlank()) {
                flushVoiceTrace(outcome = "CMD_TIMEOUT_RESCUED", isSuccess = true)
                stopWakeAndCommandRecognizerOnly()
                isSkydiveSessionActive = true
                consecutiveSilenceCount = 0
                updateSkydiveBubbleAura(true)
                launchSkydiveAgentCommand(rescued)
            } else {
                flushVoiceTrace(outcome = "CMD_TIMEOUT", isSuccess = false)
                stopWakeAndCommandRecognizerOnly()
                if (sessionActive) {
                    handleContinuousSilence()
                } else {
                    micTrampolineFallbackRunnable?.let { bubbleLifecycleHandler.removeCallbacks(it) }
                    micTrampolineFallbackRunnable = null
                    skydiveSessionGen.incrementAndGet()
                    demoteFromMicrophoneToSpecialUse()
                    updateSkydiveBubbleAura(false)
                    updateShakeDetectorState()
                }
            }
        }
    }

    private fun isSkydiveOrWakeBusy(): Boolean =
        isSkydiveSessionActive || isWakeWordActive || isSkydiveListeningActive || isSkydiveRunningAgent

    private fun cancelPendingSkydiveTimers() {
        resumeListenRunnable?.let { bubbleLifecycleHandler.removeCallbacks(it) }
        resumeListenRunnable = null
        ttsResumeWatchdogRunnable?.let { bubbleLifecycleHandler.removeCallbacks(it) }
        ttsResumeWatchdogRunnable = null
        micTrampolineFallbackRunnable?.let { bubbleLifecycleHandler.removeCallbacks(it) }
        micTrampolineFallbackRunnable = null
    }

    private fun updateSkydiveBubbleAura(active: Boolean) {
        skydiveAuraAnimator?.cancel()
        skydiveAuraAnimator = null
        val aura = skydiveAuraView ?: return
        if (!active || isDestroyedService || isExpanded) {
            aura.alpha = 0f
            aura.visibility = View.GONE
            return
        }
        aura.visibility = View.VISIBLE
        aura.alpha = 0.85f
        val animator = ValueAnimator.ofFloat(0.45f, 1.0f).apply {
            duration = 750L
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            addUpdateListener { va ->
                if (isDestroyedService || !isSkydiveSessionActive || isExpanded || skydiveAuraView !== aura) {
                    va.cancel()
                    aura.alpha = 0f
                    aura.visibility = View.GONE
                    return@addUpdateListener
                }
                aura.alpha = va.animatedValue as Float
            }
        }
        skydiveAuraAnimator = animator
        animator.start()
    }

    private fun ensureMicPromotionThenRun(expectedGen: Long, forCommand: Boolean) {
        if (expectedGen != skydiveSessionGen.get()) return
        if (isDestroyedService || !isScreenOn || isExpanded) {
            cleanupSkydiveAndWakeWord(dismissOverlay = false)
            return
        }
        val promoted = promoteForMicrophoneIfEligible()
        traceForGen(expectedGen)?.recordEvent(
            SystemClock.elapsedRealtime(),
            "FGS_DIRECT",
            "ok=$promoted err=${lastMicPromoteError ?: "none"}"
        )
        if (promoted || Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            if (forCommand) {
                startSkydiveCommandRecognizerInternal(expectedGen)
            } else {
                startWakeWordRecognizerInternal(expectedGen)
            }
            return
        }

        // Android 14/15: launch invisible non-touchable BubbleWakeActivity trampoline to gain PROCESS_STATE_TOP
        micTrampolineFallbackRunnable?.let { bubbleLifecycleHandler.removeCallbacks(it) }
        val fallback = Runnable {
            micTrampolineFallbackRunnable = null
            if (expectedGen != skydiveSessionGen.get() || wakeSpeechRecognizer != null) {
                return@Runnable
            }
            if (isDestroyedService || !isScreenOn || isExpanded) {
                cleanupSkydiveAndWakeWord(dismissOverlay = false)
                return@Runnable
            }
            Log.w(TAG, "Trampoline mic không phản hồi sau 450ms — thử khởi động STT trực tiếp.")
            traceForGen(expectedGen)?.recordEvent(SystemClock.elapsedRealtime(), "TRAMPOLINE_FALLBACK_450MS")
            if (forCommand) {
                startSkydiveCommandRecognizerInternal(expectedGen)
            } else {
                startWakeWordRecognizerInternal(expectedGen)
            }
        }
        micTrampolineFallbackRunnable = fallback
        bubbleLifecycleHandler.postDelayed(fallback, 450L)

        try {
            val trampolineIntent = Intent(this, BubbleWakeActivity::class.java).apply {
                action = BubbleWakeActivity.ACTION_PROMOTE_MIC_FOR_ORCA
                putExtra(BubbleWakeActivity.EXTRA_SKYDIVE_SESSION_GEN, expectedGen)
                putExtra(BubbleWakeActivity.EXTRA_FOR_COMMAND_MODE, forCommand)
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_NO_ANIMATION or
                        Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
                )
            }
            traceForGen(expectedGen)?.recordEvent(SystemClock.elapsedRealtime(), "TRAMPOLINE_LAUNCH")
            startActivity(trampolineIntent)
        } catch (e: Exception) {
            Log.w(TAG, "Không mở được BubbleWakeActivity trampoline: ${e.message}")
            traceForGen(expectedGen)?.recordEvent(SystemClock.elapsedRealtime(), "TRAMPOLINE_LAUNCH_ERR", "${e.javaClass.simpleName}:${e.message}")
            micTrampolineFallbackRunnable?.let { bubbleLifecycleHandler.removeCallbacks(it) }
            micTrampolineFallbackRunnable = null
            if (forCommand) {
                startSkydiveCommandRecognizerInternal(expectedGen)
            } else {
                startWakeWordRecognizerInternal(expectedGen)
            }
        }
    }

    private fun handleMicTrampolineResumed(expectedGen: Long, forCommand: Boolean) {
        if (isDestroyedService || !isScreenOn || isExpanded || expectedGen != skydiveSessionGen.get()) return
        val listeningFlagActive = if (forCommand) isSkydiveListeningActive else isWakeWordActive
        if (!listeningFlagActive) return
        micTrampolineFallbackRunnable?.let { bubbleLifecycleHandler.removeCallbacks(it) }
        micTrampolineFallbackRunnable = null
        // Attempt FGS mic promotion synchronously while BubbleWakeActivity is RESUMED (PROCESS_STATE_TOP)
        val fgsBefore = isMicFgsPromoted
        val fgsAfter = promoteForMicrophoneIfEligible()
        traceForGen(expectedGen)?.recordEvent(
            SystemClock.elapsedRealtime(),
            "TRAMPOLINE_RESUMED",
            "fgsBefore=$fgsBefore fgsAfter=$fgsAfter err=${lastMicPromoteError ?: "none"}"
        )
        if (forCommand) {
            startSkydiveCommandRecognizerInternal(expectedGen)
        } else {
            startWakeWordRecognizerInternal(expectedGen)
        }
    }

    private fun formatSpeechErrorMessage(error: Int): String = when (error) {
        SpeechRecognizer.ERROR_AUDIO -> "Lỗi micro khi ghi âm."
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Micro đang bận, thử lại sau nhé."
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Chưa đủ quyền Micro."
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Lỗi mạng khi nhận diện giọng nói."
        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> "Thiết bị chưa hỗ trợ nhận diện tiếng Việt."
        else -> "Không nhận diện được giọng nói (mã $error)."
    }

    private fun scheduleContinuousRelisten(expectedGen: Long, delayMs: Long = 320L) {
        bubbleLifecycleHandler.post {
            if (isDestroyedService || !isScreenOn || !isSkydiveSessionActive || expectedGen != skydiveSessionGen.get()) return@post
            cancelPendingSkydiveTimers()
            val r = Runnable {
                if (isDestroyedService || !isScreenOn || isExpanded || !isSkydiveSessionActive || expectedGen != skydiveSessionGen.get()) return@Runnable
                startSkydiveCommandListening(keepMicFgs = true)
            }
            resumeListenRunnable = r
            bubbleLifecycleHandler.postDelayed(r, delayMs)
        }
    }

    private fun handleContinuousSilence() {
        if (!isSkydiveSessionActive || isDestroyedService || !isScreenOn || isExpanded) {
            endSkydiveSession()
            return
        }
        consecutiveSilenceCount++
        if (consecutiveSilenceCount >= MAX_CONSECUTIVE_SILENCE) {
            endSkydiveSession(toastMessage = "Orca tạm nghỉ do không có lệnh mới")
        } else {
            scheduleContinuousRelisten(skydiveSessionGen.get(), delayMs = 350L)
        }
    }

    private fun endSkydiveSession(toastMessage: String? = null, goodbyeMessage: String? = null) {
        val wasSessionOrBusy = isSkydiveOrWakeBusy()
        val prefs = UserPreferences.getInstance(this)
        val shouldSpeakBye = !goodbyeMessage.isNullOrBlank() && wasSessionOrBusy && prefs.isScreenAgentTtsEnabled()
        cleanupSkydiveAndWakeWord(dismissOverlay = true)
        if (shouldSpeakBye) {
            try {
                com.csorca.orcaaitu.domain.voice.VoiceBriefingManager
                    .getInstance(this)
                    .speakShortResponse(goodbyeMessage!!, isEnglish = false, onComplete = null)
            } catch (_: Exception) {}
        }
        if (toastMessage != null) {
            Toast.makeText(this, toastMessage, Toast.LENGTH_SHORT).show()
        }
        if (!isExpanded && bubbleRootView != null && currentBubbleState == BubbleState.STATE_1_ACTIVE) {
            bubbleLifecycleHandler.removeCallbacks(toState2Runnable)
            bubbleLifecycleHandler.postDelayed(toState2Runnable, 2000L)
        }
        updateShakeDetectorState()
    }

    private fun promoteForMicrophoneIfEligible(): Boolean {
        if (isMicFgsPromoted) return true
        val hasMicPerm = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMicPerm) return false
        return try {
            val notification = SummaryNotificationHelper.buildBubbleForegroundNotification(this)
            val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            } else {
                0
            }
            ServiceCompat.startForeground(
                this,
                SummaryNotificationHelper.BUBBLE_FOREGROUND_NOTIFICATION_ID,
                notification,
                fgsType
            )
            lastMicPromoteError = null
            isMicFgsPromoted = true
            true
        } catch (se: SecurityException) {
            Log.w(TAG, "Android 14 chặn promote FGS microphone: ${se.message}")
            lastMicPromoteError = "${se.javaClass.simpleName}: ${se.message}"
            isMicFgsPromoted = false
            false
        } catch (t: Throwable) {
            Log.w(TAG, "Không thể promote FGS microphone: ${t.message}")
            lastMicPromoteError = "${t.javaClass.simpleName}: ${t.message}"
            isMicFgsPromoted = false
            false
        }
    }

    private fun demoteFromMicrophoneToSpecialUse() {
        if (!isMicFgsPromoted) return
        isMicFgsPromoted = false
        try {
            val notification = SummaryNotificationHelper.buildBubbleForegroundNotification(this)
            val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            } else {
                0
            }
            ServiceCompat.startForeground(
                this,
                SummaryNotificationHelper.BUBBLE_FOREGROUND_NOTIFICATION_ID,
                notification,
                fgsType
            )
        } catch (t: Throwable) {
            Log.w(TAG, "Không thể hạ FGS về specialUse: ${t.message}")
        }
    }

    private fun stopWakeAndCommandRecognizerOnly() {
        bubbleLifecycleHandler.removeCallbacks(wakeTimeoutRunnable)
        bubbleLifecycleHandler.removeCallbacks(skydiveCmdTimeoutRunnable)
        val rec = wakeSpeechRecognizer
        wakeSpeechRecognizer = null
        if (rec != null) {
            try { rec.cancel() } catch (_: Exception) {}
            try { rec.destroy() } catch (_: Exception) {}
        }
        isWakeWordActive = false
        isSkydiveListeningActive = false
        wakeWordMatchedInPartial = false
        activeCapturedCommand = ""
        activeUtteranceStartElapsedMs = 0L
        lastRmsExtendElapsedMs = 0L
        speechStartedInActiveUtterance = false
    }

    private fun cleanupSkydiveAndWakeWord(dismissOverlay: Boolean = true) {
        flushVoiceTrace(outcome = "CANCELLED_OR_CLEANUP", isSuccess = false)
        skydiveSessionGen.incrementAndGet()
        cancelPendingSkydiveTimers()
        didAutoRetrySkydiveCmd = false
        consecutiveSilenceCount = 0
        activeCapturedCommand = ""
        activeUtteranceStartElapsedMs = 0L
        lastRmsExtendElapsedMs = 0L
        speechStartedInActiveUtterance = false
        isSkydiveSessionActive = false
        updateSkydiveBubbleAura(false)
        skydiveSessionMemory.clear()
        try {
            com.csorca.orcaaitu.domain.voice.VoiceBriefingManager.getInstance(this).stop()
        } catch (_: Exception) {}
        stopWakeAndCommandRecognizerOnly()
        activeSkydiveJob?.cancel()
        activeSkydiveJob = null
        isSkydiveRunningAgent = false
        demoteFromMicrophoneToSpecialUse()
        if (dismissOverlay) {
            skydiveOverlay.dismissImmediate()
        }
    }

    private fun startOneShakeWakeWordListening() {
        if (isDestroyedService || !isScreenOn || isExpanded || isSkydiveOrWakeBusy()) return
        val prefs = UserPreferences.getInstance(this)
        if (!prefs.isScreenAgentEnabled()) return

        val hasMicPerm = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMicPerm) {
            try {
                ApiDebugLogManager.init(applicationContext)
                ApiDebugLogManager.log(
                    ApiDebugLogEntry(
                        provider = "ORCA_VOICE_TRACE",
                        model = "WAKE_ABORT",
                        endpoint = "stt=${resolveDefaultRecognitionService()} | api=${Build.VERSION.SDK_INT}",
                        isSuccess = false,
                        errorMessage = "NO_RECORD_AUDIO_PERMISSION"
                    )
                )
            } catch (_: Throwable) {}
            skydiveOverlay.showResult(
                message = "Chưa có quyền Micro để nghe \"${prefs.getScreenAgentWakeWord()}\". Mở Cài đặt AItu → Bong bóng nổi để cấp quyền.",
                isError = true,
                primaryActionLabel = "Mở Cài đặt",
                onPrimaryAction = {
                    try {
                        startActivity(OemSurvivalHelper.getAppDetailsSettingsIntent(this).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    } catch (_: Exception) {}
                    skydiveOverlay.dismissImmediate()
                    updateShakeDetectorState()
                },
                onDismiss = { updateShakeDetectorState() },
                autoDismissMs = 5500L
            )
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            try {
                ApiDebugLogManager.init(applicationContext)
                ApiDebugLogManager.log(
                    ApiDebugLogEntry(
                        provider = "ORCA_VOICE_TRACE",
                        model = "WAKE_ABORT",
                        endpoint = "stt=${resolveDefaultRecognitionService()} | api=${Build.VERSION.SDK_INT}",
                        isSuccess = false,
                        errorMessage = "STT_NOT_AVAILABLE"
                    )
                )
            } catch (_: Throwable) {}
            return
        }

        try {
            com.csorca.orcaaitu.domain.voice.VoiceBriefingManager.getInstance(this).stop()
        } catch (_: Exception) {}

        val expectedGen = skydiveSessionGen.incrementAndGet()
        beginVoiceTrace("WAKE", expectedGen, prefs.getScreenAgentWakeWord())
        didAutoRetrySkydiveCmd = false
        isWakeWordActive = true
        wakeWordMatchedInPartial = false
        updateShakeDetectorState()

        // Silent background listening: NO voice-recording popup overlay.
        ensureMicPromotionThenRun(expectedGen, forCommand = false)
    }

    private fun startWakeWordRecognizerInternal(expectedGen: Long) {
        if (isDestroyedService || !isScreenOn || isExpanded || expectedGen != skydiveSessionGen.get() || !isWakeWordActive || wakeSpeechRecognizer != null) {
            return
        }
        val prefs = UserPreferences.getInstance(this)
        val wakeWord = prefs.getScreenAgentWakeWord()

        try {
            val recognizer = SpeechRecognizer.createSpeechRecognizer(this)
            wakeSpeechRecognizer = recognizer
            activeCapturedCommand = ""
            activeUtteranceStartElapsedMs = 0L
            lastRmsExtendElapsedMs = 0L
            speechStartedInActiveUtterance = false

            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    if (wakeSpeechRecognizer !== recognizer || expectedGen != skydiveSessionGen.get()) return
                    traceForGen(expectedGen)?.recordEvent(SystemClock.elapsedRealtime(), "STT_READY")
                    if (!wakeWordMatchedInPartial) {
                        bubbleLifecycleHandler.removeCallbacks(wakeTimeoutRunnable)
                        bubbleLifecycleHandler.postDelayed(wakeTimeoutRunnable, 6500L)
                    }
                }
                override fun onBeginningOfSpeech() {
                    if (wakeSpeechRecognizer !== recognizer || expectedGen != skydiveSessionGen.get()) return
                    traceForGen(expectedGen)?.recordEvent(SystemClock.elapsedRealtime(), "STT_SPEECH_START")
                    speechStartedInActiveUtterance = true
                    if (!wakeWordMatchedInPartial) {
                        bubbleLifecycleHandler.removeCallbacks(wakeTimeoutRunnable)
                        bubbleLifecycleHandler.postDelayed(wakeTimeoutRunnable, 9500L)
                    } else {
                        refreshSkydiveCmdWatchdog(15_000L)
                    }
                }
                override fun onRmsChanged(rmsdB: Float) {
                    if (wakeSpeechRecognizer !== recognizer || expectedGen != skydiveSessionGen.get()) return
                    traceForGen(expectedGen)?.recordRms(rmsdB)
                    if (wakeWordMatchedInPartial && speechStartedInActiveUtterance && rmsdB > 2.5f) {
                        val now = SystemClock.elapsedRealtime()
                        if (now - lastRmsExtendElapsedMs >= 1000L) {
                            lastRmsExtendElapsedMs = now
                            refreshSkydiveCmdWatchdog(10_000L)
                        }
                    }
                }
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {
                    if (wakeSpeechRecognizer !== recognizer || expectedGen != skydiveSessionGen.get()) return
                    traceForGen(expectedGen)?.recordEvent(SystemClock.elapsedRealtime(), "STT_SPEECH_END")
                    speechStartedInActiveUtterance = false
                    if (wakeWordMatchedInPartial) {
                        refreshSkydiveCmdWatchdog(4_000L)
                    }
                }

                override fun onError(error: Int) {
                    if (wakeSpeechRecognizer !== recognizer || expectedGen != skydiveSessionGen.get()) return
                    val wasTriggered = wakeWordMatchedInPartial
                    val rescuedPartial = activeCapturedCommand.trim()
                    val recoverable = error == SpeechRecognizer.ERROR_NO_MATCH ||
                        error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
                    val errName = speechErrorName(error)
                    Log.w(TAG, "Wake STT error=$error (wasTriggered=$wasTriggered)")
                    traceForGen(expectedGen)?.recordEvent(
                        SystemClock.elapsedRealtime(),
                        "ERROR",
                        "code=$error($errName) wasTriggered=$wasTriggered captured=\"$rescuedPartial\""
                    )
                    stopWakeAndCommandRecognizerOnly()
                    if (wasTriggered && rescuedPartial.isNotBlank()) {
                        flushVoiceTrace(outcome = "ERROR_RESCUED_CMD", isSuccess = true, errorCode = error, errorDetail = errName)
                        isSkydiveSessionActive = true
                        consecutiveSilenceCount = 0
                        updateSkydiveBubbleAura(true)
                        launchSkydiveAgentCommand(rescuedPartial)
                    } else if (wasTriggered && recoverable && !didAutoRetrySkydiveCmd) {
                        flushVoiceTrace(outcome = "ERROR_TRIGGERED_RELISTEN", isSuccess = true, errorCode = error, errorDetail = errName)
                        isSkydiveSessionActive = true
                        consecutiveSilenceCount = 0
                        didAutoRetrySkydiveCmd = true
                        updateSkydiveBubbleAura(true)
                        scheduleContinuousRelisten(expectedGen, delayMs = 100L)
                    } else if (wasTriggered && !recoverable) {
                        flushVoiceTrace(outcome = "ERROR_TRIGGERED_$errName", isSuccess = false, errorCode = error, errorDetail = errName)
                        endSkydiveSession(toastMessage = formatSpeechErrorMessage(error))
                    } else {
                        flushVoiceTrace(outcome = "ERROR_$errName", isSuccess = false, errorCode = error, errorDetail = errName)
                        micTrampolineFallbackRunnable?.let { bubbleLifecycleHandler.removeCallbacks(it) }
                        micTrampolineFallbackRunnable = null
                        skydiveSessionGen.incrementAndGet()
                        demoteFromMicrophoneToSpecialUse()
                        updateShakeDetectorState()
                        if (!recoverable) {
                            Toast.makeText(
                                this@FloatingBubbleService,
                                formatSpeechErrorMessage(error),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    if (wakeSpeechRecognizer !== recognizer || expectedGen != skydiveSessionGen.get()) return
                    val stable = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
                    val unstable = partialResults?.getStringArrayList("android.speech.extra.UNSTABLE_TEXT")
                        ?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
                    val candidates = extractMergedCandidates(partialResults)
                    if (candidates.isEmpty()) return

                    val match = WakeWordMatcher.matchCandidates(candidates, wakeWord)
                    traceForGen(expectedGen)?.recordPartial(
                        SystemClock.elapsedRealtime(),
                        stable,
                        unstable,
                        "${match.matched}(alias=${match.matchedAlias},cmd=\"${match.inlineCommand}\")"
                    )
                    if (!wakeWordMatchedInPartial && match.matched) {
                        wakeWordMatchedInPartial = true
                        isSkydiveSessionActive = true
                        consecutiveSilenceCount = 0
                        speechStartedInActiveUtterance = true
                        activeUtteranceStartElapsedMs = SystemClock.elapsedRealtime()
                        bubbleLifecycleHandler.removeCallbacks(wakeTimeoutRunnable)
                        refreshSkydiveCmdWatchdog(10_000L)
                        triggerDoubleHapticFeedback()
                        updateSkydiveBubbleAura(true)
                        if (match.inlineCommand.isNotBlank()) {
                            activeCapturedCommand = match.inlineCommand
                        }
                    } else if (wakeWordMatchedInPartial) {
                        if (match.matched && match.inlineCommand.isNotBlank() && match.inlineCommand != activeCapturedCommand) {
                            activeCapturedCommand = match.inlineCommand
                            refreshSkydiveCmdWatchdog(10_000L)
                        } else if (match.matched) {
                            refreshSkydiveCmdWatchdog(10_000L)
                        }
                    }
                }

                override fun onResults(results: Bundle?) {
                    if (wakeSpeechRecognizer !== recognizer || expectedGen != skydiveSessionGen.get()) return
                    val candidates = extractMergedCandidates(results)
                    val wasTriggered = wakeWordMatchedInPartial
                    val rescuedPartial = activeCapturedCommand.trim()
                    val match = WakeWordMatcher.matchCandidates(candidates, wakeWord)
                    traceForGen(expectedGen)?.recordEvent(
                        SystemClock.elapsedRealtime(),
                        "RESULTS",
                        "stable=$candidates match=${match.matched}(alias=${match.matchedAlias},cmd=\"${match.inlineCommand}\") wasTriggered=$wasTriggered"
                    )

                    stopWakeAndCommandRecognizerOnly()

                    if (match.matched || wasTriggered) {
                        if (!wasTriggered) {
                            triggerDoubleHapticFeedback()
                        }
                        isSkydiveSessionActive = true
                        consecutiveSilenceCount = 0
                        updateSkydiveBubbleAura(true)
                        val cmd = when {
                            match.matched && match.inlineCommand.isNotBlank() -> match.inlineCommand
                            rescuedPartial.isNotBlank() -> rescuedPartial
                            else -> ""
                        }.trim()
                        if (cmd.isNotEmpty()) {
                            flushVoiceTrace(outcome = "MATCHED_CMD", isSuccess = true)
                            launchSkydiveAgentCommand(cmd)
                        } else if (!didAutoRetrySkydiveCmd) {
                            flushVoiceTrace(outcome = "MATCHED_RELISTEN", isSuccess = true)
                            didAutoRetrySkydiveCmd = true
                            scheduleContinuousRelisten(expectedGen, delayMs = 100L)
                        } else {
                            flushVoiceTrace(outcome = "MATCHED_SILENCE", isSuccess = false)
                            handleContinuousSilence()
                        }
                    } else {
                        flushVoiceTrace(outcome = "UNMATCHED", isSuccess = false)
                        micTrampolineFallbackRunnable?.let { bubbleLifecycleHandler.removeCallbacks(it) }
                        micTrampolineFallbackRunnable = null
                        skydiveSessionGen.incrementAndGet()
                        demoteFromMicrophoneToSpecialUse()
                        updateShakeDetectorState()
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })

            val speechIntent = buildSkydiveSpeechIntent()
            traceForGen(expectedGen)?.recordEvent(SystemClock.elapsedRealtime(), "STT_CREATE_AND_START", "fgsMic=$isMicFgsPromoted")
            recognizer.startListening(speechIntent)
            bubbleLifecycleHandler.postDelayed(wakeTimeoutRunnable, 9000L)
        } catch (e: Exception) {
            Log.e(TAG, "Lỗi khởi động nghe wake-word Orca: ${e.message}")
            traceForGen(expectedGen)?.recordEvent(SystemClock.elapsedRealtime(), "CREATE_EXCEPTION", "${e.javaClass.simpleName}:${e.message}")
            flushVoiceTrace(outcome = "CREATE_EXCEPTION", isSuccess = false, errorDetail = "${e.javaClass.simpleName}: ${e.message}")
            Toast.makeText(this, "Không thể mở micro: ${e.message ?: "lỗi không xác định"}", Toast.LENGTH_SHORT).show()
            cleanupSkydiveAndWakeWord(dismissOverlay = true)
            updateShakeDetectorState()
        }
    }

    private fun startSkydiveCommandListening(keepMicFgs: Boolean = false) {
        if (isDestroyedService || !isScreenOn || isExpanded) return
        stopWakeAndCommandRecognizerOnly()
        try {
            com.csorca.orcaaitu.domain.voice.VoiceBriefingManager.getInstance(this).stop()
        } catch (_: Exception) {}

        val hasMicPerm = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMicPerm || !SpeechRecognizer.isRecognitionAvailable(this)) {
            endSkydiveSession(toastMessage = "Không thể mở micro để nghe lệnh.")
            return
        }

        skydiveOverlay.dismissWithFade()
        updateSkydiveBubbleAura(true)

        val expectedGen = skydiveSessionGen.incrementAndGet()
        beginVoiceTrace("CMD", expectedGen, UserPreferences.getInstance(this).getScreenAgentWakeWord())
        isSkydiveListeningActive = true
        updateShakeDetectorState()

        if (!keepMicFgs || !isMicFgsPromoted) {
            ensureMicPromotionThenRun(expectedGen, forCommand = true)
        } else {
            traceForGen(expectedGen)?.recordEvent(SystemClock.elapsedRealtime(), "FGS_REUSED", "fgsMic=$isMicFgsPromoted")
            startSkydiveCommandRecognizerInternal(expectedGen)
        }
    }

    private fun startSkydiveCommandRecognizerInternal(expectedGen: Long) {
        if (isDestroyedService || !isScreenOn || isExpanded || expectedGen != skydiveSessionGen.get() || !isSkydiveListeningActive || wakeSpeechRecognizer != null) {
            return
        }

        try {
            val recognizer = SpeechRecognizer.createSpeechRecognizer(this)
            wakeSpeechRecognizer = recognizer
            activeCapturedCommand = ""
            activeUtteranceStartElapsedMs = SystemClock.elapsedRealtime()
            lastRmsExtendElapsedMs = 0L
            speechStartedInActiveUtterance = false

            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    if (wakeSpeechRecognizer !== recognizer || expectedGen != skydiveSessionGen.get()) return
                    traceForGen(expectedGen)?.recordEvent(SystemClock.elapsedRealtime(), "STT_READY")
                    refreshSkydiveCmdWatchdog(12_000L)
                }
                override fun onBeginningOfSpeech() {
                    if (wakeSpeechRecognizer !== recognizer || expectedGen != skydiveSessionGen.get()) return
                    traceForGen(expectedGen)?.recordEvent(SystemClock.elapsedRealtime(), "STT_SPEECH_START")
                    speechStartedInActiveUtterance = true
                    refreshSkydiveCmdWatchdog(15_000L)
                }
                override fun onRmsChanged(rmsdB: Float) {
                    if (wakeSpeechRecognizer !== recognizer || expectedGen != skydiveSessionGen.get()) return
                    traceForGen(expectedGen)?.recordRms(rmsdB)
                    if (speechStartedInActiveUtterance && rmsdB > 2.5f) {
                        val now = SystemClock.elapsedRealtime()
                        if (now - lastRmsExtendElapsedMs >= 1000L) {
                            lastRmsExtendElapsedMs = now
                            refreshSkydiveCmdWatchdog(10_000L)
                        }
                    }
                }
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {
                    if (wakeSpeechRecognizer !== recognizer || expectedGen != skydiveSessionGen.get()) return
                    traceForGen(expectedGen)?.recordEvent(SystemClock.elapsedRealtime(), "STT_SPEECH_END")
                    speechStartedInActiveUtterance = false
                    refreshSkydiveCmdWatchdog(4_000L)
                }
                override fun onError(error: Int) {
                    if (wakeSpeechRecognizer !== recognizer || expectedGen != skydiveSessionGen.get()) return
                    val rescued = activeCapturedCommand.trim()
                    val recoverable = error == SpeechRecognizer.ERROR_NO_MATCH ||
                        error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
                    val errName = speechErrorName(error)
                    Log.w(TAG, "Skydive command STT error=$error")
                    traceForGen(expectedGen)?.recordEvent(
                        SystemClock.elapsedRealtime(),
                        "ERROR",
                        "code=$error($errName) lastPartial=\"$rescued\""
                    )
                    stopWakeAndCommandRecognizerOnly()
                    if (rescued.isNotBlank()) {
                        flushVoiceTrace(outcome = "CMD_ERROR_RESCUED", isSuccess = true, errorCode = error, errorDetail = errName)
                        consecutiveSilenceCount = 0
                        launchSkydiveAgentCommand(rescued)
                    } else if (isSkydiveSessionActive && recoverable) {
                        flushVoiceTrace(outcome = "CMD_ERROR_$errName", isSuccess = false, errorCode = error, errorDetail = errName)
                        handleContinuousSilence()
                    } else {
                        flushVoiceTrace(outcome = "CMD_ERROR_FATAL_$errName", isSuccess = false, errorCode = error, errorDetail = errName)
                        endSkydiveSession(
                            toastMessage = if (!recoverable) formatSpeechErrorMessage(error) else null
                        )
                    }
                }
                override fun onPartialResults(partialResults: Bundle?) {
                    if (wakeSpeechRecognizer !== recognizer || expectedGen != skydiveSessionGen.get()) return
                    val stable = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
                    val unstable = partialResults?.getStringArrayList("android.speech.extra.UNSTABLE_TEXT")
                        ?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
                    val candidates = extractMergedCandidates(partialResults)
                    if (candidates.isNotEmpty()) {
                        traceForGen(expectedGen)?.recordPartial(SystemClock.elapsedRealtime(), stable, unstable, "cmd")
                    }
                    val text = candidates.firstOrNull().orEmpty()
                    if (text.isNotEmpty()) {
                        speechStartedInActiveUtterance = true
                        if (text != activeCapturedCommand) {
                            activeCapturedCommand = text
                            refreshSkydiveCmdWatchdog(10_000L)
                        }
                    }
                }
                override fun onResults(results: Bundle?) {
                    if (wakeSpeechRecognizer !== recognizer || expectedGen != skydiveSessionGen.get()) return
                    val candidates = extractMergedCandidates(results)
                    val rescued = activeCapturedCommand.trim()
                    val finalText = candidates.firstOrNull().orEmpty().ifBlank { rescued }
                    traceForGen(expectedGen)?.recordEvent(
                        SystemClock.elapsedRealtime(),
                        "RESULTS",
                        "stable=$candidates final=\"$finalText\""
                    )
                    stopWakeAndCommandRecognizerOnly()
                    if (finalText.isNotBlank()) {
                        flushVoiceTrace(outcome = "CMD_OK", isSuccess = true)
                        consecutiveSilenceCount = 0
                        launchSkydiveAgentCommand(finalText)
                    } else if (isSkydiveSessionActive) {
                        flushVoiceTrace(outcome = "CMD_BLANK_SILENCE", isSuccess = false)
                        handleContinuousSilence()
                    } else {
                        flushVoiceTrace(outcome = "CMD_BLANK_STOP", isSuccess = false)
                        micTrampolineFallbackRunnable?.let { bubbleLifecycleHandler.removeCallbacks(it) }
                        micTrampolineFallbackRunnable = null
                        skydiveSessionGen.incrementAndGet()
                        demoteFromMicrophoneToSpecialUse()
                        updateSkydiveBubbleAura(false)
                        updateShakeDetectorState()
                    }
                }
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })

            val speechIntent = buildSkydiveSpeechIntent()
            traceForGen(expectedGen)?.recordEvent(SystemClock.elapsedRealtime(), "STT_CREATE_AND_START", "fgsMic=$isMicFgsPromoted")
            recognizer.startListening(speechIntent)
            refreshSkydiveCmdWatchdog(12_000L)
        } catch (e: Exception) {
            Log.e(TAG, "Lỗi khởi động nghe lệnh Skydive: ${e.message}")
            traceForGen(expectedGen)?.recordEvent(SystemClock.elapsedRealtime(), "CREATE_EXCEPTION", "${e.javaClass.simpleName}:${e.message}")
            flushVoiceTrace(outcome = "CREATE_EXCEPTION", isSuccess = false, errorDetail = "${e.javaClass.simpleName}: ${e.message}")
            Toast.makeText(this, "Không thể mở micro nghe lệnh: ${e.message ?: "lỗi không xác định"}", Toast.LENGTH_SHORT).show()
            cleanupSkydiveAndWakeWord(dismissOverlay = true)
            updateShakeDetectorState()
        }
    }

    private fun launchSkydiveAgentCommand(commandText: String) {
        if (isDestroyedService) return
        val prefs = UserPreferences.getInstance(this)
        val endpointConfig = resolveAgenticEndpointConfig(prefs)
        if (endpointConfig == null) {
            endSkydiveSession()
            skydiveOverlay.showResult(
                message = "Chưa có mã Cloud Key hoặc API Key Gemini để chạy Orca. Hãy cấu hình trong Cài đặt.",
                isError = true,
                onDismiss = { updateShakeDetectorState() },
                autoDismissMs = 6000L
            )
            return
        }

        val baseController = AituScreenAccessibilityService.activeInstance ?: object : ScreenController {
            override fun isConnected(): Boolean = false
            override fun captureSnapshot(): ScreenSnapshot? = null
            override fun captureForegroundPackage(): String? = null
            override suspend fun clickNode(id: Int, allowSensitive: Boolean): ActionOutcome =
                ActionOutcome(false, "Chưa bật quyền Trợ năng 'AItu - Trợ lý màn hình Orca' trong Cài đặt.")
            override suspend fun tapPoint(x: Int, y: Int, allowSensitive: Boolean): ActionOutcome =
                ActionOutcome(false, "Chưa bật quyền Trợ năng 'AItu - Trợ lý màn hình Orca' trong Cài đặt.")
            override suspend fun longPress(x: Int, y: Int, durationMs: Long, allowSensitive: Boolean): ActionOutcome =
                ActionOutcome(false, "Chưa bật quyền Trợ năng 'AItu - Trợ lý màn hình Orca' trong Cài đặt.")
            override suspend fun drag(
                x1: Int, y1: Int, x2: Int, y2: Int, durationMs: Long, holdBeforeDrag: Boolean, allowSensitive: Boolean
            ): ActionOutcome =
                ActionOutcome(false, "Chưa bật quyền Trợ năng 'AItu - Trợ lý màn hình Orca' trong Cài đặt.")
            override suspend fun typeText(id: Int, text: String, submit: Boolean, allowSensitive: Boolean): ActionOutcome =
                ActionOutcome(false, "Chưa bật quyền Trợ năng 'AItu - Trợ lý màn hình Orca' trong Cài đặt.")
            override suspend fun scroll(direction: String, allowSensitive: Boolean): ActionOutcome =
                ActionOutcome(false, "Chưa bật quyền Trợ năng.")
            override fun pressBack(): ActionOutcome =
                ActionOutcome(false, "Chưa bật quyền Trợ năng.")
            override fun pressHome(): ActionOutcome =
                ActionOutcome(false, "Chưa bật quyền Trợ năng.")
            override fun listInstalledApps(query: String): List<ResolvedAppTarget> = emptyList()
            override fun openApp(appName: String): ActionOutcome =
                ActionOutcome(false, "Chưa bật quyền Trợ năng để mở ứng dụng.")
            override fun openUrl(url: String): ActionOutcome =
                ScreenIntentHelper.launchValidatedUrl(this@FloatingBubbleService, url)
            override fun openSettings(section: String): ActionOutcome =
                ScreenIntentHelper.launchSettingsSection(this@FloatingBubbleService, section)
        }

        val sessionGen = skydiveSessionGen.incrementAndGet()
        val controller = object : ScreenController by baseController {
            override suspend fun captureScreenshot(allowSensitive: Boolean): ScreenCaptureResult {
                if (!baseController.isConnected()) {
                    return ScreenCaptureResult(
                        ok = false,
                        message = "Chưa bật quyền Trợ năng 'AItu - Trợ lý màn hình Orca' để chụp màn hình."
                    )
                }
                var didAcquireHide = false
                return try {
                    // Hide & ref-count strictly on Main so rapid/cancelled sessions never race or stick INVISIBLE
                    withContext(Dispatchers.Main) {
                        if (screenshotHideRefCount == 0) {
                            bubbleWasVisibleBeforeScreenshotHide = bubbleRootView?.visibility == View.VISIBLE
                            skydiveOverlay.setTemporarilyHidden(true)
                            bubbleRootView?.visibility = View.INVISIBLE
                        }
                        screenshotHideRefCount++
                        didAcquireHide = true
                    }
                    delay(40L)
                    baseController.captureScreenshot(allowSensitive)
                } finally {
                    if (didAcquireHide) {
                        bubbleLifecycleHandler.post {
                            screenshotHideRefCount = (screenshotHideRefCount - 1).coerceAtLeast(0)
                            if (screenshotHideRefCount == 0 && !isDestroyedService) {
                                skydiveOverlay.setTemporarilyHidden(false)
                                if (bubbleWasVisibleBeforeScreenshotHide) {
                                    bubbleRootView?.visibility = View.VISIBLE
                                }
                            }
                        }
                    }
                }
            }
        }

        val bridge = object : AituActionBridge {
            override suspend fun createNote(title: String, content: String): ActionOutcome {
                return try {
                    val repo = SharedNoteRepositoryImpl(AppDatabase.getDatabase(this@FloatingBubbleService).sharedNoteDao())
                    val id = repo.createNote(title = title.ifBlank { "Ghi chú Orca" }, content = content, isPrivate = false)
                    ActionOutcome(true, "Đã lưu ghi chú #$id.")
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    ActionOutcome(false, "Không lưu được ghi chú: ${e.message}")
                }
            }

            override suspend fun setAlarm(label: String, timeHhmm: String, dateDdMmYyyy: String): ActionOutcome {
                return try {
                    val parts = timeHhmm.split(":")
                    val h = parts.getOrNull(0)?.trim()?.toIntOrNull() ?: return ActionOutcome(false, "Giờ không hợp lệ: $timeHhmm")
                    val m = parts.getOrNull(1)?.trim()?.toIntOrNull() ?: return ActionOutcome(false, "Phút không hợp lệ: $timeHhmm")
                    val cal = Calendar.getInstance().apply {
                        val dParts = dateDdMmYyyy.split("/")
                        if (dParts.size >= 2) {
                            val d = dParts[0].trim().toIntOrNull()
                            val mo = dParts[1].trim().toIntOrNull()
                            val yr = dParts.getOrNull(2)?.trim()?.toIntOrNull()
                            if (yr != null && yr in 2025..2100) set(Calendar.YEAR, yr)
                            if (mo != null && mo in 1..12) set(Calendar.MONTH, mo - 1)
                            if (d != null && d in 1..31) set(Calendar.DAY_OF_MONTH, d)
                        }
                        set(Calendar.HOUR_OF_DAY, h.coerceIn(0, 23))
                        set(Calendar.MINUTE, m.coerceIn(0, 59))
                        set(Calendar.SECOND, 0)
                        set(Calendar.MILLISECOND, 0)
                    }
                    val res = SystemAlarmHelper.scheduleSmartAlarms(
                        context = this@FloatingBubbleService,
                        taskTitle = label.ifBlank { "Nhắc nhở Orca" },
                        targetCalendar = cal,
                        mode = AlarmCascadeMode.X1,
                        skipUi = true
                    )
                    if (res.isSuccess) ActionOutcome(true, "Đã đặt báo thức $timeHhmm ($label).")
                    else ActionOutcome(false, res.exceptionOrNull()?.message ?: "Không đặt được báo thức.")
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    ActionOutcome(false, "Lỗi đặt báo thức: ${e.message}")
                }
            }
        }

        cancelPendingSkydiveTimers()
        activeSkydiveJob?.cancel()
        isSkydiveRunningAgent = true
        isSkydiveSessionActive = true
        updateShakeDetectorState()
        skydiveOverlay.showActing("Đang xử lý: \"$commandText\"") {
            endSkydiveSession(toastMessage = "Đã tắt chế độ Orca")
        }

        val loop = AgenticToolLoop(
            llmGateway = OkHttpAgenticToolClient(endpointConfig),
            screenController = controller,
            actionBridge = bridge
        )

        // Run off Main thread so DB memory reads, Accessibility binder IPC & PackageManager queries never jank/ANR
        activeSkydiveJob = serviceScope.launch(Dispatchers.IO) {
            try {
                val appContextSnippet = try {
                    val fixed = prefs.getCustomFixedContext().trim()
                    val latestDaily = if (prefs.isContextualMemoryRollupEnabled()) {
                        AppDatabase.getDatabase(this@FloatingBubbleService)
                            .dailyMemoryDao()
                            .getRecentDailyMemories(1)
                            .firstOrNull()
                            ?.condensedMemory
                            ?.trim()
                            .orEmpty()
                    } else {
                        ""
                    }
                    buildString {
                        if (fixed.isNotEmpty()) append(fixed.take(600))
                        if (latestDaily.isNotEmpty()) {
                            if (isNotEmpty()) append('\n')
                            append(latestDaily.take(800))
                        }
                    }
                } catch (_: Exception) {
                    ""
                }
                val sessionMemoryCtx = skydiveSessionMemory.formatForPrompt(appContextSnippet)
                val agentStartElapsedMs = SystemClock.elapsedRealtime()

                loop.run(commandText, sessionMemoryContext = sessionMemoryCtx) { update ->
                    bubbleLifecycleHandler.post {
                        if (isDestroyedService || sessionGen != skydiveSessionGen.get()) return@post
                        when (update) {
                            is AgentStepUpdate.Thinking -> {
                                val stepTag = if (update.maxSteps > 0) "(${update.step}/${update.maxSteps})" else "(bước ${update.step})"
                                skydiveOverlay.showActing("Orca đang xem màn hình $stepTag...") {
                                    endSkydiveSession(toastMessage = "Đã tắt chế độ Orca")
                                }
                            }
                            is AgentStepUpdate.ExecutingTool -> {
                                val stepTag = if (update.maxSteps > 0) "(${update.step}/${update.maxSteps})" else "(bước ${update.step})"
                                skydiveOverlay.showActing("${update.label} $stepTag") {
                                    endSkydiveSession(toastMessage = "Đã tắt chế độ Orca")
                                }
                            }
                            is AgentStepUpdate.AwaitingSafetyConfirm -> {
                                triggerHapticFeedback()
                                skydiveOverlay.showSafetyConfirmation(
                                    reason = update.reason,
                                    onAllow = { update.onDecision(true) },
                                    onDeny = { update.onDecision(false) }
                                )
                            }
                            is AgentStepUpdate.Completed -> {
                                isSkydiveRunningAgent = false
                                val elapsedMs = (SystemClock.elapsedRealtime() - agentStartElapsedMs).coerceAtLeast(0L)
                                val actionsTrail = if (update.executedActions.isNotEmpty()) {
                                    val safeTrailItems = update.executedActions.takeLast(30).map { entry ->
                                        if (entry.startsWith("type_text(")) {
                                            "type_text([ĐÃ ẨN]):${entry.substringAfterLast(':', "?")}"
                                        } else {
                                            entry
                                        }
                                    }
                                    val prefix = if (update.executedActions.size > 30) "… " else ""
                                    val shown = (prefix + safeTrailItems.joinToString(" → ")).take(1800)
                                    "\n[Tools (${update.executedActions.size})]: $shown"
                                } else {
                                    "\n[Tools (0)]"
                                }
                                try {
                                    ApiDebugLogManager.init(applicationContext)
                                    ApiDebugLogManager.log(
                                        ApiDebugLogEntry(
                                            provider = "ORCA_AGENT",
                                            model = update.modelUsed.ifBlank { endpointConfig.sourceMode.code },
                                            endpoint = "skydive",
                                            isSuccess = true,
                                            durationMs = elapsedMs,
                                            promptPreview = commandText,
                                            rawResponseSnippet = "${update.message}$actionsTrail"
                                        )
                                    )
                                } catch (_: Throwable) {}
                                if (update.shouldEndSession) {
                                    endSkydiveSession(
                                        toastMessage = "Đã tắt chế độ Orca",
                                        goodbyeMessage = update.message
                                    )
                                    return@post
                                }
                                skydiveSessionMemory.recordTurn(
                                    userCommand = commandText,
                                    actionsTaken = update.executedActions,
                                    assistantReply = update.message,
                                    endApp = update.endPackageName
                                )
                                val ttsEnabled = prefs.isScreenAgentTtsEnabled()
                                val stayOpen = isSkydiveSessionActive

                                if (stayOpen) {
                                    skydiveOverlay.showResult(
                                        message = update.message,
                                        isError = false,
                                        primaryActionLabel = "Tắt Orca",
                                        onPrimaryAction = { endSkydiveSession(toastMessage = "Đã tắt chế độ Orca") },
                                        onDismiss = { endSkydiveSession(toastMessage = "Đã tắt chế độ Orca") },
                                        autoDismissMs = 0L
                                    )
                                    if (ttsEnabled) {
                                        var didExtendWatchdog = false
                                        val watchdogRef = AtomicReference<Runnable?>(null)
                                        val watchdog = Runnable {
                                            if (isDestroyedService || !isSkydiveSessionActive || sessionGen != skydiveSessionGen.get()) return@Runnable
                                            val stillSpeaking = try {
                                                com.csorca.orcaaitu.domain.voice.VoiceBriefingManager
                                                    .getInstance(this@FloatingBubbleService)
                                                    .isSpeakingFlow.value
                                            } catch (_: Exception) {
                                                false
                                            }
                                            if (stillSpeaking && !didExtendWatchdog) {
                                                didExtendWatchdog = true
                                                watchdogRef.get()?.let { bubbleLifecycleHandler.postDelayed(it, 6_000L) }
                                            } else {
                                                scheduleContinuousRelisten(sessionGen, delayMs = 200L)
                                            }
                                        }
                                        watchdogRef.set(watchdog)
                                        ttsResumeWatchdogRunnable = watchdog
                                        bubbleLifecycleHandler.postDelayed(watchdog, 20_000L)
                                        try {
                                            com.csorca.orcaaitu.domain.voice.VoiceBriefingManager
                                                .getInstance(this@FloatingBubbleService)
                                                .speakShortResponse(
                                                    update.message,
                                                    isEnglish = false,
                                                    onComplete = {
                                                        scheduleContinuousRelisten(sessionGen, delayMs = 600L)
                                                    }
                                                )
                                        } catch (_: Exception) {
                                            scheduleContinuousRelisten(sessionGen, delayMs = 600L)
                                        }
                                    } else {
                                        scheduleContinuousRelisten(sessionGen, delayMs = 3200L)
                                    }
                                } else {
                                    if (ttsEnabled) {
                                        try {
                                            com.csorca.orcaaitu.domain.voice.VoiceBriefingManager
                                                .getInstance(this@FloatingBubbleService)
                                                .speakShortResponse(update.message, isEnglish = false)
                                        } catch (_: Exception) {}
                                    }
                                    skydiveOverlay.showResult(
                                        message = update.message,
                                        isError = false,
                                        primaryActionLabel = "Nói tiếp",
                                        onPrimaryAction = { startSkydiveCommandListening() },
                                        onDismiss = { updateShakeDetectorState() },
                                        autoDismissMs = 7500L
                                    )
                                }
                            }
                            is AgentStepUpdate.Error -> {
                                isSkydiveRunningAgent = false
                                val elapsedMs = (SystemClock.elapsedRealtime() - agentStartElapsedMs).coerceAtLeast(0L)
                                try {
                                    ApiDebugLogManager.init(applicationContext)
                                    ApiDebugLogManager.log(
                                        ApiDebugLogEntry(
                                            provider = "ORCA_AGENT",
                                            model = endpointConfig.sourceMode.code,
                                            endpoint = "skydive",
                                            isSuccess = false,
                                            durationMs = elapsedMs,
                                            promptPreview = commandText,
                                            errorMessage = update.message
                                        )
                                    )
                                } catch (_: Throwable) {}
                                val a11yMissing = AituScreenAccessibilityService.activeInstance == null
                                if (a11yMissing) {
                                    endSkydiveSession()
                                    skydiveOverlay.showResult(
                                        message = update.message,
                                        isError = true,
                                        primaryActionLabel = "Bật Trợ năng",
                                        onPrimaryAction = {
                                            try {
                                                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                            } catch (_: Exception) {}
                                            skydiveOverlay.dismissImmediate()
                                            updateShakeDetectorState()
                                        },
                                        onDismiss = { updateShakeDetectorState() },
                                        autoDismissMs = 7500L
                                    )
                                } else if (isSkydiveSessionActive) {
                                    skydiveOverlay.showResult(
                                        message = update.message,
                                        isError = true,
                                        primaryActionLabel = "Tắt Orca",
                                        onPrimaryAction = { endSkydiveSession(toastMessage = "Đã tắt chế độ Orca") },
                                        onDismiss = { endSkydiveSession(toastMessage = "Đã tắt chế độ Orca") },
                                        autoDismissMs = 0L
                                    )
                                    scheduleContinuousRelisten(sessionGen, delayMs = 1500L)
                                } else {
                                    skydiveOverlay.showResult(
                                        message = update.message,
                                        isError = true,
                                        primaryActionLabel = "Thử lại",
                                        onPrimaryAction = {
                                            startSkydiveCommandListening()
                                            updateShakeDetectorState()
                                        },
                                        onDismiss = { updateShakeDetectorState() },
                                        autoDismissMs = 7500L
                                    )
                                }
                            }
                            AgentStepUpdate.Cancelled -> {
                                isSkydiveRunningAgent = false
                                skydiveOverlay.dismissImmediate()
                                updateShakeDetectorState()
                            }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                bubbleLifecycleHandler.post {
                    if (!isDestroyedService && sessionGen == skydiveSessionGen.get()) {
                        isSkydiveRunningAgent = false
                        updateShakeDetectorState()
                    }
                }
            }
        }
    }

    private fun resolveAgenticEndpointConfig(prefs: UserPreferences): AgenticEndpointConfig? {
        return when (prefs.getAiSourceMode()) {
            AiKeySourceMode.CUSTOM_KEYS -> {
                val geminiKey = prefs.getKeyPool()
                    .firstOrNull { it.isEnabled && it.rawKey.isNotBlank() && it.provider == AiProviderType.GEMINI }
                if (geminiKey != null) {
                    AgenticEndpointConfig(
                        sourceMode = AiKeySourceMode.CUSTOM_KEYS,
                        geminiKeyConfig = geminiKey
                    )
                } else {
                    val code = prefs.getProxyAccessCode()
                    if (code.isNotBlank()) {
                        AgenticEndpointConfig(
                            sourceMode = AiKeySourceMode.MANAGED_CODE,
                            proxyBaseUrl = BuildConfig.PROXY_BASE_URL,
                            proxyAccessCode = code,
                            proxyClientId = prefs.getOrCreateProxyClientId()
                        )
                    } else null
                }
            }
            AiKeySourceMode.MANAGED_CODE -> {
                val code = prefs.getProxyAccessCode()
                if (code.isBlank()) return null
                AgenticEndpointConfig(
                    sourceMode = AiKeySourceMode.MANAGED_CODE,
                    proxyBaseUrl = BuildConfig.PROXY_BASE_URL,
                    proxyAccessCode = code,
                    proxyClientId = prefs.getOrCreateProxyClientId()
                )
            }
        }
    }

    private fun cleanupVoiceRecording() {
        val wasVoiceActive = isRecordingVoice || activeSpeechRecognizer != null || activeHoldRunnable != null
        activeHoldRunnable?.let { bubbleLifecycleHandler.removeCallbacks(it) }
        activeHoldRunnable = null
        activeOutsideHoldRunnable?.let { bubbleLifecycleHandler.removeCallbacks(it) }
        activeOutsideHoldRunnable = null
        try {
            activeSpeechRecognizer?.cancel()
            activeSpeechRecognizer?.destroy()
        } catch (_: Exception) {}
        activeSpeechRecognizer = null
        isRecordingVoice = false
        if (wasVoiceActive) {
            cancelActiveVoiceSession?.invoke()
        }
    }

    private val suppressActionModeCallback = object : ActionMode.Callback {
        override fun onCreateActionMode(mode: ActionMode?, menu: Menu?): Boolean = false
        override fun onPrepareActionMode(mode: ActionMode?, menu: Menu?): Boolean = false
        override fun onActionItemClicked(mode: ActionMode?, item: MenuItem?): Boolean = false
        override fun onDestroyActionMode(mode: ActionMode?) {}
    }

    private class CardShellHolder(
        val cardLayout: LinearLayout,
        val headerRow: LinearLayout,
        val titleTv: TextView,
        val modelTv: TextView,
        val openAppBtn: TextView,
        val sessionsScroll: HorizontalScrollView,
        val sessionsLayout: LinearLayout,
        val addSessionBtn: TextView,
        val scrollView: ScrollView,
        val contentLayout: LinearLayout,
        val sec1Box: LinearLayout,
        val adviceTv: TextView,
        val notesContainer: LinearLayout,
        val tasksBoardLayout: LinearLayout,
        val inputCard: LinearLayout,
        val queryEt: SelectionAwareEditText,
        val sendBtn: TextView,
        val quickActionBar: View,
        val thinkingChipRow: LinearLayout? = null,
        val voiceVisualizerBubble: View? = null,
        val soundVisualizerView: SoundWaveVisualizerView? = null,
        val refreshQueuedHint: (() -> Unit)? = null
    )

    private fun updateSummaryTextAndParseEagerly(newSummary: String, scope: CoroutineScope = serviceScope, preParsed: ParsedSummary? = null) {
        latestSummaryText = newSummary
        val currentGen = summaryParseGen.incrementAndGet()
        activeSummaryParseJob?.cancel()
        if (newSummary.isBlank()) {
            activeSummaryParseJob = null
            cachedParsedSummary = ParsedSummary(
                rawCleanText = "", reasoningNotes = null, conciseAdvice = "",
                criticalQuestions = emptyList(), tasksToDo = emptyList(),
                tasksDone = emptyList(), tasksPlanned = emptyList()
            )
            return
        }
        if (preParsed != null) { activeSummaryParseJob = null; cachedParsedSummary = preParsed; return }
        // Retain existing cachedParsedSummary during in-session streaming to avoid UI flicker
        activeSummaryParseJob = scope.launch(Dispatchers.Default) {
            val parsed = SummaryParser.parse(newSummary)
            if (isActive && summaryParseGen.get() == currentGen) {
                cachedParsedSummary = parsed
            }
        }
    }

    private enum class SendBtnState {
        CALLING_AI,
        DEFER_HAS_TEXT,
        DEFER_EMPTY,
        HAS_TEXT,
        EMPTY
    }

    @Volatile
    private var pendingThemeShellRebuild: Boolean = false

    private var cachedSendDrawableThemeKey: String = ""
    private lateinit var sendBtnBgCallingAi: Drawable
    private lateinit var sendBtnBgDeferActive: Drawable
    private lateinit var sendBtnBgDeferIdle: Drawable
    private lateinit var sendBtnBgActive: Drawable
    private lateinit var sendBtnBgInactive: Drawable
    private var currentSendBtnState: SendBtnState? = null

    private fun ensureSendBtnDrawables(theme: BubbleThemeColors) {
        if (cachedSendDrawableThemeKey == theme.themeKey && ::sendBtnBgActive.isInitialized) return
        cachedSendDrawableThemeKey = theme.themeKey
        sendBtnBgCallingAi = BubblePixelStyleHelper.createThemedBackground(
            this, theme, theme.stopBtnBg, theme.stopBtnStroke, cornerDp = 18, strokeDp = 1, subtle = true
        )
        sendBtnBgDeferActive = BubblePixelStyleHelper.createThemedBackground(
            this, theme, theme.amber, theme.amber, cornerDp = 18, strokeDp = 1, subtle = false
        )
        sendBtnBgDeferIdle = BubblePixelStyleHelper.createThemedBackground(
            this, theme, theme.deferActiveBg, theme.deferActiveStroke, cornerDp = 18, strokeDp = 1, subtle = true
        )
        sendBtnBgActive = BubblePixelStyleHelper.createThemedBackground(
            this, theme, theme.primary, theme.primary, cornerDp = 18, strokeDp = 1, subtle = false
        )
        sendBtnBgInactive = BubblePixelStyleHelper.createThemedBackground(
            this, theme, theme.sendIdleBg, theme.sendIdleStroke, cornerDp = 18, strokeDp = 1, subtle = true
        )
    }

    private fun applySendBtnAppearance(
        btn: TextView,
        targetState: SendBtnState,
        theme: BubbleThemeColors,
        isEn: Boolean
    ) {
        ensureSendBtnDrawables(theme)
        currentSendBtnState = targetState
        btn.setPadding(0, 0, 0, 0)
        btn.setCompoundDrawables(null, null, null, null)
        when (targetState) {
            SendBtnState.CALLING_AI -> {
                btn.text = if (theme.isPixelNature) {
                    BubblePixelStyleHelper.makePixelIconLabel(
                        this, AituIconKind.STOP_SQUARE, theme.stopBtnText, "", sizeDp = 12, active = true
                    )
                } else {
                    "■"
                }
                btn.setTextColor(theme.stopBtnText)
                btn.background = sendBtnBgCallingAi
                btn.contentDescription = if (isEn) "Stop" else "Dừng"
            }
            SendBtnState.DEFER_HAS_TEXT -> {
                btn.text = if (theme.isPixelNature) {
                    BubblePixelStyleHelper.makePixelIconLabel(
                        this, AituIconKind.HOURGLASS, theme.onPrimary, "", sizeDp = 13, active = true
                    )
                } else {
                    "⏳"
                }
                btn.setTextColor(theme.onPrimary)
                btn.background = sendBtnBgDeferActive
                btn.contentDescription = if (isEn) "Queue for next shift" else "Gửi đợi ca sau"
            }
            SendBtnState.DEFER_EMPTY -> {
                btn.text = if (theme.isPixelNature) {
                    BubblePixelStyleHelper.makePixelIconLabel(
                        this, AituIconKind.HOURGLASS, theme.deferActiveText, "", sizeDp = 13, active = false
                    )
                } else {
                    "⏳"
                }
                btn.setTextColor(theme.deferActiveText)
                btn.background = sendBtnBgDeferIdle
                btn.contentDescription = if (isEn) "Queue for next shift" else "Gửi đợi ca sau"
            }
            SendBtnState.HAS_TEXT -> {
                btn.text = if (isEn) "Send" else "Gửi"
                btn.setTextColor(theme.onPrimary)
                btn.background = sendBtnBgActive
                btn.contentDescription = btn.text
            }
            SendBtnState.EMPTY -> {
                btn.text = if (isEn) "Send" else "Gửi"
                btn.setTextColor(theme.sendIdleText)
                btn.background = sendBtnBgInactive
                btn.contentDescription = btn.text
            }
        }
        btn.isClickable = true
    }

    enum class BubbleState {
        STATE_1_ACTIVE,
        STATE_2_DIMMED,
        STATE_3_HIDDEN
    }

    private var currentBubbleState = BubbleState.STATE_1_ACTIVE
    private var activeBubbleView: FrameLayout? = null
    private val bubbleLifecycleHandler = Handler(Looper.getMainLooper())
    private fun shouldAutoHideToState3(): Boolean {
        val prefs = UserPreferences.getInstance(this)
        return prefs.isShakeToWakeEnabled() &&
            prefs.getBubbleDisplayMode() == com.csorca.orcaaitu.data.preferences.BubbleDisplayMode.OPTION_A
    }

    private val toState2Runnable = Runnable {
        if (!isSkydiveSessionActive && !isWakeWordActive) {
            transitionToBubbleState(BubbleState.STATE_2_DIMMED)
        }
    }
    private val toState3Runnable = Runnable {
        if (!isSkydiveSessionActive && !isWakeWordActive && shouldAutoHideToState3()) {
            transitionToBubbleState(BubbleState.STATE_3_HIDDEN)
        }
    }
    private val delayedShakeSyncRunnable = Runnable {
        if (!isDestroyedService) {
            updateShakeDetectorState()
        }
    }

    private fun promoteToForegroundSafely() {
        try {
            val notification = SummaryNotificationHelper.buildBubbleForegroundNotification(this)
            val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                if (isMicFgsPromoted) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                } else {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                }
            } else {
                0
            }
            ServiceCompat.startForeground(
                this,
                SummaryNotificationHelper.BUBBLE_FOREGROUND_NOTIFICATION_ID,
                notification,
                fgsType
            )
        } catch (t: Throwable) {
            isMicFgsPromoted = false
            Log.w(TAG, "Không thể promote ForegroundService cho bong bóng: ${t.message}")
        }
    }

    private var dismissTargetView: FrameLayout? = null
    private var dismissCircleView: FrameLayout? = null
    private var isOverDismissTarget = false
    private var skydiveTargetView: FrameLayout? = null
    private var skydiveCircleView: FrameLayout? = null
    private var skydiveLabelView: TextView? = null
    private var isOverSkydiveTarget = false
    private var isAttachedLeft = true
    private var lastCollapsedX = 0
    private var lastCollapsedY = 0
    private var isCollapsing = false

    private var sensorManager: SensorManager? = null
    private var shakeDetector: ShakeDetector? = null
    private var sensorThread: HandlerThread? = null
    private var sensorHandler: Handler? = null
    private var isScreenOn = true
    private var screenReceiver: BroadcastReceiver? = null
    private var sessionSwitchJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        isDestroyedService = false
        activeInstance = WeakReference(this)
        promoteToForegroundSafely()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager

        sensorManager = getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val st = HandlerThread("AituShakeSensorThread").apply { start() }
        sensorThread = st
        val sh = Handler(st.looper)
        sensorHandler = sh

        shakeDetector = ShakeDetector {
            bubbleLifecycleHandler.post {
                if (isDestroyedService || !isScreenOn || isExpanded || isSkydiveOrWakeBusy()) return@post
                val prefs = UserPreferences.getInstance(this@FloatingBubbleService)
                if (!prefs.isShakeToWakeEnabled()) return@post

                val isHiddenWake = currentBubbleState == BubbleState.STATE_3_HIDDEN
                val isScreenAgentWake = prefs.isScreenAgentEnabled() &&
                    (currentBubbleState == BubbleState.STATE_2_DIMMED || currentBubbleState == BubbleState.STATE_1_ACTIVE)
                if (isHiddenWake || isScreenAgentWake) {
                    Log.i(TAG, "⚡ Lắc 1 lần thành công! Đánh thức bóng nổi & kích hoạt nghe Orca.")
                    triggerHapticFeedback()
                    if (prefs.isScreenAgentEnabled()) {
                        transitionToBubbleState(BubbleState.STATE_1_ACTIVE, animate = true, activeDurationMs = 7500L)
                        startOneShakeWakeWordListening()
                    } else {
                        transitionToBubbleState(BubbleState.STATE_2_DIMMED, animate = true)
                    }
                }
            }
        }

        isScreenOn = (getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isInteractive ?: true
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (isDestroyedService) return
                when (intent?.action) {
                    Intent.ACTION_SCREEN_OFF -> {
                        isScreenOn = false
                        updateShakeDetectorState(forceScreenOff = true)
                        stopTextShimmer(null); liveStatusShimmerAnimator?.cancel(); liveStatusShimmerAnimator = null
                        hideDismissTarget(immediate = true)
                        hideSkydiveTarget(immediate = true)
                        cleanupVoiceRecording()
                        cleanupSkydiveAndWakeWord(dismissOverlay = true)
                        try { com.csorca.orcaaitu.domain.voice.VoiceBriefingManager.getInstance(this@FloatingBubbleService).stop() } catch (_: Exception) {}
                        if (isExpanded) {
                            bubbleRootView?.let { collapseExpandedCard(it, preserveStreamingJob = true, targetState = BubbleState.STATE_2_DIMMED) }
                            transitionToBubbleState(BubbleState.STATE_2_DIMMED, animate = false)
                        }
                    }
                    Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> {
                        isScreenOn = true
                        val isUserPresent = intent.action == Intent.ACTION_USER_PRESENT
                        val prefs = UserPreferences.getInstance(this@FloatingBubbleService)
                        val keyguardManager = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
                        val isLocked = if (isUserPresent) false else (keyguardManager?.isKeyguardLocked ?: false)
                        val shouldWake = shouldWakeBubbleOnUnlockEvent(
                            action = intent.action,
                            hasUnreadSummary = prefs.hasUnreadSummary(),
                            isKeyguardLocked = isLocked,
                            isOverlayGranted = isOverlayPermissionGranted(this@FloatingBubbleService)
                        )
                        if (shouldWake) {
                            if (bubbleRootView == null) {
                                applyStartCommandData(
                                    summary = "",
                                    model = "",
                                    targetSessionId = null,
                                    shouldWake = true
                                )
                            } else if (!isExpanded && currentBubbleState != BubbleState.STATE_1_ACTIVE) {
                                transitionToBubbleState(BubbleState.STATE_1_ACTIVE, animate = true, activeDurationMs = 4500L)
                            } else {
                                updateShakeDetectorState(forceRestart = isUserPresent, forceUnlocked = isUserPresent)
                            }
                        } else {
                            updateShakeDetectorState(forceRestart = isUserPresent, forceUnlocked = isUserPresent)
                        }
                        if (isUserPresent) {
                            bubbleLifecycleHandler.removeCallbacks(delayedShakeSyncRunnable)
                            bubbleLifecycleHandler.postDelayed(delayedShakeSyncRunnable, 350L)
                        }
                    }
                }
            }
        }
        screenReceiver = receiver
        try {
            ContextCompat.registerReceiver(this, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        } catch (e: Exception) {
            Log.e(TAG, "Lỗi đăng ký screenReceiver: ${e.message}")
        }
        wallpaperManager.preWarmWallpaper { currentCardLayoutRef ?: prewarmedCardShell?.cardLayout }

        serviceScope.launch {
            try {
                AppDatabase.getDatabase(this@FloatingBubbleService)
                    .smartAlarmDao()
                    .getAllAlarmsFlow()
                    .collect { alarms ->
                        taskBoardController.updateAlarmsFromDb(alarms)
                    }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Lỗi lắng nghe alarm flow: ${e.message}")
            }
        }

        serviceScope.launch {
            try {
                AppDatabase.getDatabase(this@FloatingBubbleService)
                    .summaryDao()
                    .getLatestSummaryFlow()
                    .collect { latest ->
                        val prefs = UserPreferences.getInstance(this@FloatingBubbleService)
                        val currentSessionId = prefs.getSelectedSessionId()
                        if (latest == null) {
                            sessionSummaryCache.clear()
                            if (lastKnownSummaryId != null || latestSummaryText.isNotEmpty()) {
                                lastKnownSummaryId = null
                                latestSummaryText = ""
                                cachedParsedSummary = null
                                activeChatAnswer = null
                                taskBoardController.resetDismissedTasks()
                                prefs.setHasUnreadSummary(false)
                                if (isExpanded) updateBubbleContent()
                            }
                            return@collect
                        }
                        if (latest.summaryContent.isNotBlank()) {
                            val sid = latest.sessionId ?: com.csorca.orcaaitu.data.preferences.SummarySessionConfig.MAIN_SESSION_ID
                            sessionSummaryCache[sid] = Pair(latest.summaryContent, latest.modelInfo)

                            val isMatchingSession = latest.sessionId == currentSessionId ||
                                    (currentSessionId == com.csorca.orcaaitu.data.preferences.SummarySessionConfig.MAIN_SESSION_ID &&
                                            (latest.sessionId.isNullOrBlank() || latest.sessionId == com.csorca.orcaaitu.data.preferences.SummarySessionConfig.MAIN_SESSION_ID))
                            if (!isMatchingSession) {
                                val activeBest = AppDatabase.getDatabase(this@FloatingBubbleService)
                                    .summaryDao()
                                    .getBestSummaryForSession(currentSessionId)
                                if (activeBest == null) {
                                    sessionSummaryCache.remove(currentSessionId)
                                    if (lastKnownSummaryId != null || latestSummaryText.isNotEmpty()) {
                                        lastKnownSummaryId = null
                                        latestSummaryText = ""
                                        cachedParsedSummary = null
                                        activeChatAnswer = null
                                        taskBoardController.resetDismissedTasks()
                                        if (isExpanded) updateBubbleContent()
                                    }
                                } else if (activeBest.id != lastKnownSummaryId) {
                                    lastKnownSummaryId = activeBest.id
                                    val parsedBest = SummaryParser.parse(activeBest.summaryContent)
                                    updateSummaryTextAndParseEagerly(activeBest.summaryContent, preParsed = parsedBest)
                                    activeChatAnswer = null
                                    taskBoardController.resetDismissedTasks()
                                    sessionSummaryCache[currentSessionId] = Pair(activeBest.summaryContent, activeBest.modelInfo)
                                    if (activeBest.modelInfo.isNotBlank()) latestModelInfo = activeBest.modelInfo
                                    if (isExpanded) updateBubbleContent()
                                }
                                return@collect
                            }

                            val isNewSummary = lastKnownSummaryId != null && lastKnownSummaryId != latest.id
                            lastKnownSummaryId = latest.id

                            val parsedLatest = SummaryParser.parse(latest.summaryContent)
                            updateSummaryTextAndParseEagerly(latest.summaryContent, preParsed = parsedLatest)
                            activeChatAnswer = null
                            if (latest.modelInfo.isNotBlank()) {
                                latestModelInfo = latest.modelInfo
                            }
                            if (isNewSummary) {
                                taskBoardController.resetDismissedTasks()
                                UserPreferences.getInstance(this@FloatingBubbleService).setHasUnreadSummary(true)
                                withContext(Dispatchers.Main) {
                                    if (bubbleRootView != null && !isExpanded) {
                                        transitionToBubbleState(BubbleState.STATE_1_ACTIVE, animate = true, activeDurationMs = 4000L)
                                    }
                                }
                            }
                            if (isExpanded) updateBubbleContent()
                        }
                    }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Lỗi lắng nghe summary flow: ${e.message}")
            }
        }

        serviceScope.launch {
            try {
                UserPreferences.getInstance(this@FloatingBubbleService)
                    .hasUnreadSummaryFlow
                    .collect { hasUnread ->
                        withContext(Dispatchers.Main) {
                            unreadDotView?.visibility = if (hasUnread) View.VISIBLE else View.GONE
                        }
                    }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Lỗi lắng nghe unread flow: ${e.message}")
            }
        }

        serviceScope.launch {
            try {
                val prefs = UserPreferences.getInstance(this@FloatingBubbleService)
                prefs.queuedSessionPromptsFlow.collect {
                    withContext(Dispatchers.Main) {
                        prewarmedCardShell?.refreshQueuedHint?.invoke()
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Lỗi đồng bộ queued prompts: ${e.message}")
            }
        }
        serviceScope.launch {
            try {
                val prefs = UserPreferences.getInstance(this@FloatingBubbleService)
                prefs.selectedSessionIdFlow.collect {
                    withContext(Dispatchers.Main) {
                        prewarmedCardShell?.refreshQueuedHint?.invoke()
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Lỗi đồng bộ selected session queued prompts: ${e.message}")
            }
        }

        serviceScope.launch {
            try {
                val prefs = UserPreferences.getInstance(this@FloatingBubbleService)
                prefs.shakeToWakeEnabledFlow.collect {
                    withContext(Dispatchers.Main) {
                        syncAutoHideModeFromPreferences()
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Lỗi lắng nghe shakeToWake flow: ${e.message}")
            }
        }
        serviceScope.launch {
            try {
                val prefs = UserPreferences.getInstance(this@FloatingBubbleService)
                prefs.bubbleDisplayModeFlow.collect {
                    withContext(Dispatchers.Main) {
                        syncAutoHideModeFromPreferences()
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Lỗi lắng nghe bubbleDisplayMode flow: ${e.message}")
            }
        }

        serviceScope.launch {
            try {
                val prefs = UserPreferences.getInstance(this@FloatingBubbleService)
                combine(
                    prefs.selectedThemeFlow,
                    prefs.useCustomWallpaperFlow,
                    prefs.wallpaperPathFlow,
                    prefs.wallpaperModeFlow,
                    prefs.wallpaperAvgColorFlow
                ) { preset, useCustom, path, mode, avg ->
                    "${preset.id}|$useCustom|${path.orEmpty()}|${mode.code}|$avg"
                }
                    .distinctUntilChanged()
                    .drop(1)
                    .collect {
                        wallpaperManager.release()
                        wallpaperManager.preWarmWallpaper { currentCardLayoutRef ?: prewarmedCardShell?.cardLayout }
                        withContext(Dispatchers.Main) {
                            if (isDestroyedService) return@withContext
                            if (isCallingAi || isRecordingVoice) {
                                pendingThemeShellRebuild = true
                            } else {
                                pendingThemeShellRebuild = false
                                rebuildCardShellForThemeChange()
                            }
                        }
                    }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Lỗi lắng nghe theme flow: ${e.message}")
            }
        }
    }

    private fun rebuildCardShellForThemeChange() {
        if (isDestroyedService || isCallingAi || isRecordingVoice) return
        cleanupEditorHandlesAndToolbar(prewarmedCardShell)
        val oldCard = prewarmedCardShell?.cardLayout
        (oldCard?.parent as? ViewGroup)?.removeView(oldCard)
        prewarmedCardShell = null
        currentCardLayoutRef = null
        currentSendBtnState = null
        if (isExpanded) {
            (bubbleRootView as? FrameLayout)?.let { root ->
                expandFloatingCard(root, animate = false)
            }
        } else {
            preWarmCardShell()
            bubbleRootView?.let { renderCollapsedBubble(it) }
        }
    }

    private fun syncAutoHideModeFromPreferences() {
        updateShakeDetectorState()
        if (!shouldAutoHideToState3()) {
            bubbleLifecycleHandler.removeCallbacks(toState3Runnable)
            if (!isExpanded && currentBubbleState == BubbleState.STATE_3_HIDDEN) {
                transitionToBubbleState(BubbleState.STATE_2_DIMMED, animate = true)
            }
        } else if (!isExpanded && currentBubbleState == BubbleState.STATE_2_DIMMED) {
            bubbleLifecycleHandler.removeCallbacks(toState3Runnable)
            bubbleLifecycleHandler.postDelayed(toState3Runnable, 4000L)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        promoteToForegroundSafely()

        if (!Settings.canDrawOverlays(this)) {
            Log.w(TAG, "Chưa cấp quyền SYSTEM_ALERT_WINDOW!")
            stopSelf()
            return START_NOT_STICKY
        }

        val prefs = UserPreferences.getInstance(this)
        if (intent == null) {
            if (!prefs.isFloatingBubbleEnabled()) {
                stopSelf()
                return START_NOT_STICKY
            }
            applyStartCommandData(
                summary = "",
                model = "",
                targetSessionId = null,
                shouldWake = prefs.hasUnreadSummary()
            )
            return START_STICKY
        }

        val isRestore = intent.action == ACTION_RESTORE_BUBBLE
        if (isRestore && !prefs.isFloatingBubbleEnabled()) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (!isRestore) {
            prefs.setFloatingBubbleEnabled(true)
        }

        val summary = intent.getStringExtra(EXTRA_SUMMARY_CONTENT).orEmpty()
        val model = intent.getStringExtra(EXTRA_MODEL_INFO).orEmpty()
        val shouldWake = intent.getBooleanExtra(EXTRA_WAKE_TO_STATE_1, false) ||
                intent.action == ACTION_WAKE_TO_STATE_1
        val targetSessionId = intent.getStringExtra(EXTRA_SESSION_ID)

        applyStartCommandData(
            summary = summary,
            model = model,
            targetSessionId = targetSessionId,
            shouldWake = shouldWake
        )
        return START_STICKY
    }

    private fun applyStartCommandData(
        summary: String,
        model: String,
        targetSessionId: String?,
        shouldWake: Boolean
    ) {
        if (isDestroyedService) return
        if (model.isNotBlank()) {
            latestModelInfo = model
        }

        val prefs = UserPreferences.getInstance(this)
        if (shouldWake) {
            prefs.setHasUnreadSummary(true)
        }

        if (!targetSessionId.isNullOrBlank()) {
            if (prefs.getSelectedSessionId() != targetSessionId) {
                cachedParsedSummary = null
            }
            prefs.setSelectedSessionId(targetSessionId)
        }

        val activeSessionId = prefs.getSelectedSessionId()
        if (summary.isNotBlank()) {
            if (latestSummaryText != summary) {
                cachedParsedSummary = null
            }
            updateSummaryTextAndParseEagerly(summary)
            if (model.isNotBlank()) latestModelInfo = model
            sessionSummaryCache[activeSessionId] = Pair(summary, model)
        } else {
            sessionSummaryCache[activeSessionId]?.let { cached ->
                if (cached.first.isNotBlank()) {
                    if (latestSummaryText != cached.first) {
                        cachedParsedSummary = null
                        updateSummaryTextAndParseEagerly(cached.first)
                    }
                    latestModelInfo = cached.second
                }
            }
        }

        sessionSwitchJob?.cancel()
        sessionSwitchJob = serviceScope.launch {
            try {
                val currentSessionId = prefs.getSelectedSessionId()
                val db = AppDatabase.getDatabase(this@FloatingBubbleService)
                val sessionRecord = db.summaryDao().getBestSummaryForSession(currentSessionId)

                val newSummary: String
                val newModel: String
                if (summary.isNotBlank()) {
                    newSummary = summary
                    newModel = model
                } else if (sessionRecord != null && sessionRecord.summaryContent.isNotBlank()) {
                    newSummary = sessionRecord.summaryContent
                    newModel = sessionRecord.modelInfo
                } else {
                    val activeSession = prefs.getSelectedSession()
                    newSummary = "Chưa có báo cáo cho '${activeSession.name}'.\n\nNhấn nút 'Gửi' bên dưới để tóm tắt các tin nhắn thuộc phiên này."
                    newModel = "${activeSession.iconEmoji} ${activeSession.name}"
                }
                sessionSummaryCache[currentSessionId] = Pair(newSummary, newModel)
                if (latestSummaryText != newSummary || latestModelInfo != newModel) {
                    if (latestSummaryText != newSummary) {
                        cachedParsedSummary = null
                    }
                    updateSummaryTextAndParseEagerly(newSummary)
                    latestModelInfo = newModel
                    withContext(Dispatchers.Main) {
                        if (isExpanded) updateBubbleContent()
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Lỗi đồng bộ tóm tắt khi khởi động: ${e.message}")
            }
        }

        if (Settings.canDrawOverlays(this)) {
            if (bubbleRootView == null) {
                createFloatingBubble()
                if (!shouldWake && !isExpanded) {
                    transitionToBubbleState(BubbleState.STATE_2_DIMMED, animate = false)
                }
            } else {
                updateBubbleContent()
                if (shouldWake && !isExpanded) {
                    transitionToBubbleState(BubbleState.STATE_1_ACTIVE, animate = true, activeDurationMs = 4000L)
                }
            }
        }
    }

    private fun collapsedBubbleSizePx(
        orbStyle: CollapsedOrbStyle = resolveBubbleThemeColors(this).collapsedOrb
    ): Int = dpToPx(orbStyle.containerSizeDp)

    private fun getOrCreatePixelMeadowOrbBitmap(): Bitmap {
        pixelMeadowOrbBitmap?.let { if (!it.isRecycled) return it }
        val n = PixelMeadowOrbArt.ORB_GRID_SIZE
        val bmp = Bitmap.createBitmap(PixelMeadowOrbArt.buildMeadowOrbPixels(), n, n, Bitmap.Config.ARGB_8888)
        pixelMeadowOrbBitmap = bmp
        return bmp
    }

    private fun getOrCreatePixelPoppyBadgeBitmap(): Bitmap {
        pixelPoppyBadgeBitmap?.let { if (!it.isRecycled) return it }
        val n = PixelMeadowOrbArt.POPPY_BADGE_GRID_SIZE
        val bmp = Bitmap.createBitmap(PixelMeadowOrbArt.buildPixelPoppyBadgePixels(), n, n, Bitmap.Config.ARGB_8888)
        pixelPoppyBadgeBitmap = bmp
        return bmp
    }

    private fun getOrCreatePixelHaloLogoBitmap(iconSizePx: Int): Bitmap {
        pixelHaloLogoBitmap?.let { cached ->
            if (!cached.isRecycled && pixelHaloLogoSizePx == iconSizePx) return cached
        }
        val size = iconSizePx.coerceAtLeast(16)
        val raw = BitmapFactory.decodeResource(resources, R.drawable.ic_aitu_logo)
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        if (raw != null) {
            val step = (size * 0.032f).coerceAtLeast(1f)
            val pad = kotlin.math.ceil(step.toDouble()).toInt().coerceAtLeast(1)
            val innerSize = (size - pad * 2).coerceAtLeast(8)
            val innerBmp = if (raw.width != innerSize || raw.height != innerSize) {
                Bitmap.createScaledBitmap(raw, innerSize, innerSize, true).also {
                    if (it !== raw) raw.recycle()
                }
            } else {
                raw
            }
            val canvas = Canvas(out)
            val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                colorFilter = PorterDuffColorFilter(0xF0FFFFFF.toInt(), PorterDuff.Mode.SRC_IN)
            }
            val left = pad.toFloat()
            val top = pad.toFloat()
            canvas.drawBitmap(innerBmp, left - step, top, haloPaint)
            canvas.drawBitmap(innerBmp, left + step, top, haloPaint)
            canvas.drawBitmap(innerBmp, left, top - step, haloPaint)
            canvas.drawBitmap(innerBmp, left, top + step, haloPaint)

            val fgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                colorFilter = PorterDuffColorFilter(0xFF0B1120.toInt(), PorterDuff.Mode.SRC_IN)
            }
            canvas.drawBitmap(innerBmp, left, top, fgPaint)
            innerBmp.recycle()
        }
        pixelHaloLogoBitmap = out
        pixelHaloLogoSizePx = iconSizePx
        return out
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun createFloatingBubble() {
        val layoutFlag = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY

        val bubbleSize = collapsedBubbleSizePx()
        isAttachedLeft = true
        lastCollapsedX = dpToPx(8)
        lastCollapsedY = dpToPx(180)

        val params = WindowManager.LayoutParams(
            bubbleSize,
            bubbleSize,
            layoutFlag,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = lastCollapsedX
            y = lastCollapsedY
        }
        windowParams = params

        val rootLayout = FrameLayout(this).apply {
            addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {
                    windowParams?.let { p ->
                        try {
                            windowManager.updateViewLayout(v, p)
                        } catch (_: Exception) {}
                    }
                    ViewCompat.requestApplyInsets(v)
                }
                override fun onViewDetachedFromWindow(v: View) {}
            })
        }
        ViewCompat.setOnApplyWindowInsetsListener(rootLayout) { _, insets ->
            lastWindowInsets = insets
            applyExpandedCardImeBounds()
            insets
        }
        val layoutListener = ViewTreeObserver.OnGlobalLayoutListener {
            if (isExpanded && !isCollapsing) {
                applyExpandedCardImeBounds()
            }
        }
        rootGlobalLayoutListener = layoutListener
        rootLayout.viewTreeObserver.addOnGlobalLayoutListener(layoutListener)
        bubbleRootView = rootLayout

        createDismissTargetView()
        createSkydiveTargetView()
        renderCollapsedBubble(rootLayout)

        try {
            windowManager.addView(rootLayout, params)
            isOverlayAttached = true
        } catch (e: Exception) {
            Log.e(TAG, "Lỗi thêm bubbleRootView: ${e.message}")
            isOverlayAttached = false
            ViewCompat.setOnApplyWindowInsetsListener(rootLayout, null)
            rootGlobalLayoutListener?.let { listener ->
                if (rootLayout.viewTreeObserver.isAlive) {
                    rootLayout.viewTreeObserver.removeOnGlobalLayoutListener(listener)
                }
            }
            rootGlobalLayoutListener = null
            bubbleRootView = null
            windowParams = null
            return
        }
        transitionToBubbleState(BubbleState.STATE_1_ACTIVE, animate = false)
        bubbleLifecycleHandler.postDelayed({ preWarmCardShell() }, 400L)
    }

    private fun updateShakeDetectorState(
        forceScreenOff: Boolean = false,
        forceRestart: Boolean = false,
        forceUnlocked: Boolean = false
    ) {
        val prefs = UserPreferences.getInstance(this)
        if (forceScreenOff) {
            isScreenOn = false
        } else {
            isScreenOn = (getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isInteractive ?: true
        }
        val keyguardManager = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        val isLocked = if (forceUnlocked) false else (keyguardManager?.isKeyguardLocked ?: false)
        val shouldListen = !isExpanded &&
                !isSkydiveOrWakeBusy() &&
                (currentBubbleState == BubbleState.STATE_3_HIDDEN ||
                    (prefs.isScreenAgentEnabled() &&
                        (currentBubbleState == BubbleState.STATE_2_DIMMED || currentBubbleState == BubbleState.STATE_1_ACTIVE))) &&
                isScreenOn &&
                !isLocked &&
                prefs.isShakeToWakeEnabled()

        val sm = sensorManager ?: return
        val detector = shakeDetector ?: return
        val sh = sensorHandler ?: return

        if (shouldListen) {
            if (forceRestart && detector.isStarted()) {
                detector.restart(sm, sh)
            } else {
                detector.start(sm, sh)
            }
        } else {
            detector.stop(sm)
        }
    }

    private fun triggerHapticFeedback() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vibratorManager = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vibratorManager?.defaultVibrator?.vibrate(
                    VibrationEffect.createOneShot(45L, VibrationEffect.DEFAULT_AMPLITUDE)
                )
            } else {
                @Suppress("DEPRECATION")
                val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator?.vibrate(VibrationEffect.createOneShot(45L, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator?.vibrate(45L)
                }
            }
        } catch (_: Throwable) {}
    }

    private fun triggerDoubleHapticFeedback() {
        try {
            val pattern = longArrayOf(0L, 35L, 55L, 45L)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vibratorManager = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vibratorManager?.defaultVibrator?.vibrate(
                    VibrationEffect.createWaveform(pattern, -1)
                )
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                @Suppress("DEPRECATION")
                val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                vibrator?.vibrate(VibrationEffect.createWaveform(pattern, -1))
            } else {
                triggerHapticFeedback()
            }
        } catch (_: Throwable) {
            triggerHapticFeedback()
        }
    }

    private fun createDismissTargetView() {
        if (dismissTargetView != null) return
        val layoutFlag = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        val targetSize = dpToPx(84)
        val circleSize = dpToPx(56)
        val params = WindowManager.LayoutParams(
            targetSize,
            targetSize,
            layoutFlag,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = dpToPx(56)
        }

        val container = FrameLayout(this).apply {
            contentDescription = AituScreenAccessibilityService.BUBBLE_OVERLAY_TAG
            visibility = View.GONE
            alpha = 0f
            scaleX = 0.8f
            scaleY = 0.8f
        }

        val circle = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(circleSize, circleSize).apply {
                gravity = Gravity.CENTER
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#B30F172A"))
                setStroke(dpToPx(1), Color.parseColor("#4DFFFFFF"))
            }
            elevation = dpToPx(8).toFloat()
        }

        val xIcon = TextView(this).apply {
            text = "✕"
            setTextColor(Color.WHITE)
            textSize = 20f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        circle.addView(xIcon)
        container.addView(circle)

        dismissTargetView = container
        dismissCircleView = circle

        try {
            windowManager.addView(container, params)
        } catch (e: Exception) {
            Log.e(TAG, "Lỗi tạo dismissTargetView: ${e.message}")
        }
    }

    private fun showDismissTarget() {
        val target = dismissTargetView ?: return
        target.animate().setListener(null).cancel()
        dismissCircleView?.animate()?.setListener(null)?.cancel()
        target.visibility = View.VISIBLE
        target.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(160)
            .start()
        updateDismissTargetHover(false)
    }

    private fun hideDismissTarget(immediate: Boolean = false) {
        val target = dismissTargetView ?: return
        target.animate().setListener(null).cancel()
        dismissCircleView?.animate()?.setListener(null)?.cancel()
        isOverDismissTarget = false

        (dismissCircleView?.background as? GradientDrawable)?.apply {
            setColor(Color.parseColor("#B30F172A"))
            setStroke(dpToPx(1), Color.parseColor("#4DFFFFFF"))
        }
        dismissCircleView?.scaleX = 1.0f
        dismissCircleView?.scaleY = 1.0f

        if (immediate) {
            target.alpha = 0f
            target.scaleX = 0.8f
            target.scaleY = 0.8f
            target.visibility = View.GONE
            return
        }

        target.animate()
            .alpha(0f)
            .scaleX(0.8f)
            .scaleY(0.8f)
            .setDuration(140)
            .withEndAction {
                target.visibility = View.GONE
                target.alpha = 0f
            }
            .start()
    }

    private fun createSkydiveTargetView() {
        if (skydiveTargetView != null) return
        val circleSize = dpToPx(56)
        val params = WindowManager.LayoutParams(
            dpToPx(96),
            dpToPx(100),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dpToPx(24)
        }

        val container = FrameLayout(this).apply {
            contentDescription = AituScreenAccessibilityService.BUBBLE_OVERLAY_TAG
            visibility = View.GONE
            alpha = 0f
            scaleX = 0.8f
            scaleY = 0.8f
        }

        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, dpToPx(14), 0, 0)
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        val circle = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(circleSize, circleSize)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#CC0F172A"))
                setStroke(dpToPxFloat(1.5f).toInt().coerceAtLeast(1), Color.parseColor("#9938BDF8"))
            }
            elevation = dpToPx(8).toFloat()
        }

        val logo = ImageView(this).apply {
            setImageResource(R.drawable.ic_aitu_logo)
            scaleType = ImageView.ScaleType.FIT_CENTER
            val s = dpToPx(28)
            layoutParams = FrameLayout.LayoutParams(s, s).apply {
                gravity = Gravity.CENTER
            }
        }
        circle.addView(logo)

        val label = TextView(this).apply {
            text = "Orca"
            setTextColor(Color.parseColor("#E0F2FE"))
            textSize = 10.5f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dpToPx(8)
            }
        }

        column.addView(circle)
        column.addView(label)
        container.addView(column)

        skydiveTargetView = container
        skydiveCircleView = circle
        skydiveLabelView = label

        try {
            windowManager.addView(container, params)
        } catch (e: Exception) {
            Log.e(TAG, "Lỗi tạo skydiveTargetView: ${e.message}")
            skydiveTargetView = null
            skydiveCircleView = null
            skydiveLabelView = null
        }
    }

    private fun showSkydiveTarget() {
        val target = skydiveTargetView ?: return
        target.animate().setListener(null).cancel()
        skydiveCircleView?.animate()?.setListener(null)?.cancel()
        target.visibility = View.VISIBLE
        target.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(160)
            .start()
        updateSkydiveTargetHover(false)
    }

    private fun hideSkydiveTarget(immediate: Boolean = false) {
        isOverSkydiveTarget = false
        val target = skydiveTargetView ?: return
        target.animate().setListener(null).cancel()
        skydiveCircleView?.animate()?.setListener(null)?.cancel()
        isOverSkydiveTarget = false

        (skydiveCircleView?.background as? GradientDrawable)?.apply {
            setColor(Color.parseColor("#CC0F172A"))
            setStroke(dpToPxFloat(1.5f).toInt().coerceAtLeast(1), Color.parseColor("#9938BDF8"))
        }
        skydiveCircleView?.scaleX = 1.0f
        skydiveCircleView?.scaleY = 1.0f
        skydiveLabelView?.setTextColor(Color.parseColor("#E0F2FE"))

        if (immediate) {
            target.alpha = 0f
            target.scaleX = 0.8f
            target.scaleY = 0.8f
            target.visibility = View.GONE
            return
        }

        target.animate()
            .alpha(0f)
            .scaleX(0.8f)
            .scaleY(0.8f)
            .setDuration(140)
            .withEndAction {
                target.visibility = View.GONE
                target.alpha = 0f
            }
            .start()
    }

    private fun updateSkydiveTargetHover(isHovered: Boolean) {
        val circle = skydiveCircleView ?: return
        if (isOverSkydiveTarget == isHovered) return
        isOverSkydiveTarget = isHovered
        circle.animate().setListener(null).cancel()
        if (isHovered) {
            triggerHapticFeedback()
            circle.animate().scaleX(1.24f).scaleY(1.24f).setDuration(120).start()
            (circle.background as? GradientDrawable)?.apply {
                setColor(Color.parseColor("#0284C7"))
                setStroke(dpToPx(2), Color.WHITE)
            }
            skydiveLabelView?.setTextColor(Color.WHITE)
        } else {
            circle.animate().scaleX(1.0f).scaleY(1.0f).setDuration(120).start()
            (circle.background as? GradientDrawable)?.apply {
                setColor(Color.parseColor("#CC0F172A"))
                setStroke(dpToPxFloat(1.5f).toInt().coerceAtLeast(1), Color.parseColor("#9938BDF8"))
            }
            skydiveLabelView?.setTextColor(Color.parseColor("#E0F2FE"))
        }
    }

    private fun activateSkydiveDirectlyFromGesture() {
        if (isDestroyedService || !isScreenOn || isExpanded) return
        val hasMicPerm = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMicPerm) {
            skydiveOverlay.showResult(
                message = "Chưa có quyền Micro để mở Orca tự động hóa. Mở Cài đặt AItu để cấp quyền.",
                isError = true,
                primaryActionLabel = "Mở Cài đặt",
                onPrimaryAction = {
                    try {
                        startActivity(OemSurvivalHelper.getAppDetailsSettingsIntent(this).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    } catch (_: Exception) {}
                    skydiveOverlay.dismissImmediate()
                    updateShakeDetectorState()
                },
                onDismiss = { updateShakeDetectorState() },
                autoDismissMs = 5500L
            )
            bubbleLifecycleHandler.removeCallbacks(toState2Runnable)
            bubbleLifecycleHandler.postDelayed(toState2Runnable, 2000L)
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            Toast.makeText(this, "Thiết bị chưa có dịch vụ nhận diện giọng nói.", Toast.LENGTH_SHORT).show()
            bubbleLifecycleHandler.removeCallbacks(toState2Runnable)
            bubbleLifecycleHandler.postDelayed(toState2Runnable, 2000L)
            return
        }
        if (isSkydiveOrWakeBusy()) {
            cleanupSkydiveAndWakeWord(dismissOverlay = true)
        }
        try {
            com.csorca.orcaaitu.domain.voice.VoiceBriefingManager.getInstance(this).stop()
        } catch (_: Exception) {}

        isSkydiveSessionActive = true
        consecutiveSilenceCount = 0
        didAutoRetrySkydiveCmd = false
        triggerDoubleHapticFeedback()
        startSkydiveCommandListening(keepMicFgs = false)
    }

    private fun updateDismissTargetHover(isHovered: Boolean) {
        if (isOverDismissTarget == isHovered) return
        isOverDismissTarget = isHovered
        val circle = dismissCircleView ?: return
        circle.animate().cancel()
        if (isHovered) {
            circle.animate().scaleX(1.24f).scaleY(1.24f).setDuration(120).start()
            (circle.background as? GradientDrawable)?.apply {
                setColor(Color.parseColor("#EF4444"))
                setStroke(dpToPx(2), Color.WHITE)
            }
        } else {
            circle.animate().scaleX(1.0f).scaleY(1.0f).setDuration(120).start()
            (circle.background as? GradientDrawable)?.apply {
                setColor(Color.parseColor("#B30F172A"))
                setStroke(dpToPx(1), Color.parseColor("#4DFFFFFF"))
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun renderCollapsedBubble(root: FrameLayout) {
        root.removeAllViews()
        root.contentDescription = AituScreenAccessibilityService.BUBBLE_OVERLAY_TAG
        root.setBackgroundColor(Color.TRANSPARENT)
        root.setOnClickListener(null)
        root.isClickable = true
        root.isFocusable = false
        isExpanded = false
        root.alpha = 1.0f

        val orbStyle = resolveBubbleThemeColors(this).collapsedOrb
        val dm = resources.displayMetrics
        val screenWidth = dm.widthPixels
        val screenHeight = dm.heightPixels
        val bubbleSize = collapsedBubbleSizePx(orbStyle)
        val minY = dpToPx(28)
        val maxY = screenHeight - bubbleSize - dpToPx(32)

        val isLeft = isAttachedLeft
        val halfBubble = bubbleSize / 2
        val currentX = when (currentBubbleState) {
            BubbleState.STATE_1_ACTIVE -> if (isLeft) dpToPx(8) else screenWidth - bubbleSize - dpToPx(8)
            BubbleState.STATE_2_DIMMED -> if (isLeft) -halfBubble else (screenWidth - halfBubble)
            BubbleState.STATE_3_HIDDEN -> if (isLeft) -bubbleSize else screenWidth
        }
        val currentAlpha = when (currentBubbleState) {
            BubbleState.STATE_1_ACTIVE -> 1.0f
            BubbleState.STATE_2_DIMMED -> 0.45f
            BubbleState.STATE_3_HIDDEN -> 0.0f
        }
        val currentScale = 1.0f

        val pColl = windowParams
        if (pColl != null) {
            lastCollapsedY = if (lastCollapsedY <= 0) dpToPx(180) else lastCollapsedY.coerceIn(minY, maxY)
            lastCollapsedX = currentX

            pColl.gravity = Gravity.TOP or Gravity.START
            pColl.width = bubbleSize
            pColl.height = bubbleSize
            pColl.x = currentX
            pColl.y = lastCollapsedY
            var flags = (pColl.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE) or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
            @Suppress("DEPRECATION")
            flags = flags and WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN.inv() and
                WindowManager.LayoutParams.FLAG_LAYOUT_INSET_DECOR.inv()
            if (currentBubbleState == BubbleState.STATE_3_HIDDEN) {
                flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            } else {
                flags = flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
            }
            pColl.flags = flags
            pColl.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_STATE_UNSPECIFIED
            try {
                if (bubbleRootView?.isAttachedToWindow == true) {
                    windowManager.updateViewLayout(bubbleRootView, pColl)
                }
            } catch (e: Exception) {}
        }

        val borderStrokePx = kotlin.math.round(dpToPxFloat(orbStyle.borderWidthDp)).toInt().coerceAtLeast(1)
        val bubble = FrameLayout(this).apply {
            alpha = currentAlpha
            scaleX = currentScale
            scaleY = currentScale
            layoutParams = FrameLayout.LayoutParams(bubbleSize, bubbleSize).apply {
                gravity = Gravity.CENTER
            }
            if (orbStyle.usePixelMeadowArt) {
                background = BitmapDrawable(resources, getOrCreatePixelMeadowOrbBitmap()).apply {
                    isFilterBitmap = false
                }
                elevation = 0f
            } else {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    colors = orbStyle.gradientColors.toIntArray()
                    gradientType = GradientDrawable.RADIAL_GRADIENT
                    if (orbStyle.radialCenterOffset) {
                        setGradientCenter(0.35f, 0.32f)
                        gradientRadius = bubbleSize * 0.60f
                    } else {
                        gradientRadius = bubbleSize.toFloat()
                    }
                    setStroke(borderStrokePx, orbStyle.borderColor)
                }
                elevation = dpToPx(6).toFloat()
            }
        }
        activeBubbleView = bubble

        if (orbStyle.hasSpecularArc) {
            val specularHighlight = View(this).apply {
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
                isClickable = false
                isFocusable = false
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                background = OrbSpecularHighlightDrawable(
                    strokePx = dpToPxFloat(1.4f),
                    insetPx = borderStrokePx + dpToPxFloat(1.5f)
                )
            }
            bubble.addView(specularHighlight)
        }

        // Pulsing cyan aura sits BEHIND the crisp logo so it never washes out the Orca mark
        val auraView = View(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            isClickable = false
            isFocusable = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#2838BDF8"))
                setStroke(dpToPx(3), Color.parseColor("#FF38BDF8"))
            }
            alpha = 0f
            visibility = View.GONE
        }
        skydiveAuraAnimator?.cancel()
        skydiveAuraAnimator = null
        skydiveAuraView = auraView
        bubble.addView(auraView)
        if (isSkydiveSessionActive) {
            updateSkydiveBubbleAura(true)
        }

        val iconSize = dpToPx(orbStyle.logoSizeDp)
        val icon = ImageView(this).apply {
            if (orbStyle.usePixelMeadowArt) {
                setImageBitmap(getOrCreatePixelHaloLogoBitmap(iconSize))
                translationX = dpToPxFloat(0.5f)
                translationY = dpToPxFloat(0.5f)
            } else {
                setImageResource(R.drawable.ic_aitu_logo)
                orbStyle.logoTintColor?.let { tintColor ->
                    drawable?.mutate()
                    imageTintList = ColorStateList.valueOf(tintColor)
                    imageTintMode = PorterDuff.Mode.SRC_IN
                }
            }
            layoutParams = FrameLayout.LayoutParams(iconSize, iconSize).apply {
                gravity = Gravity.CENTER
            }
        }
        bubble.addView(icon)

        val dotSize = if (orbStyle.usePixelPoppyUnreadBadge) dpToPx(14) else dpToPx(10)
        val dotMargin = if (orbStyle.usePixelPoppyUnreadBadge) dpToPx(3) else dpToPx(2)
        val redDot = View(this).apply {
            tag = TAG_UNREAD_RED_DOT
            background = if (orbStyle.usePixelPoppyUnreadBadge) {
                BitmapDrawable(resources, getOrCreatePixelPoppyBadgeBitmap()).apply {
                    isFilterBitmap = false
                }
            } else {
                GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.parseColor("#EF4444"))
                    setStroke(dpToPx(1.5f.toInt().coerceAtLeast(1)), Color.WHITE)
                }
            }
            layoutParams = FrameLayout.LayoutParams(dotSize, dotSize).apply {
                gravity = Gravity.TOP or Gravity.END
                topMargin = dotMargin
                marginEnd = dotMargin
            }
            visibility = if (UserPreferences.getInstance(this@FloatingBubbleService).hasUnreadSummary()) {
                View.VISIBLE
            } else {
                View.GONE
            }
        }
        unreadDotView = redDot
        bubble.addView(redDot)

        root.addView(bubble)

        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var isClick = false
        var downBubbleState = currentBubbleState
        var isDragging = false
        var isLongPressTriggered = false
        var velocityTracker: VelocityTracker? = null
        val touchSlop = ViewConfiguration.get(this).scaledTouchSlop.coerceAtLeast(8)
        val bubbleLongPressTimeout = 550L
        val bubbleLongPressRunnable = Runnable {
            if (!isDragging && isClick) {
                isLongPressTriggered = true
                val tapTimestampNs = SystemClock.elapsedRealtimeNanos()
                expandFloatingCard(root, tapTimestampNs = tapTimestampNs)
            }
        }

        root.setOnTouchListener { _, event ->
            val p = windowParams ?: return@setOnTouchListener false
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    velocityTracker = VelocityTracker.obtain()
                    velocityTracker?.addMovement(event)
                    if (com.csorca.orcaaitu.receiver.AlarmRingtonePlayer.isPlaying) {
                        com.csorca.orcaaitu.receiver.AlarmRingtonePlayer.stop()
                        Toast.makeText(this@FloatingBubbleService, "✓ Đã tắt chuông báo!", Toast.LENGTH_SHORT).show()
                    }

                    bubbleLifecycleHandler.removeCallbacks(toState2Runnable)
                    bubbleLifecycleHandler.removeCallbacks(toState3Runnable)
                    bubbleLifecycleHandler.removeCallbacks(bubbleLongPressRunnable)
                    currentAnimator?.cancel()
                    downBubbleState = currentBubbleState
                    initialX = p.x
                    initialY = p.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    isClick = true
                    isDragging = false
                    isLongPressTriggered = false

                    bubbleLifecycleHandler.postDelayed(bubbleLongPressRunnable, bubbleLongPressTimeout)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    velocityTracker?.addMovement(event)
                    val dx = (event.rawX - initialTouchX).toInt()
                    val dy = (event.rawY - initialTouchY).toInt()

                    if (Math.abs(dx) > touchSlop || Math.abs(dy) > touchSlop) {
                        bubbleLifecycleHandler.removeCallbacks(bubbleLongPressRunnable)
                        if (isClick) {
                            isClick = false
                            isDragging = true
                            if (currentBubbleState != BubbleState.STATE_1_ACTIVE) {
                                currentBubbleState = BubbleState.STATE_1_ACTIVE
                                activeBubbleView?.alpha = 1.0f
                                activeBubbleView?.scaleX = 1.0f
                                activeBubbleView?.scaleY = 1.0f
                            }
                            showDismissTarget()
                            if (!isSkydiveSessionActive && !isSkydiveRunningAgent) {
                                showSkydiveTarget()
                            }
                        }
                    }

                    if (isDragging) {
                        p.x = initialX + dx
                        p.y = (initialY + dy).coerceIn(minY, maxY)
                        try {
                            if (bubbleRootView?.isAttachedToWindow == true) {
                                windowManager.updateViewLayout(bubbleRootView, p)
                            }
                        } catch (_: Exception) {}

                        val bubbleCenterX = p.x + bubbleSize / 2f
                        val bubbleCenterY = p.y + bubbleSize / 2f
                        val zone = FloatingBubbleVoiceHelper.resolveBubbleDragZone(
                            bubbleCenterX = bubbleCenterX,
                            bubbleCenterY = bubbleCenterY,
                            dismissCenterX = dm.widthPixels / 2f,
                            dismissCenterY = dm.heightPixels - dpToPx(56 + 42).toFloat(),
                            dismissThresholdPx = dpToPx(76).toFloat(),
                            skydiveEnabled = skydiveTargetView != null && !isSkydiveSessionActive && !isSkydiveRunningAgent,
                            skydiveCenterX = dm.widthPixels / 2f,
                            skydiveCenterY = dpToPx(24 + 14 + 28).toFloat(),
                            skydiveThresholdPx = dpToPx(78).toFloat()
                        )
                        updateDismissTargetHover(zone == FloatingBubbleVoiceHelper.BubbleDragZone.DISMISS)
                        updateSkydiveTargetHover(zone == FloatingBubbleVoiceHelper.BubbleDragZone.SKYDIVE)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    velocityTracker?.addMovement(event)
                    velocityTracker?.computeCurrentVelocity(1000)
                    val vx = velocityTracker?.xVelocity ?: 0f
                    velocityTracker?.recycle()
                    velocityTracker = null

                    bubbleLifecycleHandler.removeCallbacks(bubbleLongPressRunnable)
                    if (isLongPressTriggered) {
                        return@setOnTouchListener true
                    }

                    if (isDragging && isOverDismissTarget) {
                        hideDismissTarget(immediate = true)
                        hideSkydiveTarget(immediate = true)
                        UserPreferences.getInstance(this@FloatingBubbleService).setFloatingBubbleEnabled(false)
                        Toast.makeText(this@FloatingBubbleService, "Đã đóng bong bóng chat", Toast.LENGTH_SHORT).show()
                        stopSelf()
                        return@setOnTouchListener true
                    }

                    if (isDragging && isOverSkydiveTarget) {
                        hideDismissTarget(immediate = true)
                        hideSkydiveTarget(immediate = true)
                        val targetX = if (isAttachedLeft) dpToPx(8) else screenWidth - bubbleSize - dpToPx(8)
                        val targetY = FloatingBubbleVoiceHelper.computeSafePostSkydiveY(initialY, dpToPx(110), maxY)
                        p.x = targetX
                        p.y = targetY
                        lastCollapsedX = targetX
                        lastCollapsedY = targetY
                        currentBubbleState = BubbleState.STATE_1_ACTIVE
                        activeBubbleView?.alpha = 1.0f
                        activeBubbleView?.scaleX = 1.0f
                        activeBubbleView?.scaleY = 1.0f
                        try {
                            if (bubbleRootView?.isAttachedToWindow == true) {
                                windowManager.updateViewLayout(bubbleRootView, p)
                            }
                        } catch (_: Exception) {}
                        activateSkydiveDirectlyFromGesture()
                        return@setOnTouchListener true
                    }

                    hideDismissTarget(immediate = false)
                    hideSkydiveTarget(immediate = false)

                    if (isClick) {
                        if (isSkydiveSessionActive || isSkydiveRunningAgent) {
                            triggerHapticFeedback()
                            endSkydiveSession(toastMessage = "Đã tắt chế độ Orca")
                            return@setOnTouchListener true
                        }
                        if (isWakeWordActive || isSkydiveListeningActive) {
                            cleanupSkydiveAndWakeWord(dismissOverlay = true)
                        }
                        when (downBubbleState) {
                            BubbleState.STATE_2_DIMMED -> {
                                transitionToBubbleState(BubbleState.STATE_1_ACTIVE)
                            }
                            BubbleState.STATE_1_ACTIVE -> {
                                cleanupSkydiveAndWakeWord(dismissOverlay = true)
                                val tapTimestampNs = SystemClock.elapsedRealtimeNanos()
                                expandFloatingCard(root, tapTimestampNs = tapTimestampNs)
                            }
                            BubbleState.STATE_3_HIDDEN -> {
                                transitionToBubbleState(BubbleState.STATE_1_ACTIVE)
                            }
                        }
                    } else if (isDragging) {
                        val isLeft = if (Math.abs(vx) > 600f) {
                            vx < 0
                        } else {
                            (p.x + bubbleSize / 2) < (screenWidth / 2)
                        }
                        isAttachedLeft = isLeft
                        val targetX = if (isLeft) dpToPx(8) else screenWidth - bubbleSize - dpToPx(8)
                        val distance = Math.abs(targetX - p.x)
                        val animDuration = if (Math.abs(vx) > 800f) {
                            (distance / (Math.abs(vx) / 1000f)).toLong().coerceIn(140L, 220L)
                        } else {
                            180L
                        }

                        val startX = p.x
                        currentAnimator?.cancel()
                        var isCanceled = false
                        val animator = ValueAnimator.ofInt(startX, targetX).apply {
                            duration = animDuration
                            interpolator = OvershootInterpolator(1.10f)
                            addUpdateListener { va ->
                                p.x = va.animatedValue as Int
                                p.y = p.y.coerceIn(minY, maxY)
                                lastCollapsedX = p.x
                                lastCollapsedY = p.y
                                try {
                                    if (bubbleRootView?.isAttachedToWindow == true) {
                                        windowManager.updateViewLayout(bubbleRootView, p)
                                    }
                                } catch (_: Exception) {}
                            }
                        }
                        animator.addListener(object : AnimatorListenerAdapter() {
                            override fun onAnimationCancel(animation: Animator) {
                                isCanceled = true
                            }
                            override fun onAnimationEnd(animation: Animator) {
                                if (isCanceled) return
                                lastCollapsedX = targetX
                                lastCollapsedY = p.y.coerceIn(minY, maxY)
                                transitionToBubbleState(BubbleState.STATE_1_ACTIVE, animate = false)
                                if (prewarmedCardShell == null) preWarmCardShell()
                            }
                        })
                        currentAnimator = animator
                        animator.start()
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    velocityTracker?.recycle()
                    velocityTracker = null
                    bubbleLifecycleHandler.removeCallbacks(bubbleLongPressRunnable)
                    hideDismissTarget(immediate = true)
                    hideSkydiveTarget(immediate = true)
                    isDragging = false
                    isClick = false

                    val isLeft = (p.x + bubbleSize / 2) < (screenWidth / 2)
                    isAttachedLeft = isLeft
                    val targetX = if (isLeft) dpToPx(8) else screenWidth - bubbleSize - dpToPx(8)
                    p.x = targetX
                    p.y = p.y.coerceIn(minY, maxY)
                    lastCollapsedX = p.x
                    lastCollapsedY = p.y
                    try {
                        if (bubbleRootView?.isAttachedToWindow == true) {
                            windowManager.updateViewLayout(bubbleRootView, p)
                        }
                    } catch (_: Exception) {}

                    transitionToBubbleState(BubbleState.STATE_1_ACTIVE, animate = false)
                    true
                }
                else -> false
            }
        }
    }

    private fun transitionToBubbleState(
        newState: BubbleState,
        animate: Boolean = true,
        activeDurationMs: Long = 2000L
    ) {
        if (isExpanded || bubbleRootView == null || windowParams == null) return
        val p = windowParams ?: return
        val dm = resources.displayMetrics
        val screenWidth = dm.widthPixels
        val bubbleSize = collapsedBubbleSizePx()
        val isLeft = isAttachedLeft

        bubbleLifecycleHandler.removeCallbacks(toState2Runnable)
        bubbleLifecycleHandler.removeCallbacks(toState3Runnable)
        bubbleLifecycleHandler.removeCallbacks(delayedShakeSyncRunnable)
        currentAnimator?.cancel()

        val effectiveState = if (newState == BubbleState.STATE_3_HIDDEN && !shouldAutoHideToState3()) {
            BubbleState.STATE_2_DIMMED
        } else {
            newState
        }

        val oldState = currentBubbleState
        currentBubbleState = effectiveState

        // Khắc phục lỗi WindowManager: Luôn giữ bubbleRootView là View.VISIBLE để tránh chết Surface / drop layout pass
        bubbleRootView?.visibility = View.VISIBLE

        val bubbleView = activeBubbleView ?: bubbleRootView

        val halfBubble = bubbleSize / 2
        val targetX = when (effectiveState) {
            BubbleState.STATE_1_ACTIVE -> if (isLeft) dpToPx(8) else (screenWidth - bubbleSize - dpToPx(8))
            BubbleState.STATE_2_DIMMED -> if (isLeft) -halfBubble else (screenWidth - halfBubble)
            BubbleState.STATE_3_HIDDEN -> if (isLeft) -bubbleSize else screenWidth
        }
        val targetAlpha = when (effectiveState) {
            BubbleState.STATE_1_ACTIVE -> 1.0f
            BubbleState.STATE_2_DIMMED -> 0.45f
            BubbleState.STATE_3_HIDDEN -> 0.0f
        }
        val targetScale = 1.0f

        p.y = lastCollapsedY

        if (!animate) {
            p.x = targetX
            lastCollapsedX = targetX
            bubbleView?.alpha = targetAlpha
            bubbleView?.scaleX = targetScale
            bubbleView?.scaleY = targetScale
            if (effectiveState == BubbleState.STATE_3_HIDDEN) {
                p.flags = p.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            } else {
                p.flags = p.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
            }
            try {
                if (bubbleRootView?.isAttachedToWindow == true) {
                    windowManager.updateViewLayout(bubbleRootView, p)
                }
            } catch (_: Exception) {}

            when (effectiveState) {
                BubbleState.STATE_1_ACTIVE -> {
                    updateShakeDetectorState()
                    bubbleLifecycleHandler.postDelayed(toState2Runnable, activeDurationMs)
                }
                BubbleState.STATE_2_DIMMED -> {
                    updateShakeDetectorState()
                    if (shouldAutoHideToState3()) {
                        bubbleLifecycleHandler.postDelayed(toState3Runnable, 4000L)
                    }
                }
                BubbleState.STATE_3_HIDDEN -> {
                    updateShakeDetectorState()
                }
            }
            return
        }

        if (oldState == BubbleState.STATE_3_HIDDEN && effectiveState == BubbleState.STATE_2_DIMMED) {
            updateShakeDetectorState()
            p.flags = p.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
            bubbleView?.alpha = 0.45f
            bubbleView?.scaleX = 1.0f
            bubbleView?.scaleY = 1.0f

            val startX = if (isLeft) -bubbleSize else screenWidth
            p.x = startX
            p.y = lastCollapsedY
            try {
                if (bubbleRootView?.isAttachedToWindow == true) {
                    windowManager.updateViewLayout(bubbleRootView, p)
                }
            } catch (_: Exception) {}

            var isCanceled = false
            val animator = ValueAnimator.ofInt(startX, targetX).apply {
                duration = 260L
                interpolator = OvershootInterpolator(1.08f)
                addUpdateListener { va ->
                    p.x = va.animatedValue as Int
                    p.y = lastCollapsedY
                    lastCollapsedX = p.x
                    try {
                        if (bubbleRootView?.isAttachedToWindow == true) {
                            windowManager.updateViewLayout(bubbleRootView, p)
                        }
                    } catch (_: Exception) {}
                }
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationCancel(animation: Animator) {
                        isCanceled = true
                    }
                    override fun onAnimationEnd(animation: Animator) {
                        if (isCanceled) return
                        p.x = targetX
                        lastCollapsedX = targetX
                        if (shouldAutoHideToState3()) {
                            bubbleLifecycleHandler.postDelayed(toState3Runnable, 4000L)
                        }
                    }
                })
            }
            currentAnimator = animator
            animator.start()
        } else {
            val startX = p.x
            val startAlpha = bubbleView?.alpha ?: 1.0f
            val animDuration = when (effectiveState) {
                BubbleState.STATE_1_ACTIVE -> 180L
                BubbleState.STATE_2_DIMMED -> 260L
                BubbleState.STATE_3_HIDDEN -> 280L
            }

            if (effectiveState != BubbleState.STATE_3_HIDDEN) {
                p.flags = p.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
            }

            var isCanceled = false
            val animator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = animDuration
                interpolator = PathInterpolator(0.4f, 0.0f, 0.2f, 1.0f)
                addUpdateListener { va ->
                    val f = va.animatedFraction
                    p.x = (startX + (targetX - startX) * f).toInt()
                    p.y = lastCollapsedY
                    val currentA = startAlpha + (targetAlpha - startAlpha) * f
                    bubbleView?.alpha = currentA
                    bubbleView?.scaleX = 1.0f
                    bubbleView?.scaleY = 1.0f
                    lastCollapsedX = p.x
                    try {
                        if (bubbleRootView?.isAttachedToWindow == true) {
                            windowManager.updateViewLayout(bubbleRootView, p)
                        }
                    } catch (_: Exception) {}
                }
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationCancel(animation: Animator) {
                        isCanceled = true
                    }
                    override fun onAnimationEnd(animation: Animator) {
                        if (isCanceled) return
                        p.x = targetX
                        lastCollapsedX = targetX
                        bubbleView?.alpha = targetAlpha
                        bubbleView?.scaleX = 1.0f
                        bubbleView?.scaleY = 1.0f
                        if (effectiveState == BubbleState.STATE_3_HIDDEN) {
                            p.flags = p.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        }
                        try {
                            if (bubbleRootView?.isAttachedToWindow == true) {
                                windowManager.updateViewLayout(bubbleRootView, p)
                            }
                        } catch (_: Exception) {}

                        when (effectiveState) {
                            BubbleState.STATE_1_ACTIVE -> {
                                updateShakeDetectorState()
                                bubbleLifecycleHandler.postDelayed(toState2Runnable, activeDurationMs)
                            }
                            BubbleState.STATE_2_DIMMED -> {
                                updateShakeDetectorState()
                                if (shouldAutoHideToState3()) {
                                    bubbleLifecycleHandler.postDelayed(toState3Runnable, 4000L)
                                }
                            }
                            BubbleState.STATE_3_HIDDEN -> {
                                updateShakeDetectorState()
                            }
                        }
                    }
                })
            }
            currentAnimator = animator
            animator.start()
        }
    }

    private fun cleanupEditorHandlesAndToolbar(shell: CardShellHolder?) {
        shell ?: return
        try {
            val plan = FloatingBubbleTextSelectionHelper.planLifecycleCleanup(
                hasText = !shell.queryEt.text.isNullOrEmpty()
            )
            if (plan.clearFocus) {
                shell.queryEt.clearFocus()
            }
            plan.targetSelection?.let { sel ->
                Selection.setSelection(shell.queryEt.text, sel)
            }
            if (plan.hideToolbar) {
                shell.quickActionBar.animate().cancel()
                shell.quickActionBar.visibility = View.GONE
                shell.quickActionBar.alpha = 0f
            }
            shell.voiceVisualizerBubble?.let { vb ->
                vb.animate().cancel()
                vb.visibility = View.GONE
                vb.alpha = 0f
            }
            shell.soundVisualizerView?.stopVisualizer()
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.hideSoftInputFromWindow(shell.queryEt.windowToken, 0)
        } catch (_: Exception) {}
    }

    private fun collapseExpandedCard(
        root: FrameLayout,
        preserveStreamingJob: Boolean = true,
        targetState: BubbleState = BubbleState.STATE_1_ACTIVE
    ) {
        if (!preserveStreamingJob) {
            activeStreamingJob?.cancel()
            activeStreamingJob = null
            activeWatchdogJob?.cancel()
            activeWatchdogJob = null
        }
        stopTextShimmer(null)
        if (!isCallingAi) {
            activeChatAnswer = null
            hasPendingAiErrorInShell = false
        }
        currentCardLayoutRef = null
        taskBoardController.clearSessionTransientState()
        dialogRenderer.dismissActiveDialogs()
        currentSendBtnState = null
        cleanupVoiceRecording()
        activeOutsideHoldRunnable?.let { bubbleLifecycleHandler.removeCallbacks(it) }
        activeOutsideHoldRunnable = null
        try {
            com.csorca.orcaaitu.domain.voice.VoiceBriefingManager.getInstance(this).stop()
        } catch (_: Exception) {}
        if (isCollapsing || !isExpanded) return
        isCollapsing = true
        hideDismissTarget(immediate = true)
        hideSkydiveTarget(immediate = true)

        cleanupEditorHandlesAndToolbar(prewarmedCardShell)
        prewarmedCardShell?.thinkingChipRow?.let {
            it.animate().cancel()
            it.visibility = View.GONE
            it.alpha = 0f
        }

        val finalizeCollapse = {
            isCollapsing = false
            currentBubbleState = targetState
            cleanupEditorHandlesAndToolbar(prewarmedCardShell)
            prewarmedCardShell?.let { shell ->
                (shell.cardLayout.parent as? ViewGroup)?.removeView(shell.cardLayout)
                resetCardLayoutToBaseBounds(shell)
            }
            renderCollapsedBubble(root)
            transitionToBubbleState(targetState, animate = false)
            if (prewarmedCardShell == null) preWarmCardShell()
        }

        if (!isScreenOn) {
            finalizeCollapse()
            return
        }

        val dm = resources.displayMetrics
        val screenWidth = dm.widthPixels
        val screenHeight = dm.heightPixels
        val bubbleSize = collapsedBubbleSizePx()
        val card = prewarmedCardShell?.cardLayout ?: root.getChildAt(0)
        val cardWidth = card?.width?.takeIf { it > 0 } ?: (screenWidth * 0.94f).toInt().coerceAtMost(dpToPx(500))
        val cardHeight = card?.height?.takeIf { it > 0 } ?: expandedCardHeightPx(screenHeight)

        val bubbleCenterX = lastCollapsedX + bubbleSize / 2f
        val bubbleCenterY = lastCollapsedY + bubbleSize / 2f
        val cardCenterX = if (card != null && card.width > 0) card.left + card.width / 2f else screenWidth / 2f
        val cardCenterY = if (card != null && card.height > 0) card.top + card.height / 2f else screenHeight / 2f
        val deltaX = bubbleCenterX - cardCenterX
        val deltaY = bubbleCenterY - cardCenterY
        val targetScaleX = (bubbleSize.toFloat() / cardWidth).coerceIn(0.08f, 0.35f)
        val targetScaleY = (bubbleSize.toFloat() / cardHeight).coerceIn(0.08f, 0.35f)

        if (card != null) {
            card.setLayerType(View.LAYER_TYPE_HARDWARE, null)
            card.animate()
                .translationX(deltaX)
                .translationY(deltaY)
                .scaleX(targetScaleX)
                .scaleY(targetScaleY)
                .alpha(0f)
                .setDuration(190)
                .setInterpolator(AccelerateInterpolator(1.2f))
                .start()
        }
        root.animate()
            .alpha(0f)
            .setDuration(190)
            .withEndAction { finalizeCollapse() }
            .start()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun View.addMicroPressEffect() {
        setOnTouchListener { v, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    v.animate().scaleX(0.95f).scaleY(0.95f).setDuration(80).start()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.animate().scaleX(1.0f).scaleY(1.0f).setDuration(100).start()
                }
            }
            false
        }
    }

    private fun renderAiErrorUi(
        adviceTv: TextView,
        notesContainer: LinearLayout,
        title: String,
        detail: String,
        promptToRetry: String,
        onRetry: (String) -> Unit
    ) {
        val theme = resolveBubbleThemeColors(this)
        adviceTv.text = "⚠️ $title\n$detail"
        adviceTv.setTextColor(theme.textSecondary)
        adviceTv.isClickable = true
        adviceTv.addMicroPressEffect()
        adviceTv.setOnClickListener {
            adviceTv.isClickable = false
            onRetry(promptToRetry)
        }

        notesContainer.removeAllViews()
        val isEnRetry = UserPreferences.getInstance(this).getAppLanguage() == com.csorca.orcaaitu.ui.locale.AppLanguage.ENGLISH
        val retryBtn = TextView(this).apply {
            text = if (theme.isPixelNature) {
                BubblePixelStyleHelper.makePixelIconLabel(
                    this@FloatingBubbleService,
                    AituIconKind.RESTORE,
                    theme.onPrimary,
                    if (isEnRetry) "Retry" else "Thử lại",
                    sizeDp = 12,
                    active = true
                )
            } else {
                if (isEnRetry) "🔄 Retry" else "🔄 Thử lại"
            }
            setTextColor(theme.onPrimary)
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = BubblePixelStyleHelper.createThemedBackground(
                this@FloatingBubbleService, theme, theme.primary, theme.primary, cornerDp = 8, strokeDp = 1, subtle = false
            )
            setPadding(dpToPx(16), dpToPx(8), dpToPx(16), dpToPx(8))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                dpToPx(36)
            ).apply {
                topMargin = dpToPx(8)
            }
            isClickable = true
            addMicroPressEffect()
            setOnClickListener {
                isClickable = false
                adviceTv.isClickable = false
                onRetry(promptToRetry)
            }
        }
        BubblePixelStyleHelper.applyBubbleTypography(retryBtn, this, theme.isPixelNature)
        notesContainer.addView(retryBtn)
    }

    private fun renderStreamTimeoutUi(
        adviceTv: TextView,
        notesContainer: LinearLayout,
        promptToRetry: String,
        onRetry: (String) -> Unit
    ) {
        renderAiErrorUi(
            adviceTv,
            notesContainer,
            "Mất kết nối mạng",
            "Chạm để thử lại",
            promptToRetry,
            onRetry
        )
    }

    private var liveStatusShimmerAnimator: ValueAnimator? = null
    private var shimmerRunnable: Runnable? = null
    private val isShimmerActive = AtomicBoolean(false)
    private var shimmerTextViewRef: WeakReference<TextView>? = null

    private fun startTextShimmer(textView: TextView?) {
        if (textView == null) return
        isShimmerActive.set(true)
        shimmerTextViewRef = WeakReference(textView)
        liveStatusShimmerAnimator?.cancel()
        liveStatusShimmerAnimator = null
        shimmerRunnable?.let { textView.removeCallbacks(it) }

        val runnable = Runnable {
            if (!isShimmerActive.get()) return@Runnable
            val textStr = textView.text?.toString().orEmpty()
            if (textStr.isBlank()) return@Runnable
            val textWidth = textView.paint.measureText(textStr).coerceAtLeast(textView.width.toFloat()).coerceAtLeast(160f)
            val gradientWidth = (textWidth * 0.45f).coerceAtLeast(100f)
            val theme = resolveBubbleThemeColors(this@FloatingBubbleService)
            val baseColor = theme.textMuted
            val highlightColor = theme.accent

            val gradient = LinearGradient(
                -gradientWidth, 0f, 0f, 0f,
                intArrayOf(baseColor, highlightColor, baseColor),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
            val matrix = Matrix()
            textView.paint.shader = gradient

            if (!isShimmerActive.get()) {
                textView.paint.shader = null
                return@Runnable
            }

            liveStatusShimmerAnimator = ValueAnimator.ofFloat(0f, textWidth + gradientWidth * 1.5f).apply {
                duration = 1400L
                repeatCount = ValueAnimator.INFINITE
                interpolator = android.view.animation.LinearInterpolator()
                addUpdateListener { anim ->
                    if (!isShimmerActive.get()) {
                        anim.cancel()
                        return@addUpdateListener
                    }
                    val v = anim.animatedValue as Float
                    matrix.setTranslate(v, 0f)
                    gradient.setLocalMatrix(matrix)
                    textView.invalidate()
                }
                start()
            }
        }
        shimmerRunnable = runnable
        textView.post(runnable)
    }

    private fun stopTextShimmer(textView: TextView?) {
        isShimmerActive.set(false)
        val targetTv = textView ?: shimmerTextViewRef?.get()
        shimmerRunnable?.let { runnable ->
            targetTv?.removeCallbacks(runnable)
            shimmerRunnable = null
        }
        liveStatusShimmerAnimator?.cancel()
        liveStatusShimmerAnimator = null
        targetTv?.paint?.shader = null
        targetTv?.setTextColor(resolveBubbleThemeColors(this).textPrimary)
        targetTv?.invalidate()
    }

    private fun expandedCardHeightPx(screenHeightPx: Int = resources.displayMetrics.heightPixels): Int {
        return FloatingBubbleImeLayoutHelper.resolveBaseCardHeightPx(
            screenHeightPx = screenHeightPx,
            maxHeightPx = dpToPx(FloatingBubbleImeLayoutHelper.EXPANDED_CARD_MAX_HEIGHT_DP)
        )
    }

    private fun preWarmCardShell() {
        if (prewarmedCardShell != null) return
        val dm = resources.displayMetrics
        val cardWidth = (dm.widthPixels * 0.94f).toInt().coerceAtMost(dpToPx(500))
        val cardHeight = expandedCardHeightPx(dm.heightPixels)
        prewarmedCardShell = buildCardShell(cardWidth, cardHeight)
    }

    private fun renderSessionChips(sessionsLayout: LinearLayout, addSessionBtn: TextView, root: FrameLayout) {
        sessionsLayout.removeAllViews()
        val prefs = UserPreferences.getInstance(this)
        val sessionsList = prefs.loadSessions()
        val currentSessionId = prefs.getSelectedSessionId()
        val theme = resolveBubbleThemeColors(this)

        for (session in sessionsList) {
            val isSelected = session.id == currentSessionId
            val chipView = TextView(this).apply {
                text = "${session.iconEmoji} ${session.name}"
                textSize = 12f
                typeface = if (isSelected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                setTextColor(if (isSelected) theme.sessionSelectedText else theme.sessionIdleText)
                background = if (isSelected) {
                    BubblePixelStyleHelper.createThemedBackground(
                        this@FloatingBubbleService, theme, theme.sessionSelectedBg, theme.sessionSelectedStroke, cornerDp = 14, strokeDp = 1, subtle = false
                    )
                } else {
                    BubblePixelStyleHelper.createThemedBackground(
                        this@FloatingBubbleService, theme, theme.sessionIdleBg, theme.sessionIdleStroke, cornerDp = 14, strokeDp = 1, subtle = true
                    )
                }
                setPadding(dpToPx(12), dpToPx(5), dpToPx(12), dpToPx(5))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    rightMargin = dpToPx(6)
                }
                addMicroPressEffect()

                setOnClickListener {
                    val targetSessionId = session.id
                    if (prefs.getSelectedSessionId() != targetSessionId) {
                        cleanupEditorHandlesAndToolbar(prewarmedCardShell)
                        prefs.setSelectedSessionId(targetSessionId)
                        cachedParsedSummary = null

                        val cached = sessionSummaryCache[targetSessionId]
                        if (cached != null && cached.first.isNotBlank()) {
                            updateSummaryTextAndParseEagerly(cached.first)
                            latestModelInfo = cached.second
                            activeChatAnswer = null
                            hasPendingAiErrorInShell = false
                            updateBubbleContent()
                            prewarmedCardShell?.refreshQueuedHint?.invoke()
                        }

                        sessionSwitchJob?.cancel()
                        sessionSwitchJob = serviceScope.launch {
                            try {
                                val db = AppDatabase.getDatabase(this@FloatingBubbleService)
                                val sessionSummary = db.summaryDao().getBestSummaryForSession(targetSessionId)
                                if (prefs.getSelectedSessionId() != targetSessionId) return@launch

                                val newSummaryText: String
                                val newModelInfo: String
                                if (sessionSummary != null && sessionSummary.summaryContent.isNotBlank()) {
                                    newSummaryText = sessionSummary.summaryContent
                                    newModelInfo = sessionSummary.modelInfo
                                } else {
                                    newSummaryText = "Chưa có báo cáo cho '${session.name}'. Gõ 'tóm tắt' để bắt đầu."
                                    newModelInfo = "${session.iconEmoji} ${session.name}"
                                }

                                sessionSummaryCache[targetSessionId] = Pair(newSummaryText, newModelInfo)

                                if (latestSummaryText != newSummaryText || latestModelInfo != newModelInfo) {
                                    updateSummaryTextAndParseEagerly(newSummaryText)
                                    latestModelInfo = newModelInfo
                                    activeChatAnswer = null
                                    hasPendingAiErrorInShell = false
                                    withContext(Dispatchers.Main) {
                                        if (prefs.getSelectedSessionId() == targetSessionId) {
                                            updateBubbleContent()
                                        }
                                    }
                                }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                Log.w(TAG, "Lỗi chuyển phiên trên bóng chat: ${e.message}")
                            }
                        }
                    }
                }
            }
            sessionsLayout.addView(chipView)
        }
        sessionsLayout.addView(addSessionBtn)
        BubblePixelStyleHelper.applyBubbleTypography(sessionsLayout, this, theme.isPixelNature)
    }

    private fun buildCardShell(cardWidth: Int, cardHeight: Int): CardShellHolder {
        val theme = resolveBubbleThemeColors(this)
        ensureSendBtnDrawables(theme)
        val cardLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(cardWidth, cardHeight).apply {
                gravity = Gravity.CENTER
            }
            elevation = dpToPx(24).toFloat()
            setPadding(dpToPx(16), dpToPx(14), dpToPx(16), dpToPx(14))
            isClickable = true
            isFocusable = true
        }
        wallpaperManager.applyCardBackground(cardLayout)

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            setPadding(0, 0, 0, dpToPx(6))
        }

        val iconHeader = ImageView(this).apply {
            setImageResource(R.drawable.ic_aitu_logo)
            if (theme.isLight) {
                drawable?.mutate()
                imageTintList = ColorStateList.valueOf(theme.textPrimary)
                imageTintMode = PorterDuff.Mode.SRC_IN
            }
            val iconSize = dpToPx(20)
            layoutParams = LinearLayout.LayoutParams(iconSize, iconSize).apply {
                rightMargin = dpToPx(7)
                gravity = Gravity.CENTER_VERTICAL
            }
        }
        headerRow.addView(iconHeader)

        val titleContainer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }

        val titleTv = TextView(this).apply {
            text = "AItu"
            setTextColor(theme.textPrimary)
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        titleContainer.addView(titleTv)

        val isEn = UserPreferences.getInstance(this).getAppLanguage() == com.csorca.orcaaitu.ui.locale.AppLanguage.ENGLISH

        val modelBadgeSlot = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                leftMargin = dpToPx(6)
                rightMargin = dpToPx(6)
            }
        }
        val modelTv = TextView(this).apply {
            text = formatCompactModelLabel(latestModelInfo, isEn)
            setTextColor(theme.accent)
            textSize = 10f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            background = BubblePixelStyleHelper.createThemedBackground(
                this@FloatingBubbleService, theme, theme.innerCardBg, theme.innerCardStroke, cornerDp = 10, strokeDp = 1, subtle = true
            )
            setPadding(dpToPx(7), dpToPx(2), dpToPx(7), dpToPx(2))
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.CENTER_VERTICAL or Gravity.START
            }
        }
        modelBadgeSlot.addView(modelTv)
        titleContainer.addView(modelBadgeSlot)
        headerRow.addView(titleContainer)

        val openAppBtn = TextView(this).apply {
            text = if (isEn) "Open app ↗" else "Mở app ↗"
            setTextColor(theme.textPrimary)
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            background = BubblePixelStyleHelper.createThemedBackground(
                this@FloatingBubbleService, theme, theme.innerCardBg, theme.cardStroke, cornerDp = 14, strokeDp = 1, subtle = true
            )
            setPadding(dpToPx(10), dpToPx(5), dpToPx(10), dpToPx(5))
            addMicroPressEffect()
            setOnClickListener {
                val intent = Intent(this@FloatingBubbleService, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra("navigate_to", "history")
                }
                startActivity(intent)
                val root = bubbleRootView
                if (root != null) collapseExpandedCard(root)
            }
        }
        headerRow.addView(openAppBtn)
        cardLayout.addView(headerRow)

        val sessionsScroll = HorizontalScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dpToPx(3)
                bottomMargin = dpToPx(5)
            }
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
        }

        val sessionsLayout = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dpToPx(1), 0, dpToPx(1))
        }

        val addSessionBtn = TextView(this).apply {
            text = if (theme.isPixelNature) {
                BubblePixelStyleHelper.makePixelIconLabel(
                    this@FloatingBubbleService,
                    AituIconKind.PLUS,
                    theme.accent,
                    "",
                    sizeDp = 12,
                    active = true
                )
            } else {
                "＋"
            }
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(theme.accent)
            background = BubblePixelStyleHelper.createThemedBackground(
                this@FloatingBubbleService, theme, theme.sessionIdleBg, theme.accent, cornerDp = 14, strokeDp = 1, subtle = true
            )
            setPadding(dpToPx(10), dpToPx(4), dpToPx(10), dpToPx(4))
            addMicroPressEffect()
            setOnClickListener {
                val intent = Intent(this@FloatingBubbleService, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra("navigate_to", "advanced_sessions")
                }
                startActivity(intent)
                val root = bubbleRootView
                if (root != null) collapseExpandedCard(root)
            }
        }
        sessionsScroll.addView(sessionsLayout)
        cardLayout.addView(sessionsScroll)

        val scrollView = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply {
                topMargin = dpToPx(4)
                bottomMargin = dpToPx(6)
            }
            isFillViewport = true
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
        }

        val contentLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
            setPadding(dpToPx(4), dpToPx(6), dpToPx(4), dpToPx(6))
        }

        val sec1Box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = BubblePixelStyleHelper.createThemedBackground(
                this@FloatingBubbleService, theme, theme.innerCardBg, theme.innerCardStroke, cornerDp = 12, strokeDp = 1, subtle = true
            )
            setPadding(dpToPx(12), dpToPx(10), dpToPx(12), dpToPx(10))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dpToPx(8)
            }
            isClickable = true
            isLongClickable = true
            setOnLongClickListener {
                try {
                    performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    val p = cachedParsedSummary ?: SummaryParser.parse(latestSummaryText)
                    val sp = taskBoardController.filterCancelledTasks(p)
                    val isEn = UserPreferences.getInstance(this@FloatingBubbleService).getAppLanguage() == com.csorca.orcaaitu.ui.locale.AppLanguage.ENGLISH
                    com.csorca.orcaaitu.domain.voice.VoiceBriefingManager.getInstance(this@FloatingBubbleService)
                        .speakSummary(0L, sp, isEnglish = isEn)
                } catch (e: Exception) {
                    Log.e(TAG, "Voice briefing failed", e)
                }
                true
            }
            setOnClickListener {
                val vm = com.csorca.orcaaitu.domain.voice.VoiceBriefingManager.getInstance(this@FloatingBubbleService)
                if (vm.isSpeakingFlow.value) {
                    vm.stop()
                }
            }
        }

        val adviceTv = TextView(this).apply {
            setTextColor(theme.textPrimary)
            textSize = 12.5f
            setLineSpacing(dpToPx(2).toFloat(), 1.15f)
            setTextIsSelectable(true)
            highlightColor = theme.selectionHighlight
            customSelectionActionModeCallback = suppressActionModeCallback
        }
        sec1Box.addView(adviceTv)

        val copySummaryToClipboard = {
            if (isCallingAi) {
                val isEn = UserPreferences.getInstance(this@FloatingBubbleService).getAppLanguage() == com.csorca.orcaaitu.ui.locale.AppLanguage.ENGLISH
                Toast.makeText(
                    this@FloatingBubbleService,
                    if (isEn) "AI is generating summary..." else "AI đang tạo tóm tắt, vui lòng đợi...",
                    Toast.LENGTH_SHORT
                ).show()
            } else {
                val textToCopy = adviceTv.text?.toString()?.trim().orEmpty().ifBlank {
                    val parsed = cachedParsedSummary ?: SummaryParser.parse(latestSummaryText)
                    parsed.conciseAdvice.trim().ifBlank { latestSummaryText.trim() }
                }
                if (textToCopy.isNotBlank()) {
                    val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    val clip = ClipData.newPlainText("AItu Summary", textToCopy)
                    clipboard?.setPrimaryClip(clip)
                    triggerHapticFeedback()
                    try {
                        sec1Box.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                    } catch (_: Throwable) {}
                    val isEn = UserPreferences.getInstance(this@FloatingBubbleService).getAppLanguage() == com.csorca.orcaaitu.ui.locale.AppLanguage.ENGLISH
                    Toast.makeText(
                        this@FloatingBubbleService,
                        if (isEn) "✓ Summary copied to clipboard" else "✓ Đã sao chép tóm tắt vào bộ nhớ tạm",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }

        var lastSummaryTapTime = 0L
        var lastSummaryDownX = 0f
        var lastSummaryDownY = 0f
        val doubleTapTimeout = ViewConfiguration.getDoubleTapTimeout().toLong().coerceAtLeast(300L)
        val touchSlop = ViewConfiguration.get(this).scaledTouchSlop

        val summaryDoubleTapListener = View.OnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    lastSummaryDownX = event.x
                    lastSummaryDownY = event.y
                    false
                }
                MotionEvent.ACTION_UP -> {
                    val dx = Math.abs(event.x - lastSummaryDownX)
                    val dy = Math.abs(event.y - lastSummaryDownY)
                    if (dx < touchSlop && dy < touchSlop) {
                        val now = SystemClock.elapsedRealtime()
                        if (now - lastSummaryTapTime < doubleTapTimeout) {
                            lastSummaryTapTime = 0L
                            copySummaryToClipboard()
                            true
                        } else {
                            lastSummaryTapTime = now
                            false
                        }
                    } else {
                        lastSummaryTapTime = 0L
                        false
                    }
                }
                MotionEvent.ACTION_CANCEL -> {
                    lastSummaryTapTime = 0L
                    false
                }
                else -> false
            }
        }

        sec1Box.setOnTouchListener(summaryDoubleTapListener)
        adviceTv.setOnTouchListener(summaryDoubleTapListener)

        val notesContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        sec1Box.addView(notesContainer)
        contentLayout.addView(sec1Box)

        val tasksBoardLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        contentLayout.addView(tasksBoardLayout)

        scrollView.addView(contentLayout)
        cardLayout.addView(scrollView)

        val inputCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = BubblePixelStyleHelper.createThemedBackground(
                this@FloatingBubbleService, theme, theme.inputContainerBg, theme.innerCardStroke, cornerDp = 12, strokeDp = 1, subtle = true
            )
            setPadding(dpToPx(8), dpToPx(6), dpToPx(8), dpToPx(6))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dpToPx(4)
            }
        }

        val prefs = UserPreferences.getInstance(this)
        var activeThinkingLevel = prefs.getAssistantThinkingLevel()
        val thinkingChipViews = mutableMapOf<AssistantThinkingLevel, TextView>()

        val thinkingLevels = listOf(
            Triple(AssistantThinkingLevel.FAST, AituIconKind.FAST, (if (isEn) "⚡" to "Fast" else "⚡" to "Nhanh")),
            Triple(AssistantThinkingLevel.BALANCED, AituIconKind.BALANCED, (if (isEn) "⚖" to "Balanced" else "⚖" to "Cân bằng")),
            Triple(AssistantThinkingLevel.DEEP, AituIconKind.DEEP, (if (isEn) "🧠" to "Deep" else "🧠" to "Sâu sắc"))
        )
        val thinkingSpecByLevel = thinkingLevels.associateBy { it.first }

        fun updateThinkingChipStyle(chipView: TextView, level: AssistantThinkingLevel, isSelected: Boolean) {
            val spec = thinkingSpecByLevel[level]
            val textCol = if (isSelected) theme.thinkingSelectedText else theme.thinkingIdleText
            chipView.typeface = if (isSelected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            chipView.setTextColor(textCol)
            if (spec != null) {
                val (_, kind, emojiLabel) = spec
                val (emoji, label) = emojiLabel
                chipView.text = if (theme.isPixelNature) {
                    BubblePixelStyleHelper.makePixelIconLabel(
                        this@FloatingBubbleService, kind, textCol, label, sizeDp = 11, active = isSelected
                    )
                } else {
                    "$emoji $label"
                }
            }
            chipView.background = if (isSelected) {
                BubblePixelStyleHelper.createThemedBackground(
                    this@FloatingBubbleService, theme, theme.thinkingSelectedBg, theme.thinkingSelectedStroke, cornerDp = 12, strokeDp = 1, subtle = false
                )
            } else {
                BubblePixelStyleHelper.createThemedBackground(
                    this@FloatingBubbleService, theme, theme.thinkingIdleBg, theme.thinkingIdleStroke, cornerDp = 12, strokeDp = 1, subtle = true
                )
            }
            BubblePixelStyleHelper.applyBubbleTypography(chipView, this@FloatingBubbleService, theme.isPixelNature)
        }

        val thinkingChipRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            alpha = 0f
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dpToPx(6)
            }
        }

        for ((index, item) in thinkingLevels.withIndex()) {
            val (level, _, _) = item
            val chip = TextView(this).apply {
                textSize = 11f
                gravity = Gravity.CENTER
                isSingleLine = true
                isFocusable = false
                setPadding(dpToPx(6), dpToPx(4), dpToPx(6), dpToPx(4))
                layoutParams = LinearLayout.LayoutParams(0, dpToPx(28), 1f).apply {
                    if (index > 0) leftMargin = dpToPx(6)
                }
                isClickable = true
                addMicroPressEffect()
                setOnClickListener {
                    if (activeThinkingLevel != level) {
                        activeThinkingLevel = level
                        prefs.setAssistantThinkingLevel(level)
                        thinkingChipViews.forEach { (lvl, view) ->
                            updateThinkingChipStyle(view, lvl, isSelected = (lvl == level))
                        }
                    }
                }
            }
            updateThinkingChipStyle(chip, level, isSelected = (level == activeThinkingLevel))
            thinkingChipViews[level] = chip
            thinkingChipRow.addView(chip)
        }

        fun updateDeferChipStyle(chipView: TextView, active: Boolean) {
            val iconCol = if (active) theme.deferActiveText else theme.thinkingIdleText
            chipView.typeface = if (active) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            chipView.setTextColor(iconCol)
            chipView.text = if (theme.isPixelNature) {
                BubblePixelStyleHelper.makePixelIconLabel(
                    this@FloatingBubbleService, AituIconKind.HOURGLASS, iconCol, "", sizeDp = 13, active = active
                )
            } else {
                "⏳"
            }
            chipView.background = if (active) {
                BubblePixelStyleHelper.createThemedBackground(
                    this@FloatingBubbleService, theme, theme.deferActiveBg, theme.deferActiveStroke, cornerDp = 12, strokeDp = 1, subtle = false
                )
            } else {
                BubblePixelStyleHelper.createThemedBackground(
                    this@FloatingBubbleService, theme, theme.thinkingIdleBg, theme.thinkingIdleStroke, cornerDp = 12, strokeDp = 1, subtle = true
                )
            }
            BubblePixelStyleHelper.applyBubbleTypography(chipView, this@FloatingBubbleService, theme.isPixelNature)
        }

        var refreshQueuedHint: (() -> Unit)? = null
        var onDeferModeToggled: (() -> Unit)? = null

        val deferToggleChip = TextView(this).apply {
            textSize = 12f
            gravity = Gravity.CENTER
            isSingleLine = true
            isFocusable = false
            contentDescription = if (isEn) "Queue for next shift" else "Gửi đợi ca sau"
            layoutParams = LinearLayout.LayoutParams(dpToPx(36), dpToPx(28)).apply {
                leftMargin = dpToPx(6)
            }
            isClickable = true
            addMicroPressEffect()
            setOnClickListener {
                isDeferModeInBubble = !isDeferModeInBubble
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                updateDeferChipStyle(this, isDeferModeInBubble)
                onDeferModeToggled?.invoke()
            }
        }
        updateDeferChipStyle(deferToggleChip, isDeferModeInBubble)
        thinkingChipRow.addView(deferToggleChip)
        inputCard.addView(thinkingChipRow)

        val queuedHintRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            background = BubblePixelStyleHelper.createThemedBackground(
                this@FloatingBubbleService, theme, theme.queuedHintBg, theme.queuedHintStroke, cornerDp = 10, strokeDp = 1, subtle = true
            )
            setPadding(dpToPx(10), dpToPx(4), dpToPx(6), dpToPx(4))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dpToPx(6)
            }
        }
        val queuedHintTv = TextView(this).apply {
            textSize = 11f
            setTextColor(theme.deferActiveText)
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val clearQueuedBtn = TextView(this).apply {
            text = if (theme.isPixelNature) {
                BubblePixelStyleHelper.makePixelIconLabel(
                    this@FloatingBubbleService, AituIconKind.CLOSE, theme.textMuted, "", sizeDp = 10, active = false
                )
            } else {
                "✕"
            }
            textSize = 12f
            gravity = Gravity.CENTER
            setTextColor(theme.textMuted)
            layoutParams = LinearLayout.LayoutParams(dpToPx(26), dpToPx(22))
            isClickable = true
            setOnClickListener {
                prefs.clearQueuedPrompts(prefs.getSelectedSessionId())
                refreshQueuedHint?.invoke()
            }
        }
        queuedHintRow.addView(queuedHintTv)
        queuedHintRow.addView(clearQueuedBtn)
        queuedHintRow.setOnClickListener {
            val sid = prefs.getSelectedSessionId()
            val queued = prefs.getQueuedPrompts(sid)
            if (queued.isNotEmpty()) {
                val summaryMsg = queued.mapIndexed { idx, item -> "${idx + 1}. $item" }.joinToString("\n")
                showFloatingConfirmationDialog(
                    title = if (isEn) "Queued for Next Shift (${queued.size})" else "Đang đợi ca sau (${queued.size})",
                    message = summaryMsg,
                    confirmText = if (isEn) "Clear All" else "Xoá hết",
                    confirmColor = theme.rose
                ) {
                    prefs.clearQueuedPrompts(sid)
                    refreshQueuedHint?.invoke()
                }
            }
        }
        inputCard.addView(queuedHintRow)

        refreshQueuedHint = {
            val sid = prefs.getSelectedSessionId()
            val list = prefs.getQueuedPrompts(sid)
            if (list.isEmpty()) {
                queuedHintRow.visibility = View.GONE
            } else {
                val sessionObj = prefs.loadSessions().find { it.id == sid }
                val sessionHours = if (sessionObj != null && !sessionObj.isMain && sessionObj.scheduledHours.isNotEmpty()) {
                    sessionObj.scheduledHours
                } else {
                    prefs.getScheduledHours()
                }
                val nextLabel = com.csorca.orcaaitu.worker.WorkScheduler.findNextScheduledTimeLabel(sessionHours)
                val shiftTag = if (nextLabel != null) {
                    if (isEn) "Next $nextLabel" else "Đợi ca $nextLabel"
                } else {
                    if (isEn) "Queued" else "Đợi ca"
                }
                val summaryLine = "$shiftTag (${list.size}): ${list.last()}"
                queuedHintTv.text = if (theme.isPixelNature) {
                    BubblePixelStyleHelper.makePixelIconLabel(
                        this@FloatingBubbleService, AituIconKind.HOURGLASS, theme.deferActiveText, summaryLine, sizeDp = 11, active = true
                    )
                } else {
                    "⏳ $summaryLine"
                }
                queuedHintRow.visibility = View.VISIBLE
            }
        }
        refreshQueuedHint.invoke()

        val quickActionScroll = HorizontalScrollView(this).apply {
            overScrollMode = View.OVER_SCROLL_NEVER
            isHorizontalScrollBarEnabled = false
            visibility = View.GONE
            alpha = 0f
            minimumHeight = dpToPx(32)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = dpToPx(6)
            }
        }

        val voiceVisualizerBubble = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            alpha = 0f
            background = BubblePixelStyleHelper.createThemedBackground(
                this@FloatingBubbleService, theme, theme.dialogBg, theme.cardStroke, cornerDp = 18, strokeDp = 1, subtle = true
            )
            setPadding(dpToPx(10), dpToPx(4), dpToPx(12), dpToPx(4))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dpToPx(36)).apply {
                bottomMargin = dpToPx(6)
            }
        }

        val soundVisualizerView = SoundWaveVisualizerView(this).apply {
            layoutParams = LinearLayout.LayoutParams(dpToPx(110), dpToPx(24))
        }

        val cancelHintTv = TextView(this).apply {
            text = if (isEn) "‹ Slide left to cancel" else "‹ Trượt sang trái để huỷ"
            setTextColor(theme.textSecondary)
            textSize = 11f
            gravity = Gravity.CENTER_VERTICAL or Gravity.END
            isSingleLine = true
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                leftMargin = dpToPx(8)
            }
        }

        voiceVisualizerBubble.addView(soundVisualizerView)
        voiceVisualizerBubble.addView(cancelHintTv)
        inputCard.addView(voiceVisualizerBubble)

        fun showQuickActionBar() {
            if (quickActionScroll.visibility == View.VISIBLE && quickActionScroll.alpha == 1f) return
            quickActionScroll.animate().cancel()
            quickActionScroll.visibility = View.VISIBLE
            quickActionScroll.animate()
                .alpha(1f)
                .setDuration(120L)
                .setListener(null)
                .start()
        }

        fun hideQuickActionBar(animated: Boolean = true) {
            if (quickActionScroll.visibility == View.GONE) return
            quickActionScroll.animate().cancel()
            if (animated) {
                quickActionScroll.animate()
                    .alpha(0f)
                    .setDuration(80L)
                    .setListener(object : AnimatorListenerAdapter() {
                        override fun onAnimationEnd(animation: Animator) {
                            quickActionScroll.visibility = View.GONE
                        }
                    })
                    .start()
            } else {
                quickActionScroll.alpha = 0f
                quickActionScroll.visibility = View.GONE
            }
        }

        var updateThinkingChipsVisibility: ((Boolean) -> Unit)? = null

        val queryEt = SelectionAwareEditText(this).apply {
            hint = if (isCallingAi) (if (isEn) "AI is thinking..." else "AI đang xử lý...") else (if (isEn) "Ask AI or command..." else "Nhập lệnh hoặc câu hỏi...")
            setHintTextColor(theme.textMuted)
            setTextColor(theme.textPrimary)
            textSize = 12.5f
            background = BubblePixelStyleHelper.createThemedBackground(
                this@FloatingBubbleService, theme, theme.inputFieldBg, theme.inputFieldStroke, cornerDp = 18, strokeDp = 1, subtle = true
            )
            setPadding(dpToPx(14), dpToPx(8), dpToPx(14), dpToPx(8))
            maxLines = 4
            minLines = 1
            isSingleLine = false
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            setHorizontallyScrolling(false)
            gravity = Gravity.CENTER_VERTICAL or Gravity.START
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            isEnabled = !isCallingAi
            highlightColor = theme.selectionHighlight
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                isForceDarkAllowed = false
            }

            customSelectionActionModeCallback = suppressActionModeCallback
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                customInsertionActionModeCallback = suppressActionModeCallback
            }

            setOnLongClickListener {
                if (!isEnabled || isCallingAi) return@setOnLongClickListener false
                if (FloatingBubbleTextSelectionHelper.shouldConsumeLongClickForInstantPaste(text)) {
                    pasteFromClipboard(this)
                } else {
                    false
                }
            }

            setOnFocusChangeListener { _, hasFocus ->
                updateThinkingChipsVisibility?.invoke(true)
                if (hasFocus) {
                    bubbleRootView?.let { ViewCompat.requestApplyInsets(it) }
                } else {
                    hideQuickActionBar(animated = false)
                }
            }
        }

        updateThinkingChipsVisibility = { animated ->
            val shouldShow = FloatingBubbleVoiceHelper.shouldShowThinkingChips(
                hasFocus = queryEt.hasFocus(),
                text = queryEt.text
            ) || isDeferModeInBubble
            if (shouldShow) {
                if (!(thinkingChipRow.visibility == View.VISIBLE && thinkingChipRow.alpha == 1f)) {
                    thinkingChipRow.animate().cancel()
                    thinkingChipRow.visibility = View.VISIBLE
                    if (animated) {
                        thinkingChipRow.animate()
                            .alpha(1f)
                            .setDuration(120L)
                            .setListener(null)
                            .start()
                    } else {
                        thinkingChipRow.alpha = 1f
                    }
                }
            } else {
                if (thinkingChipRow.visibility != View.GONE) {
                    thinkingChipRow.animate().cancel()
                    if (animated) {
                        thinkingChipRow.animate()
                            .alpha(0f)
                            .setDuration(100L)
                            .setListener(object : AnimatorListenerAdapter() {
                                override fun onAnimationEnd(animation: Animator) {
                                    thinkingChipRow.visibility = View.GONE
                                }
                            })
                            .start()
                    } else {
                        thinkingChipRow.alpha = 0f
                        thinkingChipRow.visibility = View.GONE
                    }
                }
            }
        }

        queryEt.onSelectionChangedListener = { selStart, selEnd ->
            if (!queryEt.isEnabled || isCallingAi) {
                hideQuickActionBar(animated = false)
            } else if (selStart != selEnd) {
                showQuickActionBar()
            } else {
                hideQuickActionBar(animated = true)
            }
        }

        val quickActionBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dpToPx(32)
            background = BubblePixelStyleHelper.createThemedBackground(
                this@FloatingBubbleService, theme, theme.toolbarBg, theme.toolbarStroke, cornerDp = 16, strokeDp = 1, subtle = false
            )
            setPadding(dpToPx(6), 0, dpToPx(6), 0)
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }

        fun createActionPill(iconEmoji: String, title: String, onClick: () -> Unit): TextView {
            return TextView(this).apply {
                text = "$iconEmoji $title"
                textSize = 11.5f
                setTextColor(theme.textPrimary)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                isSingleLine = true
                setPadding(dpToPx(8), dpToPx(4), dpToPx(8), dpToPx(4))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                isClickable = true
                isFocusable = false
                addMicroPressEffect()
                setOnClickListener {
                    onClick()
                }
            }
        }

        fun createPillDivider(): View {
            return View(this).apply {
                background = GradientDrawable().apply {
                    setColor(theme.toolbarDivider)
                }
                layoutParams = LinearLayout.LayoutParams(dpToPx(1), dpToPx(14)).apply {
                    setMargins(dpToPx(2), 0, dpToPx(2), 0)
                }
            }
        }

        val pastePill = createActionPill("📋", if (isEn) "Paste" else "Dán") {
            if (!queryEt.isEnabled || isCallingAi) return@createActionPill
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            val clipData = clipboard?.primaryClip
            val clipText = if (clipData != null && clipData.itemCount > 0) {
                clipData.getItemAt(0)?.coerceToText(this@FloatingBubbleService)?.toString()
            } else {
                null
            }
            if (!clipText.isNullOrEmpty()) {
                queryEt.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                val editable = queryEt.text
                if (editable != null) {
                    val (start, end) = FloatingBubbleTextSelectionHelper.resolvePasteRange(
                        textLength = editable.length,
                        selStart = queryEt.selectionStart,
                        selEnd = queryEt.selectionEnd
                    )
                    editable.replace(start, end, clipText)
                    val newCursor = FloatingBubbleTextSelectionHelper.resolveNewCursorPosition(
                        start = start,
                        insertedLength = clipText.length,
                        totalLength = editable.length
                    )
                    queryEt.setSelection(newCursor)
                }
                Toast.makeText(this@FloatingBubbleService, if (isEn) "✓ Pasted" else "✓ Đã dán", Toast.LENGTH_SHORT).show()
                hideQuickActionBar(animated = true)
            } else {
                Toast.makeText(this@FloatingBubbleService, if (isEn) "Clipboard is empty" else "Bộ nhớ tạm đang trống", Toast.LENGTH_SHORT).show()
            }
        }

        val copyPill = createActionPill("📑", if (isEn) "Copy" else "Sao chép") {
            val editable = queryEt.text
            if (editable.isNullOrEmpty()) {
                Toast.makeText(this@FloatingBubbleService, if (isEn) "No content to copy" else "Không có nội dung để sao chép", Toast.LENGTH_SHORT).show()
                return@createActionPill
            }
            val textToCopy = FloatingBubbleTextSelectionHelper.resolveCopyText(
                text = editable,
                selStart = queryEt.selectionStart,
                selEnd = queryEt.selectionEnd
            )
            if (textToCopy.isNotEmpty()) {
                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                val clip = ClipData.newPlainText("text", textToCopy)
                clipboard?.setPrimaryClip(clip)
                queryEt.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                Toast.makeText(this@FloatingBubbleService, if (isEn) "✓ Copied" else "✓ Đã chép", Toast.LENGTH_SHORT).show()
            }
        }

        val cutPill = createActionPill("✂️", if (isEn) "Cut" else "Cắt") {
            if (!queryEt.isEnabled || isCallingAi) return@createActionPill
            val editable = queryEt.text
            if (editable.isNullOrEmpty()) {
                Toast.makeText(this@FloatingBubbleService, if (isEn) "No content to cut" else "Không có nội dung để cắt", Toast.LENGTH_SHORT).show()
                return@createActionPill
            }
            val cutRange = FloatingBubbleTextSelectionHelper.resolveCutRange(
                text = editable,
                selStart = queryEt.selectionStart,
                selEnd = queryEt.selectionEnd
            )
            if (cutRange != null) {
                val (start, end) = cutRange
                val textToCut = editable.substring(start, end)
                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                val clip = ClipData.newPlainText("text", textToCut)
                clipboard?.setPrimaryClip(clip)
                editable.delete(start, end)
                queryEt.setSelection(start)
                queryEt.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                Toast.makeText(this@FloatingBubbleService, if (isEn) "✓ Cut" else "✓ Đã cắt", Toast.LENGTH_SHORT).show()
                hideQuickActionBar(animated = true)
            } else {
                Toast.makeText(this@FloatingBubbleService, if (isEn) "No text selected to cut" else "Chưa chọn đoạn chữ cần cắt", Toast.LENGTH_SHORT).show()
            }
        }

        val selectAllPill = createActionPill("🔘", if (isEn) "Select All" else "Chọn tất cả") {
            if (!queryEt.isEnabled || isCallingAi) return@createActionPill
            if (!queryEt.text.isNullOrEmpty()) {
                queryEt.requestFocus()
                queryEt.selectAll()
                queryEt.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            }
        }

        quickActionBar.addView(pastePill)
        quickActionBar.addView(createPillDivider())
        quickActionBar.addView(copyPill)
        quickActionBar.addView(createPillDivider())
        quickActionBar.addView(cutPill)
        quickActionBar.addView(createPillDivider())
        quickActionBar.addView(selectAllPill)
        quickActionScroll.addView(quickActionBar)

        inputCard.addView(quickActionScroll)

        val inputRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.BOTTOM
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        inputRow.addView(queryEt)

        var sendBtnRef: TextView? = null

        fun updateSendBtnState(hasText: Boolean) {
            val btn = sendBtnRef ?: return
            if (isRecordingVoice) return
            val targetState = when {
                isCallingAi -> SendBtnState.CALLING_AI
                isDeferModeInBubble && hasText -> SendBtnState.DEFER_HAS_TEXT
                isDeferModeInBubble -> SendBtnState.DEFER_EMPTY
                hasText -> SendBtnState.HAS_TEXT
                else -> SendBtnState.EMPTY
            }
            if (targetState == currentSendBtnState) return
            applySendBtnAppearance(btn, targetState, theme, isEn)
        }
        onDeferModeToggled = {
            updateSendBtnState(!queryEt.text.isNullOrBlank())
            updateThinkingChipsVisibility?.invoke(false)
        }

        queryEt.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                updateSendBtnState(!s.isNullOrBlank())
                updateThinkingChipsVisibility?.invoke(true)
                if (queryEt.selectionStart == queryEt.selectionEnd) {
                    hideQuickActionBar(animated = false)
                }
            }
            override fun afterTextChanged(s: android.text.Editable?) {}
        })

        val sendBtn = TextView(this).apply {
            text = if (isCallingAi) "■" else (if (isEn) "Send" else "Gửi")
            setTextColor(if (isCallingAi) theme.stopBtnText else theme.sendIdleText)
            textSize = 12f
            gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
            background = BubblePixelStyleHelper.createThemedBackground(
                this@FloatingBubbleService, theme, theme.sendIdleBg, theme.sendIdleStroke, cornerDp = 18, strokeDp = 1, subtle = true
            )
            layoutParams = LinearLayout.LayoutParams(dpToPx(56), dpToPx(36)).apply {
                leftMargin = dpToPx(8)
                bottomMargin = dpToPx(1)
            }
            isClickable = true
        }
        sendBtnRef = sendBtn
        updateSendBtnState(false)

        lateinit var executeAiCall: (String) -> Unit
        executeAiCall = { queryText ->
            if (!isCallingAi) {
                isCallingAi = true
                isUserCancelledStream.set(false)
                hasPendingAiErrorInShell = false
                activeStreamingJob?.cancel()

                val promptToSend = queryText.trim()
                queryEt.setText("")
                queryEt.clearFocus()
                queryEt.isEnabled = false
                queryEt.hint = if (isEn) "AI is thinking..." else "AI đang xử lý..."
                hideQuickActionBar(animated = false)
                updateThinkingChipsVisibility?.invoke(false)
                updateSendBtnState(false)

                taskBoardController.clearEmptyBox()

                val targetAdviceTv = adviceTv
                val targetNotesContainer = notesContainer
                val targetSec1Box = sec1Box

                targetSec1Box.visibility = View.VISIBLE
                targetNotesContainer.removeAllViews()
                targetAdviceTv.setOnClickListener(null)
                targetAdviceTv.setTextColor(theme.textPrimary)
                targetAdviceTv.isClickable = false
                targetAdviceTv.text = if (isEn) "⏳ Connecting to AI..." else "⏳ Đang kết nối AI..."
                startTextShimmer(targetAdviceTv)

                val globalRequestStartedAt = System.currentTimeMillis()
                val requestStartedAt = AtomicLong(System.currentTimeMillis())
                val hasReceivedFirstToken = AtomicBoolean(false)
                val hasSeenThinkingHeartbeat = AtomicBoolean(false)
                val lastTokenReceivedAt = AtomicLong(0L)
                val isWatchdogTimedOut = AtomicBoolean(false)

                activeWatchdogJob?.cancel()
                activeWatchdogJob = serviceScope.launch(Dispatchers.Main) {
                    while (isActive) {
                        delay(500)
                        val now = System.currentTimeMillis()
                        val totalElapsed = now - globalRequestStartedAt
                        if (totalElapsed >= GLOBAL_REQUEST_TIMEOUT_MS) {
                            isWatchdogTimedOut.set(true)
                            activeStreamingJob?.cancel(CancellationException("GLOBAL_REQUEST_TIMEOUT"))
                            break
                        }
                        if (hasReceivedFirstToken.get()) {
                            val elapsedSinceLastToken = now - lastTokenReceivedAt.get()
                            if (elapsedSinceLastToken >= SSE_WATCHDOG_TIMEOUT_MS) {
                                isWatchdogTimedOut.set(true)
                                activeStreamingJob?.cancel(CancellationException("SSE_STREAM_WATCHDOG_TIMEOUT"))
                                break
                            }
                        } else if (hasSeenThinkingHeartbeat.get()) {
                            val elapsedSinceThought = now - requestStartedAt.get()
                            if (elapsedSinceThought >= THINKING_STALL_TIMEOUT_MS) {
                                isWatchdogTimedOut.set(true)
                                activeStreamingJob?.cancel(CancellationException("SSE_STREAM_WATCHDOG_TIMEOUT"))
                                break
                            }
                        } else {
                            val elapsedSinceStart = now - requestStartedAt.get()
                            if (elapsedSinceStart >= INITIAL_CONNECTION_TIMEOUT_MS) {
                                isWatchdogTimedOut.set(true)
                                activeStreamingJob?.cancel(CancellationException("INITIAL_CONNECTION_TIMEOUT"))
                                break
                            }
                        }
                    }
                }

                activeStreamingJob = serviceScope.launch(Dispatchers.Main) {
                    val streamParentScope = this
                    val streamThrottleJobRef = AtomicReference<Job?>(null)
                    val isStreamActive = AtomicBoolean(true)
                    var activeRequestSessionId = prefs.getSelectedSessionId()
                    try {
                        val allSessions = prefs.loadSessions()
                        val selectedSession = prefs.getSelectedSession()
                        val currentSession = com.csorca.orcaaitu.domain.assistant.SessionSummaryIntentDetector.resolveTargetSession(
                            promptToSend,
                            allSessions,
                            selectedSession
                        )
                        activeRequestSessionId = currentSession.id
                        if (currentSession.id != selectedSession.id) {
                            prefs.setSelectedSessionId(currentSession.id)
                            bubbleRootView?.let { root ->
                                renderSessionChips(sessionsLayout, addSessionBtn, root)
                            }
                        }
                        val accumulatedLive = StringBuilder()
                        val lastStreamUpdateMs = AtomicLong(0L)
                        val liveIsEn = UserPreferences.getInstance(this@FloatingBubbleService).getAppLanguage() ==
                            com.csorca.orcaaitu.ui.locale.AppLanguage.ENGLISH

                        fun buildDisplayPreview(): String {
                            val raw = synchronized(accumulatedLive) { accumulatedLive.toString() }
                            val liveSnippet = SummaryParser.extractLiveAdvicePreview(raw, isEnglish = liveIsEn)
                            val cleanLive = CommandStripper.cleanLive(liveSnippet)
                            return if (cleanLive.isNotBlank()) cleanLive else "..."
                        }

                        val result = try {
                            withContext(Dispatchers.IO) {
                                LiveAiChatHelper.summarizeSession(
                                    context = this@FloatingBubbleService,
                                    session = currentSession,
                                    userQueryOrInstruction = promptToSend,
                                    onTokenDelta = { delta ->
                                        if (!isStreamActive.get()) return@summarizeSession
                                        hasReceivedFirstToken.set(true)
                                        lastTokenReceivedAt.set(System.currentTimeMillis())
                                        synchronized(accumulatedLive) {
                                            accumulatedLive.append(delta)
                                        }

                                        val now = android.os.SystemClock.uptimeMillis()
                                        val prev = lastStreamUpdateMs.get()
                                        if (now - prev >= 70L && lastStreamUpdateMs.compareAndSet(prev, now)) {
                                            val displayText = buildDisplayPreview()
                                            streamThrottleJobRef.getAndSet(null)?.cancel()
                                            streamParentScope.launch(Dispatchers.Main.immediate) {
                                                if (!isStreamActive.get() || !isActive) return@launch
                                                stopTextShimmer(targetAdviceTv)
                                                targetAdviceTv.text = "$displayText ▌"
                                            }
                                        } else if (isStreamActive.get() && streamThrottleJobRef.get()?.isActive != true) {
                                            val scheduled = streamParentScope.launch(Dispatchers.Main) {
                                                delay(70L)
                                                if (!isStreamActive.get() || !isActive) return@launch
                                                lastStreamUpdateMs.set(android.os.SystemClock.uptimeMillis())
                                                val displayText = withContext(Dispatchers.Default) { buildDisplayPreview() }
                                                if (!isStreamActive.get() || !isActive) return@launch
                                                stopTextShimmer(targetAdviceTv)
                                                targetAdviceTv.text = "$displayText ▌"
                                            }
                                            streamThrottleJobRef.getAndSet(scheduled)?.cancel()
                                            if (!isStreamActive.get()) {
                                                streamThrottleJobRef.getAndSet(null)?.cancel()
                                            }
                                        }
                                    },
                                    onStatusUpdate = { statusMsg ->
                                        if (!isStreamActive.get()) return@summarizeSession
                                        requestStartedAt.set(System.currentTimeMillis())
                                        if (statusMsg.contains("➜") || statusMsg.contains("⚡")) {
                                            hasSeenThinkingHeartbeat.set(false)
                                        }
                                        hasReceivedFirstToken.set(false)
                                        lastTokenReceivedAt.set(0L)
                                        synchronized(accumulatedLive) {
                                            accumulatedLive.setLength(0)
                                        }
                                        streamThrottleJobRef.getAndSet(null)?.cancel()
                                        streamParentScope.launch(Dispatchers.Main.immediate) {
                                            if (!isStreamActive.get() || !isActive) return@launch
                                            targetAdviceTv.text = statusMsg
                                            startTextShimmer(targetAdviceTv)
                                        }
                                    },
                                    onThinkingHeartbeat = {
                                        if (isStreamActive.get()) {
                                            hasSeenThinkingHeartbeat.set(true)
                                            requestStartedAt.set(System.currentTimeMillis())
                                        }
                                    }
                                )
                            }
                        } finally {
                            isStreamActive.set(false)
                            streamThrottleJobRef.getAndSet(null)?.cancel()
                        }
                        stopTextShimmer(targetAdviceTv)
                        if (result.isSuccess) {
                            val (cleanSummary, usedKey, shownCards) = result.getOrThrow()
                            val modelLabel = "${usedKey.provider.displayName} • ${usedKey.modelName}"
                            sessionSummaryCache[currentSession.id] = Pair(cleanSummary, modelLabel)
                            if (prefs.getSelectedSessionId() == currentSession.id) {
                                hasPendingAiErrorInShell = false
                                val (parsed, cleanAdvice) = withContext(Dispatchers.Default) {
                                    val p = SummaryParser.parse(cleanSummary)
                                    val a = SummaryParser.cleanAdviceText(p.conciseAdvice)
                                    p to a
                                }
                                updateSummaryTextAndParseEagerly(cleanSummary, preParsed = parsed)
                                activeChatAnswer = null
                                latestModelInfo = modelLabel
                                val isEn = prefs.getAppLanguage() == com.csorca.orcaaitu.ui.locale.AppLanguage.ENGLISH
                                modelTv.text = formatCompactModelLabel(latestModelInfo, isEn)

                                targetAdviceTv.setOnClickListener(null)
                                targetAdviceTv.setTextColor(theme.textPrimary)
                                targetAdviceTv.text = if (cleanAdvice.isNotBlank()) cleanAdvice else parsed.conciseAdvice.ifBlank { cleanSummary }

                                dialogRenderer.renderLocalNoteCardsInBubble(targetNotesContainer, shownCards)
                                taskBoardController.refreshTasksBoardOnly()
                            }
                        } else if (prefs.getSelectedSessionId() == currentSession.id) {
                            val err = result.exceptionOrNull()
                            val (title, detail) = buildAiErrorMessage(this@FloatingBubbleService, err, isWatchdogTimedOut.get())
                            renderAiErrorUi(targetAdviceTv, targetNotesContainer, title, detail, promptToSend, executeAiCall)
                            hasPendingAiErrorInShell = !isExpanded || isCollapsing
                        }
                    } catch (e: CancellationException) {
                        stopTextShimmer(targetAdviceTv)
                        if (isUserCancelledStream.get()) {
                            if (prefs.getSelectedSessionId() == activeRequestSessionId) {
                                val stoppedText = if (hasReceivedFirstToken.get()) {
                                    val partial = targetAdviceTv.text?.toString()
                                        ?.removeSuffix("▌")
                                        ?.trim()
                                        ?.takeIf { it.isNotBlank() && it != "..." }
                                    if (partial == null) {
                                        if (isEn) "⏹ Stopped." else "⏹ Đã dừng."
                                    } else {
                                        "$partial\n\n${if (isEn) "⏹ Stopped" else "⏹ Đã dừng"}"
                                    }
                                } else {
                                    if (isEn) "⏹ Stopped." else "⏹ Đã dừng."
                                }
                                targetAdviceTv.setOnClickListener(null)
                                targetAdviceTv.text = stoppedText
                                targetAdviceTv.setTextColor(theme.textPrimary)
                                targetAdviceTv.isClickable = true
                                activeChatAnswer = stoppedText
                                hasPendingAiErrorInShell = false
                            }
                        } else if (!isWatchdogTimedOut.get()) {
                            throw e
                        } else if (prefs.getSelectedSessionId() == activeRequestSessionId) {
                            val (title, detail) = buildAiErrorMessage(this@FloatingBubbleService, e, true)
                            renderAiErrorUi(targetAdviceTv, targetNotesContainer, title, detail, promptToSend, executeAiCall)
                            hasPendingAiErrorInShell = !isExpanded || isCollapsing
                        }
                    } catch (t: Throwable) {
                        stopTextShimmer(targetAdviceTv)
                        if (prefs.getSelectedSessionId() == activeRequestSessionId) {
                            val (title, detail) = buildAiErrorMessage(this@FloatingBubbleService, t, isWatchdogTimedOut.get())
                            renderAiErrorUi(targetAdviceTv, targetNotesContainer, title, detail, promptToSend, executeAiCall)
                            hasPendingAiErrorInShell = !isExpanded || isCollapsing
                        }
                    } finally {
                        isStreamActive.set(false)
                        streamThrottleJobRef.getAndSet(null)?.cancel()
                        stopTextShimmer(targetAdviceTv)
                        activeWatchdogJob?.cancel()
                        activeWatchdogJob = null
                        isCallingAi = false
                        queryEt.isEnabled = true
                        queryEt.hint = if (isEn) "Ask AI or command..." else "Nhập lệnh hoặc câu hỏi..."
                        sendBtnRef?.isClickable = true
                        currentSendBtnState = null
                        updateSendBtnState(queryEt.text?.isNotBlank() == true)
                        updateThinkingChipsVisibility?.invoke(false)
                        activeStreamingJob = null
                        if (pendingThemeShellRebuild && !isRecordingVoice) {
                            pendingThemeShellRebuild = false
                            rebuildCardShellForThemeChange()
                        }
                    }
                }
            }
        }

        var downRawX = 0f
        var downRawY = 0f
        var isHoldTriggered = false
        var isSlideCancelled = false
        var hasCrossedThreshold = false
        var isSlopExceeded = false
        var initialRecordedText = ""
        val cancelThresholdPx = dpToPx(50).toFloat()
        val touchSlopPx = dpToPx(8).toFloat()

        fun cleanupVoiceSession(revertText: Boolean, destroyRecognizer: Boolean = false) {
            activeHoldRunnable?.let { bubbleLifecycleHandler.removeCallbacks(it) }
            activeHoldRunnable = null
            try {
                if (revertText) {
                    activeSpeechRecognizer?.cancel()
                    activeSpeechRecognizer?.destroy()
                    activeSpeechRecognizer = null
                } else if (destroyRecognizer) {
                    activeSpeechRecognizer?.destroy()
                    activeSpeechRecognizer = null
                } else {
                    activeSpeechRecognizer?.stopListening()
                }
            } catch (_: Exception) {}
            if (revertText || destroyRecognizer) {
                activeSpeechRecognizer = null
            }
            isRecordingVoice = false

            if (revertText) {
                queryEt.setText(initialRecordedText)
                queryEt.setSelection(initialRecordedText.length)
            }

            soundVisualizerView.stopVisualizer()
            voiceVisualizerBubble.animate().cancel()
            voiceVisualizerBubble.animate()
                .alpha(0f)
                .scaleX(0.92f)
                .scaleY(0.92f)
                .setDuration(120L)
                .setListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        voiceVisualizerBubble.visibility = View.GONE
                        voiceVisualizerBubble.scaleX = 1f
                        voiceVisualizerBubble.scaleY = 1f
                    }
                })
                .start()

            sendBtn.setPadding(0, 0, 0, 0)
            sendBtn.setCompoundDrawables(null, null, null, null)
            sendBtn.parent?.requestDisallowInterceptTouchEvent(false)
            sendBtn.animate().scaleX(1.0f).scaleY(1.0f).setDuration(100L).start()
            currentSendBtnState = null
            updateSendBtnState(!queryEt.text.isNullOrBlank())

            isHoldTriggered = false
            isSlideCancelled = false
            hasCrossedThreshold = false
            isSlopExceeded = false
            if (pendingThemeShellRebuild && !isCallingAi) {
                pendingThemeShellRebuild = false
                rebuildCardShellForThemeChange()
            }
        }

        cancelActiveVoiceSession = {
            cleanupVoiceSession(revertText = isRecordingVoice, destroyRecognizer = true)
        }

        sendBtn.setOnTouchListener { v, event ->
            if (isCallingAi) {
                return@setOnTouchListener when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        v.animate().scaleX(0.92f).scaleY(0.92f).setDuration(80L).start()
                        true
                    }
                    MotionEvent.ACTION_UP -> {
                        v.animate().scaleX(1.0f).scaleY(1.0f).setDuration(80L).start()
                        v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        isUserCancelledStream.set(true)
                        activeWatchdogJob?.cancel()
                        activeWatchdogJob = null
                        activeStreamingJob?.cancel(CancellationException("USER_CANCELLED_STREAM"))
                        true
                    }
                    MotionEvent.ACTION_CANCEL -> {
                        v.animate().scaleX(1.0f).scaleY(1.0f).setDuration(80L).start()
                        true
                    }
                    else -> true
                }
            }

            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.parent?.requestDisallowInterceptTouchEvent(true)
                    downRawX = event.rawX
                    downRawY = event.rawY
                    isHoldTriggered = false
                    isSlideCancelled = false
                    hasCrossedThreshold = false
                    isSlopExceeded = false
                    initialRecordedText = queryEt.text.toString()

                    v.animate().scaleX(0.92f).scaleY(0.92f).setDuration(80L).start()

                    activeHoldRunnable?.let { bubbleLifecycleHandler.removeCallbacks(it) }
                    val r = Runnable {
                        if (isCallingAi) return@Runnable

                        val hasMic = ContextCompat.checkSelfPermission(
                            this@FloatingBubbleService,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED

                        if (!hasMic) {
                            isSlopExceeded = true
                            v.parent?.requestDisallowInterceptTouchEvent(false)
                            v.animate().scaleX(1.0f).scaleY(1.0f).setDuration(80L).start()
                            showFloatingConfirmationDialog(
                                title = if (isEn) "Microphone Permission Required" else "Cần quyền Micro",
                                message = if (isEn) "To recognize voice and auto-fill prompts, AItu requires Microphone permission. Please grant it in Settings." else "Để nhận diện giọng nói tiếng Việt và tự động điền câu lệnh, AItu cần quyền Microphone. Vui lòng cấp quyền trong Cài đặt.",
                                confirmText = if (isEn) "Open Settings" else "Mở Cài đặt",
                                confirmColor = theme.primary
                            ) {
                                try {
                                    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                        data = Uri.fromParts("package", packageName, null)
                                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                                    }
                                    startActivity(intent)
                                } catch (_: Exception) {}
                            }
                            return@Runnable
                        }

                        if (!SpeechRecognizer.isRecognitionAvailable(this@FloatingBubbleService)) {
                            isSlopExceeded = true
                            v.parent?.requestDisallowInterceptTouchEvent(false)
                            v.animate().scaleX(1.0f).scaleY(1.0f).setDuration(80L).start()
                            Toast.makeText(this@FloatingBubbleService, if (isEn) "Voice recognition not supported on device" else "Thiết bị chưa hỗ trợ nhận diện giọng nói", Toast.LENGTH_SHORT).show()
                            return@Runnable
                        }

                        isHoldTriggered = true
                        v.parent?.requestDisallowInterceptTouchEvent(true)

                        sendBtn.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)

                        sendBtn.text = ""
                        val micDrawable = ContextCompat.getDrawable(this@FloatingBubbleService, R.drawable.ic_mic)?.mutate()?.apply {
                            val size = dpToPx(18)
                            setBounds(0, 0, size, size)
                            setTint(theme.onPrimary)
                        }
                        val pad = (sendBtn.width - dpToPx(18)) / 2
                        val horizontalPadding = if (pad > 0) pad else dpToPx(19)
                        sendBtn.setPadding(horizontalPadding, 0, 0, 0)
                        sendBtn.setCompoundDrawables(micDrawable, null, null, null)
                        sendBtn.setTextColor(theme.onPrimary)
                        sendBtn.background = BubblePixelStyleHelper.createThemedBackground(
                            this@FloatingBubbleService, theme, theme.primary, theme.accent, cornerDp = 18, strokeDp = 1, subtle = false
                        )
                        sendBtn.animate().scaleX(1.08f).scaleY(1.08f).setDuration(120L).start()

                        voiceVisualizerBubble.animate().cancel()
                        voiceVisualizerBubble.visibility = View.VISIBLE
                        voiceVisualizerBubble.alpha = 0f
                        voiceVisualizerBubble.scaleX = 0.95f
                        voiceVisualizerBubble.scaleY = 0.95f
                        voiceVisualizerBubble.animate()
                            .alpha(1f)
                            .scaleX(1f)
                            .scaleY(1f)
                            .setDuration(120L)
                            .setListener(null)
                            .start()

                        soundVisualizerView.startVisualizer()
                        soundVisualizerView.setCancelProgress(0f)
                        cancelHintTv.text = if (isEn) "‹ Slide left to cancel" else "‹ Trượt sang trái để huỷ"
                        cancelHintTv.setTextColor(theme.textSecondary)

                        try {
                            activeSpeechRecognizer?.cancel()
                            activeSpeechRecognizer?.destroy()
                            activeSpeechRecognizer = null

                            val recognizer = SpeechRecognizer.createSpeechRecognizer(this@FloatingBubbleService)
                            activeSpeechRecognizer = recognizer

                            recognizer.setRecognitionListener(object : RecognitionListener {
                                override fun onReadyForSpeech(params: Bundle?) {}
                                override fun onBeginningOfSpeech() {}
                                override fun onRmsChanged(rmsdB: Float) {
                                    if (activeSpeechRecognizer !== recognizer) return
                                    soundVisualizerView.setRmsDb(rmsdB)
                                }
                                override fun onBufferReceived(buffer: ByteArray?) {}
                                override fun onEndOfSpeech() {}
                                override fun onError(error: Int) {
                                    if (activeSpeechRecognizer !== recognizer) return
                                    val message = when (error) {
                                        SpeechRecognizer.ERROR_NETWORK,
                                        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> if (isEn) "Network connection error during voice recognition" else "Lỗi kết nối mạng khi nhận diện giọng nói"
                                        SpeechRecognizer.ERROR_AUDIO -> if (isEn) "Microphone audio recording error" else "Lỗi ghi âm từ microphone"
                                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> if (isEn) "Insufficient microphone permission" else "Chưa đủ quyền truy cập microphone"
                                        else -> null
                                    }
                                    if (message != null) {
                                        Toast.makeText(this@FloatingBubbleService, message, Toast.LENGTH_SHORT).show()
                                    }
                                    cleanupVoiceSession(revertText = false, destroyRecognizer = true)
                                }
                                override fun onResults(results: Bundle?) {
                                    if (activeSpeechRecognizer !== recognizer) return
                                    if (!isSlideCancelled) {
                                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                                        val text = matches?.firstOrNull()?.trim()
                                        if (!text.isNullOrEmpty()) {
                                            val combined = FloatingBubbleVoiceHelper.combineTranscribedText(initialRecordedText, text)
                                            queryEt.setText(combined)
                                            queryEt.setSelection(combined.length)
                                        }
                                    }
                                    try {
                                        activeSpeechRecognizer?.destroy()
                                    } catch (_: Exception) {}
                                    activeSpeechRecognizer = null
                                }
                                override fun onPartialResults(partialResults: Bundle?) {
                                    if (activeSpeechRecognizer !== recognizer) return
                                    if (!isSlideCancelled) {
                                        val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                                        val text = matches?.firstOrNull()?.trim()
                                        if (!text.isNullOrEmpty()) {
                                            val combined = FloatingBubbleVoiceHelper.combineTranscribedText(initialRecordedText, text)
                                            queryEt.setText(combined)
                                            queryEt.setSelection(combined.length)
                                        }
                                    }
                                }
                                override fun onEvent(eventType: Int, params: Bundle?) {}
                            })

                            val speechIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                val langTag = if (isEn) "en-US" else "vi-VN"
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE, langTag)
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, langTag)
                                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
                            }
                            recognizer.startListening(speechIntent)
                            isRecordingVoice = true
                        } catch (e: Exception) {
                            Log.e("FloatingBubble", "Lỗi SpeechRecognizer: ${e.message}")
                            cleanupVoiceSession(revertText = false, destroyRecognizer = true)
                        }
                    }
                    activeHoldRunnable = r
                    bubbleLifecycleHandler.postDelayed(r, FloatingBubbleVoiceHelper.HOLD_THRESHOLD_MS)
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    if (!isHoldTriggered) {
                        val dx = Math.abs(event.rawX - downRawX)
                        val dy = Math.abs(event.rawY - downRawY)
                        if (dx > touchSlopPx || dy > touchSlopPx) {
                            isSlopExceeded = true
                            v.parent?.requestDisallowInterceptTouchEvent(false)
                            v.animate().scaleX(1.0f).scaleY(1.0f).setDuration(80L).start()
                            activeHoldRunnable?.let { bubbleLifecycleHandler.removeCallbacks(it) }
                            activeHoldRunnable = null
                        }
                    } else if (isRecordingVoice) {
                        v.parent?.requestDisallowInterceptTouchEvent(true)
                        val dragProgress = FloatingBubbleVoiceHelper.calculateCancelProgress(
                            downRawX,
                            event.rawX,
                            cancelThresholdPx
                        )
                        val isExceeded = FloatingBubbleVoiceHelper.isCancelThresholdExceeded(
                            downRawX,
                            event.rawX,
                            cancelThresholdPx
                        )

                        soundVisualizerView.setCancelProgress(dragProgress)

                        if (FloatingBubbleVoiceHelper.didCrossCancelThreshold(hasCrossedThreshold, isExceeded)) {
                            hasCrossedThreshold = true
                            isSlideCancelled = true
                            sendBtn.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            voiceVisualizerBubble.animate().scaleX(1.08f).scaleY(1.08f).setDuration(120L).start()
                            cancelHintTv.text = if (isEn) "✕ Release to cancel" else "✕ Thả để hủy"
                            cancelHintTv.setTextColor(theme.rose)
                        } else if (FloatingBubbleVoiceHelper.didRevertFromCancel(hasCrossedThreshold, isExceeded)) {
                            hasCrossedThreshold = false
                            isSlideCancelled = false
                            voiceVisualizerBubble.animate().scaleX(1.0f).scaleY(1.0f).setDuration(120L).start()
                            cancelHintTv.text = if (isEn) "‹ Slide left to cancel" else "‹ Trượt sang trái để huỷ"
                            cancelHintTv.setTextColor(theme.textSecondary)
                        }
                    }
                    true
                }

                MotionEvent.ACTION_UP -> {
                    v.parent?.requestDisallowInterceptTouchEvent(false)
                    activeHoldRunnable?.let { bubbleLifecycleHandler.removeCallbacks(it) }
                    activeHoldRunnable = null

                    val action = FloatingBubbleVoiceHelper.resolveTouchAction(
                        isHoldTriggered = isHoldTriggered,
                        isSlideCancelled = isSlideCancelled,
                        isSlopExceeded = isSlopExceeded
                    )

                    when (action) {
                        FloatingBubbleVoiceHelper.TouchAction.TAP -> {
                            v.animate().scaleX(1.0f).scaleY(1.0f).setDuration(80L).start()
                            if (!isCallingAi) {
                                val q = queryEt.text.toString().trim()
                                if (isDeferModeInBubble) {
                                    if (q.isBlank()) {
                                        Toast.makeText(
                                            this@FloatingBubbleService,
                                            if (isEn) "Type or hold Send to speak a note to queue." else "Hãy nhập hoặc giữ nút Gửi để nói lời nhắc đợi ca.",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                        return@setOnTouchListener true
                                    }
                                    val targetSession = prefs.getSelectedSession()
                                    prefs.enqueueSessionPrompt(targetSession.id, q)
                                    queryEt.setText("")
                                    refreshQueuedHint?.invoke()
                                    val sessionHours = if (!targetSession.isMain && targetSession.scheduledHours.isNotEmpty()) {
                                        targetSession.scheduledHours
                                    } else {
                                        prefs.getScheduledHours()
                                    }
                                    val nextLabel = com.csorca.orcaaitu.worker.WorkScheduler.findNextScheduledTimeLabel(sessionHours)
                                    val msg = if (nextLabel != null) {
                                        if (isEn) "⏳ Queued for $nextLabel (${targetSession.name})" else "⏳ Đã lưu đợi ca $nextLabel (${targetSession.name})"
                                    } else {
                                        if (isEn) "⏳ Queued for next shift (${targetSession.name})" else "⏳ Đã lưu đợi ca sau (${targetSession.name})"
                                    }
                                    Toast.makeText(this@FloatingBubbleService, msg, Toast.LENGTH_SHORT).show()
                                } else {
                                    executeAiCall(q)
                                }
                            }
                        }
                        FloatingBubbleVoiceHelper.TouchAction.IGNORE -> {
                            v.animate().scaleX(1.0f).scaleY(1.0f).setDuration(80L).start()
                        }
                        FloatingBubbleVoiceHelper.TouchAction.HOLD_RELEASE_CANCEL -> {
                            sendBtn.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            cleanupVoiceSession(revertText = true, destroyRecognizer = true)
                        }
                        FloatingBubbleVoiceHelper.TouchAction.HOLD_RELEASE_COMMIT -> {
                            cleanupVoiceSession(revertText = false, destroyRecognizer = false)
                        }
                        else -> {
                            cleanupVoiceSession(revertText = false, destroyRecognizer = false)
                        }
                    }
                    true
                }

                MotionEvent.ACTION_CANCEL -> {
                    v.parent?.requestDisallowInterceptTouchEvent(false)
                    activeHoldRunnable?.let { bubbleLifecycleHandler.removeCallbacks(it) }
                    activeHoldRunnable = null
                    if (isHoldTriggered) {
                        cleanupVoiceSession(revertText = true, destroyRecognizer = true)
                    } else {
                        v.animate().scaleX(1.0f).scaleY(1.0f).setDuration(80L).start()
                    }
                    true
                }

                else -> false
            }
        }

        inputRow.addView(sendBtn)
        inputCard.addView(inputRow)
        cardLayout.addView(inputCard)
        BubblePixelStyleHelper.applyBubbleTypography(cardLayout, this, theme.isPixelNature)

        return CardShellHolder(
            cardLayout = cardLayout,
            headerRow = headerRow,
            titleTv = titleTv,
            modelTv = modelTv,
            openAppBtn = openAppBtn,
            sessionsScroll = sessionsScroll,
            sessionsLayout = sessionsLayout,
            addSessionBtn = addSessionBtn,
            scrollView = scrollView,
            contentLayout = contentLayout,
            sec1Box = sec1Box,
            adviceTv = adviceTv,
            notesContainer = notesContainer,
            tasksBoardLayout = tasksBoardLayout,
            inputCard = inputCard,
            queryEt = queryEt,
            sendBtn = sendBtn,
            quickActionBar = quickActionScroll,
            thinkingChipRow = thinkingChipRow,
            voiceVisualizerBubble = voiceVisualizerBubble,
            soundVisualizerView = soundVisualizerView,
            refreshQueuedHint = refreshQueuedHint
        )
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun expandFloatingCard(
        root: FrameLayout,
        animate: Boolean = true,
        tapTimestampNs: Long = SystemClock.elapsedRealtimeNanos()
    ) {
        cleanupSkydiveAndWakeWord(dismissOverlay = true)
        val wasExpanded = isExpanded
        UserPreferences.getInstance(this).setHasUnreadSummary(false)
        bubbleLifecycleHandler.removeCallbacks(toState2Runnable)
        bubbleLifecycleHandler.removeCallbacks(toState3Runnable)
        bubbleLifecycleHandler.removeCallbacks(delayedShakeSyncRunnable)
        hideDismissTarget(immediate = true)
        hideSkydiveTarget(immediate = true)
        currentAnimator?.cancel()
        isCollapsing = false
        updateShakeDetectorState()
        taskBoardController.resetDismissedTasks()
        currentSendBtnState = null

        com.csorca.orcaaitu.receiver.AlarmRingtonePlayer.stop()

        val dm = resources.displayMetrics
        val screenWidth = dm.widthPixels
        val screenHeight = dm.heightPixels
        val bubbleSize = collapsedBubbleSizePx()

        val cardWidth = (screenWidth * 0.94f).toInt().coerceAtMost(dpToPx(500))
        val cardHeight = expandedCardHeightPx(screenHeight)

        activeBubbleView?.let { bubble ->
            val bubbleLp = FrameLayout.LayoutParams(bubbleSize, bubbleSize).apply {
                gravity = Gravity.TOP or Gravity.START
                leftMargin = lastCollapsedX
                topMargin = lastCollapsedY
            }
            bubble.layoutParams = bubbleLp
            bubble.animate()
                .alpha(0f)
                .setDuration(70)
                .withEndAction {
                    root.removeView(bubble)
                }
                .start()
        }

        val p = windowParams
        if (p != null) {
            if (!wasExpanded) {
                lastCollapsedX = p.x
                lastCollapsedY = p.y
            }
            p.gravity = Gravity.CENTER
            p.width = WindowManager.LayoutParams.MATCH_PARENT
            p.height = WindowManager.LayoutParams.MATCH_PARENT
            p.x = 0
            p.y = 0
            @Suppress("DEPRECATION")
            p.flags = (p.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()) and
                      WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS.inv() and
                      WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv() or
                      WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                      WindowManager.LayoutParams.FLAG_LAYOUT_INSET_DECOR
            if (!wasExpanded) {
                @Suppress("DEPRECATION")
                p.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN
                try {
                    if (bubbleRootView?.isAttachedToWindow == true) {
                        windowManager.updateViewLayout(bubbleRootView, p)
                    }
                } catch (_: Exception) {}
            }
        }
        isExpanded = true
        updateShakeDetectorState()

        root.setBackgroundColor(Color.TRANSPARENT)
        root.isClickable = false
        root.isFocusable = false
        root.alpha = 1.0f

        val shell = prewarmedCardShell ?: buildCardShell(cardWidth, cardHeight).also { prewarmedCardShell = it }
        val cardLayout = shell.cardLayout
        if (!wasExpanded) {
            shell.quickActionBar.visibility = View.GONE
            shell.quickActionBar.alpha = 0f

            val shouldShowChips = FloatingBubbleVoiceHelper.shouldShowThinkingChips(
                hasFocus = shell.queryEt.hasFocus(),
                text = shell.queryEt.text
            ) || isDeferModeInBubble
            shell.thinkingChipRow?.visibility = if (shouldShowChips) View.VISIBLE else View.GONE
            shell.thinkingChipRow?.alpha = if (shouldShowChips) 1f else 0f
            shell.voiceVisualizerBubble?.visibility = View.GONE
            shell.voiceVisualizerBubble?.alpha = 0f
            shell.soundVisualizerView?.stopVisualizer()
            shell.refreshQueuedHint?.invoke()
        }

        currentCardLayoutRef = cardLayout
        taskBoardController.attachBoard(shell.tasksBoardLayout, cardLayout)

        val cardRect = Rect()
        var outsideDownStarted = false
        var outsideDownTime = 0L
        var isOutsideHoldAborted = false

        fun cleanupOutsideTouch() {
            activeOutsideHoldRunnable?.let { bubbleLifecycleHandler.removeCallbacks(it) }
            activeOutsideHoldRunnable = null
            outsideDownStarted = false
            isOutsideHoldAborted = false
            outsideDownTime = 0L
        }

        root.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    cardLayout.getGlobalVisibleRect(cardRect)
                    val isOutside = !cardRect.contains(event.rawX.toInt(), event.rawY.toInt())
                    if (isOutside) {
                        outsideDownStarted = true
                        outsideDownTime = System.currentTimeMillis()
                        isOutsideHoldAborted = false

                        activeOutsideHoldRunnable?.let { bubbleLifecycleHandler.removeCallbacks(it) }
                        val r = Runnable {
                            if (outsideDownStarted) {
                                isOutsideHoldAborted = true
                                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            }
                        }
                        activeOutsideHoldRunnable = r
                        bubbleLifecycleHandler.postDelayed(r, FloatingBubbleVoiceHelper.OUTSIDE_HOLD_ABORT_THRESHOLD_MS)
                        return@setOnTouchListener true
                    }
                    cleanupOutsideTouch()
                    false
                }

                MotionEvent.ACTION_MOVE -> {
                    if (outsideDownStarted) {
                        cardLayout.getGlobalVisibleRect(cardRect)
                        val isInsideCard = cardRect.contains(event.rawX.toInt(), event.rawY.toInt())
                        if (isInsideCard) {
                            isOutsideHoldAborted = true
                            activeOutsideHoldRunnable?.let { bubbleLifecycleHandler.removeCallbacks(it) }
                            activeOutsideHoldRunnable = null
                        }
                        return@setOnTouchListener true
                    }
                    false
                }

                MotionEvent.ACTION_UP -> {
                    if (outsideDownStarted) {
                        val duration = System.currentTimeMillis() - outsideDownTime
                        cardLayout.getGlobalVisibleRect(cardRect)
                        val isReleaseOutside = !cardRect.contains(event.rawX.toInt(), event.rawY.toInt())
                        val shouldCollapse = FloatingBubbleVoiceHelper.shouldCollapseOnOutsideRelease(
                            downStartedOutside = true,
                            isReleaseOutside = isReleaseOutside,
                            pressDurationMs = duration,
                            isHoldAborted = isOutsideHoldAborted
                        )
                        cleanupOutsideTouch()
                        if (shouldCollapse) {
                            collapseExpandedCard(root)
                        }
                        return@setOnTouchListener true
                    }
                    false
                }

                MotionEvent.ACTION_CANCEL -> {
                    cleanupOutsideTouch()
                    false
                }

                else -> false
            }
        }

        val needsAttach = cardLayout.parent !== root
        if (needsAttach) {
            (cardLayout.parent as? ViewGroup)?.removeView(cardLayout)
            resetCardLayoutToBaseBounds(shell, cardWidth, cardHeight)
            root.addView(cardLayout)
            cardLayout.bringToFront()
        }

        applyExpandedCardImeBounds()
        ViewCompat.requestApplyInsets(root)

        syncExpandedCardContent(root, shell, populateTasks = !animate)

        var hasLoggedTelemetry = false
        cardLayout.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                if (!hasLoggedTelemetry) {
                    hasLoggedTelemetry = true
                    cardLayout.viewTreeObserver.removeOnPreDrawListener(this)
                    val renderTimestampNs = SystemClock.elapsedRealtimeNanos()
                    val latencyMs = (renderTimestampNs - tapTimestampNs) / 1_000_000.0
                    Log.i(TAG, "⚡ [Telemetry] Bubble Tap-to-Render Latency: ${"%.2f".format(Locale.US, latencyMs)}ms (Frame 0 ready)")
                }
                return true
            }
        })

        if (animate) {
            cardLayout.alpha = 1.0f
            cardLayout.setLayerType(View.LAYER_TYPE_HARDWARE, null)

            val deltaX = (lastCollapsedX + bubbleSize / 2f) - (screenWidth / 2f)
            val deltaY = (lastCollapsedY + bubbleSize / 2f) - (screenHeight / 2f)
            cardLayout.translationX = deltaX
            cardLayout.translationY = deltaY
            cardLayout.scaleX = 0.12f
            cardLayout.scaleY = 0.12f

            cardLayout.animate()
                .translationX(0f)
                .translationY(0f)
                .scaleX(1.0f)
                .scaleY(1.0f)
                .setDuration(180)
                .setInterpolator(PathInterpolator(0.05f, 0.7f, 0.1f, 1.0f))
                .withEndAction {
                    cardLayout.setLayerType(View.LAYER_TYPE_NONE, null)
                    taskBoardController.populateTaskBoard(shell.tasksBoardLayout, cardLayout, hasAdvice = shell.sec1Box.visibility == View.VISIBLE)
                }
                .start()
        } else {
            cardLayout.alpha = 1.0f
            cardLayout.translationX = 0f
            cardLayout.translationY = 0f
            cardLayout.scaleX = 1.0f
            cardLayout.scaleY = 1.0f
        }
    }

    private fun showFloatingConfirmationDialog(
        title: String,
        message: String,
        confirmText: String,
        confirmColor: Int = resolveBubbleThemeColors(this).primary,
        onConfirm: () -> Unit
    ) {
        dialogRenderer.showFloatingConfirmationDialog(
            title = title,
            message = message,
            confirmText = confirmText,
            confirmColor = confirmColor,
            onConfirm = onConfirm
        )
    }

    private fun getStatusBarFallbackPx(): Int {
        val resId = resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (resId > 0) resources.getDimensionPixelSize(resId) else dpToPx(24)
    }

    private fun resetCardLayoutToBaseBounds(
        shell: CardShellHolder,
        baseWidth: Int? = null,
        baseHeight: Int? = null
    ) {
        val dm = resources.displayMetrics
        val w = baseWidth ?: (dm.widthPixels * 0.94f).toInt().coerceAtMost(dpToPx(500))
        val h = baseHeight ?: expandedCardHeightPx(dm.heightPixels)
        shell.sessionsScroll.visibility = View.VISIBLE
        val lp = (shell.cardLayout.layoutParams as? FrameLayout.LayoutParams) ?: FrameLayout.LayoutParams(w, h)
        if (lp.width != w || lp.height != h || lp.gravity != Gravity.CENTER || lp.topMargin != 0 || lp.bottomMargin != 0) {
            lp.width = w
            lp.height = h
            lp.gravity = Gravity.CENTER
            lp.topMargin = 0
            lp.bottomMargin = 0
            shell.cardLayout.layoutParams = lp
        }
    }

    private fun applyExpandedCardImeBounds() {
        if (!isExpanded || isCollapsing) return
        val root = bubbleRootView ?: return
        val shell = prewarmedCardShell ?: return
        val card = shell.cardLayout
        if (card.parent !== root || !root.isAttachedToWindow) return

        val dm = resources.displayMetrics
        val rootWidth = root.width.takeIf { it > 0 } ?: dm.widthPixels
        val rootHeight = root.height.takeIf { it > 0 } ?: dm.heightPixels
        val baseCardWidth = (dm.widthPixels * 0.94f).toInt().coerceAtMost(dpToPx(500))
        val baseCardHeight = expandedCardHeightPx(dm.heightPixels)

        val insets = lastWindowInsets ?: ViewCompat.getRootWindowInsets(root)
        val sysTop = insets?.getInsets(WindowInsetsCompat.Type.statusBars() or WindowInsetsCompat.Type.displayCutout())?.top ?: 0
        val sysNavBottom = insets?.getInsets(WindowInsetsCompat.Type.navigationBars())?.bottom ?: 0
        val imeBottom = insets?.getInsets(WindowInsetsCompat.Type.ime())?.bottom ?: 0
        val imeVisible = insets?.isVisible(WindowInsetsCompat.Type.ime()) == true

        root.getLocationOnScreen(rootLocationOnScreen)
        val rootTopOnScreen = rootLocationOnScreen[1]
        root.getWindowVisibleDisplayFrame(visibleFrameRect)
        val hasValidVisFrame = root.height > 0 && visibleFrameRect.bottom > visibleFrameRect.top
        val visTopInRoot = if (hasValidVisFrame) (visibleFrameRect.top - rootTopOnScreen).coerceAtLeast(0) else 0
        val visBottomInsetInRoot = if (hasValidVisFrame) {
            ((rootTopOnScreen + rootHeight) - visibleFrameRect.bottom).coerceAtLeast(0)
        } else 0

        val spec = FloatingBubbleImeLayoutHelper.calculateCardLayout(
            rootWidth = rootWidth,
            rootHeight = rootHeight,
            rootTopOnScreen = rootTopOnScreen,
            baseCardWidth = baseCardWidth,
            baseCardHeight = baseCardHeight,
            sysTopInset = sysTop,
            sysNavBottomInset = sysNavBottom,
            insetsImeBottom = imeBottom,
            insetsImeVisible = imeVisible,
            visibleFrameTopInRoot = visTopInRoot,
            visibleFrameBottomInsetInRoot = visBottomInsetInRoot,
            hasVisibleFrame = hasValidVisFrame,
            statusBarFallbackPx = getStatusBarFallbackPx(),
            edgeMarginPx = dpToPx(8),
            minImeFallbackJumpPx = dpToPx(64),
            compactHideSessionsThresholdPx = dpToPx(240),
            minCardHeightPx = dpToPx(120)
        )

        val targetSessionsVis = if (spec.hideSessionStripForCompactIme) View.GONE else View.VISIBLE
        if (shell.sessionsScroll.visibility != targetSessionsVis) {
            shell.sessionsScroll.visibility = targetSessionsVis
        }

        val targetGravity = when (spec.placement) {
            FloatingBubbleImeLayoutHelper.VerticalPlacement.CENTER -> Gravity.CENTER
            FloatingBubbleImeLayoutHelper.VerticalPlacement.ABOVE_IME -> Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        }
        val lp = (card.layoutParams as? FrameLayout.LayoutParams) ?: FrameLayout.LayoutParams(spec.width, spec.height)
        if (lp.width != spec.width ||
            lp.height != spec.height ||
            lp.gravity != targetGravity ||
            lp.topMargin != spec.topMargin ||
            lp.bottomMargin != spec.bottomMargin
        ) {
            lp.width = spec.width
            lp.height = spec.height
            lp.gravity = targetGravity
            lp.topMargin = spec.topMargin
            lp.bottomMargin = spec.bottomMargin
            card.layoutParams = lp
        }
    }

    private fun syncExpandedCardContent(
        root: FrameLayout,
        shell: CardShellHolder,
        populateTasks: Boolean = true
    ) {
        val isEn = UserPreferences.getInstance(this).getAppLanguage() == com.csorca.orcaaitu.ui.locale.AppLanguage.ENGLISH
        renderSessionChips(shell.sessionsLayout, shell.addSessionBtn, root)
        shell.modelTv.text = formatCompactModelLabel(latestModelInfo, isEn)

        val theme = resolveBubbleThemeColors(this)
        ensureSendBtnDrawables(theme)
        if (isCallingAi) {
            shell.sec1Box.visibility = View.VISIBLE
            shell.queryEt.isEnabled = false
            shell.queryEt.hint = if (isEn) "AI is thinking..." else "AI đang xử lý..."
            applySendBtnAppearance(shell.sendBtn, SendBtnState.CALLING_AI, theme, isEn)
            val curAdvice = shell.adviceTv.text?.toString().orEmpty()
            if (curAdvice.startsWith("⏳") || curAdvice.startsWith("🤖") || curAdvice.startsWith("🔍") || curAdvice.startsWith("🧠") || curAdvice.startsWith("⚡")) {
                startTextShimmer(shell.adviceTv)
            }
            if (populateTasks) {
                taskBoardController.populateTaskBoard(shell.tasksBoardLayout, shell.cardLayout, hasAdvice = true)
            }
        } else {
            UserPreferences.getInstance(this).setHasUnreadSummary(false)
            shell.queryEt.isEnabled = true
            shell.queryEt.hint = when {
                isDeferModeInBubble && isEn -> "Queue note for next shift..."
                isDeferModeInBubble -> "Nhập lời nhắc gửi đợi ca..."
                isEn -> "Ask AI or command..."
                else -> "Nhập lệnh hoặc câu hỏi..."
            }
            val hasText = shell.queryEt.text?.isNotBlank() == true
            val targetBtnState = when {
                isDeferModeInBubble && hasText -> SendBtnState.DEFER_HAS_TEXT
                isDeferModeInBubble -> SendBtnState.DEFER_EMPTY
                hasText -> SendBtnState.HAS_TEXT
                else -> SendBtnState.EMPTY
            }
            applySendBtnAppearance(shell.sendBtn, targetBtnState, theme, isEn)

            if (hasPendingAiErrorInShell) {
                hasPendingAiErrorInShell = false
                shell.sec1Box.visibility = View.VISIBLE
            } else {
                shell.notesContainer.removeAllViews()
                shell.adviceTv.setOnClickListener(null)
                shell.adviceTv.setTextColor(theme.textPrimary)
                val cachedChatAnswer = activeChatAnswer
                if (!cachedChatAnswer.isNullOrBlank()) {
                    shell.adviceTv.text = cachedChatAnswer
                    shell.adviceTv.isClickable = true
                    shell.sec1Box.visibility = View.VISIBLE
                } else {
                    val parsed = cachedParsedSummary ?: SummaryParser.parse(latestSummaryText).also { cachedParsedSummary = it }
                    val cleanAdvice = SummaryParser.cleanAdviceText(parsed.conciseAdvice)
                    val adviceText = if (cleanAdvice.isNotBlank()) cleanAdvice else parsed.conciseAdvice.ifBlank { latestSummaryText }
                    shell.adviceTv.text = adviceText
                    shell.adviceTv.isClickable = true
                    shell.sec1Box.visibility = if (adviceText.isNotBlank()) View.VISIBLE else View.GONE
                }
            }
            if (populateTasks) {
                taskBoardController.populateTaskBoard(shell.tasksBoardLayout, shell.cardLayout, hasAdvice = shell.sec1Box.visibility == View.VISIBLE)
            }
        }
    }

    private fun updateBubbleContent() {
        val root = bubbleRootView as? FrameLayout ?: return
        if (isExpanded) {
            val shell = prewarmedCardShell
            if (shell != null && shell.cardLayout.parent === root) {
                syncExpandedCardContent(root, shell)
            } else {
                expandFloatingCard(root, animate = false)
            }
        } else {
            renderCollapsedBubble(root)
            transitionToBubbleState(currentBubbleState, animate = false)
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        skydiveOverlay.onConfigurationChanged()
        (prewarmedCardShell?.cardLayout?.parent as? ViewGroup)?.removeView(prewarmedCardShell?.cardLayout)
        prewarmedCardShell = null
        hasPendingAiErrorInShell = false
        val dm = resources.displayMetrics
        val screenWidth = dm.widthPixels
        val screenHeight = dm.heightPixels
        val bubbleSize = collapsedBubbleSizePx()
        val minY = dpToPx(28)
        val maxY = (screenHeight - bubbleSize - dpToPx(32)).coerceAtLeast(minY)

        lastCollapsedY = lastCollapsedY.coerceIn(minY, maxY)
        val isLeft = isAttachedLeft
        val halfBubble = bubbleSize / 2
        lastCollapsedX = when (currentBubbleState) {
            BubbleState.STATE_1_ACTIVE -> if (isLeft) dpToPx(8) else (screenWidth - bubbleSize - dpToPx(8))
            BubbleState.STATE_2_DIMMED -> if (isLeft) -halfBubble else (screenWidth - halfBubble)
            BubbleState.STATE_3_HIDDEN -> if (isLeft) -bubbleSize else screenWidth
        }

        if (isExpanded) {
            (bubbleRootView as? FrameLayout)?.let { expandFloatingCard(it, animate = false) }
        } else {
            windowParams?.let { p ->
                p.x = lastCollapsedX
                p.y = lastCollapsedY
                try {
                    if (bubbleRootView?.isAttachedToWindow == true) {
                        windowManager.updateViewLayout(bubbleRootView, p)
                    }
                } catch (_: Exception) {}
            }
        }
    }

    override fun onDestroy() {
        isDestroyedService = true
        isOverlayAttached = false
        if (activeInstance?.get() === this) {
            activeInstance = null
        }
        super.onDestroy()
        activeStreamingJob?.cancel()
        activeStreamingJob = null
        activeWatchdogJob?.cancel()
        activeWatchdogJob = null
        sessionSwitchJob?.cancel()
        sessionSwitchJob = null
        activeSummaryParseJob?.cancel()
        activeSummaryParseJob = null
        stopTextShimmer(null)
        cleanupVoiceRecording()
        cleanupSkydiveAndWakeWord(dismissOverlay = true)
        skydiveAuraView = null
        cancelActiveVoiceSession = null
        try {
            com.csorca.orcaaitu.domain.voice.VoiceBriefingManager.getInstance(this).stop()
        } catch (_: Exception) {}
        serviceScope.cancel()
        bubbleLifecycleHandler.removeCallbacks(toState2Runnable)
        bubbleLifecycleHandler.removeCallbacks(toState3Runnable)
        bubbleLifecycleHandler.removeCallbacks(delayedShakeSyncRunnable)
        currentAnimator?.cancel()
        currentAnimator = null
        sessionSummaryCache.clear()
        wallpaperManager.release()
        dialogRenderer.dismissActiveDialogs()
        taskBoardController.clearSessionTransientState()
        hideDismissTarget(immediate = true)
        hideSkydiveTarget(immediate = true)

        screenReceiver?.let {
            try { unregisterReceiver(it) } catch (_: Exception) {}
        }
        screenReceiver = null

        sensorManager?.let { sm ->
            shakeDetector?.stop(sm)
        }
        shakeDetector = null
        sensorThread?.quitSafely()
        sensorThread = null

        cleanupEditorHandlesAndToolbar(prewarmedCardShell)
        prewarmedCardShell = null

        bubbleRootView?.let { root ->
            ViewCompat.setOnApplyWindowInsetsListener(root, null)
            rootGlobalLayoutListener?.let { listener ->
                if (root.viewTreeObserver.isAlive) {
                    root.viewTreeObserver.removeOnGlobalLayoutListener(listener)
                }
            }
            rootGlobalLayoutListener = null
            lastWindowInsets = null
            try {
                if (root.isAttachedToWindow) {
                    windowManager.removeView(root)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Lỗi khi gỡ bỏ bong bóng: ${e.message}")
            }
        }
        bubbleRootView = null

        dismissTargetView?.let {
            try {
                if (it.isAttachedToWindow) {
                    windowManager.removeView(it)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Lỗi khi gỡ bỏ dismissTargetView: ${e.message}")
            }
        }
        dismissTargetView = null
        dismissCircleView = null
        skydiveTargetView?.let {
            try {
                if (it.isAttachedToWindow) {
                    windowManager.removeView(it)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Lỗi khi gỡ bỏ skydiveTargetView: ${e.message}")
            }
        }
        skydiveTargetView = null
        skydiveCircleView = null
        skydiveLabelView = null
        activeBubbleView = null
        unreadDotView = null
        pixelMeadowOrbBitmap?.let { if (!it.isRecycled) it.recycle() }
        pixelMeadowOrbBitmap = null
        pixelPoppyBadgeBitmap?.let { if (!it.isRecycled) it.recycle() }
        pixelPoppyBadgeBitmap = null
        pixelHaloLogoBitmap?.let { if (!it.isRecycled) it.recycle() }
        pixelHaloLogoBitmap = null
        pixelHaloLogoSizePx = 0
    }

    private fun dpToPx(dp: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            dp.toFloat(),
            resources.displayMetrics
        ).toInt()
    }

    private fun dpToPxFloat(dp: Float): Float {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            dp,
            resources.displayMetrics
        )
    }

    private fun pasteFromClipboard(target: EditText): Boolean {
        return try {
            target.requestFocus()
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            val clipData = clipboard?.primaryClip
            val clipText = if (clipData != null && clipData.itemCount > 0) {
                clipData.getItemAt(0)?.coerceToText(this)?.toString()
            } else {
                null
            }
            if (!clipText.isNullOrEmpty()) {
                target.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                val editable = target.text ?: return false
                val rawStart = target.selectionStart.coerceAtLeast(0)
                val rawEnd = target.selectionEnd.coerceAtLeast(0)
                val start = minOf(rawStart, rawEnd).coerceAtMost(editable.length)
                val end = maxOf(rawStart, rawEnd).coerceAtMost(editable.length)
                editable.replace(start, end, clipText)
                val newCursor = (start + clipText.length).coerceAtMost(editable.length)
                target.setSelection(newCursor)
                val isEn = try { UserPreferences.getInstance(this).getAppLanguage() == com.csorca.orcaaitu.ui.locale.AppLanguage.ENGLISH } catch (_: Exception) { false }
                Toast.makeText(this, if (isEn) "✓ Pasted" else "✓ Đã dán", Toast.LENGTH_SHORT).show()
                true
            } else {
                val isEn = try { UserPreferences.getInstance(this).getAppLanguage() == com.csorca.orcaaitu.ui.locale.AppLanguage.ENGLISH } catch (_: Exception) { false }
                Toast.makeText(this, if (isEn) "Clipboard is empty" else "Bộ nhớ tạm đang trống", Toast.LENGTH_SHORT).show()
                true
            }
        } catch (e: Exception) {
            Log.e(TAG, "Lỗi dán từ clipboard: ${e.message}", e)
            true
        }
    }

    companion object {
        private const val TAG = "FloatingBubble"
        private const val MAX_CONSECUTIVE_SILENCE = 3
        private const val MAX_UTTERANCE_CEILING_MS = 45_000L
        @Volatile
        private var activeInstance: WeakReference<FloatingBubbleService>? = null
        @Volatile
        var isOverlayAttached: Boolean = false
            private set
        const val GLOBAL_REQUEST_TIMEOUT_MS = 120_000L
        const val SSE_WATCHDOG_TIMEOUT_MS = 28_000L
        const val THINKING_STALL_TIMEOUT_MS = 40_000L
        const val INITIAL_CONNECTION_TIMEOUT_MS = 95_000L
        const val TAG_UNREAD_RED_DOT = "tag_unread_red_dot"
        const val ACTION_WAKE_TO_STATE_1 = "com.csorca.orcaaitu.action.WAKE_TO_STATE_1"
        const val ACTION_RESTORE_BUBBLE = "com.csorca.orcaaitu.action.RESTORE_BUBBLE"
        const val EXTRA_WAKE_TO_STATE_1 = "extra_wake_to_state_1"
        const val EXTRA_SUMMARY_CONTENT = "extra_summary_content"
        const val EXTRA_MODEL_INFO = "extra_model_info"
        const val EXTRA_SESSION_ID = "extra_session_id"

        fun refreshShakeState() {
            val svc = activeInstance?.get() ?: return
            svc.bubbleLifecycleHandler.post {
                if (!svc.isDestroyedService) {
                    svc.updateShakeDetectorState()
                }
            }
        }

        fun onMicTrampolineResumed(expectedGen: Long, forCommand: Boolean) {
            val svc = activeInstance?.get() ?: return
            if (Looper.myLooper() == Looper.getMainLooper()) {
                svc.handleMicTrampolineResumed(expectedGen, forCommand)
            } else {
                svc.bubbleLifecycleHandler.post {
                    svc.handleMicTrampolineResumed(expectedGen, forCommand)
                }
            }
        }

        internal fun formatCompactModelLabel(rawModelInfo: String, isEn: Boolean): String {
            val trimmed = rawModelInfo.trim()
            if (trimmed.isNotBlank()) {
                val afterBullet = if ('•' in trimmed) {
                    trimmed.substringAfterLast('•').trim()
                } else {
                    trimmed
                }
                if (afterBullet.isNotBlank()) return afterBullet
                val beforeBullet = trimmed.substringBefore('•').trim()
                if (beforeBullet.isNotBlank()) return beforeBullet
            }
            return if (isEn) "Smart AI" else "Trợ lý AI"
        }

        fun isPhysicalNetworkOffline(context: Context?, t: Throwable?): Boolean {
            if (context != null) {
                try {
                    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                    if (cm != null) {
                        val activeNet = cm.activeNetwork
                        if (activeNet == null) return true
                        val caps = cm.getNetworkCapabilities(activeNet)
                        if (caps == null ||
                            !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) ||
                            !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                        ) {
                            return true
                        }
                    }
                } catch (_: Throwable) {}
            }
            var curr = t
            while (curr != null) {
                if (curr is java.net.UnknownHostException ||
                    curr.message?.contains("Unable to resolve host", ignoreCase = true) == true
                ) {
                    return true
                }
                curr = curr.cause
            }
            return false
        }

        fun buildAiErrorMessage(context: Context?, t: Throwable?, isWatchdogTimedOut: Boolean): Pair<String, String> {
            val isEn = if (context != null) {
                try {
                    UserPreferences.getInstance(context).getAppLanguage() == com.csorca.orcaaitu.ui.locale.AppLanguage.ENGLISH
                } catch (_: Exception) {
                    false
                }
            } else false

            if (isPhysicalNetworkOffline(context, t)) {
                return if (isEn) {
                    Pair("No network connection", "Device is offline. Tap to retry.")
                } else {
                    Pair("Mất kết nối mạng", "Thiết bị chưa có kết nối Internet. Chạm để thử lại.")
                }
            }

            var proxyCause: Throwable? = t
            var depth = 0
            while (proxyCause != null && proxyCause !is ProxyServiceException && depth < 10) {
                proxyCause = proxyCause.cause
                depth++
            }
            if (proxyCause is ProxyServiceException) {
                return when (proxyCause.errorCode) {
                    ProxyErrorCode.ACCESS_CODE_REQUIRED -> if (isEn) {
                        Pair("Access Code Required / Expired", "Access code is invalid or expired. Please enter a new code in Settings.")
                    } else {
                        Pair("Mã Key sẵn chưa hợp lệ", proxyCause.message ?: "Mã truy cập không đúng hoặc đã hết hiệu lực. Vui lòng cập nhật trong Cài đặt.")
                    }
                    ProxyErrorCode.SERVICE_LOCKED -> if (isEn) {
                        Pair("Managed Service Paused", proxyCause.serverMessage.ifBlank { "Trial service is currently paused. Try again later or add your own API key." })
                    } else {
                        Pair("Key sẵn đang tạm đóng", proxyCause.serverMessage.ifBlank { "Hệ thống dùng thử đang tạm đóng, vui lòng quay lại sau hoặc tự nhập Key riêng." })
                    }
                    ProxyErrorCode.DAILY_QUOTA_EXCEEDED -> if (isEn) {
                        val resetAt = proxyCause.quotaSnapshot?.resetAt?.ifBlank { null } ?: "00:00 (UTC+7)"
                        val limit = proxyCause.quotaSnapshot?.limit ?: 7
                        Pair("Daily Trial Quota Reached", "Used $limit/$limit turns today (resets at $resetAt). You can add your own API key in Settings.")
                    } else {
                        Pair("Hết lượt Key sẵn hôm nay", proxyCause.message ?: "Đã dùng hết lượt hôm nay (làm mới lúc 00:00 UTC+7). Bạn có thể tự nhập API Key riêng trong Cài đặt.")
                    }
                    ProxyErrorCode.UPSTREAM_ERROR -> if (isEn) {
                        Pair("Cloud AI Temporarily Busy", "Upstream AI is busy. Your turn was refunded automatically — tap to retry.")
                    } else {
                        Pair("Máy chủ AI tạm bận", "Đã tự động hoàn lượt, chạm để thử lại.")
                    }
                    else -> if (isEn) {
                        Pair("Proxy Error", proxyCause.serverMessage.ifBlank { "Could not reach Managed Key service (HTTP ${proxyCause.httpStatus})." })
                    } else {
                        Pair("Lỗi Key sẵn", proxyCause.message ?: "Không thể kết nối máy chủ Key sẵn.")
                    }
                }
            }

            if (RateLimitDetector.isRateLimit(t)) {
                return if (isEn) {
                    Pair("AI Quota Exceeded (HTTP 429)", "AI account or all fallback keys have hit the quota limit. Please add a new Key in Settings.")
                } else {
                    Pair("Hết hạn mức AI (HTTP 429)", "Tài khoản AI hoặc toàn bộ Key dự phòng đã chạm hạn mức. Vui lòng thêm Key mới trong Cài đặt.")
                }
            }

            val msg = t?.message.orEmpty()

            if (msg.contains("GLOBAL_REQUEST_TIMEOUT", ignoreCase = true)) {
                return if (isEn) {
                    Pair("Request timed out (>120s)", "AI session exceeded 120 seconds. Tap to retry.")
                } else {
                    Pair("Tổng thời gian chờ quá lâu (>120s)", "Toàn bộ phiên kết nối AI vượt quá 120 giây. Chạm để thử lại.")
                }
            }

            if (msg.contains("danh sách dự phòng đều thất bại", ignoreCase = true) ||
                msg.contains("đều phản hồi quá lâu", ignoreCase = true)
            ) {
                return if (isEn) {
                    Pair("All API Keys Failed", "All keys in the fallback pool failed or timed out. Please check your keys in Settings.")
                } else {
                    Pair("Toàn bộ API Key đều lỗi", "Tất cả các Key trong danh sách dự phòng đều thất bại hoặc phản hồi quá lâu. Vui lòng kiểm tra lại Key trong Cài đặt.")
                }
            }

            if (msg.contains("SSE_STREAM_WATCHDOG_TIMEOUT", ignoreCase = true)) {
                return if (isEn) {
                    Pair("AI Stream Interrupted", "AI response stream was stalled for too long. Tap to retry.")
                } else {
                    Pair("Gián đoạn dữ liệu AI", "Dòng phản hồi AI bị ngắt quãng quá lâu. Chạm để thử lại.")
                }
            }

            if (isWatchdogTimedOut || msg.contains("INITIAL_CONNECTION_TIMEOUT", ignoreCase = true)) {
                return if (isEn) {
                    Pair("Server response timeout (>90s)", "No response from AI after 90 seconds. Tap to retry.")
                } else {
                    Pair("Máy chủ phản hồi quá lâu (>90s)", "Không nhận được phản hồi từ AI sau 90 giây. Chạm để thử lại.")
                }
            }

            if (msg.contains("phản hồi quá lâu", ignoreCase = true)) {
                return if (isEn) {
                    Pair("Server slow response", "$msg. Tap to retry.")
                } else {
                    Pair("Máy chủ phản hồi quá lâu", "$msg. Chạm để thử lại.")
                }
            }

            if (msg.contains("401") || msg.contains("403") || msg.contains("Unauthorized", ignoreCase = true) || msg.contains("Forbidden", ignoreCase = true)) {
                return if (isEn) {
                    Pair("Invalid API Key (401/403)", "API Key was rejected or expired. Please check your key in Settings.")
                } else {
                    Pair("API Key không hợp lệ (401/403)", "Khóa API bị từ chối hoặc hết hạn. Vui lòng kiểm tra lại Key trong Cài đặt.")
                }
            }

            if (msg.contains("500") || msg.contains("502") || msg.contains("503") || msg.contains("504") || msg.contains("Bad Gateway", ignoreCase = true) || msg.contains("Service Unavailable", ignoreCase = true)) {
                return if (isEn) {
                    Pair("AI Server Overload (50x)", "AI provider is busy or under maintenance. Tap to retry.")
                } else {
                    Pair("Máy chủ AI quá tải (50x)", "Nhà cung cấp AI đang bận hoặc bảo trì. Chạm để thử lại.")
                }
            }

            val cleanErr = msg.ifBlank { if (isEn) "Unknown error calling AI" else "Lỗi không xác định khi gọi AI" }
            return if (isEn) {
                Pair("AI Request Error", "$cleanErr. Tap to retry.")
            } else {
                Pair("Lỗi gọi AI", "$cleanErr. Chạm để thử lại.")
            }
        }

        fun isNetworkException(t: Throwable?): Boolean {
            if (t == null) return false
            var curr: Throwable? = t
            while (curr != null) {
                if (curr is java.net.UnknownHostException ||
                    curr is java.net.SocketTimeoutException ||
                    curr is java.net.ConnectException ||
                    curr is java.util.concurrent.TimeoutException ||
                    curr.message?.contains("timeout", ignoreCase = true) == true ||
                    curr.message?.contains("Unable to resolve host", ignoreCase = true) == true ||
                    curr.message?.contains("Failed to connect", ignoreCase = true) == true ||
                    curr.message?.contains("Software caused connection abort", ignoreCase = true) == true ||
                    curr.message?.contains("SSE_STREAM_WATCHDOG_TIMEOUT", ignoreCase = true) == true ||
                    curr.message?.contains("INITIAL_CONNECTION_TIMEOUT", ignoreCase = true) == true
                ) {
                    return true
                }
                curr = curr.cause
            }
            return false
        }

        fun isOverlayPermissionGranted(context: Context): Boolean {
            return Settings.canDrawOverlays(context)
        }

        fun shouldWakeBubbleOnUnlockEvent(
            action: String?,
            hasUnreadSummary: Boolean,
            isKeyguardLocked: Boolean,
            isOverlayGranted: Boolean
        ): Boolean {
            if (!hasUnreadSummary || !isOverlayGranted) return false
            return when (action) {
                Intent.ACTION_USER_PRESENT -> true
                Intent.ACTION_SCREEN_ON -> !isKeyguardLocked
                else -> false
            }
        }

        fun getOverlayPermissionIntent(context: Context): Intent {
            return Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}")
            )
        }

        private fun startBubbleServiceSafely(context: Context, intent: Intent): Boolean {
            return try {
                ContextCompat.startForegroundService(context, intent)
                true
            } catch (e: Throwable) {
                try {
                    context.startService(intent)
                    true
                } catch (fallbackErr: Throwable) {
                    Log.w("FloatingBubbleService", "Không thể khởi động FloatingBubbleService: ${fallbackErr.message}")
                    false
                }
            }
        }

        fun restoreIfEnabled(context: Context): Boolean {
            if (!isOverlayPermissionGranted(context)) return false
            val prefs = UserPreferences.getInstance(context)
            if (!prefs.isFloatingBubbleEnabled()) return false
            val running = activeInstance?.get()
            if (running != null && !running.isDestroyedService && isOverlayAttached) {
                return true
            }
            val intent = Intent(context, FloatingBubbleService::class.java).apply {
                action = ACTION_RESTORE_BUBBLE
            }
            return startBubbleServiceSafely(context, intent)
        }

        fun wakeToState1(context: Context): Boolean {
            if (!isOverlayPermissionGranted(context)) return false
            UserPreferences.getInstance(context).setFloatingBubbleEnabled(true)
            val running = activeInstance?.get()
            if (running != null && !running.isDestroyedService) {
                Handler(Looper.getMainLooper()).post {
                    if (!running.isDestroyedService) {
                        running.applyStartCommandData(
                            summary = "",
                            model = "",
                            targetSessionId = null,
                            shouldWake = true
                        )
                    }
                }
                return true
            }
            val intent = Intent(context, FloatingBubbleService::class.java).apply {
                action = ACTION_WAKE_TO_STATE_1
                putExtra(EXTRA_WAKE_TO_STATE_1, true)
            }
            return startBubbleServiceSafely(context, intent)
        }

        fun show(context: Context, summaryContent: String = "", modelInfo: String = "", sessionId: String = "", wakeToState1: Boolean = true): Boolean {
            if (!isOverlayPermissionGranted(context)) return false
            UserPreferences.getInstance(context).setFloatingBubbleEnabled(true)
            val running = activeInstance?.get()
            if (running != null && !running.isDestroyedService) {
                Handler(Looper.getMainLooper()).post {
                    if (!running.isDestroyedService) {
                        running.applyStartCommandData(
                            summary = summaryContent,
                            model = modelInfo,
                            targetSessionId = sessionId.takeIf { it.isNotBlank() },
                            shouldWake = wakeToState1
                        )
                    }
                }
                return true
            }
            val intent = Intent(context, FloatingBubbleService::class.java).apply {
                putExtra(EXTRA_SUMMARY_CONTENT, summaryContent)
                putExtra(EXTRA_MODEL_INFO, modelInfo)
                if (sessionId.isNotBlank()) {
                    putExtra(EXTRA_SESSION_ID, sessionId)
                }
                if (wakeToState1) {
                    action = ACTION_WAKE_TO_STATE_1
                    putExtra(EXTRA_WAKE_TO_STATE_1, true)
                }
            }
            return startBubbleServiceSafely(context, intent)
        }

        fun hide(context: Context) {
            UserPreferences.getInstance(context).setFloatingBubbleEnabled(false)
            val intent = Intent(context, FloatingBubbleService::class.java)
            context.stopService(intent)
        }
    }

    private class OrbSpecularHighlightDrawable(
        strokePx: Float,
        private val insetPx: Float
    ) : Drawable() {
        private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeWidth = strokePx
            color = 0xEBFFFFFF.toInt()
        }
        private val arcBounds = RectF()

        override fun onBoundsChange(bounds: Rect) {
            super.onBoundsChange(bounds)
            arcBounds.set(
                bounds.left + insetPx,
                bounds.top + insetPx,
                bounds.right - insetPx,
                bounds.bottom - insetPx
            )
        }

        override fun draw(canvas: Canvas) {
            if (arcBounds.width() <= 0f || arcBounds.height() <= 0f) return
            canvas.drawArc(arcBounds, 195f, 68f, false, arcPaint)
        }

        override fun setAlpha(alpha: Int) {
            arcPaint.alpha = (alpha * 235) / 255
            invalidateSelf()
        }

        override fun setColorFilter(colorFilter: ColorFilter?) {
            arcPaint.colorFilter = colorFilter
            invalidateSelf()
        }

        @Suppress("OVERRIDE_DEPRECATION")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }
}
