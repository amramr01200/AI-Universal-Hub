package com.aiuniversalhub.personal

import com.aiuniversalhub.brain.HubKnowledgeStore
import com.aiuniversalhub.evolution.StoragePoolManager
import com.aiuniversalhub.net.VpnResilientNetwork
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder

data class WebResearchOutcome(
    val ok: Boolean,
    val query: String,
    val summary: String
)

class WebResearchBridge(
    private val knowledgeStore: HubKnowledgeStore,
    private val storagePool: StoragePoolManager? = null
) {
    private val http = VpnResilientNetwork.buildClient(
        connectSec = 25,
        readSec = 45,
        writeSec = 30,
        callSec = 75
    )

    fun researchAndGrowBase(query: String, actor: String = "personal-ai-web"): WebResearchOutcome {
        val cleanQ = query.trim()
        if (cleanQ.isBlank()) return WebResearchOutcome(false, query, "Empty research query")

        return try {
            val encoded = URLEncoder.encode(cleanQ, "UTF-8")
            val ddgUrl = "https://api.duckduckgo.com/?q=$encoded&format=json&no_html=1&skip_disambig=1"
            val req = Request.Builder()
                .url(ddgUrl)
                .get()
                .header("User-Agent", "AI-Universal-Hub/1.0")
                .build()

            val bodyText = VpnResilientNetwork.executeSyncWithRetry(http, req, maxRetries = 2).use { resp ->
                if (!resp.isSuccessful) error("Web HTTP ${resp.code}")
                resp.body?.string().orEmpty()
            }

            val json = runCatching { JSONObject(bodyText) }.getOrNull()
            val abstractText = json?.optString("AbstractText").orEmpty().trim()
            val heading = json?.optString("Heading").orEmpty().trim()
            val related = mutableListOf<String>()
            val relArr = json?.optJSONArray("RelatedTopics")
            if (relArr != null) {
                for (i in 0 until minOf(relArr.length(), 6)) {
                    val item = relArr.optJSONObject(i) ?: continue
                    val txt = item.optString("Text").trim()
                    if (txt.isNotEmpty()) related.add("• $txt")
                }
            }

            val compiled = buildString {
                appendLine("Query: $cleanQ")
                if (heading.isNotEmpty()) appendLine("Topic: $heading")
                if (abstractText.isNotEmpty()) appendLine("Summary: $abstractText")
                if (related.isNotEmpty()) {
                    appendLine("Related findings:")
                    related.forEach { appendLine(it) }
                }
                if (abstractText.isEmpty() && related.isEmpty()) {
                    appendLine("Raw web response length: ${bodyText.length} chars; queued for deeper synthesis.")
                }
            }.trim()

            storagePool?.storeKnowledgeResilient(
                category = "web-knowledge-growth",
                title = "Web research: $cleanQ",
                body = compiled,
                source = actor
            ) ?: knowledgeStore.put("web-knowledge-growth", "Web research: $cleanQ", compiled, actor)

            WebResearchOutcome(true, cleanQ, compiled)
        } catch (ex: Exception) {
            knowledgeStore.audit(
                actor = actor,
                action = "web_research",
                target = cleanQ,
                outcome = "failed",
                detail = ex.message ?: "Network error"
            )
            WebResearchOutcome(false, cleanQ, ex.message ?: "Failed web research over VPN")
        }
    }
}
