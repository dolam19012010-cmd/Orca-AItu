package com.csorca.orcaaitu.data.preferences

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.reflect.TypeToken
import com.csorca.orcaaitu.data.remote.AiKeySourceMode
import com.csorca.orcaaitu.data.remote.ApiKeyConfig
import com.csorca.orcaaitu.data.remote.ProxyExecutionConfig
import com.csorca.orcaaitu.data.remote.ProxyQuotaSnapshot
import com.csorca.orcaaitu.domain.alarm.SystemAlarmHelper
import com.csorca.orcaaitu.domain.prompt.AiLanguage
import com.csorca.orcaaitu.domain.prompt.PromptPersona
import com.csorca.orcaaitu.ui.locale.AppLanguage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

class UserPreferences private constructor(context: Context) {

    private val appContext: Context = context.applicationContext
    private val snapshotScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val snapshotLock = Any()
    @Volatile private var snapshotJob: Job? = null

    private val prefs: SharedPreferences = appContext.getSharedPreferences(
        PREFS_FILENAME,
        Context.MODE_PRIVATE
    )

    private fun scheduleAutoSnapshot() {
        synchronized(snapshotLock) {
            snapshotJob?.cancel()
            snapshotJob = snapshotScope.launch {
                delay(400L)
                try {
                    com.csorca.orcaaitu.data.backup.BackupManager.saveAutoSnapshot(appContext)
                } catch (_: Throwable) {}
            }
        }
    }

    fun cancelPendingAutoSnapshot() {
        synchronized(snapshotLock) {
            snapshotJob?.cancel()
            snapshotJob = null
        }
    }
    private val gson: Gson = GsonBuilder()
        .registerTypeAdapter(SummarySessionConfig::class.java, SummarySessionConfigDeserializer())
        .create()

    // In-memory thread-safe cache for recent senders per package (O(1) lookups, zero disk reads/Gson serialization churn)
    private val _recentSendersCache = ConcurrentHashMap<String, List<String>>()

    init {
        loadRecentSendersCache()
    }

    private fun loadRecentSendersCache() {
        try {
            val json = prefs.getString(KEY_RECENT_SENDERS, null)
            if (!json.isNullOrBlank()) {
                val type = object : TypeToken<Map<String, List<String>>>() {}.type
                val map: Map<String, List<String>>? = gson.fromJson(json, type)
                map?.forEach { (pkg, list) ->
                    _recentSendersCache[pkg] = list.take(15)
                }
            }
        } catch (e: Throwable) {
            android.util.Log.e("UserPreferences", "Lỗi khởi tạo _recentSendersCache: ${e.message}")
        }
    }

    private val _keyPoolFlow = MutableStateFlow(loadKeyPool())
    val keyPoolFlow: StateFlow<List<ApiKeyConfig>> = _keyPoolFlow.asStateFlow()

    private val _aiSourceModeFlow = MutableStateFlow(getAiSourceMode())
    val aiSourceModeFlow: StateFlow<AiKeySourceMode> = _aiSourceModeFlow.asStateFlow()

    private val _proxyAccessCodeFlow = MutableStateFlow(getProxyAccessCode())
    val proxyAccessCodeFlow: StateFlow<String> = _proxyAccessCodeFlow.asStateFlow()

    private val _proxyQuotaFlow = MutableStateFlow(loadCachedProxyQuota())
    val proxyQuotaFlow: StateFlow<ProxyQuotaSnapshot?> = _proxyQuotaFlow.asStateFlow()

    private val proxyClientIdLock = Any()

    private val _zaloEnabledFlow = MutableStateFlow(isZaloEnabled())
    val zaloEnabledFlow: StateFlow<Boolean> = _zaloEnabledFlow.asStateFlow()

    private val _telegramEnabledFlow = MutableStateFlow(isTelegramEnabled())
    val telegramEnabledFlow: StateFlow<Boolean> = _telegramEnabledFlow.asStateFlow()

    private val _messengerEnabledFlow = MutableStateFlow(isMessengerEnabled())
    val messengerEnabledFlow: StateFlow<Boolean> = _messengerEnabledFlow.asStateFlow()

    private val _customFixedContextFlow = MutableStateFlow(getCustomFixedContext())
    val customFixedContextFlow: StateFlow<String> = _customFixedContextFlow.asStateFlow()

    private val _scheduledHoursFlow = MutableStateFlow(getScheduledHours())
    val scheduledHoursFlow: StateFlow<List<String>> = _scheduledHoursFlow.asStateFlow()

    private val _promptPersonaFlow = MutableStateFlow(getPromptPersona())
    val promptPersonaFlow: StateFlow<PromptPersona> = _promptPersonaFlow.asStateFlow()

    private val _userTimezoneFlow = MutableStateFlow(getUserTimezone())
    val userTimezoneFlow: StateFlow<String> = _userTimezoneFlow.asStateFlow()

    private val _recentSummaryContextEnabledFlow = MutableStateFlow(isRecentSummaryContextEnabled())
    val recentSummaryContextEnabledFlow: StateFlow<Boolean> = _recentSummaryContextEnabledFlow.asStateFlow()

    private val _longTermTasksContextEnabledFlow = MutableStateFlow(isLongTermTasksContextEnabled())
    val longTermTasksContextEnabledFlow: StateFlow<Boolean> = _longTermTasksContextEnabledFlow.asStateFlow()

    private val _wallpaperPathFlow = MutableStateFlow(getWallpaperPath())
    val wallpaperPathFlow: StateFlow<String?> = _wallpaperPathFlow.asStateFlow()

    private val _wallpaperModeFlow = MutableStateFlow(getWallpaperMode())
    val wallpaperModeFlow: StateFlow<com.csorca.orcaaitu.ui.wallpaper.WallpaperMode> = _wallpaperModeFlow.asStateFlow()

    private val _selectedThemeFlow = MutableStateFlow(getSelectedTheme())
    val selectedThemeFlow: StateFlow<com.csorca.orcaaitu.ui.theme.AppThemePreset> = _selectedThemeFlow.asStateFlow()

    private val _useCustomWallpaperFlow = MutableStateFlow(isUsingCustomWallpaper())
    val useCustomWallpaperFlow: StateFlow<Boolean> = _useCustomWallpaperFlow.asStateFlow()

    private val _wallpaperAvgColorFlow = MutableStateFlow(getWallpaperAvgColor())
    val wallpaperAvgColorFlow: StateFlow<Int> = _wallpaperAvgColorFlow.asStateFlow()

    private val _bubbleDisplayModeFlow = MutableStateFlow(getBubbleDisplayMode())
    val bubbleDisplayModeFlow: StateFlow<BubbleDisplayMode> = _bubbleDisplayModeFlow.asStateFlow()

    private val _hasUnreadSummaryFlow = MutableStateFlow(hasUnreadSummary())
    val hasUnreadSummaryFlow: StateFlow<Boolean> = _hasUnreadSummaryFlow.asStateFlow()

    private val _filterRulesFlow = MutableStateFlow(loadAllFilterRules())
    val filterRulesFlow: StateFlow<Map<String, AppFilterRule>> = _filterRulesFlow.asStateFlow()

    private val sessionsLock = Any()
    @Volatile private var cachedSessions: List<SummarySessionConfig>? = null
    @Volatile private var cachedSelectedSessionId: String? = null

    private val _sessionsFlow = MutableStateFlow(loadSessions())
    val sessionsFlow: StateFlow<List<SummarySessionConfig>> = _sessionsFlow.asStateFlow()

    private val _selectedSessionIdFlow = MutableStateFlow(getSelectedSessionId())
    val selectedSessionIdFlow: StateFlow<String> = _selectedSessionIdFlow.asStateFlow()

    private val queuedPromptsLock = Any()
    private val shiftSlotsLock = Any()
    private val _queuedSessionPromptsFlow = MutableStateFlow(loadAllQueuedPrompts())
    val queuedSessionPromptsFlow: StateFlow<Map<String, List<String>>> = _queuedSessionPromptsFlow.asStateFlow()

    private val _appLanguageFlow = MutableStateFlow(getAppLanguage())
    val appLanguageFlow: StateFlow<AppLanguage> = _appLanguageFlow.asStateFlow()

    private val _aiLanguageFlow = MutableStateFlow(getAiLanguage())
    val aiLanguageFlow: StateFlow<AiLanguage> = _aiLanguageFlow.asStateFlow()

    private val _assistantThinkingLevelFlow = MutableStateFlow(getAssistantThinkingLevel())
    val assistantThinkingLevelFlow: StateFlow<AssistantThinkingLevel> = _assistantThinkingLevelFlow.asStateFlow()

    private val _summaryStatusBarNotifFlow = MutableStateFlow(isSummaryStatusBarNotificationEnabled())
    val summaryStatusBarNotifFlow: StateFlow<Boolean> = _summaryStatusBarNotifFlow.asStateFlow()

    private val _contextualMemoryEnabledFlow = MutableStateFlow(isContextualMemoryRollupEnabled())
    val contextualMemoryEnabledFlow: StateFlow<Boolean> = _contextualMemoryEnabledFlow.asStateFlow()

    private val _shakeToWakeEnabledFlow = MutableStateFlow(isShakeToWakeEnabled())
    val shakeToWakeEnabledFlow: StateFlow<Boolean> = _shakeToWakeEnabledFlow.asStateFlow()

    private val _screenAgentEnabledFlow = MutableStateFlow(isScreenAgentEnabled())
    val screenAgentEnabledFlow: StateFlow<Boolean> = _screenAgentEnabledFlow.asStateFlow()

    private val _screenAgentTtsEnabledFlow = MutableStateFlow(isScreenAgentTtsEnabled())
    val screenAgentTtsEnabledFlow: StateFlow<Boolean> = _screenAgentTtsEnabledFlow.asStateFlow()

    private val _screenAgentWakeWordFlow = MutableStateFlow(getScreenAgentWakeWord())
    val screenAgentWakeWordFlow: StateFlow<String> = _screenAgentWakeWordFlow.asStateFlow()

    private val taskPrefsLock = Any()
    @Volatile private var cachedTaskNotes: Map<String, String>? = null
    @Volatile private var cachedPinnedTasks: Set<String>? = null

    private val _pinnedTaskTitlesFlow = MutableStateFlow(getPinnedTaskTitles())
    val pinnedTaskTitlesFlow: StateFlow<Set<String>> = _pinnedTaskTitlesFlow.asStateFlow()

    private fun loadKeyPool(): List<ApiKeyConfig> {
        val json = try {
            prefs.getString(KEY_API_KEY_POOL, null)
        } catch (e: Throwable) {
            null
        }
        if (!json.isNullOrBlank()) {
            val type = object : TypeToken<List<ApiKeyConfig>>() {}.type
            return try {
                gson.fromJson(json, type)
            } catch (e: Throwable) {
                emptyList()
            }
        }

        // Backward compatibility: migrate legacy single key if present
        val legacyKey = try {
            prefs.getString(KEY_GEMINI_API_KEY, "") ?: ""
        } catch (e: Throwable) {
            ""
        }
        if (legacyKey.isNotBlank()) {
            val initialConfig = ApiKeyConfig.fromRawKey(legacyKey)
            saveKeyPool(listOf(initialConfig))
            return listOf(initialConfig)
        }
        return emptyList()
    }

    fun getKeyPool(): List<ApiKeyConfig> {
        return _keyPoolFlow.value
    }

    private fun saveKeyPool(list: List<ApiKeyConfig>) {
        try {
            val json = gson.toJson(list)
            prefs.edit().putString(KEY_API_KEY_POOL, json).apply()
            scheduleAutoSnapshot()
        } catch (e: Throwable) {
            android.util.Log.e("UserPreferences", "Không thể lưu KeyPool: ${e.message}")
        }
        _keyPoolFlow.value = list
    }

    fun saveKeyPoolExternal(list: List<ApiKeyConfig>) {
        saveKeyPool(list)
    }

    fun addApiKey(rawKey: String, customModel: String? = null): ApiKeyConfig? {
        val trimmed = rawKey.trim()
        if (trimmed.isBlank()) return null

        val currentList = _keyPoolFlow.value.toMutableList()
        // Prevent duplicate keys
        if (currentList.any { it.rawKey == trimmed }) return null

        val newConfig = ApiKeyConfig.fromRawKey(trimmed, customModel)
        currentList.add(newConfig)
        saveKeyPool(currentList)
        return newConfig
    }

    fun removeApiKey(id: String) {
        val currentList = _keyPoolFlow.value.filter { it.id != id }
        saveKeyPool(currentList)
    }

    fun toggleApiKey(id: String, enabled: Boolean) {
        val currentList = _keyPoolFlow.value.map {
            if (it.id == id) it.copy(isEnabled = enabled) else it
        }
        saveKeyPool(currentList)
    }

    fun getAiSourceMode(): AiKeySourceMode {
        val raw = try {
            prefs.getString(KEY_AI_SOURCE_MODE, null)
        } catch (_: Throwable) {
            null
        }
        if (raw != null) {
            return AiKeySourceMode.fromCode(raw)
        }
        val hasExistingByokKeys = try {
            _keyPoolFlow.value.isNotEmpty() || !prefs.getString(KEY_GEMINI_API_KEY, null).isNullOrBlank()
        } catch (_: Throwable) {
            false
        }
        return if (hasExistingByokKeys) AiKeySourceMode.CUSTOM_KEYS else AiKeySourceMode.MANAGED_CODE
    }

    fun setAiSourceMode(mode: AiKeySourceMode) {
        try {
            prefs.edit().putString(KEY_AI_SOURCE_MODE, mode.code).apply()
            _aiSourceModeFlow.value = mode
            scheduleAutoSnapshot()
        } catch (e: Throwable) {
            android.util.Log.e("UserPreferences", "Lỗi setAiSourceMode: ${e.message}")
        }
    }

    fun isManagedCodeMode(): Boolean = getAiSourceMode() == AiKeySourceMode.MANAGED_CODE

    fun getProxyAccessCode(): String = try {
        prefs.getString(KEY_PROXY_ACCESS_CODE, "")?.trim().orEmpty()
    } catch (_: Throwable) {
        ""
    }

    fun setProxyAccessCode(code: String) {
        val previous = getProxyAccessCode()
        val trimmed = code.trim()
        try {
            prefs.edit().putString(KEY_PROXY_ACCESS_CODE, trimmed).apply()
            _proxyAccessCodeFlow.value = trimmed
            if (trimmed.isEmpty() || trimmed != previous) {
                updateProxyQuotaSnapshot(null)
            }
            scheduleAutoSnapshot()
        } catch (e: Throwable) {
            android.util.Log.e("UserPreferences", "Lỗi setProxyAccessCode: ${e.message}")
        }
    }

    fun getOrCreateProxyClientId(): String = synchronized(proxyClientIdLock) {
        val existing = try {
            prefs.getString(KEY_PROXY_CLIENT_ID, null)?.trim()
        } catch (_: Throwable) {
            null
        }
        if (!existing.isNullOrBlank() && existing.length >= 12) {
            return@synchronized existing
        }
        val created = java.util.UUID.randomUUID().toString()
        try {
            prefs.edit().putString(KEY_PROXY_CLIENT_ID, created).apply()
        } catch (e: Throwable) {
            android.util.Log.e("UserPreferences", "Lỗi lưu proxy client ID: ${e.message}")
        }
        created
    }

    private fun loadCachedProxyQuota(): ProxyQuotaSnapshot? {
        return try {
            val json = prefs.getString(KEY_PROXY_QUOTA_CACHE, null)
            if (json.isNullOrBlank()) null else gson.fromJson(json, ProxyQuotaSnapshot::class.java)
        } catch (_: Throwable) {
            null
        }
    }

    fun updateProxyQuotaSnapshot(snapshot: ProxyQuotaSnapshot?) {
        _proxyQuotaFlow.value = snapshot
        try {
            val editor = prefs.edit()
            if (snapshot == null) {
                editor.remove(KEY_PROXY_QUOTA_CACHE)
            } else {
                editor.putString(KEY_PROXY_QUOTA_CACHE, gson.toJson(snapshot))
            }
            editor.apply()
        } catch (e: Throwable) {
            android.util.Log.e("UserPreferences", "Lỗi lưu proxy quota: ${e.message}")
        }
    }

    fun markProxyGateRejected(serviceOpen: Boolean, accessCodeValid: Boolean, lockMessage: String) {
        val current = _proxyQuotaFlow.value
        val updated = ProxyQuotaSnapshot(
            used = current?.used ?: 0,
            reserved = current?.reserved ?: 0,
            limit = current?.limit ?: 7,
            remaining = current?.remaining ?: 7,
            resetAt = current?.resetAt ?: "00:00 (UTC+7)",
            allowed = false,
            serviceOpen = serviceOpen,
            accessCodeRequired = true,
            accessCodeValid = accessCodeValid,
            lockMessage = lockMessage
        )
        updateProxyQuotaSnapshot(updated)
    }

    fun getProxyExecutionConfig(): ProxyExecutionConfig? {
        if (!isManagedCodeMode()) return null
        val code = getProxyAccessCode()
        if (code.isBlank()) return null
        return ProxyExecutionConfig(
            accessCode = code,
            clientId = getOrCreateProxyClientId(),
            onQuotaUpdated = { snapshot -> updateProxyQuotaSnapshot(snapshot) },
            onGateRejected = { serviceOpen, valid, lockMsg ->
                markProxyGateRejected(serviceOpen, valid, lockMsg)
            }
        )
    }

    fun getCustomFixedContext(): String = try {
        prefs.getString(KEY_CUSTOM_FIXED_CONTEXT, "") ?: ""
    } catch (e: Throwable) {
        ""
    }

    fun setCustomFixedContext(text: String) {
        try {
            prefs.edit().putString(KEY_CUSTOM_FIXED_CONTEXT, text.trim()).apply()
            scheduleAutoSnapshot()
        } catch (e: Throwable) {
            android.util.Log.e("UserPreferences", "Lỗi setCustomFixedContext: ${e.message}")
        }
        _customFixedContextFlow.value = text.trim()
    }

    fun getPromptPersona(): PromptPersona {
        val id = try {
            prefs.getString(KEY_PROMPT_PERSONA, PromptPersona.GENTLE_ASSISTANT.id)
        } catch (e: Throwable) {
            PromptPersona.GENTLE_ASSISTANT.id
        }
        return PromptPersona.fromId(id)
    }

    fun setPromptPersona(persona: PromptPersona) {
        try {
            prefs.edit().putString(KEY_PROMPT_PERSONA, persona.id).apply()
            scheduleAutoSnapshot()
        } catch (e: Throwable) {
            android.util.Log.e("UserPreferences", "Lỗi setPromptPersona: ${e.message}")
        }
        _promptPersonaFlow.value = persona
    }

    fun getScheduledHours(): List<String> {
        val json = try {
            prefs.getString(KEY_SCHEDULED_HOURS, null)
        } catch (e: Throwable) {
            null
        }
        if (!json.isNullOrBlank()) {
            val type = object : TypeToken<List<String>>() {}.type
            return try {
                gson.fromJson<List<String>>(json, type).sorted()
            } catch (e: Throwable) {
                listOf("12:00", "18:00")
            }
        }
        return listOf("12:00", "18:00")
    }

    fun setScheduledHours(hours: List<String>) {
        val sorted = hours.map { it.trim() }.filter { it.matches(HOUR_FORMAT_REGEX) }.sorted()
        try {
            prefs.edit().putString(KEY_SCHEDULED_HOURS, gson.toJson(sorted)).apply()
            scheduleAutoSnapshot()
        } catch (e: Throwable) {
            android.util.Log.e("UserPreferences", "Lỗi setScheduledHours: ${e.message}")
        }
        _scheduledHoursFlow.value = sorted
    }

    fun addScheduledHour(hourStr: String): Boolean {
        val formatted = hourStr.trim()
        if (!formatted.matches(HOUR_FORMAT_REGEX)) return false
        val current = getScheduledHours().toMutableList()
        val normalized = if (formatted.length == 4) "0$formatted" else formatted
        if (current.contains(normalized)) return false
        current.add(normalized)
        current.sort()
        try {
            prefs.edit().putString(KEY_SCHEDULED_HOURS, gson.toJson(current)).apply()
            scheduleAutoSnapshot()
        } catch (e: Throwable) {
            android.util.Log.e("UserPreferences", "Lỗi addScheduledHour: ${e.message}")
        }
        _scheduledHoursFlow.value = current
        return true
    }

    fun removeScheduledHour(hourStr: String) {
        val current = getScheduledHours().filter { it != hourStr.trim() }
        try {
            prefs.edit().putString(KEY_SCHEDULED_HOURS, gson.toJson(current)).apply()
            scheduleAutoSnapshot()
        } catch (e: Throwable) {
            android.util.Log.e("UserPreferences", "Lỗi removeScheduledHour: ${e.message}")
        }
        _scheduledHoursFlow.value = current
    }

    fun isZaloEnabled(): Boolean = try {
        prefs.getBoolean(KEY_APP_ZALO, true)
    } catch (e: Throwable) {
        true
    }

    fun setZaloEnabled(enabled: Boolean) {
        try {
            prefs.edit().putBoolean(KEY_APP_ZALO, enabled).apply()
        } catch (e: Throwable) {
            android.util.Log.e("UserPreferences", "Lỗi setZaloEnabled: ${e.message}")
        }
        _zaloEnabledFlow.value = enabled
    }

    fun isTelegramEnabled(): Boolean = try {
        prefs.getBoolean(KEY_APP_TELEGRAM, true)
    } catch (e: Throwable) {
        true
    }

    fun setTelegramEnabled(enabled: Boolean) {
        try {
            prefs.edit().putBoolean(KEY_APP_TELEGRAM, enabled).apply()
        } catch (e: Throwable) {
            android.util.Log.e("UserPreferences", "Lỗi setTelegramEnabled: ${e.message}")
        }
        _telegramEnabledFlow.value = enabled
    }

    fun isMessengerEnabled(): Boolean = try {
        prefs.getBoolean(KEY_APP_MESSENGER, true)
    } catch (e: Throwable) {
        true
    }

    fun setMessengerEnabled(enabled: Boolean) {
        try {
            prefs.edit().putBoolean(KEY_APP_MESSENGER, enabled).apply()
        } catch (e: Throwable) {
            android.util.Log.e("UserPreferences", "Lỗi setMessengerEnabled: ${e.message}")
        }
        _messengerEnabledFlow.value = enabled
    }

    fun isAppMonitored(packageName: String): Boolean {
        return when (canonicalFilterPackage(packageName)) {
            PACKAGE_ZALO -> isZaloEnabled()
            PACKAGE_TELEGRAM -> isTelegramEnabled()
            PACKAGE_MESSENGER -> isMessengerEnabled()
            else -> false
        }
    }

    fun isIntroDismissedPermanently(): Boolean = try {
        prefs.getBoolean(KEY_INTRO_DISMISSED, false)
    } catch (e: Throwable) {
        false
    }

    fun setIntroDismissedPermanently(dismissed: Boolean) {
        try {
            prefs.edit().putBoolean(KEY_INTRO_DISMISSED, dismissed).apply()
        } catch (e: Throwable) {
            android.util.Log.e("UserPreferences", "Lỗi setIntroDismissedPermanently: ${e.message}")
        }
    }

    fun isPermissionBannerDismissed(): Boolean = try {
        prefs.getBoolean(KEY_PERMISSION_BANNER_DISMISSED, false)
    } catch (e: Throwable) {
        false
    }

    fun setPermissionBannerDismissed(dismissed: Boolean) {
        try {
            prefs.edit().putBoolean(KEY_PERMISSION_BANNER_DISMISSED, dismissed).apply()
        } catch (e: Throwable) {
            android.util.Log.e("UserPreferences", "Lỗi setPermissionBannerDismissed: ${e.message}")
        }
    }

    fun getUserTimezone(): String = try {
        prefs.getString(KEY_USER_TIMEZONE, "Asia/Ho_Chi_Minh") ?: "Asia/Ho_Chi_Minh"
    } catch (e: Throwable) {
        "Asia/Ho_Chi_Minh"
    }

    fun setUserTimezone(timezone: String) {
        val trimmed = timezone.trim().ifBlank { "Asia/Ho_Chi_Minh" }
        try {
            prefs.edit().putString(KEY_USER_TIMEZONE, trimmed).apply()
            scheduleAutoSnapshot()
        } catch (e: Throwable) {
            android.util.Log.e("UserPreferences", "Lỗi setUserTimezone: ${e.message}")
        }
        _userTimezoneFlow.value = trimmed
    }

    fun isRecentSummaryContextEnabled(): Boolean = try {
        prefs.getBoolean(KEY_RECENT_SUMMARY_CONTEXT, true)
    } catch (e: Throwable) {
        true
    }

    fun setRecentSummaryContextEnabled(enabled: Boolean) {
        try {
            prefs.edit().putBoolean(KEY_RECENT_SUMMARY_CONTEXT, enabled).apply()
        } catch (e: Throwable) {
            android.util.Log.e("UserPreferences", "Lỗi setRecentSummaryContextEnabled: ${e.message}")
        }
        _recentSummaryContextEnabledFlow.value = enabled
    }

    fun isLongTermTasksContextEnabled(): Boolean = try {
        prefs.getBoolean(KEY_LONG_TERM_TASKS_CONTEXT, true)
    } catch (e: Throwable) {
        true
    }

    fun setLongTermTasksContextEnabled(enabled: Boolean) {
        try {
            prefs.edit().putBoolean(KEY_LONG_TERM_TASKS_CONTEXT, enabled).apply()
        } catch (e: Throwable) {
            android.util.Log.e("UserPreferences", "Lỗi setLongTermTasksContextEnabled: ${e.message}")
        }
        _longTermTasksContextEnabledFlow.value = enabled
    }

    fun updateKeyModel(rawKey: String, newModelName: String) {
        val currentPool = loadKeyPool().toMutableList()
        val index = currentPool.indexOfFirst { it.rawKey == rawKey }
        if (index != -1) {
            currentPool[index] = currentPool[index].copy(modelName = newModelName.trim())
            saveKeyPool(currentPool)
        }
    }

    fun getWallpaperPath(): String? = try {
        prefs.getString(KEY_WALLPAPER_PATH, null)
    } catch (e: Throwable) {
        null
    }

    fun setWallpaperPath(path: String?) {
        try {
            prefs.edit().putString(KEY_WALLPAPER_PATH, path).apply()
        } catch (e: Throwable) {
            android.util.Log.e("UserPreferences", "Lỗi setWallpaperPath: ${e.message}")
        }
        _wallpaperPathFlow.value = path
    }

    fun getWallpaperMode(): com.csorca.orcaaitu.ui.wallpaper.WallpaperMode = try {
        val code = prefs.getString(KEY_WALLPAPER_MODE, "clear")
        com.csorca.orcaaitu.ui.wallpaper.WallpaperMode.fromCode(code)
    } catch (e: Throwable) {
        com.csorca.orcaaitu.ui.wallpaper.WallpaperMode.CLEAR
    }

    fun setWallpaperMode(mode: com.csorca.orcaaitu.ui.wallpaper.WallpaperMode) {
        try {
            prefs.edit().putString(KEY_WALLPAPER_MODE, mode.code).apply()
        } catch (e: Throwable) {
            android.util.Log.e("UserPreferences", "Lỗi setWallpaperMode: ${e.message}")
        }
        _wallpaperModeFlow.value = mode
    }

    fun getSelectedTheme(): com.csorca.orcaaitu.ui.theme.AppThemePreset = try {
        com.csorca.orcaaitu.ui.theme.AppThemePreset.fromId(prefs.getString(KEY_SELECTED_THEME, null))
    } catch (_: Throwable) {
        com.csorca.orcaaitu.ui.theme.AppThemePreset.OBSIDIAN
    }

    fun setSelectedTheme(preset: com.csorca.orcaaitu.ui.theme.AppThemePreset, disableCustomWallpaper: Boolean = true) {
        try {
            prefs.edit().putString(KEY_SELECTED_THEME, preset.id).apply()
        } catch (e: Throwable) {
            android.util.Log.e("UserPreferences", "Lỗi setSelectedTheme: ${e.message}")
        }
        _selectedThemeFlow.value = preset
        if (disableCustomWallpaper) {
            setUseCustomWallpaper(false)
        }
        scheduleAutoSnapshot()
    }

    fun isUsingCustomWallpaper(): Boolean {
        val path = getWallpaperPath()
        if (path.isNullOrBlank()) return false
        return try {
            if (prefs.contains(KEY_USE_CUSTOM_WALLPAPER)) {
                prefs.getBoolean(KEY_USE_CUSTOM_WALLPAPER, false)
            } else {
                true
            }
        } catch (_: Throwable) {
            false
        }
    }

    fun setUseCustomWallpaper(enabled: Boolean) {
        val actual = enabled && !getWallpaperPath().isNullOrBlank()
        try {
            prefs.edit().putBoolean(KEY_USE_CUSTOM_WALLPAPER, actual).apply()
        } catch (e: Throwable) {
            android.util.Log.e("UserPreferences", "Lỗi setUseCustomWallpaper: ${e.message}")
        }
        _useCustomWallpaperFlow.value = actual
        scheduleAutoSnapshot()
    }

    fun getWallpaperAvgColor(): Int = try {
        prefs.getInt(KEY_WALLPAPER_AVG_COLOR, 0)
    } catch (_: Throwable) {
        0
    }

    fun setWallpaperAvgColor(argb: Int) {
        try {
            prefs.edit().putInt(KEY_WALLPAPER_AVG_COLOR, argb).apply()
        } catch (e: Throwable) {
            android.util.Log.e("UserPreferences", "Lỗi setWallpaperAvgColor: ${e.message}")
        }
        _wallpaperAvgColorFlow.value = argb
    }

    fun clearWallpaper(context: Context) {
        try {
            val oldPath = getWallpaperPath()
            if (!oldPath.isNullOrBlank()) {
                val f = java.io.File(oldPath)
                if (f.exists()) f.delete()
            }
        } catch (_: Throwable) {}
        setWallpaperPath(null)
        setWallpaperAvgColor(0)
        setUseCustomWallpaper(false)
        setWallpaperMode(com.csorca.orcaaitu.ui.wallpaper.WallpaperMode.CLEAR)
    }

    fun isSummaryStatusBarNotificationEnabled(): Boolean {
        return prefs.getBoolean(KEY_SUMMARY_STATUS_BAR_NOTIF, false)
    }

    fun setSummaryStatusBarNotificationEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SUMMARY_STATUS_BAR_NOTIF, enabled).apply()
        _summaryStatusBarNotifFlow.value = enabled
        scheduleAutoSnapshot()
    }

    fun isContextualMemoryRollupEnabled(): Boolean {
        return try {
            prefs.getBoolean(KEY_CONTEXTUAL_MEMORY_ENABLED, true)
        } catch (_: Throwable) {
            true
        }
    }

    fun setContextualMemoryRollupEnabled(enabled: Boolean) {
        try {
            prefs.edit().putBoolean(KEY_CONTEXTUAL_MEMORY_ENABLED, enabled).apply()
            _contextualMemoryEnabledFlow.value = enabled
            scheduleAutoSnapshot()
        } catch (e: Throwable) {
            android.util.Log.e("UserPreferences", "Lỗi setContextualMemoryRollupEnabled: ${e.message}")
        }
    }

    fun getBubbleDisplayMode(): BubbleDisplayMode = try {
        val code = prefs.getString(KEY_BUBBLE_DISPLAY_MODE, BubbleDisplayMode.OPTION_A.code)
        BubbleDisplayMode.fromCode(code)
    } catch (_: Throwable) {
        BubbleDisplayMode.OPTION_A
    }

    fun setBubbleDisplayMode(mode: BubbleDisplayMode) {
        prefs.edit().putString(KEY_BUBBLE_DISPLAY_MODE, mode.code).apply()
        _bubbleDisplayModeFlow.value = mode
        scheduleAutoSnapshot()
    }

    fun isShakeToWakeEnabled(): Boolean {
        return prefs.getBoolean(KEY_SHAKE_TO_WAKE, true)
    }

    fun setShakeToWakeEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SHAKE_TO_WAKE, enabled).apply()
        _shakeToWakeEnabledFlow.value = enabled
        scheduleAutoSnapshot()
    }

    fun isScreenAgentEnabled(): Boolean {
        return prefs.getBoolean(KEY_SCREEN_AGENT_ENABLED, true)
    }

    fun setScreenAgentEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SCREEN_AGENT_ENABLED, enabled).apply()
        _screenAgentEnabledFlow.value = enabled
        scheduleAutoSnapshot()
    }

    fun isScreenAgentTtsEnabled(): Boolean {
        return prefs.getBoolean(KEY_SCREEN_AGENT_TTS_ENABLED, true)
    }

    fun setScreenAgentTtsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SCREEN_AGENT_TTS_ENABLED, enabled).apply()
        _screenAgentTtsEnabledFlow.value = enabled
        scheduleAutoSnapshot()
    }

    fun getScreenAgentWakeWord(): String {
        val raw = prefs.getString(KEY_SCREEN_AGENT_WAKE_WORD, "Orca")?.trim().orEmpty()
        return raw.ifBlank { "Orca" }
    }

    fun setScreenAgentWakeWord(word: String) {
        val clean = word.trim().ifBlank { "Orca" }
        prefs.edit().putString(KEY_SCREEN_AGENT_WAKE_WORD, clean).apply()
        _screenAgentWakeWordFlow.value = clean
        scheduleAutoSnapshot()
    }

    fun hasUnreadSummary(): Boolean {
        return prefs.getBoolean(KEY_HAS_UNREAD_SUMMARY, false)
    }

    fun setHasUnreadSummary(hasUnread: Boolean) {
        prefs.edit().putBoolean(KEY_HAS_UNREAD_SUMMARY, hasUnread).apply()
        _hasUnreadSummaryFlow.value = hasUnread
    }

    fun isFloatingBubbleEnabled(): Boolean {
        return prefs.getBoolean(KEY_FLOATING_BUBBLE_ENABLED, false)
    }

    fun setFloatingBubbleEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_FLOATING_BUBBLE_ENABLED, enabled).apply()
    }

    fun getAssistantThinkingLevel(): AssistantThinkingLevel {
        val id = try {
            prefs.getString(KEY_ASSISTANT_THINKING_LEVEL, AssistantThinkingLevel.BALANCED.id)
        } catch (e: Throwable) {
            AssistantThinkingLevel.BALANCED.id
        }
        return AssistantThinkingLevel.fromId(id)
    }

    fun setAssistantThinkingLevel(level: AssistantThinkingLevel) {
        try {
            prefs.edit().putString(KEY_ASSISTANT_THINKING_LEVEL, level.id).apply()
        } catch (e: Throwable) {
            android.util.Log.e("UserPreferences", "Lỗi setAssistantThinkingLevel: ${e.message}")
        }
        _assistantThinkingLevelFlow.value = level
    }

    fun getTaskNotes(): Map<String, String> {
        cachedTaskNotes?.let { return it }
        return synchronized(taskPrefsLock) {
            cachedTaskNotes?.let { return@synchronized it }
            val json = try {
                prefs.getString(KEY_TASK_NOTES, null)
            } catch (_: Throwable) {
                null
            }
            val loaded: Map<String, String> = if (!json.isNullOrBlank()) {
                val type = object : TypeToken<Map<String, String>>() {}.type
                try {
                    gson.fromJson<Map<String, String>>(json, type)?.toMap() ?: emptyMap()
                } catch (_: Throwable) {
                    emptyMap()
                }
            } else {
                emptyMap()
            }
            cachedTaskNotes = loaded
            loaded
        }
    }

    fun getTaskNote(taskTitle: String): String? {
        val clean = SystemAlarmHelper.cleanTaskTitle(taskTitle)
        val notes = getTaskNotes()
        return notes[clean] ?: notes[taskTitle.trim()]
    }

    fun setTaskNote(taskTitle: String, note: String) {
        val clean = SystemAlarmHelper.cleanTaskTitle(taskTitle)
        synchronized(taskPrefsLock) {
            val current = getTaskNotes().toMutableMap()
            if (note.isBlank()) {
                current.remove(clean)
                current.remove(taskTitle.trim())
            } else {
                current[clean] = note.trim()
            }
            val immutable = current.toMap()
            cachedTaskNotes = immutable
            try {
                prefs.edit().putString(KEY_TASK_NOTES, gson.toJson(immutable)).apply()
            } catch (e: Throwable) {
                android.util.Log.e("UserPreferences", "Lỗi setTaskNote: ${e.message}")
            }
        }
    }

    fun removeTaskNote(taskTitle: String) {
        setTaskNote(taskTitle, "")
    }

    fun getPinnedTaskTitles(): Set<String> {
        cachedPinnedTasks?.let { return it }
        return synchronized(taskPrefsLock) {
            cachedPinnedTasks?.let { return@synchronized it }
            val json = try {
                prefs.getString(KEY_PINNED_TASKS, null)
            } catch (_: Throwable) {
                null
            }
            val loaded: Set<String> = if (!json.isNullOrBlank()) {
                val type = object : TypeToken<Set<String>>() {}.type
                try {
                    gson.fromJson<Set<String>>(json, type)?.toSet() ?: emptySet()
                } catch (_: Throwable) {
                    emptySet()
                }
            } else {
                emptySet()
            }
            cachedPinnedTasks = loaded
            loaded
        }
    }

    fun isTaskPinned(taskTitle: String): Boolean {
        val clean = SystemAlarmHelper.cleanTaskTitle(taskTitle)
        val pinned = getPinnedTaskTitles()
        if (pinned.isEmpty()) return false
        return pinned.any { SystemAlarmHelper.isTitleMatching(clean, it) || clean.equals(it, ignoreCase = true) }
    }

    fun setTaskPinned(taskTitle: String, pinned: Boolean) {
        val clean = SystemAlarmHelper.cleanTaskTitle(taskTitle)
        synchronized(taskPrefsLock) {
            val current = getPinnedTaskTitles().toMutableSet()
            if (pinned) {
                current.add(clean)
            } else {
                current.removeAll { SystemAlarmHelper.isTitleMatching(clean, it) || clean.equals(it, ignoreCase = true) }
            }
            val immutable = current.toSet()
            cachedPinnedTasks = immutable
            _pinnedTaskTitlesFlow.value = immutable
            try {
                prefs.edit().putString(KEY_PINNED_TASKS, gson.toJson(immutable)).apply()
            } catch (e: Throwable) {
                android.util.Log.e("UserPreferences", "Lỗi setTaskPinned: ${e.message}")
            }
        }
    }

    fun getTargetAppName(packageName: String): String {
        return when (canonicalFilterPackage(packageName)) {
            PACKAGE_ZALO -> "Zalo"
            PACKAGE_TELEGRAM -> "Telegram"
            PACKAGE_MESSENGER -> "Messenger"
            else -> packageName
        }
    }

    private fun loadAllFilterRules(): Map<String, AppFilterRule> {
        val json = try {
            prefs.getString(KEY_APP_FILTER_RULES, null)
        } catch (_: Throwable) {
            null
        }
        if (!json.isNullOrBlank()) {
            val type = object : TypeToken<Map<String, AppFilterRule>>() {}.type
            return try {
                gson.fromJson<Map<String, AppFilterRule>>(json, type) ?: emptyMap()
            } catch (_: Throwable) {
                emptyMap()
            }
        }
        return emptyMap()
    }

    fun setTaskNotesMap(notes: Map<String, String>) {
        synchronized(taskPrefsLock) {
            val immutable = notes.toMap()
            cachedTaskNotes = immutable
            try {
                prefs.edit().putString(KEY_TASK_NOTES, gson.toJson(immutable)).apply()
            } catch (_: Throwable) {}
        }
    }

    fun setPinnedTaskTitles(titles: Set<String>) {
        synchronized(taskPrefsLock) {
            val immutable = titles.toSet()
            cachedPinnedTasks = immutable
            _pinnedTaskTitlesFlow.value = immutable
            try {
                prefs.edit().putString(KEY_PINNED_TASKS, gson.toJson(immutable)).apply()
            } catch (_: Throwable) {}
        }
    }

    fun getAllFilterRules(): Map<String, AppFilterRule> = _filterRulesFlow.value

    fun getAppFilterRule(packageName: String): AppFilterRule {
        val canonical = canonicalFilterPackage(packageName)
        val allRules = _filterRulesFlow.value
        return allRules[canonical] ?: allRules[packageName] ?: AppFilterRule(appPackage = canonical)
    }

    fun saveAppFilterRule(rule: AppFilterRule) {
        val canonical = canonicalFilterPackage(rule.appPackage)
        val canonicalRule = if (canonical == rule.appPackage) rule else rule.copy(appPackage = canonical)
        val allRules = loadAllFilterRules().toMutableMap()
        allRules[canonical] = canonicalRule
        val json = gson.toJson(allRules)
        try {
            prefs.edit().putString(KEY_APP_FILTER_RULES, json).apply()
            scheduleAutoSnapshot()
        } catch (e: Throwable) {
            android.util.Log.e("UserPreferences", "Lỗi saveAppFilterRule: ${e.message}")
        }
        _filterRulesFlow.value = allRules
    }

    fun getRecentSenders(packageName: String): List<String> {
        val canonical = canonicalFilterPackage(packageName)
        return _recentSendersCache[canonical] ?: emptyList()
    }

    fun addRecentSender(packageName: String, senderName: String) {
        val canonical = canonicalFilterPackage(packageName)
        val cleanName = senderName.trim().take(80)
        if (cleanName.isBlank() || cleanName.length < 2) return

        // Fast-path: Check top item from in-memory cache without locking or disk reads
        val currentList = _recentSendersCache[canonical]
        if (currentList != null && currentList.isNotEmpty() && currentList[0].equals(cleanName, ignoreCase = true)) {
            return
        }

        synchronized(_recentSendersCache) {
            val existing = _recentSendersCache[canonical] ?: emptyList()
            if (existing.isNotEmpty() && existing[0].equals(cleanName, ignoreCase = true)) {
                return
            }
            val mutableList = existing.toMutableList()
            mutableList.removeAll { it.equals(cleanName, ignoreCase = true) }
            mutableList.add(0, cleanName)
            if (mutableList.size > 15) {
                mutableList.subList(15, mutableList.size).clear()
            }
            val immutableList = mutableList.toList()
            _recentSendersCache[canonical] = immutableList

            // Persist updated snapshot asynchronously to SharedPreferences
            try {
                val snapshot = HashMap<String, List<String>>(_recentSendersCache)
                prefs.edit().putString(KEY_RECENT_SENDERS, gson.toJson(snapshot)).apply()
            } catch (e: Throwable) {
                android.util.Log.e("UserPreferences", "Lỗi addRecentSender: ${e.message}")
            }
        }
    }

    fun loadSessions(): List<SummarySessionConfig> = synchronized(sessionsLock) {
        cachedSessions?.let { return@synchronized it }
        val json = try {
            prefs.getString(KEY_SUMMARY_SESSIONS, null)
        } catch (e: Throwable) {
            null
        }
        val loadedList: List<SummarySessionConfig> = if (!json.isNullOrBlank()) {
            val type = object : TypeToken<List<SummarySessionConfig>>() {}.type
            try {
                gson.fromJson(json, type) ?: emptyList()
            } catch (e: Throwable) {
                emptyList()
            }
        } else {
            emptyList()
        }

        val result = loadedList.map { s ->
            s.copy(
                promptPersonaId = if (s.promptPersonaId.isNullOrBlank()) "gentle_assistant" else s.promptPersonaId,
                customFixedContext = s.customFixedContext ?: "",
                scheduledHours = s.scheduledHours ?: emptyList(),
                aiLanguage = if (s.aiLanguage.isNullOrBlank()) "auto" else s.aiLanguage,
                whitelist = s.whitelist ?: emptySet(),
                banlist = s.banlist ?: emptySet(),
                keyPriorityIds = s.keyPriorityIds ?: emptyList(),
                customInstruction = s.customInstruction ?: "",
                iconEmoji = if (s.iconEmoji.isNullOrBlank() || s.iconEmoji.contains("?") || s.iconEmoji.length > 4) "\u26A1" else s.iconEmoji
            )
        }.toMutableList()
        val mainIndex = result.indexOfFirst { it.isMain || it.id == SummarySessionConfig.MAIN_SESSION_ID }
        if (mainIndex == -1) {
            result.add(0, SummarySessionConfig.createMainSession())
        } else {
            val existingMain = result[mainIndex]
            val safeName = if (existingMain.name.isBlank() || existingMain.name.contains("?") || existingMain.name.contains("\uFFFD")) "Phi\u00EAn ch\u00EDnh" else existingMain.name
            val safeEmoji = if (existingMain.iconEmoji.isBlank() || existingMain.iconEmoji.contains("?") || existingMain.iconEmoji.length > 4) "\u26A1" else existingMain.iconEmoji
            result[mainIndex] = existingMain.copy(
                isMain = true,
                id = SummarySessionConfig.MAIN_SESSION_ID,
                name = safeName,
                iconEmoji = safeEmoji
            )
        }

        // Migrate back to preferences if json was missing "aiLanguage" so subsequent reads have modern schema
        if (json != null && !json.contains("\"aiLanguage\"")) {
            try {
                prefs.edit().putString(KEY_SUMMARY_SESSIONS, gson.toJson(result)).apply()
            } catch (_: Throwable) {}
        }

        val sorted = result.sortedWith(
            compareByDescending<SummarySessionConfig> { it.isMain }
                .thenBy { it.createdAt }
        )
        cachedSessions = sorted
        sorted
    }

    fun saveSessions(sessions: List<SummarySessionConfig>) {
        synchronized(sessionsLock) {
            try {
                val sanitized = sessions.toMutableList()
                val mainIndex = sanitized.indexOfFirst { it.isMain || it.id == SummarySessionConfig.MAIN_SESSION_ID }
                if (mainIndex == -1) {
                    sanitized.add(0, SummarySessionConfig.createMainSession())
                }
                val sorted = sanitized.sortedWith(
                    compareByDescending<SummarySessionConfig> { it.isMain }
                        .thenBy { it.createdAt }
                )
                cachedSessions = sorted
                _sessionsFlow.value = sorted
                prefs.edit().putString(KEY_SUMMARY_SESSIONS, gson.toJson(sorted)).apply()
                scheduleAutoSnapshot()
            } catch (e: Throwable) {
                android.util.Log.e("UserPreferences", "Lỗi saveSessions: ${e.message}")
            }
        }
    }

    fun saveSession(session: SummarySessionConfig) {
        synchronized(sessionsLock) {
            val current = loadSessions().toMutableList()
            val index = current.indexOfFirst { it.id == session.id }
            if (index >= 0) {
                current[index] = session
            } else {
                current.add(session)
            }
            saveSessions(current)
        }
    }

    fun deleteSession(sessionId: String): Boolean {
        if (sessionId == SummarySessionConfig.MAIN_SESSION_ID) return false
        synchronized(sessionsLock) {
            val current = loadSessions().toMutableList()
            val removed = current.removeAll { it.id == sessionId && !it.isMain }
            if (removed) {
                saveSessions(current)
                clearQueuedPrompts(sessionId)
                if (getSelectedSessionId() == sessionId) {
                    setSelectedSessionId(SummarySessionConfig.MAIN_SESSION_ID)
                }
            }
            return removed
        }
    }

    fun getSelectedSessionId(): String = synchronized(sessionsLock) {
        cachedSelectedSessionId?.let { return@synchronized it }
        val id = try {
            prefs.getString(KEY_SELECTED_SESSION_ID, SummarySessionConfig.MAIN_SESSION_ID)
                ?: SummarySessionConfig.MAIN_SESSION_ID
        } catch (e: Throwable) {
            SummarySessionConfig.MAIN_SESSION_ID
        }
        cachedSelectedSessionId = id
        id
    }

    fun setSelectedSessionId(sessionId: String) = synchronized(sessionsLock) {
        cachedSelectedSessionId = sessionId
        try {
            prefs.edit().putString(KEY_SELECTED_SESSION_ID, sessionId).apply()
            _selectedSessionIdFlow.value = sessionId
        } catch (e: Throwable) {
            android.util.Log.e("UserPreferences", "Lỗi setSelectedSessionId: ${e.message}")
        }
    }

    private fun loadAllQueuedPrompts(): Map<String, List<String>> = synchronized(queuedPromptsLock) {
        try {
            val json = prefs.getString(KEY_QUEUED_SESSION_PROMPTS, null) ?: return emptyMap()
            if (json.isBlank()) return emptyMap()
            val type = object : TypeToken<Map<String, List<String>>>() {}.type
            val raw: Map<String, List<String>>? = gson.fromJson(json, type)
            raw?.mapValues { (_, list) ->
                list.map { it.trim() }.filter { it.isNotBlank() }.take(MAX_QUEUED_PROMPTS_PER_SESSION)
            }?.filterValues { it.isNotEmpty() } ?: emptyMap()
        } catch (e: Throwable) {
            android.util.Log.e("UserPreferences", "Lỗi đọc queued prompts: ${e.message}")
            emptyMap()
        }
    }

    private fun saveAllQueuedPromptsLocked(map: Map<String, List<String>>) {
        val cleaned = map.mapValues { (_, list) ->
            list.map { it.trim() }.filter { it.isNotBlank() }.take(MAX_QUEUED_PROMPTS_PER_SESSION)
        }.filterValues { it.isNotEmpty() }
        try {
            prefs.edit().putString(KEY_QUEUED_SESSION_PROMPTS, gson.toJson(cleaned)).apply()
            _queuedSessionPromptsFlow.value = cleaned
        } catch (e: Throwable) {
            android.util.Log.e("UserPreferences", "Lỗi lưu queued prompts: ${e.message}")
        }
    }

    fun getQueuedPrompts(sessionId: String): List<String> = synchronized(queuedPromptsLock) {
        _queuedSessionPromptsFlow.value[sessionId].orEmpty()
    }

    fun getAllQueuedPrompts(): Map<String, List<String>> = synchronized(queuedPromptsLock) {
        _queuedSessionPromptsFlow.value
    }

    fun restoreQueuedPromptsMap(restored: Map<String, List<String>>) = synchronized(queuedPromptsLock) {
        if (restored.isEmpty()) return@synchronized
        val mutable = _queuedSessionPromptsFlow.value.toMutableMap()
        for ((sid, items) in restored) {
            val cleanRestored = items.map { it.trim().take(500) }.filter { it.isNotBlank() }
            if (cleanRestored.isEmpty()) continue
            val existing = mutable[sid].orEmpty()
            val merged = (existing + cleanRestored).distinct().take(MAX_QUEUED_PROMPTS_PER_SESSION)
            mutable[sid] = merged
        }
        saveAllQueuedPromptsLocked(mutable)
    }

    fun enqueueSessionPrompt(sessionId: String, prompt: String): Int = synchronized(queuedPromptsLock) {
        val clean = prompt.trim().take(500)
        if (clean.isBlank()) return@synchronized getQueuedPrompts(sessionId).size
        val mutable = _queuedSessionPromptsFlow.value.toMutableMap()
        val list = mutable[sessionId].orEmpty().toMutableList()
        if (list.size >= MAX_QUEUED_PROMPTS_PER_SESSION) {
            list.removeAt(0)
        }
        list.add(clean)
        mutable[sessionId] = list
        saveAllQueuedPromptsLocked(mutable)
        list.size
    }

    fun removeQueuedPrompt(sessionId: String, index: Int) = synchronized(queuedPromptsLock) {
        val mutable = _queuedSessionPromptsFlow.value.toMutableMap()
        val list = mutable[sessionId].orEmpty().toMutableList()
        if (index in list.indices) {
            list.removeAt(index)
            if (list.isEmpty()) mutable.remove(sessionId) else mutable[sessionId] = list
            saveAllQueuedPromptsLocked(mutable)
        }
    }

    fun clearQueuedPrompts(sessionId: String) = synchronized(queuedPromptsLock) {
        if (!_queuedSessionPromptsFlow.value.containsKey(sessionId)) return@synchronized
        val mutable = _queuedSessionPromptsFlow.value.toMutableMap()
        mutable.remove(sessionId)
        saveAllQueuedPromptsLocked(mutable)
    }

    /**
     * Removes only the leading [consumedSnapshot] entries so any new deferred prompt added concurrently
     * while a scheduled shift is executing stays preserved for the subsequent shift.
     */
    fun consumeQueuedPrompts(sessionId: String, consumedSnapshot: List<String>) = synchronized(queuedPromptsLock) {
        if (consumedSnapshot.isEmpty()) return@synchronized
        val current = _queuedSessionPromptsFlow.value[sessionId].orEmpty()
        val remaining = com.csorca.orcaaitu.worker.WorkScheduler.consumeLeadingSnapshot(current, consumedSnapshot)
        val mutable = _queuedSessionPromptsFlow.value.toMutableMap()
        if (remaining.isEmpty()) mutable.remove(sessionId) else mutable[sessionId] = remaining
        saveAllQueuedPromptsLocked(mutable)
    }

    fun isShiftHandledForDate(dateKey: String, slotTime: String): Boolean = synchronized(shiftSlotsLock) {
        val raw = try {
            prefs.getString(KEY_COMPLETED_SHIFT_SLOTS_TODAY, null)
        } catch (_: Throwable) {
            null
        }
        com.csorca.orcaaitu.worker.WorkScheduler.isSlotCompletedInRecord(raw, dateKey, slotTime)
    }

    fun markShiftHandledForDate(dateKey: String, slotTime: String) = synchronized(shiftSlotsLock) {
        try {
            val raw = prefs.getString(KEY_COMPLETED_SHIFT_SLOTS_TODAY, null)
            val updated = com.csorca.orcaaitu.worker.WorkScheduler.addCompletedSlotToRecord(raw, dateKey, slotTime)
            prefs.edit().putString(KEY_COMPLETED_SHIFT_SLOTS_TODAY, updated).commit()
        } catch (e: Throwable) {
            android.util.Log.e("UserPreferences", "Lỗi markShiftHandledForDate: ${e.message}")
        }
    }

    fun clearHandledShiftSlotForDate(dateKey: String, slotTime: String) = synchronized(shiftSlotsLock) {
        try {
            val raw = prefs.getString(KEY_COMPLETED_SHIFT_SLOTS_TODAY, null)
            val updated = com.csorca.orcaaitu.worker.WorkScheduler.removeCompletedSlotFromRecord(raw, dateKey, slotTime)
            prefs.edit().putString(KEY_COMPLETED_SHIFT_SLOTS_TODAY, updated).apply()
        } catch (e: Throwable) {
            android.util.Log.e("UserPreferences", "Lỗi clearHandledShiftSlotForDate: ${e.message}")
        }
    }

    fun hasMigratedSchedulerV3(): Boolean = try {
        prefs.getBoolean(KEY_SCHEDULER_V3_MIGRATED, false)
    } catch (_: Throwable) {
        false
    }

    fun clearOperationalState() {
        synchronized(queuedPromptsLock) {
            if (_queuedSessionPromptsFlow.value.isNotEmpty()) {
                _queuedSessionPromptsFlow.value = emptyMap()
                prefs.edit().remove(KEY_QUEUED_SESSION_PROMPTS).commit()
            }
        }
        synchronized(shiftSlotsLock) {
            prefs.edit().remove(KEY_COMPLETED_SHIFT_SLOTS_TODAY).commit()
        }
        _recentSendersCache.clear()
        synchronized(taskPrefsLock) {
            cachedTaskNotes = emptyMap()
            cachedPinnedTasks = emptySet()
            _pinnedTaskTitlesFlow.value = emptySet()
            prefs.edit()
                .remove(KEY_RECENT_SENDERS)
                .remove(KEY_HAS_UNREAD_SUMMARY)
                .remove(KEY_TASK_NOTES)
                .remove(KEY_PINNED_TASKS)
                .commit()
        }
        _hasUnreadSummaryFlow.value = false
    }

    fun factoryResetAllPreferences(context: Context) {
        cancelPendingAutoSnapshot()
        try {
            val oldPath = getWallpaperPath()
            if (!oldPath.isNullOrBlank()) {
                val f = java.io.File(oldPath)
                if (f.exists()) f.delete()
            }
        } catch (_: Throwable) {}

        synchronized(sessionsLock) {
            cachedSessions = null
            cachedSelectedSessionId = null
        }
        synchronized(taskPrefsLock) {
            cachedTaskNotes = emptyMap()
            cachedPinnedTasks = emptySet()
        }
        _recentSendersCache.clear()

        prefs.edit().clear().commit()

        _keyPoolFlow.value = emptyList()
        _aiSourceModeFlow.value = getAiSourceMode()
        _proxyAccessCodeFlow.value = ""
        _proxyQuotaFlow.value = null
        _zaloEnabledFlow.value = isZaloEnabled()
        _telegramEnabledFlow.value = isTelegramEnabled()
        _messengerEnabledFlow.value = isMessengerEnabled()
        _customFixedContextFlow.value = getCustomFixedContext()
        _scheduledHoursFlow.value = getScheduledHours()
        _promptPersonaFlow.value = getPromptPersona()
        _userTimezoneFlow.value = getUserTimezone()
        _recentSummaryContextEnabledFlow.value = isRecentSummaryContextEnabled()
        _longTermTasksContextEnabledFlow.value = isLongTermTasksContextEnabled()
        _wallpaperPathFlow.value = null
        _wallpaperModeFlow.value = getWallpaperMode()
        _selectedThemeFlow.value = getSelectedTheme()
        _useCustomWallpaperFlow.value = false
        _wallpaperAvgColorFlow.value = 0
        _bubbleDisplayModeFlow.value = getBubbleDisplayMode()
        _hasUnreadSummaryFlow.value = false
        _filterRulesFlow.value = emptyMap()
        _sessionsFlow.value = loadSessions()
        _selectedSessionIdFlow.value = getSelectedSessionId()
        _queuedSessionPromptsFlow.value = emptyMap()
        _appLanguageFlow.value = getAppLanguage()
        _aiLanguageFlow.value = getAiLanguage()
        _assistantThinkingLevelFlow.value = getAssistantThinkingLevel()
        _summaryStatusBarNotifFlow.value = isSummaryStatusBarNotificationEnabled()
        _contextualMemoryEnabledFlow.value = isContextualMemoryRollupEnabled()
        _shakeToWakeEnabledFlow.value = isShakeToWakeEnabled()
        _screenAgentEnabledFlow.value = isScreenAgentEnabled()
        _screenAgentTtsEnabledFlow.value = isScreenAgentTtsEnabled()
        _screenAgentWakeWordFlow.value = getScreenAgentWakeWord()
        _pinnedTaskTitlesFlow.value = emptySet()
    }

    fun markSchedulerV3Migrated() {
        try {
            prefs.edit().putBoolean(KEY_SCHEDULER_V3_MIGRATED, true).commit()
        } catch (e: Throwable) {
            android.util.Log.e("UserPreferences", "Lỗi markSchedulerV3Migrated: ${e.message}")
        }
    }

    fun getSelectedSession(): SummarySessionConfig = synchronized(sessionsLock) {
        val selectedId = getSelectedSessionId()
        val all = loadSessions()
        all.find { it.id == selectedId }
            ?: all.firstOrNull { it.isMain }
            ?: SummarySessionConfig.createMainSession()
    }

    fun getAppLanguage(): AppLanguage {
        val code = prefs.getString(KEY_APP_LANGUAGE, AppLanguage.VIETNAMESE.code)
        return AppLanguage.fromCode(code)
    }

    fun setAppLanguage(language: AppLanguage) {
        try {
            prefs.edit().putString(KEY_APP_LANGUAGE, language.code).apply()
            _appLanguageFlow.value = language
            scheduleAutoSnapshot()
        } catch (e: Throwable) {
            android.util.Log.e("UserPreferences", "Lỗi setAppLanguage: ${e.message}")
        }
    }

    fun getAiLanguage(): AiLanguage {
        val code = prefs.getString(KEY_AI_LANGUAGE, AiLanguage.AUTO.code)
        return AiLanguage.fromCode(code)
    }

    fun setAiLanguage(language: AiLanguage) {
        try {
            prefs.edit().putString(KEY_AI_LANGUAGE, language.code).apply()
            _aiLanguageFlow.value = language
            scheduleAutoSnapshot()
        } catch (e: Throwable) {
            android.util.Log.e("UserPreferences", "Lỗi setAiLanguage: ${e.message}")
        }
    }

    fun getEffectiveAiLanguage(): AppLanguage {
        return getAiLanguage().resolve(getAppLanguage())
    }

    companion object {
        private val HOUR_FORMAT_REGEX = Regex("^([01]?[0-9]|2[0-3]):[0-5][0-9]$")
        private const val PREFS_FILENAME = "aitu_secure_prefs"
        private const val KEY_APP_LANGUAGE = "key_app_language"
        private const val KEY_AI_LANGUAGE = "key_ai_language"
        private const val KEY_SUMMARY_SESSIONS = "key_summary_sessions"
        private const val KEY_SELECTED_SESSION_ID = "key_selected_session_id"
        private const val KEY_GEMINI_API_KEY = "key_gemini_api_key"
        private const val KEY_API_KEY_POOL = "key_api_key_pool"
        private const val KEY_APP_ZALO = "key_app_zalo"
        private const val KEY_APP_TELEGRAM = "key_app_telegram"
        private const val KEY_APP_MESSENGER = "key_app_messenger"
        private const val KEY_APP_FILTER_RULES = "key_app_filter_rules"
        private const val KEY_RECENT_SENDERS = "key_recent_senders"
        private const val KEY_CUSTOM_FIXED_CONTEXT = "key_custom_fixed_context"
        private const val KEY_SCHEDULED_HOURS = "key_scheduled_hours"
        private const val KEY_PROMPT_PERSONA = "key_prompt_persona"
        private const val KEY_INTRO_DISMISSED = "key_intro_dismissed"
        private const val KEY_PERMISSION_BANNER_DISMISSED = "key_permission_banner_dismissed"
        private const val KEY_USER_TIMEZONE = "key_user_timezone"
        private const val KEY_RECENT_SUMMARY_CONTEXT = "key_recent_summary_context"
        private const val KEY_LONG_TERM_TASKS_CONTEXT = "key_long_term_tasks_context"
        private const val KEY_WALLPAPER_PATH = "key_wallpaper_path"
        private const val KEY_WALLPAPER_MODE = "key_wallpaper_mode"
        private const val KEY_SELECTED_THEME = "key_selected_theme"
        private const val KEY_USE_CUSTOM_WALLPAPER = "key_use_custom_wallpaper"
        private const val KEY_WALLPAPER_AVG_COLOR = "key_wallpaper_avg_color"
        private const val KEY_SUMMARY_STATUS_BAR_NOTIF = "key_summary_status_bar_notif"
        private const val KEY_BUBBLE_DISPLAY_MODE = "key_bubble_display_mode"
        private const val KEY_SHAKE_TO_WAKE = "key_shake_to_wake"
        private const val KEY_SCREEN_AGENT_ENABLED = "key_screen_agent_enabled"
        private const val KEY_SCREEN_AGENT_TTS_ENABLED = "key_screen_agent_tts_enabled"
        private const val KEY_SCREEN_AGENT_WAKE_WORD = "key_screen_agent_wake_word"
        private const val KEY_HAS_UNREAD_SUMMARY = "key_has_unread_summary"
        private const val KEY_FLOATING_BUBBLE_ENABLED = "key_floating_bubble_enabled"
        private const val KEY_TASK_NOTES = "key_task_notes"
        private const val KEY_PINNED_TASKS = "key_pinned_tasks"
        private const val KEY_ASSISTANT_THINKING_LEVEL = "key_assistant_thinking_level"
        private const val KEY_CONTEXTUAL_MEMORY_ENABLED = "key_contextual_memory_enabled"
        private const val KEY_AI_SOURCE_MODE = "key_ai_source_mode"
        private const val KEY_PROXY_ACCESS_CODE = "key_proxy_access_code"
        private const val KEY_PROXY_CLIENT_ID = "key_proxy_client_id"
        private const val KEY_PROXY_QUOTA_CACHE = "key_proxy_quota_cache"
        private const val KEY_QUEUED_SESSION_PROMPTS = "key_queued_session_prompts"
        private const val MAX_QUEUED_PROMPTS_PER_SESSION = 8
        private const val KEY_COMPLETED_SHIFT_SLOTS_TODAY = "key_completed_shift_slots_today"
        private const val KEY_SCHEDULER_V3_MIGRATED = "key_scheduler_v3_migrated"

        const val PACKAGE_ZALO = "com.zing.zalo"
        const val PACKAGE_TELEGRAM = "org.telegram.messenger"
        const val PACKAGE_TELEGRAM_WEB = "org.telegram.messenger.web"
        const val PACKAGE_TELEGRAM_X = "org.thunderdog.challegram"
        const val PACKAGE_MESSENGER = "com.facebook.orca"
        const val PACKAGE_MESSENGER_LITE = "com.facebook.mlite"

        fun canonicalFilterPackage(packageName: String): String {
            return when (packageName) {
                PACKAGE_TELEGRAM, PACKAGE_TELEGRAM_WEB, PACKAGE_TELEGRAM_X -> PACKAGE_TELEGRAM
                PACKAGE_MESSENGER, PACKAGE_MESSENGER_LITE -> PACKAGE_MESSENGER
                else -> packageName
            }
        }

        @Volatile
        private var INSTANCE: UserPreferences? = null

        fun getInstance(context: Context): UserPreferences {
            return INSTANCE ?: synchronized(this) {
                val instance = UserPreferences(context.applicationContext)
                INSTANCE = instance
                instance
            }
        }
    }
}
