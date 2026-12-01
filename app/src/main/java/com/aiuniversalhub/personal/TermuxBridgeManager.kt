package com.aiuniversalhub.personal

import android.content.Context
import com.aiuniversalhub.brain.HubKnowledgeStore
import com.aiuniversalhub.evolution.StoragePoolManager
import com.aiuniversalhub.net.VpnResilientNetwork
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class TermuxLinkedEntry(
    val id: String,
    val name: String,
    val kind: String, // "tool" | "model" | "gateway" | "service"
    val linkMethod: String, // e.g., "local-http://127.0.0.1:3001", "termux-prefix-bin", "ollama-model"
    val endpointOrPath: String,
    val isAvailableLocally: Boolean,
    val lastUpdatedAt: Long = System.currentTimeMillis()
)

data class TermuxBootstrapReport(
    val checkedCount: Int,
    val readyCount: Int,
    val missingCount: Int,
    val summaryText: String
)

class TermuxBridgeManager(
    context: Context,
    private val knowledgeStore: HubKnowledgeStore,
    private val storagePool: StoragePoolManager? = null
) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("ai_hub_termux_bridge", Context.MODE_PRIVATE)
    private val probeHttp = VpnResilientNetwork.buildClient(
        connectSec = 4,
        readSec = 6,
        writeSec = 4,
        callSec = 10
    )

    private val termuxBinDir = File("/data/data/com.termux/files/usr/bin")
    private val termuxHomeDir = File("/data/data/com.termux/files/home")

    fun listSavedEntries(): List<TermuxLinkedEntry> {
        val raw = prefs.getString("termux_entries_json", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        TermuxLinkedEntry(
                            id = o.optString("id", "entry_$i"),
                            name = o.optString("name", "unknown"),
                            kind = o.optString("kind", "tool"),
                            linkMethod = o.optString("linkMethod", "termux-local"),
                            endpointOrPath = o.optString("endpointOrPath", ""),
                            isAvailableLocally = o.optBoolean("isAvailableLocally", false),
                            lastUpdatedAt = o.optLong("lastUpdatedAt", 0L)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun registerOrUpdateEntry(
        id: String,
        name: String,
        kind: String,
        linkMethod: String,
        endpointOrPath: String,
        isAvailableLocally: Boolean
    ) {
        val cleanId = id.trim().ifEmpty { name.trim().lowercase().replace(Regex("[^a-z0-9]+"), "-") }
        val updatedEntry = TermuxLinkedEntry(
            id = cleanId,
            name = name.trim(),
            kind = kind.trim(),
            linkMethod = linkMethod.trim(),
            endpointOrPath = endpointOrPath.trim(),
            isAvailableLocally = isAvailableLocally,
            lastUpdatedAt = System.currentTimeMillis()
        )
        val merged = listSavedEntries().filterNot { it.id == cleanId }.toMutableList()
        merged.add(0, updatedEntry)
        saveEntries(merged.take(120))
    }

    private fun saveEntries(entries: List<TermuxLinkedEntry>) {
        val arr = JSONArray()
        entries.forEach { e ->
            arr.put(
                JSONObject()
                    .put("id", e.id)
                    .put("name", e.name)
                    .put("kind", e.kind)
                    .put("linkMethod", e.linkMethod)
                    .put("endpointOrPath", e.endpointOrPath)
                    .put("isAvailableLocally", e.isAvailableLocally)
                    .put("lastUpdatedAt", e.lastUpdatedAt)
            )
        }
        prefs.edit().putString("termux_entries_json", arr.toString()).apply()
    }

    private fun isLocalHttpReachable(url: String): Boolean {
        return try {
            val req = Request.Builder().url(url).get().build()
            VpnResilientNetwork.executeSyncWithRetry(probeHttp, req, maxRetries = 1).use { resp ->
                resp.code in 100..499
            }
        } catch (_: Exception) {
            false
        }
    }

    fun bootstrapOnAppStart(forceRefresh: Boolean = false): TermuxBootstrapReport {
        val existing = listSavedEntries()
        if (existing.isNotEmpty() && !forceRefresh) {
            val ageMs = System.currentTimeMillis() - existing.maxOf { it.lastUpdatedAt }
            if (ageMs < 30_000L) {
                val ready = existing.count { it.isAvailableLocally }
                return TermuxBootstrapReport(
                    checkedCount = existing.size,
                    readyCount = ready,
                    missingCount = existing.size - ready,
                    summaryText = buildReportText(existing)
                )
            }
        }

        // 1. فحص الأدوات والنماذج المحفوظة مسبقاً دون تنزيل أي شيء من الإنترنت
        val knownTools = listOf(
            "ollama",
            "freegateway",
            "opencode",
            "free-pi-cli",
            "termux-mcp",
            "sshd",
            "git",
            "python",
            "node"
        )
        for (binName in knownTools) {
            val binFile = File(termuxBinDir, binName)
            val altFile = File(termuxHomeDir, ".local/bin/$binName")
            val found = binFile.exists() || altFile.exists()
            val pathStr = when {
                binFile.exists() -> binFile.absolutePath
                altFile.exists() -> altFile.absolutePath
                else -> "$/usr/bin/$binName (cached-route)"
            }
            val prev = existing.find { it.name.equals(binName, ignoreCase = true) }
            registerOrUpdateEntry(
                id = "tool-$binName",
                name = binName,
                kind = "tool",
                linkMethod = prev?.linkMethod ?: "termux-bridge-route",
                endpointOrPath = pathStr,
                isAvailableLocally = found || (prev?.isAvailableLocally == true)
            )
        }

        // 2. فحص البوابات والنماذج المحلية في Termux (مثل Ollama وFreeLLMAPI)
        val localEndpoints = listOf(
            Triple("ollama-daemon", "http://127.0.0.1:11434/api/tags", "model"),
            Triple("freellmapi-gateway", "http://127.0.0.1:3001/v1/models", "gateway")
        )
        for ((label, url, kind) in localEndpoints) {
            val up = isLocalHttpReachable(url)
            val prev = existing.find { it.name == label }
            registerOrUpdateEntry(
                id = "endpoint-$label",
                name = label,
                kind = kind,
                linkMethod = "local-loopback-bridge",
                endpointOrPath = url,
                isAvailableLocally = up || (prev?.isAvailableLocally == true)
            )
        }

        val finalList = listSavedEntries()
        val readyCount = finalList.count { it.isAvailableLocally }
        val missingCount = finalList.size - readyCount
        val summary = buildReportText(finalList)

        knowledgeStore.put(
            category = "termux-bridge-state",
            title = "Termux tools & models link state ($readyCount/${finalList.size} ready)",
            body = summary,
            source = "TermuxBridgeManager"
        )
        storagePool?.storeKnowledgeResilient(
            category = "termux-bridge-sync",
            title = "Termux bridge snapshot",
            body = summary,
            source = "TermuxBridgeManager"
        )

        return TermuxBootstrapReport(
            checkedCount = finalList.size,
            readyCount = readyCount,
            missingCount = missingCount,
            summaryText = summary
        )
    }

    private fun buildReportText(entries: List<TermuxLinkedEntry>): String {
        if (entries.isEmpty()) return "No Termux entries registered yet."
        return entries.joinToString("\n") { e ->
            val st = if (e.isAvailableLocally) "READY/CACHED" else "ROUTE-SAVED (NO REDOWNLOAD)"
            "• [${e.kind}] ${e.name} -> $st | method=${e.linkMethod} | target=${e.endpointOrPath}"
        }
    }
}
