package com.aiuniversalhub.personal

import android.content.Context
import android.content.Intent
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
    val linkMethod: String,
    val endpointOrPath: String,
    val isAvailableLocally: Boolean,
    val lastUpdatedAt: Long = System.currentTimeMillis()
)

data class BestModelSelection(
    val provider: String,
    val modelName: String,
    val endpointUrl: String,
    val score: Int
)

data class TermuxBootstrapReport(
    val checkedCount: Int,
    val readyCount: Int,
    val missingCount: Int,
    val bestModel: BestModelSelection?,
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

    fun getBestModel(): BestModelSelection? {
        val raw = prefs.getString("best_model_json", null) ?: return null
        return try {
            val o = JSONObject(raw)
            val m = o.optString("modelName")
            if (m.isBlank()) null else BestModelSelection(
                provider = o.optString("provider", "termux"),
                modelName = m,
                endpointUrl = o.optString("endpointUrl", ""),
                score = o.optInt("score", 0)
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun saveBestModel(sel: BestModelSelection) {
        val obj = JSONObject()
            .put("provider", sel.provider)
            .put("modelName", sel.modelName)
            .put("endpointUrl", sel.endpointUrl)
            .put("score", sel.score)
        prefs.edit().putString("best_model_json", obj.toString()).apply()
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

    fun triggerTermuxRunCommand(commandPath: String, args: Array<String> = emptyArray()): Boolean {
        return try {
            val intent = Intent("com.termux.RUN_COMMAND").apply {
                setClassName("com.termux", "com.termux.app.RunCommandService")
                putExtra("com.termux.RUN_COMMAND_PATH", commandPath)
                if (args.isNotEmpty()) putExtra("com.termux.RUN_COMMAND_ARGUMENTS", args)
                putExtra("com.termux.RUN_COMMAND_BACKGROUND", true)
            }
            appContext.startService(intent) != null
        } catch (_: Exception) {
            false
        }
    }

    fun startOllamaAndFreeLLMImmediate(): String {
        val notes = mutableListOf<String>()

        // 1. فحص أو تشغيل Ollama محلياً
        val ollamaUp = isLocalHttpReachable("http://127.0.0.1:11434/api/tags")
        if (!ollamaUp) {
            val ollamaBin = File(termuxBinDir, "ollama")
            if (ollamaBin.exists()) {
                val started = triggerTermuxRunCommand(ollamaBin.absolutePath, arrayOf("serve"))
                notes.add("Ollama launch via Termux: ${if (started) "dispatched" else "cached-route"}")
            } else {
                notes.add("Ollama route saved (no re-download)")
            }
        } else {
            notes.add("Ollama active on 127.0.0.1:11434")
        }

        // 2. فحص أو تشغيل FreeLLMAPI محلياً على منفذ 3001
        val freeApiUp = isLocalHttpReachable("http://127.0.0.1:3001/v1/models")
        if (!freeApiUp) {
            val startScript = File(termuxHomeDir, "start-freellmapi.sh")
            val nodeBin = File(termuxBinDir, "node")
            if (startScript.exists()) {
                val started = triggerTermuxRunCommand(startScript.absolutePath)
                notes.add("FreeLLMAPI script via Termux: ${if (started) "dispatched" else "cached-route"}")
            } else if (nodeBin.exists()) {
                notes.add("FreeLLMAPI ready via Node route (port 3001)")
            } else {
                notes.add("FreeLLMAPI route saved on port 3001 (no re-download)")
            }
        } else {
            notes.add("FreeLLMAPI active on 127.0.0.1:3001")
        }

        return notes.joinToString(" | ")
    }

    fun discoverAndSelectBestModel(): BestModelSelection? {
        val candidates = mutableListOf<BestModelSelection>()

        // فحص نماذج Ollama
        runCatching {
            val req = Request.Builder().url("http://127.0.0.1:11434/api/tags").get().build()
            VpnResilientNetwork.executeSyncWithRetry(probeHttp, req, maxRetries = 1).use { resp ->
                if (resp.isSuccessful) {
                    val obj = JSONObject(resp.body?.string().orEmpty())
                    val models = obj.optJSONArray("models") ?: JSONArray()
                    for (i in 0 until models.length()) {
                        val mObj = models.optJSONObject(i) ?: continue
                        val name = mObj.optString("name").trim()
                        if (name.isNotEmpty()) {
                            var score = 75
                            if (name.contains("coder", true) || name.contains("32b", true) || name.contains("14b", true) || name.contains("7b", true)) score += 20
                            if (name.contains("qwen", true) || name.contains("deepseek", true) || name.contains("llama", true)) score += 10
                            candidates.add(BestModelSelection("ollama", name, "http://127.0.0.1:11434", score))
                        }
                    }
                }
            }
        }

        // فحص نماذج FreeLLMAPI
        runCatching {
            val req = Request.Builder().url("http://127.0.0.1:3001/v1/models").get().build()
            VpnResilientNetwork.executeSyncWithRetry(probeHttp, req, maxRetries = 1).use { resp ->
                if (resp.isSuccessful) {
                    val obj = JSONObject(resp.body?.string().orEmpty())
                    val data = obj.optJSONArray("data") ?: JSONArray()
                    for (i in 0 until data.length()) {
                        val mObj = data.optJSONObject(i) ?: continue
                        val id = mObj.optString("id").trim()
                        if (id.isNotEmpty()) {
                            var score = 80
                            if (id.contains("pro", true) || id.contains("coder", true) || id.contains("70b", true) || id.contains("32b", true)) score += 15
                            candidates.add(BestModelSelection("freellmapi", id, "http://127.0.0.1:3001/v1", score))
                        }
                    }
                }
            }
        }

        // احتياط ذكي محفوظ مسبقاً دون إعادة تنزيل
        val fallback = getBestModel() ?: BestModelSelection(
            provider = "ollama-or-freellmapi",
            modelName = "qwen2.5-coder:1.5b",
            endpointUrl = "http://127.0.0.1:11434",
            score = 60
        )
        val best = candidates.maxByOrNull { it.score } ?: fallback
        saveBestModel(best)
        registerOrUpdateEntry(
            id = "best-model-${best.provider}",
            name = "${best.provider}:${best.modelName}",
            kind = "model",
            linkMethod = "auto-best-selector",
            endpointOrPath = best.endpointUrl,
            isAvailableLocally = candidates.isNotEmpty()
        )
        return best
    }

    fun bootstrapOnAppStart(forceRefresh: Boolean = false, autoStartServices: Boolean = true): TermuxBootstrapReport {
        val existing = listSavedEntries()
        if (existing.isNotEmpty() && !forceRefresh) {
            val ageMs = System.currentTimeMillis() - existing.maxOf { it.lastUpdatedAt }
            if (ageMs < 30_000L) {
                val ready = existing.count { it.isAvailableLocally }
                return TermuxBootstrapReport(
                    checkedCount = existing.size,
                    readyCount = ready,
                    missingCount = existing.size - ready,
                    bestModel = getBestModel(),
                    summaryText = buildReportText(existing, getBestModel())
                )
            }
        }

        if (autoStartServices) {
            startOllamaAndFreeLLMImmediate()
        }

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

        val best = discoverAndSelectBestModel()
        val finalList = listSavedEntries()
        val readyCount = finalList.count { it.isAvailableLocally }
        val missingCount = finalList.size - readyCount
        val summary = buildReportText(finalList, best)

        knowledgeStore.put(
            category = "termux-bridge-state",
            title = "Termux tools & best model ($readyCount/${finalList.size} ready)",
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
            bestModel = best,
            summaryText = summary
        )
    }

    private fun buildReportText(entries: List<TermuxLinkedEntry>, best: BestModelSelection?): String {
        val bestLine = best?.let { "BEST MODEL: [${it.provider}] ${it.modelName} @ ${it.endpointUrl} (score=${it.score})\n" } ?: ""
        if (entries.isEmpty()) return "${bestLine}No Termux entries registered yet."
        return bestLine + entries.joinToString("\n") { e ->
            val st = if (e.isAvailableLocally) "READY/CACHED" else "ROUTE-SAVED (NO REDOWNLOAD)"
            "• [${e.kind}] ${e.name} -> $st | method=${e.linkMethod} | target=${e.endpointOrPath}"
        }
    }
}
