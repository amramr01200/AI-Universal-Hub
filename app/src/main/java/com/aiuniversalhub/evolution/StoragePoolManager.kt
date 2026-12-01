package com.aiuniversalhub.evolution

import android.content.Context
import com.aiuniversalhub.brain.HubKnowledgeStore
import com.aiuniversalhub.data.SecureStore
import com.aiuniversalhub.net.VpnResilientNetwork
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

data class StorageSpace(
    val id: String,
    val name: String,
    val providerType: String,
    val endpointUrl: String,
    val enabled: Boolean = true,
    val priority: Int = 1
)

data class SpaceSyncSummary(
    val pushedSpaces: Int,
    val flushedPending: Int,
    val remainingPending: Int,
    val lastError: String? = null
)

class StoragePoolManager(
    context: Context,
    private val knowledgeStore: HubKnowledgeStore,
    private val supabaseCloud: SupabaseCloudMemory? = null
) {
    private val prefs = context.applicationContext.getSharedPreferences("ai_hub_storage_pool", Context.MODE_PRIVATE)
    private val secureStore = SecureStore(context.applicationContext)
    private val http = VpnResilientNetwork.buildClient(connectSec = 30, readSec = 60, writeSec = 45, callSec = 90)
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    fun listSpaces(): List<StorageSpace> {
        val raw = prefs.getString("spaces_json", null)
        val defaultSupabase = StorageSpace(
            id = "supabase-primary",
            name = "Supabase Cloud",
            providerType = "supabase",
            endpointUrl = "https://rfijihdhsceefoyhuyer.supabase.co/rest/v1",
            enabled = true,
            priority = 1
        )
        if (raw.isNullOrBlank()) return listOf(defaultSupabase)
        return try {
            val arr = JSONArray(raw)
            val parsed = buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    add(
                        StorageSpace(
                            id = obj.optString("id"),
                            name = obj.optString("name"),
                            providerType = obj.optString("providerType", "rest-json"),
                            endpointUrl = obj.optString("endpointUrl"),
                            enabled = obj.optBoolean("enabled", true),
                            priority = obj.optInt("priority", i + 1)
                        )
                    )
                }
            }
            if (parsed.none { it.id == defaultSupabase.id }) listOf(defaultSupabase) + parsed else parsed
        } catch (_: Exception) {
            listOf(defaultSupabase)
        }
    }

    fun upsertSpace(space: StorageSpace, apiKeyOrToken: String? = null) {
        val current = listSpaces().filterNot { it.id == space.id }.toMutableList()
        current.add(space)
        val sorted = current.sortedBy { it.priority }
        val arr = JSONArray()
        sorted.forEach { s ->
            arr.put(
                JSONObject()
                    .put("id", s.id)
                    .put("name", s.name)
                    .put("providerType", s.providerType)
                    .put("endpointUrl", s.endpointUrl)
                    .put("enabled", s.enabled)
                    .put("priority", s.priority)
            )
        }
        prefs.edit().putString("spaces_json", arr.toString()).apply()
        if (!apiKeyOrToken.isNullOrBlank()) {
            secureStore.putSecret("storage_space_key_${space.id}", apiKeyOrToken.trim())
        }
    }

    fun getSpaceSecret(spaceId: String): String? = secureStore.getSecret("storage_space_key_$spaceId")

    fun removeSpace(spaceId: String) {
        if (spaceId == "supabase-primary") return
        val updated = listSpaces().filterNot { it.id == spaceId }
        val arr = JSONArray()
        updated.forEachIndexed { idx, s ->
            arr.put(
                JSONObject()
                    .put("id", s.id)
                    .put("name", s.name)
                    .put("providerType", s.providerType)
                    .put("endpointUrl", s.endpointUrl)
                    .put("enabled", s.enabled)
                    .put("priority", idx + 1)
            )
        }
        prefs.edit().putString("spaces_json", arr.toString()).apply()
        secureStore.removeSecret("storage_space_key_$spaceId")
    }

    fun storeKnowledgeResilient(
        category: String,
        title: String,
        body: String,
        source: String = "storage-pool"
    ): SpaceSyncSummary {
        knowledgeStore.put(category, title, body, source)
        val delivered = dispatchToSpaces(category, title, body, source)
        return if (delivered > 0) {
            flushPendingSync()
            SpaceSyncSummary(
                pushedSpaces = delivered,
                flushedPending = 0,
                remainingPending = knowledgeStore.pendingSyncCount()
            )
        } else {
            val err = "Queued locally due to network/VPN state"
            knowledgeStore.enqueuePendingSync(category, title, body, source, err)
            SpaceSyncSummary(
                pushedSpaces = 0,
                flushedPending = 0,
                remainingPending = knowledgeStore.pendingSyncCount(),
                lastError = err
            )
        }
    }

    fun flushPendingSync(maxBatch: Int = 25): SpaceSyncSummary {
        val pending = knowledgeStore.listPendingSync(maxBatch)
        var flushed = 0
        var lastErr: String? = null
        for (item in pending) {
            val ok = dispatchToSpaces(item.category, item.title, item.body, item.source ?: "vpn-queue") > 0
            if (ok) {
                knowledgeStore.removePendingSync(item.id)
                flushed++
            } else {
                lastErr = "Still waiting for stable connection across storage spaces"
                knowledgeStore.markSyncAttemptFailed(item.id, lastErr)
            }
        }
        return SpaceSyncSummary(
            pushedSpaces = 0,
            flushedPending = flushed,
            remainingPending = knowledgeStore.pendingSyncCount(),
            lastError = lastErr
        )
    }

    private fun dispatchToSpaces(category: String, title: String, body: String, source: String): Int {
        var successCount = 0
        val spaces = listSpaces().filter { it.enabled }.sortedBy { it.priority }
        for (space in spaces) {
            try {
                when (space.providerType.lowercase()) {
                    "supabase" -> {
                        val pushed = supabaseCloud?.pushKnowledge(category, title, body, source) == true
                        if (pushed) successCount++
                    }
                    else -> {
                        if (space.endpointUrl.startsWith("http://") || space.endpointUrl.startsWith("https://")) {
                            val payload = JSONObject()
                                .put("category", category)
                                .put("title", title)
                                .put("body", body)
                                .put("source", source)
                                .put("space_id", space.id)
                                .toString()
                                .toRequestBody(jsonType)
                            val reqBuilder = Request.Builder()
                                .url(space.endpointUrl.trim())
                                .post(payload)
                                .header("Content-Type", "application/json")
                            val token = getSpaceSecret(space.id)
                            if (!token.isNullOrBlank()) {
                                reqBuilder.header("Authorization", "Bearer $token")
                            }
                            VpnResilientNetwork.executeSyncWithRetry(http, reqBuilder.build(), maxRetries = 2).use { resp ->
                                if (resp.isSuccessful) successCount++
                            }
                        }
                    }
                }
            } catch (_: IOException) {
            } catch (_: Exception) {
            }
        }
        return successCount
    }
}
