package com.aiuniversalhub.cloud

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class SupabaseAuthSession(
    val accessToken: String,
    val refreshToken: String,
    val expiresAtMillis: Long
)

/** Password is sent only to Supabase Auth over HTTPS and is never persisted. */
class SupabaseAuthClient(
    projectUrl: String,
    private val publishableKey: String,
    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .callTimeout(25, TimeUnit.SECONDS)
        .build()
) {
    private val baseUrl = projectUrl.trim().trimEnd('/')

    init {
        val parsed = baseUrl.toHttpUrl()
        require(parsed.isHttps && parsed.host.endsWith(".supabase.co") &&
            parsed.encodedPath == "/" && parsed.querySize == 0 &&
            parsed.username.isEmpty() && parsed.password.isEmpty()) {
            "Use the HTTPS project URL from Supabase project settings."
        }
        require(publishableKey.isNotBlank()) { "Supabase publishable key is required." }
    }

    suspend fun signIn(email: String, password: String): SupabaseAuthSession = withContext(Dispatchers.IO) {
        require(email.isNotBlank() && password.isNotBlank()) { "Enter your email and password." }
        postGrant("password", JSONObject().put("email", email.trim()).put("password", password))
    }

    suspend fun refresh(refreshToken: String): SupabaseAuthSession = withContext(Dispatchers.IO) {
        require(refreshToken.isNotBlank()) { "Supabase session has expired. Sign in again." }
        postGrant("refresh_token", JSONObject().put("refresh_token", refreshToken))
    }

    suspend fun signOut(accessToken: String) = withContext(Dispatchers.IO) {
        val url = "$baseUrl/auth/v1/logout".toHttpUrl()
        val request = Request.Builder().url(url)
            .header("apikey", publishableKey)
            .header("Authorization", "Bearer $accessToken")
            .post(ByteArray(0).toRequestBody(null))
            .build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful && response.code != 401) {
                error("Supabase sign-out failed (HTTP ${response.code}).")
            }
        }
    }

    private fun postGrant(grant: String, payload: JSONObject): SupabaseAuthSession {
        val url = "$baseUrl/auth/v1/token".toHttpUrl().newBuilder()
            .addQueryParameter("grant_type", grant)
            .build()
        val request = Request.Builder().url(url)
            .header("apikey", publishableKey)
            .header("Accept", "application/json")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()
        return http.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                error("Supabase sign-in/refresh failed (HTTP ${response.code}). Check the account details and project Auth settings.")
            }
            val json = JSONObject(body)
            val access = json.optString("access_token")
            val refresh = json.optString("refresh_token")
            require(access.isNotBlank() && refresh.isNotBlank()) { "Supabase returned an incomplete session." }
            val expiresIn = json.optLong("expires_in", 3600L).coerceIn(60L, 31_536_000L)
            SupabaseAuthSession(access, refresh, System.currentTimeMillis() + expiresIn * 1000L)
        }
    }
}
