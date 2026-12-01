package com.aiuniversalhub.evolution

import com.aiuniversalhub.auth.SessionStore
import com.aiuniversalhub.net.SupabaseAuthClient
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class CloudKnowledgeItem(val id: String, val category: String, val title: String, val body: String, val source: String)

class SupabaseCloudMemory(private val sessionStore: SessionStore, private val authClient: SupabaseAuthClient) {
    private val baseUrl = "https://" + "rfijihdhsceefoyhuyer" + ".supabase.co/rest/v1"
    private val anonKey = "sb_publishable_p6SaNiMzo-EnLDJ1l5mpvg_80y-vCRL"
    private val jsonType = "application/json; charset=utf-8".toMediaType()
    private val http = OkHttpClient.Builder().connectTimeout(30, TimeUnit.SECONDS).readTimeout(45, TimeUnit.SECONDS).retryOnConnectionFailure(true).build()

    private fun validSession() = sessionStore.load()?.let { s ->
        if (s.isExpired()) { authClient.refresh(s.refreshToken).also { sessionStore.save(it) } } else s
    }

    fun pushKnowledge(category: String, title: String, body: String, source: String = "multi-brain"): Boolean {
        val sess = validSession() ?: return false
        val payload = JSONObject().put("user_id", sess.userId).put("category", category.take(80)).put("title", title.take(240)).put("body", body).put("source", source).toString().toRequestBody(jsonType)
        val req = Request.Builder().url("$baseUrl/hub_knowledge").addHeader("apikey", anonKey).addHeader("Authorization", "Bearer ${sess.accessToken}").addHeader("Content-Type", "application/json").addHeader("Prefer", "return=minimal").post(payload).build()
        return runCatching { http.newCall(req).execute().use { it.isSuccessful } }.getOrDefault(false)
    }

    fun pushLesson(task: String, outcome: String, lesson: String): Boolean {
        val sess = validSession() ?: return false
        val payload = JSONObject().put("user_id", sess.userId).put("task", task.take(240)).put("outcome", outcome.take(80)).put("lesson", lesson).toString().toRequestBody(jsonType)
        val req = Request.Builder().url("$baseUrl/hub_lessons").addHeader("apikey", anonKey).addHeader("Authorization", "Bearer ${sess.accessToken}").addHeader("Content-Type", "application/json").addHeader("Prefer", "return=minimal").post(payload).build()
        return runCatching { http.newCall(req).execute().use { it.isSuccessful } }.getOrDefault(false)
    }

    fun searchCloud(query: String, limit: Int = 10): List<CloudKnowledgeItem> {
        val sess = validSession() ?: return emptyList()
        val clean = query.trim().take(60)
        val url = if (clean.isBlank()) "$baseUrl/hub_knowledge?select=id,category,title,body,source&order=updated_at.desc&limit=$limit"
        else { val enc = URLEncoder.encode("*$clean*", "UTF-8"); "$baseUrl/hub_knowledge?select=id,category,title,body,source&or=(title.ilike.$enc,body.ilike.$enc)&order=updated_at.desc&limit=$limit" }
        val req = Request.Builder().url(url).addHeader("apikey", anonKey).addHeader("Authorization", "Bearer ${sess.accessToken}").get().build()
        return runCatching {
            http.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return emptyList()
                val arr = JSONArray(res.body?.string().orEmpty())
                (0 until arr.length()).map { i -> val o = arr.getJSONObject(i); CloudKnowledgeItem(o.optString("id"), o.optString("category"), o.optString("title"), o.optString("body"), o.optString("source")) }
            }
        }.getOrDefault(emptyList())
    }
}
