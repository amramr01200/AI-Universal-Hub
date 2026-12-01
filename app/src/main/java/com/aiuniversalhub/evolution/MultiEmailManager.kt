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

data class EmailAccountProfile(
    val id: String,
    val label: String,
    val emailAddress: String,
    val imapHost: String = "imap.gmail.com",
    val imapPort: Int = 993,
    val smtpHost: String = "smtp.gmail.com",
    val smtpPort: Int = 465,
    val enabled: Boolean = true,
    val linkedSpaceId: String = "supabase-primary"
)

data class MultiEmailScanSummary(
    val accountsChecked: Int,
    val succeededAccounts: Int,
    val totalSubjectsCollected: Int,
    val errors: List<String> = emptyList()
)

class MultiEmailManager(
    context: Context,
    private val knowledgeStore: HubKnowledgeStore,
    private val storagePool: StoragePoolManager? = null
) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("ai_hub_multi_email", Context.MODE_PRIVATE)
    private val secureStore = SecureStore(appContext)
    private val sessionStore = SessionStore(appContext)
    private val authClient = SupabaseAuthClient(appContext)
    private val singleClient = EmailHubClient(appContext, knowledgeStore, storagePool)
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

    private fun cacheAccounts(list: List<EmailAccountProfile>) {
        val arr = JSONArray()
        list.forEach { acc ->
            arr.put(
                JSONObject()
                    .put("id", acc.id)
                    .put("label", acc.label)
                    .put("emailAddress", acc.emailAddress)
                    .put("imapHost", acc.imapHost)
                    .put("imapPort", acc.imapPort)
                    .put("smtpHost", acc.smtpHost)
                    .put("smtpPort", acc.smtpPort)
                    .put("enabled", acc.enabled)
                    .put("linkedSpaceId", acc.linkedSpaceId)
            )
        }
        prefs.edit().putString("email_accounts_cache_json", arr.toString()).apply()
    }

    fun fetchAccountsFromSupabase(): List<EmailAccountProfile> {
        val token = bearerToken() ?: return listAccounts()
        return try {
            val req = Request.Builder()
                .url("$supabaseRestBase/email_accounts?select=*")
                .get()
                .header("apikey", supabaseAnonKey)
                .header("Authorization", "Bearer $token")
                .build()
            VpnResilientNetwork.executeSyncWithRetry(http, req, maxRetries = 2).use { resp ->
                if (!resp.isSuccessful) return listAccounts()
                val arr = JSONArray(resp.body?.string().orEmpty())
                val parsed = buildList {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val addr = o.optString("email_address").trim()
                        if (addr.isNotEmpty()) {
                            add(
                                EmailAccountProfile(
                                    id = o.optString("account_id", o.optString("id", "acc_$i")),
                                    label = o.optString("label", addr),
                                    emailAddress = addr,
                                    imapHost = o.optString("imap_host", "imap.gmail.com"),
                                    imapPort = o.optInt("imap_port", 993),
                                    smtpHost = o.optString("smtp_host", "smtp.gmail.com"),
                                    smtpPort = o.optInt("smtp_port", 465),
                                    enabled = o.optBoolean("enabled", true),
                                    linkedSpaceId = o.optString("linked_space_id", "supabase-primary")
                                )
                            )
                        }
                    }
                }
                cacheAccounts(parsed)
                parsed
            }
        } catch (_: Exception) {
            listAccounts()
        }
    }

    fun listAccounts(): List<EmailAccountProfile> {
        val raw = prefs.getString("email_accounts_cache_json", null)
        if (!raw.isNullOrBlank()) {
            return try {
                val arr = JSONArray(raw)
                buildList {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val addr = o.optString("emailAddress").trim()
                        if (addr.isNotEmpty()) {
                            add(
                                EmailAccountProfile(
                                    id = o.optString("id", "acc_$i"),
                                    label = o.optString("label", addr),
                                    emailAddress = addr,
                                    imapHost = o.optString("imapHost", "imap.gmail.com"),
                                    imapPort = o.optInt("imapPort", 993),
                                    smtpHost = o.optString("smtpHost", "smtp.gmail.com"),
                                    smtpPort = o.optInt("smtpPort", 465),
                                    enabled = o.optBoolean("enabled", true),
                                    linkedSpaceId = o.optString("linkedSpaceId", "supabase-primary")
                                )
                            )
                        }
                    }
                }
            } catch (_: Exception) {
                emptyList()
            }
        }
        return emptyList()
    }

    fun upsertAccount(profile: EmailAccountProfile, appPasswordOrToken: String? = null) {
        val cleanId = profile.id.trim().ifEmpty { "email_${System.currentTimeMillis()}" }
        val normalized = profile.copy(
            id = cleanId,
            label = profile.label.trim().ifEmpty { profile.emailAddress.trim() },
            emailAddress = profile.emailAddress.trim()
        )
        val updated = listAccounts().filterNot { it.id == normalized.id }.toMutableList()
        updated.add(normalized)
        cacheAccounts(updated)

        if (!appPasswordOrToken.isNullOrBlank()) {
            secureStore.putSecret("email_secret_${normalized.id}", appPasswordOrToken.trim())
        }

        val token = bearerToken()
        val userId = sessionStore.load()?.userId
        if (!token.isNullOrBlank() && !userId.isNullOrBlank()) {
            val payload = JSONObject()
                .put("user_id", userId)
                .put("account_id", normalized.id)
                .put("label", normalized.label)
                .put("email_address", normalized.emailAddress)
                .put("imap_host", normalized.imapHost)
                .put("imap_port", normalized.imapPort)
                .put("smtp_host", normalized.smtpHost)
                .put("smtp_port", normalized.smtpPort)
                .put("enabled", normalized.enabled)
                .put("linked_space_id", normalized.linkedSpaceId)
            val req = Request.Builder()
                .url("$supabaseRestBase/email_accounts?on_conflict=user_id,account_id")
                .post(payload.toString().toRequestBody(jsonType))
                .header("apikey", supabaseAnonKey)
                .header("Authorization", "Bearer $token")
                .header("Prefer", "resolution=merge-duplicates,return=minimal")
                .build()
            runCatching {
                VpnResilientNetwork.executeSyncWithRetry(http, req, maxRetries = 2).close()
            }
        }

        knowledgeStore.audit(
            actor = "multi-email",
            action = "upsert_account",
            target = normalized.emailAddress,
            outcome = "success",
            detail = "id=${normalized.id}, linkedSpace=${normalized.linkedSpaceId}, enabled=${normalized.enabled}"
        )
    }

    fun getAccountSecret(accountId: String): String? =
        secureStore.getSecret("email_secret_$accountId") ?: singleClient.getSecret()

    fun removeAccount(accountId: String) {
        val updated = listAccounts().filterNot { it.id == accountId }
        cacheAccounts(updated)
        secureStore.removeSecret("email_secret_$accountId")
        val token = bearerToken() ?: return
        val req = Request.Builder()
            .url("$supabaseRestBase/email_accounts?account_id=eq.$accountId")
            .delete()
            .header("apikey", supabaseAnonKey)
            .header("Authorization", "Bearer $token")
            .build()
        runCatching {
            VpnResilientNetwork.executeSyncWithRetry(http, req, maxRetries = 2).close()
        }
    }

    fun scanAllEnabledAccounts(maxSubjectsPerAccount: Int = 8): MultiEmailScanSummary {
        val active = listAccounts().filter { it.enabled }
        if (active.isEmpty()) {
            return MultiEmailScanSummary(0, 0, 0, listOf("No enabled email accounts"))
        }

        var succeeded = 0
        var totalSubjects = 0
        val errors = mutableListOf<String>()
        val aggregatedLines = mutableListOf<String>()

        for (acc in active) {
            val secret = getAccountSecret(acc.id)
            if (secret.isNullOrBlank()) {
                errors.add("${acc.emailAddress}: missing app secret")
                continue
            }
            singleClient.saveConfig(
                EmailAccountConfig(
                    emailAddress = acc.emailAddress,
                    imapHost = acc.imapHost,
                    imapPort = acc.imapPort,
                    smtpHost = acc.smtpHost,
                    smtpPort = acc.smtpPort
                ),
                secret
            )
            val res = singleClient.fetchRecentSubjects(maxSubjectsPerAccount)
            if (res.ok) {
                succeeded++
                totalSubjects += res.recentSubjects.size
                aggregatedLines.add("[${acc.label} | ${acc.emailAddress} -> ${acc.linkedSpaceId}]: ${res.recentSubjects.joinToString(" ; ")}")
            } else {
                errors.add("${acc.emailAddress}: ${res.message}")
            }
        }

        if (aggregatedLines.isNotEmpty()) {
            storagePool?.storeKnowledgeResilient(
                category = "federated-email-mesh",
                title = "Aggregated scan across $succeeded/${active.size} email accounts",
                body = aggregatedLines.joinToString("
"),
                source = "MultiEmailManager"
            )
        }

        return MultiEmailScanSummary(
            accountsChecked = active.size,
            succeededAccounts = succeeded,
            totalSubjectsCollected = totalSubjects,
            errors = errors
        )
    }
}
