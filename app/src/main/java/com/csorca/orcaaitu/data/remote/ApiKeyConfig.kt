package com.csorca.orcaaitu.data.remote

import androidx.compose.runtime.Immutable

@Immutable
enum class AiProviderType(
    val displayName: String,
    val badgeColor: String,
    val defaultModel: String,
    val supportedModels: List<String>
) {
    GEMINI(
        displayName = "Google Gemini",
        badgeColor = "#FFFFFF",
        defaultModel = "gemini-3.8-flash",
        supportedModels = listOf(
            "gemini-3.8-flash",
            "gemini-3.5-flash-lite",
            "gemini-4-argon",
            "gemini-3.6-flash",
            "gemini-3.0-flash",
            "gemini-2.5-flash",
            "gemini-2.5-pro"
        )
    ),
    GROQ(
        displayName = "Groq Cloud (LPU)",
        badgeColor = "#F59E0B",
        defaultModel = "llama-3.3-70b-versatile",
        supportedModels = listOf(
            "llama-3.3-70b-versatile",
            "qwen/qwen3.8-27b",
            "openai/gpt-oss-120b",
            "openai/gpt-oss-20b",
            "llama-3.1-8b-instant",
            "deepseek-r1-distill-llama-70b",
            "qwen-2.5-32b",
            "mistral-saba-24b",
            "mixtral-8x7b-32768"
        )
    ),
    DEEPSEEK(
        displayName = "DeepSeek Platform",
        badgeColor = "#10B981",
        defaultModel = "deepseek-chat",
        supportedModels = listOf(
            "deepseek-flash",
            "deepseek-v4-pro",
            "deepseek-chat",
            "deepseek-reasoner"
        )
    ),
    OPENROUTER(
        displayName = "OpenRouter (Multi-AI)",
        badgeColor = "#06B6D4",
        defaultModel = "openrouter/free",
        supportedModels = listOf(
            "openrouter/free",
            "nvidia/nemotron-3-ultra-550b-a55b:free",
            "nvidia/nemotron-3.5-super-vl:free",
            "google/gemma-4-31b-it:free",
            "meta-llama/llama-3.3-70b-instruct:free",
            "deepseek/deepseek-r1:free",
            "deepseek/deepseek-chat:free",
            "anthropic/claude-sonnet-5-5",
            "anthropic/claude-haiku-5-5",
            "anthropic/claude-3.7-sonnet",
            "anthropic/claude-3.5-haiku",
            "openai/gpt-5-mini",
            "openai/gpt-4o-mini"
        )
    ),
    NVIDIA(
        displayName = "NVIDIA NIM",
        badgeColor = "#76B900",
        defaultModel = "nvidia/llama-3.1-nemotron-70b-instruct",
        supportedModels = listOf(
            "nvidia/llama-3.1-nemotron-70b-instruct",
            "nvidia/nemotron-3-ultra-550b-a55b",
            "meta/llama-3.3-70b-instruct",
            "deepseek-ai/deepseek-r1",
            "nvidia/nemotron-4-340b-instruct",
            "mistralai/mixtral-8x22b-instruct-v0.1"
        )
    ),
    OPENAI_COMPATIBLE(
        displayName = "OpenAI / Custom",
        badgeColor = "#E4E4E7",
        defaultModel = "gpt-4o-mini",
        supportedModels = listOf(
            "gpt-4o-mini",
            "gpt-5-mini",
            "gpt-5",
            "o3-mini",
            "o3",
            "gpt-4o",
            "o1"
        )
    )
}

@Immutable
data class ApiKeyConfig(
    val id: String = java.util.UUID.randomUUID().toString(),
    val rawKey: String,
    val provider: AiProviderType,
    val modelName: String,
    val endpointUrl: String,
    val isEnabled: Boolean = true
) {
    val maskedKey: String
        get() = if (rawKey.length > 8) "${rawKey.take(4)}...${rawKey.takeLast(4)}" else "****"

    companion object {
        fun fromRawKey(key: String, customModel: String? = null): ApiKeyConfig {
            val trimmed = key.trim()
            return when {
                trimmed.startsWith("AIzaSy") || trimmed.startsWith("AQ.") -> {
                    val model = customModel ?: AiProviderType.GEMINI.defaultModel
                    ApiKeyConfig(
                        rawKey = trimmed,
                        provider = AiProviderType.GEMINI,
                        modelName = model,
                        endpointUrl = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$trimmed"
                    )
                }
                trimmed.startsWith("gsk_") -> {
                    val model = customModel ?: AiProviderType.GROQ.defaultModel
                    ApiKeyConfig(
                        rawKey = trimmed,
                        provider = AiProviderType.GROQ,
                        modelName = model,
                        endpointUrl = "https://api.groq.com/openai/v1/chat/completions"
                    )
                }
                trimmed.startsWith("sk-or-") -> {
                    val model = customModel ?: AiProviderType.OPENROUTER.defaultModel
                    ApiKeyConfig(
                        rawKey = trimmed,
                        provider = AiProviderType.OPENROUTER,
                        modelName = model,
                        endpointUrl = "https://openrouter.ai/api/v1/chat/completions"
                    )
                }
                trimmed.startsWith("nvapi-") -> {
                    val model = customModel ?: AiProviderType.NVIDIA.defaultModel
                    ApiKeyConfig(
                        rawKey = trimmed,
                        provider = AiProviderType.NVIDIA,
                        modelName = model,
                        endpointUrl = "https://integrate.api.nvidia.com/v1/chat/completions"
                    )
                }
                trimmed.startsWith("sk-proj-") || trimmed.startsWith("sk-admin-") -> {
                    val model = customModel ?: AiProviderType.OPENAI_COMPATIBLE.defaultModel
                    ApiKeyConfig(
                        rawKey = trimmed,
                        provider = AiProviderType.OPENAI_COMPATIBLE,
                        modelName = model,
                        endpointUrl = "https://api.openai.com/v1/chat/completions"
                    )
                }
                trimmed.startsWith("sk-") -> {
                    val model = customModel ?: AiProviderType.DEEPSEEK.defaultModel
                    ApiKeyConfig(
                        rawKey = trimmed,
                        provider = AiProviderType.DEEPSEEK,
                        modelName = model,
                        endpointUrl = "https://api.deepseek.com/chat/completions"
                    )
                }
                else -> {
                    val model = customModel ?: AiProviderType.GEMINI.defaultModel
                    ApiKeyConfig(
                        rawKey = trimmed,
                        provider = AiProviderType.GEMINI,
                        modelName = model,
                        endpointUrl = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$trimmed"
                    )
                }
            }
        }
    }
}
