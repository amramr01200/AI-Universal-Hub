package com.aiuniversalhub.net

import com.aiuniversalhub.auth.Session
import com.aiuniversalhub.auth.SessionStore
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class RouterResult(
    val content: String,
    val provider: String,
    val model: String,
    val taskType: String,
    val latencyMs: Long,
    val promptTokens: Int?,
    val completionTokens: Int?
)

class RouterClient(
    private val sessionStore: SessionStore,
    private val authClient: SupabaseAuthClient
) {
    private val routerUrl = "https://rfijihdhsceefoyhuyer.supabase.co/functions/v1/router"
    private val http = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(150, TimeUnit.SECONDS)
        .writeTimeout(45, TimeUnit.SECONDS)
        .callTimeout(180, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    fun chat(
        prompt: String,
        system: String? = null,
        taskType: String? = null,
        maxTokens: Int? = null,
        temperature: Double? = null
    ): RouterResult {
        val session = ensureSession()
        return try {
            doCall(session.accessToken, prompt, system, taskType, maxTokens, temperature)
        } catch (e: UnauthorizedException) {
            val refreshed = authClient.refresh(session.refreshToken)
            sessionStore.save(refreshed)
            doCall(refreshed.accessToken, prompt, system, taskType, maxTokens, temperature)
        }
    }

    private fun ensureSession(): Session {
        val s = sessionStore.load() ?: throw IllegalStateException("login_required")
        if (!s.isExpired()) return s
        val refreshed = authClient.refresh(s.refreshToken)
        sessionStore.save(refreshed)
        return refreshed
    }

    private fun doCall(
        token: String,
        prompt: String,
        system: String?,
        taskType: String?,
        maxTokens: Int?,
        temperature: Double?
    ): RouterResult {
        val body = JSONObject().apply {
            put("prompt", prompt)
            if (system != null) put("system", system)
            if (taskType != null) put("task_type", taskType)
            if (maxTokens != null) put("max_tokens", maxTokens)
            if (temperature != null) put("temperature", temperature)
        }.toString().toRequestBody(jsonType)

        val req = Request.Builder()
            .url(routerUrl)
            .addHeader("Authorization", "Bearer $token")
            .addHeader("Content-Type", "application/json")
            .post(body)
            .build()

        http.newCall(req).execute().use { res ->
            val raw = res.body?.string().orEmpty()
            if (res.code == 401) throw UnauthorizedException()
            if (!res.isSuccessful) throw RuntimeException("router_error_${res.code}: $raw")
            return parseResult(raw)
        }
    }

    private fun parseResult(raw: String): RouterResult {
        val obj = JSONObject(raw)
        val routed = obj.getJSONObject("routed_to")
        val usage = obj.optJSONObject("usage")
        return RouterResult(
            content = obj.optString("content", ""),
            provider = routed.optString("provider", ""),
            model = routed.optString("model", ""),
            taskType = obj.optString("task_type", ""),
            latencyMs = obj.optLong("latency_ms", 0),
            promptTokens = usage?.optInt("prompt_tokens"),
            completionTokens = usage?.optInt("completion_tokens")
        )
    }

    private class UnauthorizedException : RuntimeException("unauthorized")
}
