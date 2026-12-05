package com.csorca.orcaaitu.domain.ai

import android.content.Context
import android.util.Log
import com.csorca.orcaaitu.data.preferences.AssistantThinkingLevel
import com.csorca.orcaaitu.data.preferences.SummarySessionConfig
import com.csorca.orcaaitu.data.preferences.UserPreferences
import com.csorca.orcaaitu.data.remote.ApiKeyConfig
import com.csorca.orcaaitu.data.remote.ManagedProxyClient
import com.csorca.orcaaitu.data.remote.ProxyExecutionConfig
import com.csorca.orcaaitu.data.remote.ProxyRoundContext
import com.csorca.orcaaitu.data.remote.ProxyServiceException
import com.csorca.orcaaitu.data.remote.RateLimitDetector
import com.csorca.orcaaitu.data.remote.StreamUiEvent
import com.csorca.orcaaitu.data.remote.StreamingAiClient
import com.csorca.orcaaitu.data.remote.UniversalAiClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Strict FIFO Sequential AI Execution Queue with Priority Key Resolution.
 * Guarantees that:
 * 1. AI calls NEVER run concurrently (protects against rate limits, memory spikes, and device battery drain).
 * 2. Requests are processed First-In-First-Out (FIFO).
 * 3. Simultaneous requests are prioritized by session creation time (earlier created session runs first).
 * 4. Each session resolves its preferred API keys in priority order (Priority 1 -> Priority 2 -> ... -> Fallbacks).
 */
object SequentialAiQueue {

    private const val TAG = "SequentialAiQueue"

    private val executionMutex = Mutex()
    private val client = UniversalAiClient()
    private val proxyClient = ManagedProxyClient()

    /**
     * Enqueues an AI summary request for a given session and waits for its sequential execution.
     * Uses Mutex to ensure requests are processed sequentially (Strict FIFO).
     * Supports optional [onTokenDelta] streaming callback for real-time word-by-word token delivery.
     */
    suspend fun execute(
        context: Context,
        session: SummarySessionConfig,
        prompt: String,
        onTokenDelta: ((String) -> Unit)? = null,
        onStatusUpdate: ((String) -> Unit)? = null,
        proxyConfig: ProxyExecutionConfig? = null,
        proxyRoundContext: ProxyRoundContext? = null,
        onThinkingHeartbeat: (() -> Unit)? = null,
        thinkingLevelOverride: AssistantThinkingLevel? = null,
        forceStream: Boolean = false
    ): Result<Pair<String, ApiKeyConfig>> {
        val userPrefs = UserPreferences.getInstance(context)
        val effectiveProxyConfig = proxyConfig ?: if (userPrefs.isManagedCodeMode()) userPrefs.getProxyExecutionConfig() else null
        val globalKeyPool = userPrefs.getKeyPool()

        // 1. Resolve prioritized keys for this session unless executing via Managed Code Proxy
        val resolvedKeys = if (effectiveProxyConfig == null) {
            resolveKeysForSession(session, globalKeyPool)
        } else {
            emptyList()
        }
        if (effectiveProxyConfig == null && resolvedKeys.none { it.isEnabled && it.rawKey.isNotBlank() }) {
            return Result.failure(
                IllegalArgumentException("Chưa cấu hình API Key nào hoặc các Key đang bị vô hiệu hóa trong Key Pool.")
            )
        }

        val requestedAt = System.currentTimeMillis()
        Log.i(TAG, "[AI Queue Enqueued] Session: '${session.name}' (ID: ${session.id}, Created: ${session.createdAt}, ReqAt: $requestedAt)")

        // 2. Acquire execution lock sequentially (Strict FIFO)
        return executionMutex.withLock {
            Log.i(TAG, "[AI Queue Running] Session: '${session.name}' acquired execution lock. ProxyMode=${effectiveProxyConfig != null}, Resolved keys: ${resolvedKeys.size}")
            try {
                if (effectiveProxyConfig != null) {
                    val thinkingLevel = thinkingLevelOverride ?: userPrefs.getAssistantThinkingLevel()
                    if (onTokenDelta != null || forceStream) {
                        var lastStreamErr: Throwable? = null
                        for (attempt in 0..1) {
                            val (turnId, round) = if (attempt == 0) {
                                proxyRoundContext?.resolveRound2Args()
                                    ?: (java.util.UUID.randomUUID().toString() to "direct")
                            } else {
                                onStatusUpdate?.invoke("🔄 Luồng phản hồi chưa hoàn tất, đang tự thử lại...")
                                java.util.UUID.randomUUID().toString() to "direct"
                            }
                            val rawContentAcc = StringBuilder()
                            var usedKeyConfig: ApiKeyConfig? = null
                            var completedFullContent = ""
                            var hasNotifiedStarted = false
                            var hasNotifiedThinking = false

                            try {
                                proxyClient.streamChat(
                                    config = effectiveProxyConfig,
                                    prompt = prompt,
                                    thinkingLevel = thinkingLevel,
                                    turnId = turnId,
                                    round = round,
                                    fixedSession = proxyRoundContext?.isFixedSession == true
                                ).collect { event ->
                                    when (event) {
                                        is StreamUiEvent.Started -> {
                                            onThinkingHeartbeat?.invoke()
                                            if (!hasNotifiedStarted && !hasNotifiedThinking && rawContentAcc.isEmpty()) {
                                                hasNotifiedStarted = true
                                                onStatusUpdate?.invoke("🤖 Đang kết nối kênh AI...")
                                            }
                                        }
                                        is StreamUiEvent.ThoughtDelta -> {
                                            onThinkingHeartbeat?.invoke()
                                            if (!hasNotifiedThinking && rawContentAcc.isEmpty()) {
                                                hasNotifiedThinking = true
                                                onStatusUpdate?.invoke("🧠 AI đang suy nghĩ...")
                                            }
                                        }
                                        is StreamUiEvent.ContentDelta -> {
                                            rawContentAcc.append(event.text)
                                            onTokenDelta?.invoke(event.text)
                                        }
                                        is StreamUiEvent.Complete -> {
                                            usedKeyConfig = event.usedKey
                                            completedFullContent = event.fullContent
                                        }
                                        is StreamUiEvent.Error -> throw event.throwable
                                        else -> {}
                                    }
                                }

                                val finalOutput = completedFullContent.ifBlank { rawContentAcc.toString() }
                                if (finalOutput.isBlank()) {
                                    throw java.io.IOException("AI trả về nội dung rỗng")
                                }
                                val finalUsedKey = usedKeyConfig ?: ApiKeyConfig(
                                    provider = com.csorca.orcaaitu.data.remote.AiProviderType.OPENROUTER,
                                    rawKey = "managed-code-proxy",
                                    modelName = "cloud-proxy",
                                    endpointUrl = ManagedProxyClient.DEFAULT_PROXY_BASE_URL
                                )
                                return@withLock Result.success(Pair(finalOutput, finalUsedKey))
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: ProxyServiceException) {
                                return@withLock Result.failure(e)
                            } catch (t: Throwable) {
                                lastStreamErr = t
                                Log.w(TAG, "[AI Queue Proxy Stream attempt ${attempt + 1} failed]: ${t.message}")
                                if (attempt == 1) break
                            }
                        }
                        return@withLock Result.failure(lastStreamErr ?: java.io.IOException("Lỗi luồng Cloud Proxy"))
                    } else {
                        val (turnId, round) = proxyRoundContext?.resolveRound2Args()
                            ?: (java.util.UUID.randomUUID().toString() to "direct")
                        return@withLock proxyClient.executeNonStream(
                            config = effectiveProxyConfig,
                            prompt = prompt,
                            thinkingLevel = thinkingLevel,
                            turnId = turnId,
                            round = round,
                            fixedSession = proxyRoundContext?.isFixedSession == true
                        )
                    }
                }

                if (onTokenDelta != null || forceStream) {
                    val streamingClient = StreamingAiClient()
                    val thinkingLevel = thinkingLevelOverride ?: userPrefs.getAssistantThinkingLevel()
                    val rawContentAcc = StringBuilder()
                    var usedKeyConfig: ApiKeyConfig? = null
                    var completedFullContent = ""
                    var hasNotifiedStarted = false
                    var hasNotifiedThinking = false

                    try {
                        val streamFlow = streamingClient.streamWithSpikeRacing(
                            keyPool = resolvedKeys,
                            prompt = prompt,
                            thinkingLevel = thinkingLevel
                        )
                        streamFlow.collect { event ->
                            when (event) {
                                is StreamUiEvent.Started -> {
                                    onThinkingHeartbeat?.invoke()
                                    if (!hasNotifiedStarted && !hasNotifiedThinking && rawContentAcc.isEmpty()) {
                                        hasNotifiedStarted = true
                                        onStatusUpdate?.invoke("🤖 Đang kết nối kênh AI...")
                                    }
                                }
                                is StreamUiEvent.ThoughtDelta -> {
                                    onThinkingHeartbeat?.invoke()
                                    if (!hasNotifiedThinking && rawContentAcc.isEmpty()) {
                                        hasNotifiedThinking = true
                                        onStatusUpdate?.invoke("🧠 AI đang suy nghĩ...")
                                    }
                                }
                                is StreamUiEvent.ContentDelta -> {
                                    rawContentAcc.append(event.text)
                                    onTokenDelta?.invoke(event.text)
                                }
                                is StreamUiEvent.Complete -> {
                                    usedKeyConfig = event.usedKey
                                    completedFullContent = event.fullContent
                                }
                                is StreamUiEvent.SpikeDetected -> {
                                    if (event.isInFlightReset) {
                                        rawContentAcc.setLength(0)
                                        hasNotifiedStarted = false
                                        hasNotifiedThinking = false
                                    }
                                    val statusMsg = "Key ${event.failedKeyIndex} ${event.failureReason} ➜ Đang kết nối Key ${event.backupKeyIndex}"
                                    onStatusUpdate?.invoke(statusMsg)
                                }
                                is StreamUiEvent.Error -> {
                                    throw event.throwable
                                }
                            }
                        }
                        val finalUsedKey = usedKeyConfig ?: resolvedKeys.first()
                        val finalOutput = completedFullContent.ifBlank { rawContentAcc.toString() }
                        if (finalOutput.isBlank()) {
                            throw java.io.IOException("AI trả về nội dung rỗng")
                        }
                        val finalResult = Result.success(Pair(finalOutput, finalUsedKey))
                        Log.i(TAG, "[AI Queue Streaming Completed] Session: '${session.name}' succeeded with key: ${finalUsedKey.provider.displayName} (${finalUsedKey.modelName})")
                        finalResult
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Throwable) {
                        Log.w(TAG, "[AI Queue Streaming Failed] Session: '${session.name}' stream failed, evaluating fallback: ${e.message}")
                        if (RateLimitDetector.isRateLimit(e)) {
                            Log.w(TAG, "[AI Queue 429 Suppressed] Toàn bộ API Key đã cạn hoặc Key đơn bị 429 - Dừng ngay không thử lại batch.")
                            return@withLock Result.failure(e)
                        }
                        client.executeWithFailover(resolvedKeys, prompt)
                    }
                } else {
                    val result = client.executeWithFailover(resolvedKeys, prompt)
                    if (result.isSuccess) {
                        val (_, usedKey) = result.getOrThrow()
                        Log.i(TAG, "[AI Queue Completed] Session: '${session.name}' succeeded with key: ${usedKey.provider.displayName} (${usedKey.modelName})")
                    } else {
                        Log.w(TAG, "[AI Queue Failed] Session: '${session.name}' failed all keys: ${result.exceptionOrNull()?.message}")
                    }
                    result
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                Log.e(TAG, "[AI Queue Error] Session: '${session.name}' unhandled error: ${e.message}", e)
                Result.failure(e)
            } finally {
                Log.i(TAG, "[AI Queue Released] Session: '${session.name}' released execution lock.")
            }
        }
    }

    /**
     * Resolves and sorts the keys for a session based on its keyPriorityIds:
     * - Keys matching keyPriorityIds come first in the exact priority order.
     * - Any remaining active keys in the global pool act as fallback.
     * - If keyPriorityIds is empty, uses global pool order.
     */
    fun resolveKeysForSession(
        session: SummarySessionConfig,
        globalPool: List<ApiKeyConfig>
    ): List<ApiKeyConfig> {
        val activeKeys = globalPool.filter { it.isEnabled && it.rawKey.isNotBlank() }
        if (session.keyPriorityIds.isEmpty()) {
            return activeKeys
        }

        val prioritized = mutableListOf<ApiKeyConfig>()
        // Add keys explicitly configured in priority order
        for (id in session.keyPriorityIds) {
            val key = activeKeys.find { it.id == id }
            if (key != null && key !in prioritized) {
                prioritized.add(key)
            }
        }
        // Add remaining active keys as failover backups
        for (key in activeKeys) {
            if (key !in prioritized) {
                prioritized.add(key)
            }
        }
        return prioritized
    }

    /**
     * Orders a list of sessions for sequential batch execution (e.g. at a scheduled time slot).
     * The main session executes first, followed by sessions ordered by createdAt ascending.
     */
    fun orderSessionsForBatch(sessions: List<SummarySessionConfig>): List<SummarySessionConfig> {
        return sessions.sortedWith(
            compareByDescending<SummarySessionConfig> { it.isMain }
                .thenBy { it.createdAt }
        )
    }
}
