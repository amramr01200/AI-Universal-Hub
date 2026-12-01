package com.aiuniversalhub.evolution

import android.content.Context
import com.aiuniversalhub.auth.SessionStore
import com.aiuniversalhub.brain.HubKnowledgeStore
import com.aiuniversalhub.data.SecureStore
import com.aiuniversalhub.net.SupabaseAuthClient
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
    val priority: Int = 1,
    val linkedSpaceIds: List<String> = emptyList()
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
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("ai_hub_storage_pool", Context.MODE_PRIVATE)
    private val secureStore = SecureStore(appContext)
    private val sessionStore = SessionStore(appContext)
    private val authClient = SupabaseAuthClient()
    private val http = VpnResilientNetwork.buildClient(connectSec = 30, readSec = 60, writeSec = 45, callSec = 90)
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    private val supabaseRestBase = "https://" + "rfijihdhsceefoyhuyer" + ".supabase.co/rest/v1"
    private val supabaseAnonKey = "sb_publishable_p6SaNiMzo-EnLDJ1l5mpvg_80y-vCRL"

    private fun bearerToken(): String? {
        val s = sessionStore.load() ?: return null
        return if (s.isExpired()) {
            runCatching { authClient.refresh(s.refreshToken).also { sessionStore.save(it) }.accessToken }.getOrNull()
        } else {
            s.accessToken
        }
    }

    private fun defaultSupabaseSpace(): StorageSpace = StorageSpace(
        id = "supabase-primary",
        name = "Supabase Cloud",
        providerType = "supabase",
        endpointUrl = supabaseRestBase,
        enabled = true,
        priority = 1,
        linkedSpaceIds = emptyList()
    )

    private fun cacheLocalSpaces(spaces: List<StorageSpace>) {
        val arr = JSONArray()
        spaces.forEach { s ->
            arr.put(
                JSONObject()
                    .put("id", s.id)
                    .put("name", s.name)
                    .put("providerType", s.providerType)
                    .put("endpointUrl", s.endpointUrl)
                    .put("enabled", s.enabled)
                    .put("priority", s.priority)
                    .put("linkedSpaceIds", JSONArray(s.linkedSpaceIds))
            )
        }
        prefs.edit().putString("spaces_cache_json", arr.toString()).apply()
    }

    private fun readCachedSpaces(): List<StorageSpace> {
        val raw = prefs.getString("spaces_cache_json", null)
        if (raw.isNullOrBlank()) return listOf(defaultSupabaseSpace())
        return try {
            val arr = JSONArray(raw)
            val parsed = buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val linksArr = obj.optJSONArray("linkedSpaceIds") ?: JSONArray()
                    val links = (0 until linksArr.length()).mapNotNull { idx -> linksArr.optString(idx).takeIf { it.isNotBlank() } }
                    add(
                        StorageSpace(
                            id = obj.optString("id"),
                            name = obj.optString("name"),
                            providerType = obj.optString("providerType", "cloud-space"),
                            endpointUrl = obj.optString("endpointUrl"),
                            enabled = obj.optBoolean("enabled", true),
                            priority = obj.optInt("priority", i + 1),
                            linkedSpaceIds = links
                        )
                    )
                }
            }
            if (parsed.none { it.id == "supabase-primary" }) listOf(defaultSupabaseSpace()) + parsed else parsed
        } catch (_: Exception) {
            listOf(defaultSupabaseSpace())
        }
    }

    fun fetchSpacesFromSupabase(): List<StorageSpace> {
        val token = bearerToken() ?: return readCachedSpaces()
        return try {
            val req = Request.Builder()
                .url("$supabaseRestBase/storage_spaces?select=*&order=priority.asc")
                .get()
                .header("apikey", supabaseAnonKey)
                .header("Authorization", "Bearer $token")
                .build()
            VpnResilientNetwork.executeSyncWithRetry(http, req, maxRetries = 2).use { resp ->
                if (!resp.isSuccessful) return readCachedSpaces()
                val arr = JSONArray(resp.body?.string().orEmpty())
                val list = buildList {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val linksRaw = o.optString("linked_spaces", "")
                        val links = linksRaw.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                        add(
                            StorageSpace(
                                id = o.optString("space_id", o.optString("id", "space_$i")),
                                name = o.optString("name", "Cloud Space"),
                                providerType = o.optString("provider_type", "cloud-space"),
                                endpointUrl = o.optString("endpoint_url", ""),
                                enabled = o.optBoolean("enabled", true),
                                priority = o.optInt("priority", i + 1),
                                linkedSpaceIds = links
                            )
                        )
                    }
                }
                val finalList = if (list.none { it.id == "supabase-primary" }) listOf(defaultSupabaseSpace()) + list else list
                cacheLocalSpaces(finalList)
                finalList
            }
        } catch (_: Exception) {
            readCachedSpaces()
        }
    }

    fun listSpaces(): List<StorageSpace> = readCachedSpaces()

    fun upsertSpace(space: StorageSpace, apiKeyOrToken: String? = null): Boolean {
        val current = readCachedSpaces().filterNot { it.id == space.id }.toMutableList()
        current.add(space)
        val sorted = current.sortedBy { it.priority }
        cacheLocalSpaces(sorted)

        if (!apiKeyOrToken.isNullOrBlank()) {
            prefs.edit().putString("sec_" + ("storage_space_key_${space.id}", apiKeyOrToken.trim().apply()))
        }

        val token = bearerToken()
        val userId = sessionStore.load()?.userId
        if (token.isNullOrBlank() || userId.isNullOrBlank()) {
            knowledgeStore.enqueuePendingSync(
                category = "storage-space-upsert",
                title = "Space ${space.id}",
                body = JSONObject()
                    .put("space_id", space.id)
                    .put("name", space.name)
                    .put("provider_type", space.providerType)
                    .put("endpoint_url", space.endpointUrl)
                    .put("enabled", space.enabled)
                    .put("priority", space.priority)
                    .put("linked_spaces", space.linkedSpaceIds.joinToString(","))
                    .toString(),
                source = "StoragePoolManager",
                lastError = "No active Supabase session; queued for sync"
            )
            return false
        }

        return try {
            val bodyJson = JSONObject()
                .put("user_id", userId)
                .put("space_id", space.id)
                .put("name", space.name)
                .put("provider_type", space.providerType)
                .put("endpoint_url", space.endpointUrl)
                .put("enabled", space.enabled)
                .put("priority", space.priority)
                .put("linked_spaces", space.linkedSpaceIds.joinToString(","))
            val req = Request.Builder()
                .url("$supabaseRestBase/storage_spaces?on_conflict=user_id,space_id")
                .post(bodyJson.toString().toRequestBody(jsonType))
                .header("apikey", supabaseAnonKey)
                .header("Authorization", "Bearer $token")
                .header("Prefer", "resolution=merge-duplicates,return=minimal")
                .build()
            VpnResilientNetwork.executeSyncWithRetry(http, req, maxRetries = 2).use { resp ->
                if (resp.isSuccessful) {
                    true
                } else {
                    knowledgeStore.enqueuePendingSync(
                        category = "storage-space-upsert",
                        title = "Space ${space.id}",
                        body = bodyJson.toString(),
                        source = "StoragePoolManager",
                        lastError = "HTTP ${resp.code}"
                    )
                    false
                }
            }
        } catch (ex: Exception) {
            knowledgeStore.enqueuePendingSync(
                category = "storage-space-upsert",
                title = "Space ${space.id}",
                body = JSONObject()
                    .put("space_id", space.id)
                    .put("name", space.name)
                    .put("provider_type", space.providerType)
                    .put("endpoint_url", space.endpointUrl)
                    .put("enabled", space.enabled)
                    .put("priority", space.priority)
                    .put("linked_spaces", space.linkedSpaceIds.joinToString(","))
                    .toString(),
                source = "StoragePoolManager",
                lastError = ex.message ?: "Supabase space sync error"
            )
            false
        }
    }

    fun getSpaceSecret(spaceId: String): String? = prefs.getString("sec_" + ("storage_space_key_$spaceId", null))

    fun removeSpace(spaceId: String) {
        if (spaceId == "supabase-primary") return
        val updated = readCachedSpaces().filterNot { it.id == spaceId }
        cacheLocalSpaces(updated)
        prefs.edit().remove("sec_" + ("storage_space_key_$spaceId").apply())
        val token = bearerToken() ?: return
        val req = Request.Builder()
            .url("$supabaseRestBase/storage_spaces?space_id=eq.$spaceId")
            .delete()
            .header("apikey", supabaseAnonKey)
            .header("Authorization", "Bearer $token")
            .build()
        runCatching {
            VpnResilientNetwork.executeSyncWithRetry(http, req, maxRetries = 2).close()
        }
    }

    fun linkSpacesTopology(): String {
        val spaces = readCachedSpaces()
        val activeIds = spaces.filter { it.enabled }.map { it.id }
        val relinked = spaces.map { s ->
            s.copy(linkedSpaceIds = activeIds.filterNot { it == s.id })
        }
        cacheLocalSpaces(relinked)
        relinked.forEach { s ->
            if (s.id != "supabase-primary") upsertSpace(s)
        }
        val topology = JSONObject()
            .put("total_spaces", relinked.size)
            .put("active_spaces", JSONArray(activeIds))
            .put("linked_at", System.currentTimeMillis())
        val summary = topology.toString(2)
        storeKnowledgeResilient(
            category = "storage-federation",
            title = "Linked ${activeIds.size} cloud spaces on Supabase",
            body = summary,
            source = "StoragePoolManager"
        )
        return summary
    }

    fun storeKnowledgeResilient(
        category: String,
        title: String,
        body: String,
        source: String = "supabase-storage-pool"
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
            val err = "Queued locally due to network/VPN state; will sync to Supabase"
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
            val ok = if (item.category == "storage-space-upsert") {
                runCatching {
                    val obj = JSONObject(item.body)
                    upsertSpace(
                        StorageSpace(
                            id = obj.optString("space_id"),
                            name = obj.optString("name"),
                            providerType = obj.optString("provider_type", "cloud-space"),
                            endpointUrl = obj.optString("endpoint_url"),
                            enabled = obj.optBoolean("enabled", true),
                            priority = obj.optInt("priority", 1),
                            linkedSpaceIds = obj.optString("linked_spaces").split(",").map { it.trim() }.filter { it.isNotEmpty() }
                        )
                    )
                }.getOrDefault(false)
            } else {
                dispatchToSpaces(item.category, item.title, item.body, item.source ?: "vpn-queue") > 0
            }
            if (ok) {
                knowledgeStore.removePendingSync(item.id)
                flushed++
            } else {
                lastErr = "Waiting for stable VPN/Supabase connection"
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
        val spaces = readCachedSpaces().filter { it.enabled }.sortedBy { it.priority }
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
                                .put("linked_spaces", JSONArray(space.linkedSpaceIds))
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
