package com.csorca.orcaaitu.domain.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.csorca.orcaaitu.domain.filter.ParsedSummary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

class VoiceBriefingManager private constructor(context: Context) : TextToSpeech.OnInitListener {

    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = null
    @Volatile
    private var isInitialized = false
    private val pendingLock = Any()
    @Volatile
    private var pendingSpeech: Triple<Long, String, Boolean>? = null
    @Volatile
    private var activeUtteranceId: String? = null
    @Volatile
    private var activeCompletionCallback: (() -> Unit)? = null
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val audioFocusLock = Any()
    private val utteranceSeq = AtomicLong(0L)
    private var audioFocusRequest: AudioFocusRequest? = null

    private val _isSpeakingFlow = MutableStateFlow(false)
    val isSpeakingFlow: StateFlow<Boolean> = _isSpeakingFlow.asStateFlow()

    private val _currentSummaryIdFlow = MutableStateFlow<Long?>(null)
    val currentSummaryIdFlow: StateFlow<Long?> = _currentSummaryIdFlow.asStateFlow()

    init {
        tts = TextToSpeech(appContext, this)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val result = tts?.setLanguage(Locale("vi", "VN"))
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts?.setLanguage(Locale.getDefault())
                Log.w(TAG, "Gói tiếng Việt chưa có sẵn trên thiết bị, sử dụng ngôn ngữ mặc định.")
            } else {
                Log.i(TAG, "TextToSpeech tiếng Việt khởi tạo thành công.")
            }
            tts?.setSpeechRate(1.05f) // Tốc độ tự nhiên, hơi nhanh nhẹ để nghe sảng khoái
            tts?.setPitch(1.0f)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                tts?.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
            }

            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    if (utteranceId == null || utteranceId != activeUtteranceId) return
                    _isSpeakingFlow.value = true
                }

                override fun onDone(utteranceId: String?) {
                    val cb = synchronized(pendingLock) {
                        if (utteranceId == null || utteranceId != activeUtteranceId) return
                        activeUtteranceId = null
                        activeCompletionCallback.also { activeCompletionCallback = null }
                    }
                    _isSpeakingFlow.value = false
                    _currentSummaryIdFlow.value = null
                    abandonAudioFocus()
                    cb?.invoke()
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    val cb = synchronized(pendingLock) {
                        if (utteranceId == null || utteranceId != activeUtteranceId) return
                        activeUtteranceId = null
                        activeCompletionCallback.also { activeCompletionCallback = null }
                    }
                    _isSpeakingFlow.value = false
                    _currentSummaryIdFlow.value = null
                    abandonAudioFocus()
                    cb?.invoke()
                }

                override fun onStop(utteranceId: String?, interrupted: Boolean) {
                    val cb = synchronized(pendingLock) {
                        if (utteranceId == null || utteranceId != activeUtteranceId) return
                        activeUtteranceId = null
                        activeCompletionCallback.also { activeCompletionCallback = null }
                    }
                    _isSpeakingFlow.value = false
                    _currentSummaryIdFlow.value = null
                    abandonAudioFocus()
                    cb?.invoke()
                }
            })
            val (pending, pendingCb) = synchronized(pendingLock) {
                isInitialized = true
                val p = pendingSpeech.also { pendingSpeech = null }
                val c = if (p?.first == SHORT_RESPONSE_UTTERANCE_KEY) activeCompletionCallback else null
                p to c
            }
            pending?.let { (pendingId, pendingScript, pendingIsEnglish) ->
                if (pendingIsEnglish) {
                    tts?.setLanguage(Locale.US)
                } else {
                    tts?.setLanguage(Locale("vi", "VN"))
                }
                if (pendingId == SHORT_RESPONSE_UTTERANCE_KEY) {
                    speakUtteranceInternal(
                        summaryId = null,
                        script = pendingScript,
                        utteranceId = "SHORT_VOICE_${utteranceSeq.incrementAndGet()}",
                        onComplete = pendingCb
                    )
                } else {
                    startSpeaking(pendingId, pendingScript)
                }
            }
        } else {
            val cb = synchronized(pendingLock) {
                pendingSpeech = null
                activeCompletionCallback.also { activeCompletionCallback = null }
            }
            Log.e(TAG, "Khởi tạo TextToSpeech thất bại: status=$status")
            cb?.invoke()
        }
    }

    fun speakSummary(summaryId: Long, parsed: ParsedSummary, isEnglish: Boolean = false) {
        if (tts == null) {
            Log.w(TAG, "TextToSpeech chưa sẵn sàng.")
            return
        }

        val isPendingSame = synchronized(pendingLock) { pendingSpeech?.first == summaryId }
        if ((_isSpeakingFlow.value && _currentSummaryIdFlow.value == summaryId) || isPendingSame) {
            stop()
            return
        }

        stop()

        val script = buildSpokenScript(parsed, isEnglish)
        if (script.isBlank()) return

        val ready = synchronized(pendingLock) {
            if (!isInitialized) {
                pendingSpeech = Triple(summaryId, script, isEnglish)
                false
            } else {
                true
            }
        }
        if (!ready) return

        if (isEnglish) {
            tts?.setLanguage(Locale.US)
        } else {
            tts?.setLanguage(Locale("vi", "VN"))
        }

        startSpeaking(summaryId, script)
    }

    /**
     * Speaks a concise one-shot response (used by Orca Skydive mode) without mutating
     * summary-card playback identity.
     */
    fun speakShortResponse(text: String, isEnglish: Boolean = false, onComplete: (() -> Unit)? = null) {
        if (tts == null) {
            onComplete?.invoke()
            return
        }
        val cleaned = cleanMarkdown(text).take(320)
        if (cleaned.isBlank()) {
            onComplete?.invoke()
            return
        }
        stop()
        val ready = synchronized(pendingLock) {
            if (!isInitialized) {
                activeCompletionCallback = onComplete
                pendingSpeech = Triple(SHORT_RESPONSE_UTTERANCE_KEY, cleaned, isEnglish)
                false
            } else {
                true
            }
        }
        if (!ready) return
        if (isEnglish) {
            tts?.setLanguage(Locale.US)
        } else {
            tts?.setLanguage(Locale("vi", "VN"))
        }
        speakUtteranceInternal(
            summaryId = null,
            script = cleaned,
            utteranceId = "SHORT_VOICE_${utteranceSeq.incrementAndGet()}",
            onComplete = onComplete
        )
    }

    private fun startSpeaking(summaryId: Long, script: String) {
        speakUtteranceInternal(summaryId = summaryId, script = script, utteranceId = "SUMMARY_VOICE_$summaryId", onComplete = null)
    }

    private fun speakUtteranceInternal(
        summaryId: Long?,
        script: String,
        utteranceId: String,
        onComplete: (() -> Unit)?
    ) {
        requestAudioFocus()
        synchronized(pendingLock) {
            activeUtteranceId = utteranceId
            activeCompletionCallback = onComplete
        }
        _currentSummaryIdFlow.value = summaryId
        _isSpeakingFlow.value = true

        val res = tts?.speak(script, TextToSpeech.QUEUE_FLUSH, null, utteranceId) ?: TextToSpeech.ERROR
        if (res == TextToSpeech.ERROR) {
            val cb = synchronized(pendingLock) {
                if (activeUtteranceId == utteranceId) {
                    activeUtteranceId = null
                    activeCompletionCallback.also { activeCompletionCallback = null }
                } else null
            }
            _isSpeakingFlow.value = false
            _currentSummaryIdFlow.value = null
            abandonAudioFocus()
            cb?.invoke()
        }
    }

    fun stop() {
        synchronized(pendingLock) {
            pendingSpeech = null
            activeUtteranceId = null
            // Intentionally drop callback without invoking so cancel never triggers auto-relisten
            activeCompletionCallback = null
        }
        tts?.stop()
        _isSpeakingFlow.value = false
        _currentSummaryIdFlow.value = null
        abandonAudioFocus()
    }

    fun buildSpokenScript(parsed: ParsedSummary, isEnglish: Boolean = false): String = Companion.buildSpokenScript(parsed, isEnglish)

    private fun requestAudioFocus() {
        val am = audioManager ?: return
        synchronized(audioFocusLock) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                audioFocusRequest?.let {
                    try { am.abandonAudioFocusRequest(it) } catch (_: Exception) {}
                }
                val playbackAttributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
                val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(playbackAttributes)
                    .setAcceptsDelayedFocusGain(false)
                    .build()
                audioFocusRequest = focusRequest
                try { am.requestAudioFocus(focusRequest) } catch (_: Exception) {}
            } else {
                @Suppress("DEPRECATION")
                try { am.requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK) } catch (_: Exception) {}
            }
        }
    }

    private fun abandonAudioFocus() {
        val am = audioManager ?: return
        synchronized(audioFocusLock) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                audioFocusRequest?.let {
                    try { am.abandonAudioFocusRequest(it) } catch (_: Exception) {}
                }
                audioFocusRequest = null
            } else {
                @Suppress("DEPRECATION")
                try { am.abandonAudioFocus(null) } catch (_: Exception) {}
            }
        }
    }

    fun shutdown() {
        stop()
        tts?.shutdown()
        tts = null
        isInitialized = false
    }

    companion object {
        private const val TAG = "VoiceBriefingManager"
        private const val SHORT_RESPONSE_UTTERANCE_KEY = -9001L
        private val MD_SYMBOL_REGEX = Regex("""[*#_~`>]""")
        private val MD_CHECKBOX_REGEX = Regex("""-?\s*\[[ xX]?\]""")
        private val MD_BRACKETS_REGEX = Regex("""[\[\]]""")
        private val MULTI_SPACE_REGEX = Regex("""\s+""")

        @Volatile
        private var INSTANCE: VoiceBriefingManager? = null

        fun getInstance(context: Context): VoiceBriefingManager {
            return INSTANCE ?: synchronized(this) {
                val instance = VoiceBriefingManager(context.applicationContext)
                INSTANCE = instance
                instance
            }
        }

        fun buildSpokenScript(parsed: ParsedSummary, isEnglish: Boolean = false): String {
            val sb = StringBuilder()

            if (isEnglish) {
                // 1. Advice
                if (parsed.conciseAdvice.isNotBlank()) {
                    val cleanAdvice = cleanMarkdown(parsed.conciseAdvice)
                    sb.append("Executive advice for you: ").append(cleanAdvice).append(". ")
                }

                // 2. Tasks (To-Do & Planned)
                val activeTasks = parsed.tasksToDo + parsed.tasksPlanned
                if (activeTasks.isNotEmpty()) {
                    sb.append("Actionable tasks to complete. ")
                    activeTasks.forEachIndexed { index, task ->
                        val cleanTitle = cleanMarkdown(task.title)
                        sb.append("Task ").append(index + 1).append(": ").append(cleanTitle).append(". ")
                        if (task.deadline.isNotBlank()) {
                            sb.append("Deadline is ").append(cleanMarkdown(task.deadline)).append(". ")
                        }
                    }
                }

                // 3. Notes
                if (parsed.criticalQuestions.isNotEmpty()) {
                    sb.append("Key notes: ")
                    parsed.criticalQuestions.forEach { q ->
                        sb.append(cleanMarkdown(q)).append(". ")
                    }
                }
            } else {
                // 1. Đọc Phần Lời khuyên & Lưu ý
                if (parsed.conciseAdvice.isNotBlank()) {
                    val cleanAdvice = cleanMarkdown(parsed.conciseAdvice)
                    sb.append("Lời khuyên dành cho bạn: ").append(cleanAdvice).append(". ")
                }

                // 2. Đọc Phần Nhiệm vụ cần thực hiện (To-Do & Planned)
                val activeTasks = parsed.tasksToDo + parsed.tasksPlanned
                if (activeTasks.isNotEmpty()) {
                    sb.append("Các nhiệm vụ cần thực hiện. ")
                    activeTasks.forEachIndexed { index, task ->
                        val cleanTitle = cleanMarkdown(task.title)
                        sb.append("Nhiệm vụ ").append(index + 1).append(": ").append(cleanTitle).append(". ")
                        if (task.deadline.isNotBlank()) {
                            sb.append("Hạn chót là ").append(cleanMarkdown(task.deadline)).append(". ")
                        }
                    }
                }

                // 3. Đọc Phần Lưu ý / Phản biện nếu có
                if (parsed.criticalQuestions.isNotEmpty()) {
                    sb.append("Lưu ý quan trọng: ")
                    parsed.criticalQuestions.forEach { q ->
                        sb.append(cleanMarkdown(q)).append(". ")
                    }
                }
            }

            return sb.toString().trim()
        }

        fun cleanMarkdown(text: String): String {
            return text
                .replace(MD_SYMBOL_REGEX, "")
                .replace(MD_CHECKBOX_REGEX, "")
                .replace(MD_BRACKETS_REGEX, "")
                .replace(MULTI_SPACE_REGEX, " ")
                .trim()
        }
    }
}
