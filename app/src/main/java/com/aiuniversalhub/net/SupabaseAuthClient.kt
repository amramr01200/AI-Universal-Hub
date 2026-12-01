package com.aiuniversalhub.net

import com.aiuniversalhub.auth.Session
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class SupabaseAuthClient {
    private val supabaseUrl = "https://" + "rfijihdhsceefoyhuyer" + ".supabase.co"
    private val anonKey = "sb_publishable_p6SaNiMzo-EnLDJ1l5mpvg_80y-vCRL"

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    fun login(email: String, password: String): Session {
        val body = JSONObject().apply {
            put("email", email)
            put("password", password)
        }.toString().toRequestBody(jsonType)

        val req = Request.Builder()
            .url("$supabaseUrl/auth/v1/token?grant_type=password")
            .addHeader("apikey", anonKey)
            .addHeader("Content-Type", "application/json")
            .post(body)
            .build()

        http.newCall(req).execute().use { res ->
            val raw = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw RuntimeException("login failed: ${res.code} $raw")
            return parseSession(raw)
        }
    }

    fun refresh(refreshToken: String): Session {
        val body = JSONObject().apply {
            put("refresh_token", refreshToken)
        }.toString().toRequestBody(jsonType)

        val req = Request.Builder()
            .url("$supabaseUrl/auth/v1/token?grant_type=refresh_token")
            .addHeader("apikey", anonKey)
            .addHeader("Content-Type", "application/json")
            .post(body)
            .build()

        http.newCall(req).execute().use { res ->
            val raw = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw RuntimeException("refresh failed: ${res.code} $raw")
            return parseSession(raw)
        }
    }

    fun logout(accessToken: String) {
        try {
            val req = Request.Builder()
                .url("$supabaseUrl/auth/v1/logout")
                .addHeader("apikey", anonKey)
                .addHeader("Authorization", "Bearer $accessToken")
                .post(ByteArray(0).toRequestBody(null))
                .build()
            http.newCall(req).execute().close()
        } catch (_: Exception) { }
    }

    private fun parseSession(raw: String): Session {
        val obj = JSONObject(raw)
        val user = obj.getJSONObject("user")
        val expiresIn = obj.optLong("expires_in", 3600L)
        return Session(
            accessToken = obj.getString("access_token"),
            refreshToken = obj.getString("refresh_token"),
            userId = user.getString("id"),
            userEmail = user.optString("email", ""),
            expiresAtEpoch = System.currentTimeMillis() / 1000 + expiresIn
        )
    }
}
