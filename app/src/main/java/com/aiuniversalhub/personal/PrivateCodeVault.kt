package com.aiuniversalhub.personal

import android.content.Context
import com.aiuniversalhub.brain.HubKnowledgeStore
import com.aiuniversalhub.evolution.StoragePoolManager
import org.json.JSONArray
import org.json.JSONObject

data class SavedCodeSnippet(
    val id: String,
    val title: String,
    val language: String,
    val code: String,
    val providerTag: String = "custom-provider",
    val createdAt: Long = System.currentTimeMillis()
)

class PrivateCodeVault(
    context: Context,
    private val knowledgeStore: HubKnowledgeStore,
    private val storagePool: StoragePoolManager? = null
) {
    private val prefs = context.applicationContext.getSharedPreferences("ai_hub_private_code_vault", Context.MODE_PRIVATE)

    fun saveCodeForProvider(
        title: String,
        language: String,
        code: String,
        providerTag: String = "custom-provider",
        source: String = "personal-ai"
    ): SavedCodeSnippet {
        val cleanTitle = title.trim().ifEmpty { "custom_snippet_${System.currentTimeMillis()}" }
        val cleanLang = language.trim().ifEmpty { "kotlin" }
        val cleanProvider = providerTag.trim().ifEmpty { "custom-provider" }
        val item = SavedCodeSnippet(
            id = "code_${System.currentTimeMillis()}",
            title = cleanTitle,
            language = cleanLang,
            code = code,
            providerTag = cleanProvider
        )

        val current = listCodes().toMutableList()
        current.add(0, item)
        val trimmed = current.take(100)

        val arr = JSONArray()
        trimmed.forEach { s ->
            arr.put(
                JSONObject()
                    .put("id", s.id)
                    .put("title", s.title)
                    .put("language", s.language)
                    .put("code", s.code)
                    .put("providerTag", s.providerTag)
                    .put("createdAt", s.createdAt)
            )
        }
        prefs.edit().putString("snippets_json", arr.toString()).apply()

        val summary = "[$cleanProvider][$cleanLang] $cleanTitle\n$code"
        storagePool?.storeKnowledgeResilient(
            category = "private-code-provider",
            title = "Code: $cleanTitle ($cleanLang)",
            body = summary,
            source = source
        ) ?: knowledgeStore.put("private-code-provider", "Code: $cleanTitle ($cleanLang)", summary, source)

        return item
    }

    fun listCodes(): List<SavedCodeSnippet> {
        val raw = prefs.getString("snippets_json", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        SavedCodeSnippet(
                            id = o.optString("id", "code_$i"),
                            title = o.optString("title", "snippet"),
                            language = o.optString("language", "kotlin"),
                            code = o.optString("code", ""),
                            providerTag = o.optString("providerTag", "custom-provider"),
                            createdAt = o.optLong("createdAt", 0L)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun buildProviderContextPrompt(maxItems: Int = 6): String {
        val items = listCodes().take(maxItems)
        if (items.isEmpty()) return ""
        return buildString {
            appendLine("=== PRIVATE CODE VAULT (CUSTOM PROVIDER MEMORY) ===")
            items.forEach { s ->
                appendLine("- [${s.providerTag}] ${s.title} (${s.language}):")
                appendLine(s.code.take(1500))
                appendLine("---")
            }
        }
    }
}
