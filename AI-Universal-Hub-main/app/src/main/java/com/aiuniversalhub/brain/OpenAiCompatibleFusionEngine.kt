package com.aiuniversalhub.brain

import com.aiuniversalhub.data.SecureStore
import com.aiuniversalhub.net.AiClient
import org.json.JSONObject

/** Real adapter for configured OpenAI-compatible providers stored in the encrypted vault. */
class OpenAiCompatibleFusionEngine(
    private val store: SecureStore,
    private val client: AiClient = AiClient()
) {
    fun configuredEngines(): List<FusionEngine> = store.listProviders().mapNotNull { provider ->
        val key = store.getApiKey(provider.id).orEmpty()
        val model = store.getSelectedModel(provider.id)
        if (model.isBlank()) null else object : FusionEngine {
            override val name: String = "${provider.name} / $model"
            override fun isConfigured(): Boolean = store.getProviderUrl(provider.id).isNotBlank() && store.getSelectedModel(provider.id).isNotBlank()
            override fun answer(prompt: String): String {
                val configuredUrl = store.getProviderUrl(provider.id).trim().ifBlank { provider.baseUrl }
                require(configuredUrl.startsWith("https://", true) || configuredUrl.startsWith("http://10.0.2.2") || configuredUrl.startsWith("http://127.0.0.1") || configuredUrl.startsWith("http://localhost")) {
                    "عنوان المزود يجب أن يستخدم HTTPS؛ يسمح بـ HTTP محلياً فقط"
                }
                val raw = client.chat(configuredUrl, key, model, prompt)
                val root = JSONObject(raw)
                val choice = root.optJSONArray("choices")?.optJSONObject(0)
                val message = choice?.optJSONObject("message")
                return message?.optString("content")?.takeIf { it.isNotBlank() }
                    ?: choice?.optString("text")?.takeIf { it.isNotBlank() }
                    ?: "استجابة غير متوافقة مع تنسيق chat-completions: ${raw.take(600)}"
            }
        }
    }
}

/** Token estimates are deliberately approximate unless a provider reports usage. */
object ContextBudgetEstimator {
    fun estimateTokens(text: String): Int = if (text.isBlank()) 0 else {
        // Conservative multilingual heuristic; not a tokenizer and never shown as exact.
        kotlin.math.ceil(text.codePointCount(0, text.length) / 3.2).toInt().coerceAtLeast(1)
    }
    fun remaining(contextWindow: Int?, used: Int?): Int? {
        if (contextWindow == null || used == null || contextWindow <= 0 || used < 0) return null
        return (contextWindow - used).coerceAtLeast(0)
    }
}
