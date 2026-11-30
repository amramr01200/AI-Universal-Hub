package com.aiuniversalhub.cloud

import android.util.Base64
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * User-scoped Supabase REST adapter.
 *
 * Supply a publishable/anon key and a short-lived Supabase Auth access token.
 * Never pass a service-role key, provider key, or password to this class.
 * Row Level Security remains the authority for every read/write.
 */
data class SupabaseSession(
    val projectUrl: String,
    val publishableKey: String,
    val accessToken: String
)

data class CloudKnowledge(
    val id: String,
    val category: String,
    val title: String,
    val body: String,
    val source: String? = null,
    val updatedAt: String? = null
)

class SupabaseRestClient(
    private val session: SupabaseSession,
    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .callTimeout(25, TimeUnit.SECONDS)
        .build()
) {
    private val baseUrl = session.projectUrl.trim().trimEnd('/')

    init {
        val parsedUrl = baseUrl.toHttpUrl()
        require(parsedUrl.isHttps && parsedUrl.host.endsWith(".supabase.co") &&
            parsedUrl.encodedPath == "/" && parsedUrl.querySize == 0 &&
            parsedUrl.username.isEmpty() && parsedUrl.password.isEmpty()) {
            "Use the HTTPS project URL from your Supabase project settings."
        }
        require(session.publishableKey.isNotBlank()) { "Supabase publishable key is required." }
        require(session.accessToken.isNotBlank()) { "Sign in to Supabase before syncing." }
        require(userId().isNotBlank()) { "Supabase access token has no user subject." }
    }

    private fun userId(): String {
        val parts = session.accessToken.split(".")
        require(parts.size == 3) { "Invalid Supabase access token." }
        val payload = String(Base64.decode(parts[1], Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING))
        return JSONObject(payload).optString("sub")
    }

    private fun request(path: String): Request.Builder =
        Request.Builder()
            .url("$baseUrl/rest/v1/$path")
            .header("apikey", session.publishableKey)
            .header("Authorization", "Bearer ${session.accessToken}")
            .header("Accept", "application/json")

    suspend fun upsertKnowledge(item: CloudKnowledge) = withContext(Dispatchers.IO) {
        require(item.category.isNotBlank() && item.title.isNotBlank() && item.body.isNotBlank())
        val row = JSONObject()
            .put("id", item.id)
            .put("user_id", userId())
            .put("category", item.category.take(80))
            .put("title", item.title.take(240))
            .put("body", item.body)
            .put("source", item.source)
            .put("updated_at", java.time.Instant.now().toString())
        val req = request("hub_knowledge")
            .header("Prefer", "resolution=merge-duplicates,return=minimal")
            .post(row.toString().toRequestBody("application/json".toMediaType()))
            .build()
        http.newCall(req).execute().use { response ->
            if (!response.isSuccessful) error("Supabase sync failed (HTTP ${response.code}).")
        }
    }

    suspend fun recentKnowledge(limit: Int = 30): List<CloudKnowledge> = withContext(Dispatchers.IO) {
        val safeLimit = limit.coerceIn(1, 100)
        val url = "$baseUrl/rest/v1/hub_knowledge".toHttpUrl().newBuilder()
            .addQueryParameter("select", "id,category,title,body,source,updated_at")
            .addQueryParameter("order", "updated_at.desc")
            .addQueryParameter("limit", safeLimit.toString())
            .build()
        val req = request("hub_knowledge").url(url).get().build()
        http.newCall(req).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) error("Supabase read failed (HTTP ${response.code}).")
            val rows = JSONArray(body)
            (0 until rows.length()).map { index ->
                val row = rows.getJSONObject(index)
                CloudKnowledge(
                    id = row.getString("id"),
                    category = row.getString("category"),
                    title = row.getString("title"),
                    body = row.getString("body"),
                    source = row.optString("source").takeIf { it.isNotBlank() && it != "null" },
                    updatedAt = row.optString("updated_at").takeIf { it.isNotBlank() }
                )
            }
        }
    }

    suspend fun deleteKnowledge(id: String) = withContext(Dispatchers.IO) {
        require(id.matches(Regex("[0-9a-fA-F-]{36}"))) { "Invalid knowledge record ID." }
        val url = "$baseUrl/rest/v1/hub_knowledge".toHttpUrl().newBuilder()
            .addQueryParameter("id", "eq.$id")
            .build()
        val req = request("hub_knowledge").url(url)
            .header("Prefer", "return=minimal")
            .delete()
            .build()
        http.newCall(req).execute().use { response ->
            if (!response.isSuccessful) error("Supabase delete failed (HTTP ${response.code}).")
        }
    }
}
