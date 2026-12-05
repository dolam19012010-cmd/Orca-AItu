package com.csorca.orcaaitu.domain.assistant

import android.util.Log
import com.csorca.orcaaitu.data.remote.AiProviderType
import com.csorca.orcaaitu.data.remote.ApiKeyConfig
import com.csorca.orcaaitu.data.remote.ManagedProxyClient
import com.csorca.orcaaitu.data.remote.ProxyErrorCode
import com.csorca.orcaaitu.data.remote.ProxyExecutionConfig
import com.csorca.orcaaitu.data.remote.ProxyRoundContext
import com.csorca.orcaaitu.data.remote.ProxyServiceException
import com.csorca.orcaaitu.data.remote.UniversalAiClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject

/**
 * Stage 2: Round1Router (Sub-ground lightweight model call).
 *
 * Runs completely hidden from the user interface.
 * Analyzes user prompt against lightweight catalog and 24h notification summary,
 * selecting relevant note IDs and sender filters.
 *
 * RESILIENCE INVARIANTS:
 * 1. Coroutine cancellation cleanly propagates (re-throws CancellationException).
 * 2. Robust JSON parsing: handles markdown code fences, embedded JSON, and loose text.
 * 3. Intelligent fallback: if AI fails, errors, or produces invalid output,
 *    heuristically matches keywords from user prompt against catalog titles.
 * 4. Bogus ID prevention: filters selected note IDs against actual catalog items.
 */
open class Round1Router(
    private val aiClient: UniversalAiClient = UniversalAiClient(),
    private val aiCaller: (suspend (keyPool: List<ApiKeyConfig>, prompt: String) -> Result<Pair<String, ApiKeyConfig>>)? = null,
    private val proxyClient: ManagedProxyClient = ManagedProxyClient()
) {

    companion object {
        private const val TAG = "Round1Router"
        private val COMBINING_MARKS_REGEX = Regex("\\p{InCombiningDiacriticalMarks}+")
        private val DELETE_MSG_TAG_REGEX = Regex("""\[DELETE_MSG\s*[:|]\s*([0-9,\s|]+)\]""", RegexOption.IGNORE_CASE)
        private val DELETE_FUNC_REGEX = Regex("""delete_spam\s*\(\s*(?:ids\s*=\s*)?\[?([0-9,\s]+)\]?\s*\)""", RegexOption.IGNORE_CASE)
        private val SPLIT_PIPE_COMMA_SPACE_REGEX = Regex("""[,\s|]+""")
        private val SPLIT_COMMA_SPACE_REGEX = Regex("""[,\s]+""")
        private val LOOSE_NOTE_ID_REGEX = Regex("""(?:id|ghi chú|note)\s*[:#]?\s*(\d+)""", RegexOption.IGNORE_CASE)
        private val NON_ALNUM_SPACE_REGEX = Regex("""[^\p{L}\p{N}\s]""")
        private val MULTI_SPACE_REGEX = Regex("""\s+""")

        fun normalizeVietnamese(text: String): String {
            val nfd = java.text.Normalizer.normalize(text.lowercase(), java.text.Normalizer.Form.NFD)
            return nfd.replace(COMBINING_MARKS_REGEX, "")
                .replace('đ', 'd').replace('Đ', 'D')
                .trim()
        }
    }

    open suspend fun route(
        userPrompt: String,
        packagedContext: PackagedContext,
        keyPool: List<ApiKeyConfig>
    ): Round1Decision = executeRoute(userPrompt, packagedContext, keyPool, null, null)

    suspend fun routeWithProxy(
        userPrompt: String,
        packagedContext: PackagedContext,
        keyPool: List<ApiKeyConfig>,
        proxyConfig: ProxyExecutionConfig?,
        proxyRoundContext: ProxyRoundContext?
    ): Round1Decision {
        return if (proxyConfig == null) {
            route(userPrompt, packagedContext, keyPool)
        } else {
            executeRoute(userPrompt, packagedContext, keyPool, proxyConfig, proxyRoundContext)
        }
    }

    private suspend fun executeRoute(
        userPrompt: String,
        packagedContext: PackagedContext,
        keyPool: List<ApiKeyConfig>,
        proxyConfig: ProxyExecutionConfig?,
        proxyRoundContext: ProxyRoundContext?
    ): Round1Decision {
        val validCatalogIds = packagedContext.catalogItems.map { it.id }.toSet()

        // If catalog is completely empty and no recent notifications, skip AI call
        if (packagedContext.catalogItems.isEmpty() &&
            packagedContext.notificationSummarySnippet.contains("Không có thông báo")
        ) {
            return Round1Decision(
                neededNoteIds = emptyList(),
                senderFilter = emptyList(),
                reasoning = "Danh mục trống và không có thông báo gần đây",
                rawAiResponse = ""
            )
        }

        val promptForRouter = buildRouterPrompt(userPrompt, packagedContext)
        val prioritizedKeyPool = sortKeyPoolForRound1(keyPool)

        val rawResponse = try {
            val result = if (aiCaller != null) {
                aiCaller.invoke(prioritizedKeyPool, promptForRouter)
            } else if (proxyConfig != null) {
                val roundCtx = proxyRoundContext ?: ProxyRoundContext()
                val (turnId, round) = roundCtx.round1RequestArgs()
                val res = withTimeoutOrNull(45_000L) {
                    proxyClient.executeNonStream(
                        config = proxyConfig,
                        prompt = promptForRouter,
                        turnId = turnId,
                        round = round,
                        fixedSession = roundCtx.isFixedSession
                    )
                }
                if (res?.isSuccess == true) {
                    roundCtx.round1CommittedOnProxy = true
                }
                res
            } else {
                withTimeoutOrNull(15_000L) {
                    aiClient.executeWithFailover(prioritizedKeyPool, promptForRouter)
                }
            }
            if (result == null) {
                Log.w(TAG, "Round 1 AI call timed out. Falling back to local heuristic...")
                return buildLocalFallbackDecision(userPrompt, packagedContext, "Vòng 1 vượt quá thời gian chờ, dùng bộ lọc từ khóa cục bộ")
            } else if (result.isSuccess) {
                result.getOrNull()?.first.orEmpty()
            } else {
                val errThrowable = result.exceptionOrNull()
                if (errThrowable is ProxyServiceException && (
                        errThrowable.errorCode == ProxyErrorCode.ACCESS_CODE_REQUIRED ||
                        errThrowable.errorCode == ProxyErrorCode.SERVICE_LOCKED ||
                        errThrowable.errorCode == ProxyErrorCode.DAILY_QUOTA_EXCEEDED
                    )
                ) {
                    throw errThrowable
                }
                val err = errThrowable?.message ?: "Unknown router failure"
                Log.w(TAG, "Round 1 AI call failed: $err. Falling back to local heuristic...")
                ""
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: ProxyServiceException) {
            throw e
        } catch (t: Throwable) {
            Log.e(TAG, "Round 1 unexpected error: ${t.message}", t)
            ""
        }

        // Parse response or fallback
        val decision = parseRouterResponse(rawResponse, userPrompt, packagedContext, validCatalogIds)
        Log.i(TAG, "Round 1 decision: neededNotes=${decision.neededNoteIds}, senders=${decision.senderFilter}, reasoning='${decision.reasoning}'")
        return decision
    }

    /**
     * Prioritizes fast, lightweight models at the head of the Round 1 list.
     * Round 1 only selects catalog note IDs and message spam filters;
     * fast execution avoids blocking UI transitions.
     */
    internal fun sortKeyPoolForRound1(keyPool: List<ApiKeyConfig>): List<ApiKeyConfig> {
        return keyPool.sortedWith(
            compareBy<ApiKeyConfig> { config ->
                val model = config.modelName.lowercase()
                when {
                    // Priority 0: Ultra-lightweight Gemini Flash-Lite
                    model.contains("flash-lite") -> 0
                    // Priority 1: 8B Instant models or Groq 8B
                    model.contains("8b-instant") || (config.provider == AiProviderType.GROQ && (model.contains("8b") || model.contains("instant"))) -> 1
                    // Priority 2: Mistral Small
                    model.contains("mistral-small") -> 2
                    // Priority 3: Other 1B - 8B parameter models
                    model.contains("8b") || model.contains("7b") || model.contains("3b") || model.contains("1b") -> 3
                    // Priority 4: Gemini Flash models (not Pro)
                    model.contains("flash") && !model.contains("pro") -> 4
                    // Priority 5: Groq LPU models
                    config.provider == AiProviderType.GROQ -> 5
                    // Priority 6: Other small/mini/haiku models
                    model.contains("small") || model.contains("mini") || model.contains("haiku") -> 6
                    // Priority 20: Heavy Reasoning models (DeepSeek R1, OpenAI o1/o3) - placed at the tail
                    model.contains("r1") || model.contains("reasoner") || model.contains("o1") || model.contains("o3") -> 20
                    // Priority 21: Pro / Ultra heavy models
                    model.contains("pro") || model.contains("ultra") || model.contains("nemotron") -> 21
                    // Priority 10: Default standard models
                    else -> 10
                }
            }
        )
    }

    private fun buildRouterPrompt(userPrompt: String, packagedContext: PackagedContext): String {
        return buildString {
            appendLine("Bạn là Bộ điều hướng bối cảnh (Context Router) chạy ngầm của AItu.")
            appendLine("Nhiệm vụ: Phân tích yêu cầu người dùng cùng với danh mục ghi chú và tổng quan tin nhắn để quyết định xem có cần truy xuất nội dung ghi chú cụ thể (noteIds), lọc tin nhắn của người gửi nào, hoặc phát hiện tin nhắn rác để xóa.")
            appendLine()
            appendLine("QUY TẮC BẮT BUỘC:")
            appendLine("1. Chỉ chọn noteId nếu câu hỏi của người dùng thực sự liên quan hoặc nhắc đến ghi chú đó.")
            appendLine("2. ĐẶC BIỆT: Nếu câu hỏi hoặc yêu cầu của người dùng có chủ đề, từ khóa hoặc ý định trùng khớp/tương đồng với tiêu đề hoặc nội dung gợi ý của bất kỳ ghi chú nào trong danh mục (ví dụ người dùng hỏi về 'quay chụp bóng đá', 'kinh nghiệm quay chụp' hoặc 'Tip đi làm quay chụp bóng đá'), BẮT BUỘC phải đưa noteId đó vào 'neededNoteIds' để trích xuất nội dung thực tế trên máy, kể cả khi người dùng không viết rõ từ 'ghi chú'.")
            appendLine("3. Chỉ dùng ID có thực trong danh mục bên dưới. KHÔNG tự bịa ID.")
            appendLine("4. PHÁT HIỆN & XÓA TIN NHẮN RÁC (SPAM): Nếu trong danh sách tin nhắn có tin nhắn quảng cáo rác, vay tiền, cờ bạc lừa đảo, hãy đưa danh sách vé ID tạm [1], [2]... vào mảng 'deleteSpamTicketIds'. Nếu không có tin rác cần xóa, để mảng này rỗng [].")
            appendLine("5. Nếu câu hỏi hoàn toàn chung chung và không liên quan gì đến danh mục ghi chú (ví dụ: chào hỏi, hỏi kiến thức chung, dịch thuật), trả về neededNoteIds là [].")
            appendLine("6. Trả về DUY NHẤT một đối tượng JSON hợp lệ theo cấu trúc sau (không kèm lời giải thích thừa ngoài JSON):")
            appendLine("```json")
            appendLine("{")
            appendLine("  \"neededNoteIds\": [1, 2],")
            appendLine("  \"senderFilter\": [\"tên người gửi nếu cần\"],")
            appendLine("  \"deleteSpamTicketIds\": [3, 4],")
            appendLine("  \"reasoning\": \"lý do ngắn gọn\"")
            appendLine("}")
            appendLine("```")
            appendLine()
            appendLine(packagedContext.fullOverviewPrompt)
        }
    }

    private fun parseRouterResponse(
        rawResponse: String,
        userPrompt: String,
        packagedContext: PackagedContext,
        validCatalogIds: Set<Long>
    ): Round1Decision {
        if (rawResponse.isBlank()) {
            return fallbackHeuristicDecision(userPrompt, packagedContext, validCatalogIds, "AI không phản hồi, dùng bộ lọc từ khóa cục bộ")
        }

        try {
            val jsonString = extractJsonSubstring(rawResponse)
            val jsonObject = JSONObject(jsonString)

            val neededIds = mutableListOf<Long>()
            val jsonArray = jsonObject.optJSONArray("neededNoteIds")
            if (jsonArray != null) {
                for (i in 0 until jsonArray.length()) {
                    val id = jsonArray.optLong(i, -1L)
                    if (id > 0 && validCatalogIds.contains(id)) {
                        neededIds.add(id)
                    }
                }
            }

            val senders = mutableListOf<String>()
            val sendersArray = jsonObject.optJSONArray("senderFilter")
            if (sendersArray != null) {
                for (i in 0 until sendersArray.length()) {
                    val s = sendersArray.optString(i, "").trim()
                    if (s.isNotBlank()) {
                        senders.add(s)
                    }
                }
            }

            val deleteSpamIds = extractDeleteSpamIds(rawResponse, jsonObject)

            val reasoning = jsonObject.optString("reasoning", "").trim()

            // If JSON was parsed but no note IDs found, do a quick heuristic check
            // to ensure we didn't miss an obvious title mention
            val combinedIds = if (neededIds.isEmpty()) {
                heuristicMatchNoteIds(userPrompt, packagedContext, validCatalogIds)
            } else {
                neededIds
            }

            return Round1Decision(
                neededNoteIds = combinedIds.distinct(),
                senderFilter = senders.distinct(),
                reasoning = reasoning.ifBlank { "Đã phân tích bối cảnh tự động" },
                rawAiResponse = rawResponse,
                deleteSpamTicketIds = deleteSpamIds.distinct()
            )
        } catch (e: Exception) {
            Log.w(TAG, "Failed to parse JSON from Round 1 response: ${e.message}. Attempting regex fallback...")
            return parseLooseTextOrFallback(rawResponse, userPrompt, packagedContext, validCatalogIds)
        }
    }

    private fun extractDeleteSpamIds(rawResponse: String, jsonObject: JSONObject?): List<Int> {
        val deleteSpamIds = mutableListOf<Int>()

        // 1. JSON array parsing
        if (jsonObject != null) {
            val spamArray = jsonObject.optJSONArray("deleteSpamTicketIds")
                ?: jsonObject.optJSONArray("delete_spam")
            if (spamArray != null) {
                for (i in 0 until spamArray.length()) {
                    val ticket = spamArray.optInt(i, -1)
                    if (ticket > 0) {
                        deleteSpamIds.add(ticket)
                    }
                }
            }
        }

        // 2. Fallback: Tag-based [DELETE_MSG: 1, 2] or [DELETE_MSG: 1 | 2]
        if (deleteSpamIds.isEmpty()) {
            for (match in DELETE_MSG_TAG_REGEX.findAll(rawResponse)) {
                val rawIds = match.groupValues[1]
                rawIds.split(SPLIT_PIPE_COMMA_SPACE_REGEX).mapNotNull { it.toIntOrNull() }.filter { it > 0 }.forEach { id ->
                    deleteSpamIds.add(id)
                }
            }
        }

        // 3. Fallback: Function-calling style delete_spam(ids=[1, 2]) or delete_spam([1, 2])
        if (deleteSpamIds.isEmpty()) {
            for (match in DELETE_FUNC_REGEX.findAll(rawResponse)) {
                val rawIds = match.groupValues[1]
                rawIds.split(SPLIT_COMMA_SPACE_REGEX).mapNotNull { it.toIntOrNull() }.filter { it > 0 }.forEach { id ->
                    deleteSpamIds.add(id)
                }
            }
        }

        return deleteSpamIds
    }

    private fun extractJsonSubstring(text: String): String {
        // Strip markdown code fences if present
        var clean = text.trim()
        if (clean.startsWith("```json")) {
            clean = clean.removePrefix("```json").trim()
        } else if (clean.startsWith("```")) {
            clean = clean.removePrefix("```").trim()
        }
        if (clean.endsWith("```")) {
            clean = clean.removeSuffix("```").trim()
        }

        // Find outer curly braces
        val start = clean.indexOf('{')
        val end = clean.lastIndexOf('}')
        if (start != -1 && end != -1 && end > start) {
            return clean.substring(start, end + 1)
        }
        return clean
    }

    private fun parseLooseTextOrFallback(
        rawResponse: String,
        userPrompt: String,
        packagedContext: PackagedContext,
        validCatalogIds: Set<Long>
    ): Round1Decision {
        val extractedIds = mutableListOf<Long>()

        // Scan regex for note ID patterns like "ID: 4", "note #4", "ghi chú 4"
        for (match in LOOSE_NOTE_ID_REGEX.findAll(rawResponse)) {
            val num = match.groupValues[1].toLongOrNull()
            if (num != null && validCatalogIds.contains(num)) {
                extractedIds.add(num)
            }
        }

        val deleteSpamIds = extractDeleteSpamIds(rawResponse, null)

        if (extractedIds.isNotEmpty() || deleteSpamIds.isNotEmpty()) {
            return Round1Decision(
                neededNoteIds = extractedIds.distinct(),
                senderFilter = emptyList(),
                reasoning = "Trích xuất thông tin qua biểu thức chính quy",
                rawAiResponse = rawResponse,
                deleteSpamTicketIds = deleteSpamIds.distinct()
            )
        }

        return fallbackHeuristicDecision(
            userPrompt = userPrompt,
            packagedContext = packagedContext,
            validCatalogIds = validCatalogIds,
            reason = "Phân giải phản hồi Vòng 1 thất bại, áp dụng tìm kiếm từ khóa cục bộ"
        )
    }

    internal fun buildLocalFallbackDecision(
        userPrompt: String,
        packagedContext: PackagedContext,
        reason: String
    ): Round1Decision {
        return fallbackHeuristicDecision(
            userPrompt = userPrompt,
            packagedContext = packagedContext,
            validCatalogIds = packagedContext.catalogItems.map { it.id }.toSet(),
            reason = reason
        )
    }

    private fun fallbackHeuristicDecision(
        userPrompt: String,
        packagedContext: PackagedContext,
        validCatalogIds: Set<Long>,
        reason: String
    ): Round1Decision {
        val matchedIds = heuristicMatchNoteIds(userPrompt, packagedContext, validCatalogIds)
        return Round1Decision(
            neededNoteIds = matchedIds,
            senderFilter = emptyList(),
            reasoning = reason,
            rawAiResponse = ""
        )
    }

    /**
     * Local heuristic keyword matcher:
     * Tokenizes user prompt and checks for semantic overlap with note titles in catalog.
     * Supports bidirectional containment, unaccented matching, Vietnamese 2-letter words ("đá", "đi", "xe", "ca", "vé", "ví", "ăn"),
     * and relaxed threshold (match >= 1 distinct key token or >= 40% title words).
     */
    internal fun heuristicMatchNoteIds(
        userPrompt: String,
        packagedContext: PackagedContext,
        validCatalogIds: Set<Long>
    ): List<Long> {
        val promptNormalized = userPrompt.lowercase().trim()
        val promptNoAccent = normalizeVietnamese(userPrompt)
        val cleanPrompt = promptNormalized.replace(NON_ALNUM_SPACE_REGEX, " ").replace(MULTI_SPACE_REGEX, " ").trim()
        val cleanPromptNoAccent = promptNoAccent.replace(NON_ALNUM_SPACE_REGEX, " ").replace(MULTI_SPACE_REGEX, " ").trim()

        val promptTokens = cleanPrompt.split(MULTI_SPACE_REGEX).filter { it.length >= 2 }.toSet()
        val promptTokensNoAccent = cleanPromptNoAccent.split(MULTI_SPACE_REGEX).filter { it.length >= 2 }.toSet()

        val paddedPrompt = " $cleanPrompt "
        val paddedPromptNoAccent = " $cleanPromptNoAccent "

        val matched = mutableListOf<Long>()

        for (item in packagedContext.catalogItems) {
            if (!validCatalogIds.contains(item.id)) continue

            val titleNormalized = item.title.lowercase().trim()
            val titleNoAccent = normalizeVietnamese(item.title)
            val cleanTitle = titleNormalized.replace(NON_ALNUM_SPACE_REGEX, " ").replace(MULTI_SPACE_REGEX, " ").trim()
            val cleanTitleNoAccent = titleNoAccent.replace(NON_ALNUM_SPACE_REGEX, " ").replace(MULTI_SPACE_REGEX, " ").trim()

            if (cleanTitle.isNotBlank()) {
                val paddedTitle = " $cleanTitle "
                val paddedTitleNoAccent = " $cleanTitleNoAccent "

                // 1. Bidirectional whole-phrase containment check (accented and unaccented)
                if (paddedPrompt.contains(paddedTitle) || paddedTitle.contains(paddedPrompt) ||
                    paddedPromptNoAccent.contains(paddedTitleNoAccent) || paddedTitleNoAccent.contains(paddedPromptNoAccent)
                ) {
                    matched.add(item.id)
                    continue
                }

                // 2. Token-level matching: Keep words length >= 2, preserving Vietnamese 2-letter words
                val titleWords = cleanTitle.split(MULTI_SPACE_REGEX)
                    .filter { it.length >= 2 && it !in commonStopWords }
                val titleWordsNoAccent = cleanTitleNoAccent.split(MULTI_SPACE_REGEX)
                    .filter { it.length >= 2 && it !in commonStopWordsNoAccent }

                if (titleWords.isEmpty()) continue

                var matchCount = 0

                for (idx in titleWords.indices) {
                    val word = titleWords[idx]
                    val wordNoAccent = if (idx < titleWordsNoAccent.size) titleWordsNoAccent[idx] else normalizeVietnamese(word)

                    val isWordMatched = promptTokens.contains(word) || promptTokensNoAccent.contains(wordNoAccent)

                    if (isWordMatched) {
                        matchCount++
                    }
                }

                val matchRatio = matchCount.toDouble() / titleWords.size
                // Threshold: match >= 40% of title words, or if title is short (1-2 words) match >= 1 key word
                if (matchRatio >= 0.4 || (titleWords.size <= 2 && matchCount >= 1)) {
                    matched.add(item.id)
                }
            }
        }

        return matched.distinct()
    }

    private val commonStopWords = setOf(
        "ghi", "chú", "danh", "sách", "của", "và", "các", "những", "cho", "với", "trong", "ngày", "này", "đó", "ở", "tại", "là", "bị", "được", "có", "về", "nhé", "nha", "ạ", "ơi"
    )

    private val commonStopWordsNoAccent = commonStopWords.map { normalizeVietnamese(it) }.toSet()
}
