package com.aiuniversalhub.auth

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

data class Session(
    val accessToken: String,
    val refreshToken: String,
    val userId: String,
    val userEmail: String,
    val expiresAtEpoch: Long
) {
    fun isExpired(): Boolean = System.currentTimeMillis() / 1000 >= expiresAtEpoch - 60
}

class SessionStore(context: Context) {
    private val prefs = run {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            "ai_hub_session_v1",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    fun save(session: Session) {
        prefs.edit()
            .putString("access_token", session.accessToken)
            .putString("refresh_token", session.refreshToken)
            .putString("user_id", session.userId)
            .putString("user_email", session.userEmail)
            .putLong("expires_at", session.expiresAtEpoch)
            .apply()
    }

    fun load(): Session? {
        val access = prefs.getString("access_token", null) ?: return null
        val refresh = prefs.getString("refresh_token", null) ?: return null
        val uid = prefs.getString("user_id", null) ?: return null
        val email = prefs.getString("user_email", "") ?: ""
        val exp = prefs.getLong("expires_at", 0L)
        return Session(access, refresh, uid, email, exp)
    }

    fun clear() {
        prefs.edit().clear().apply()
    }
}
