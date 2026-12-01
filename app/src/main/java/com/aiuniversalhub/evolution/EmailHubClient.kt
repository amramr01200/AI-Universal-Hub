package com.aiuniversalhub.evolution

import android.content.Context
import android.util.Base64
import com.aiuniversalhub.brain.HubKnowledgeStore
import com.aiuniversalhub.data.SecureStore
import com.aiuniversalhub.net.VpnResilientNetwork
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.io.PrintWriter
import java.net.InetSocketAddress
import java.net.Socket
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

data class EmailAccountConfig(
    val emailAddress: String,
    val imapHost: String = "imap.gmail.com",
    val imapPort: Int = 993,
    val smtpHost: String = "smtp.gmail.com",
    val smtpPort: Int = 465,
    val webhookUrl: String = ""
)

data class EmailCheckResult(
    val ok: Boolean,
    val message: String,
    val recentSubjects: List<String> = emptyList()
)

class EmailHubClient(
    context: Context,
    private val knowledgeStore: HubKnowledgeStore,
    private val storagePool: StoragePoolManager? = null
) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("ai_hub_email_cfg", Context.MODE_PRIVATE)
    private val secureStore = SecureStore(appContext)

    fun saveConfig(config: EmailAccountConfig, appPasswordOrToken: String? = null) {
        prefs.edit()
            .putString("email_address", config.emailAddress.trim())
            .putString("imap_host", config.imapHost.trim())
            .putInt("imap_port", config.imapPort)
            .putString("smtp_host", config.smtpHost.trim())
            .putInt("smtp_port", config.smtpPort)
            .putString("webhook_url", config.webhookUrl.trim())
            .apply()

        if (!appPasswordOrToken.isNullOrBlank()) {
            prefs.edit().putString("sec_" + ("email_app_secret", appPasswordOrToken.trim().apply())
        }
        knowledgeStore.audit(
            actor = "email-hub",
            action = "save_config",
            target = config.emailAddress.trim(),
            outcome = "success",
            detail = "Saved IMAP ${config.imapHost}:${config.imapPort} and SMTP ${config.smtpHost}:${config.smtpPort}"
        )
    }

    fun loadConfig(): EmailAccountConfig? {
        val addr = prefs.getString("email_address", "").orEmpty().trim()
        if (addr.isBlank()) return null
        return EmailAccountConfig(
            emailAddress = addr,
            imapHost = prefs.getString("imap_host", "imap.gmail.com").orEmpty(),
            imapPort = prefs.getInt("imap_port", 993),
            smtpHost = prefs.getString("smtp_host", "smtp.gmail.com").orEmpty(),
            smtpPort = prefs.getInt("smtp_port", 465),
            webhookUrl = prefs.getString("webhook_url", "").orEmpty()
        )
    }

    fun getSecret(): String? = prefs.getString("sec_" + ("email_app_secret", null)

    private fun openTlsSocket(host: String, port: Int, timeoutMs: Int = 25000): SSLSocket {
        val plain = Socket()
        plain.soTimeout = timeoutMs
        plain.connect(InetSocketAddress(host, port), timeoutMs)
        val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
        val ssl = factory.createSocket(plain, host, port, true) as SSLSocket
        ssl.soTimeout = timeoutMs
        ssl.startHandshake()
        return ssl
    }

    private fun escapeImapArg(value: String): String =
        "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

    fun fetchRecentSubjects(maxSubjects: Int = 10): EmailCheckResult {
        val cfg = loadConfig() ?: return EmailCheckResult(false, "Email account not configured yet")
        val secret = getSecret()
        if (secret.isNullOrBlank()) return EmailCheckResult(false, "Missing email App Password / token in SecureStore")

        return try {
            val subjects = VpnResilientNetwork.runSuspendWithRetry(maxRetries = 2, baseDelayMs = 600L) {
                openTlsSocket(cfg.imapHost, cfg.imapPort).use { sock ->
                    val reader = BufferedReader(InputStreamReader(sock.getInputStream(), Charsets.UTF_8))
                    val writer = PrintWriter(OutputStreamWriter(sock.getOutputStream(), Charsets.UTF_8), true)

                    fun readUntilTag(tag: String): List<String> {
                        val lines = mutableListOf<String>()
                        while (true) {
                            val line = reader.readLine() ?: break
                            lines.add(line)
                            if (line.startsWith("$tag ")) break
                        }
                        return lines
                    }

                    reader.readLine()
                    writer.println("A1 LOGIN ${escapeImapArg(cfg.emailAddress)} ${escapeImapArg(secret)}")
                    val loginLines = readUntilTag("A1")
                    if (loginLines.lastOrNull()?.contains("OK", ignoreCase = true) != true) {
                        error("IMAP login failed: ${loginLines.lastOrNull().orEmpty()}")
                    }

                    writer.println("A2 SELECT INBOX")
                    val selectLines = readUntilTag("A2")
                    var totalMsgs = 0
                    for (l in selectLines) {
                        val m = Regex("\\*\\s+(\\d+)\\s+EXISTS").find(l)
                        if (m != null) totalMsgs = m.groupValues[1].toIntOrNull() ?: 0
                    }

                    val found = mutableListOf<String>()
                    if (totalMsgs > 0) {
                        val startSeq = (totalMsgs - maxSubjects.coerceIn(1, 25) + 1).coerceAtLeast(1)
                        writer.println("A3 FETCH $startSeq:$totalMsgs BODY[HEADER.FIELDS (SUBJECT FROM DATE)]")
                        val fetchLines = readUntilTag("A3")
                        for (line in fetchLines) {
                            if (line.startsWith("Subject:", ignoreCase = true)) {
                                found.add(line.substringAfter(":").trim())
                            }
                        }
                    }

                    writer.println("A4 LOGOUT")
                    runCatching { readUntilTag("A4") }
                    found.reversed()
                }
            }

            if (subjects.isNotEmpty()) {
                val summaryBody = subjects.joinToString("\n") { "• $it" }
                storagePool?.storeKnowledgeResilient(
                    category = "email-inbox",
                    title = "Inbox scan for ${cfg.emailAddress}",
                    body = summaryBody,
                    source = "EmailHubClient"
                ) ?: knowledgeStore.put("email-inbox", "Inbox scan for ${cfg.emailAddress}", summaryBody, "EmailHubClient")
            }

            EmailCheckResult(
                ok = true,
                message = "Fetched ${subjects.size} recent subject(s)",
                recentSubjects = subjects
            )
        } catch (ex: Exception) {
            knowledgeStore.audit(
                actor = "email-hub",
                action = "fetch_subjects",
                target = cfg.emailAddress,
                outcome = "failed",
                detail = ex.message ?: "IMAP error"
            )
            EmailCheckResult(false, ex.message ?: "Failed to check inbox over VPN")
        }
    }

    fun sendNotificationEmail(toAddress: String, subject: String, body: String): EmailCheckResult {
        val cfg = loadConfig() ?: return EmailCheckResult(false, "Email account not configured yet")
        val secret = getSecret()
        if (secret.isNullOrBlank()) return EmailCheckResult(false, "Missing email App Password / token in SecureStore")

        return try {
            VpnResilientNetwork.runSuspendWithRetry(maxRetries = 2, baseDelayMs = 600L) {
                openTlsSocket(cfg.smtpHost, cfg.smtpPort).use { sock ->
                    val reader = BufferedReader(InputStreamReader(sock.getInputStream(), Charsets.UTF_8))
                    val writer = PrintWriter(OutputStreamWriter(sock.getOutputStream(), Charsets.UTF_8), true)

                    fun expectCode(vararg codes: String): String {
                        val responseLines = mutableListOf<String>()
                        while (true) {
                            val line = reader.readLine() ?: break
                            responseLines.add(line)
                            if (line.length >= 4 && line[3] == ' ') break
                        }
                        val joined = responseLines.joinToString(" | ")
                        if (codes.none { code -> responseLines.any { it.startsWith(code) } }) {
                            error("SMTP unexpected response: $joined")
                        }
                        return joined
                    }

                    expectCode("220")
                    writer.println("EHLO ai-universal-hub.local")
                    expectCode("250")
                    writer.println("AUTH LOGIN")
                    expectCode("334")
                    writer.println(Base64.encodeToString(cfg.emailAddress.toByteArray(Charsets.UTF_8), Base64.NO_WRAP))
                    expectCode("334")
                    writer.println(Base64.encodeToString(secret.toByteArray(Charsets.UTF_8), Base64.NO_WRAP))
                    expectCode("235")

                    writer.println("MAIL FROM:<${cfg.emailAddress}>")
                    expectCode("250")
                    writer.println("RCPT TO:<${toAddress.trim()}>")
                    expectCode("250", "251")
                    writer.println("DATA")
                    expectCode("354")

                    val cleanSubject = subject.replace("\r", "").replace("\n", " ")
                    val cleanBody = body.replace("\r\n", "\n").replace("\n", "\r\n")
                    writer.println("From: <${cfg.emailAddress}>")
                    writer.println("To: <${toAddress.trim()}>")
                    writer.println("Subject: $cleanSubject")
                    writer.println("Content-Type: text/plain; charset=utf-8")
                    writer.println()
                    writer.println(cleanBody)
                    writer.println(".")
                    expectCode("250")

                    writer.println("QUIT")
                    runCatching { expectCode("221") }
                }
            }

            knowledgeStore.audit(
                actor = "email-hub",
                action = "send_email",
                target = toAddress.trim(),
                outcome = "success",
                detail = "Subject: $subject"
            )
            EmailCheckResult(true, "Email sent to ${toAddress.trim()}")
        } catch (ex: Exception) {
            knowledgeStore.audit(
                actor = "email-hub",
                action = "send_email",
                target = toAddress.trim(),
                outcome = "failed",
                detail = ex.message ?: "SMTP error"
            )
            EmailCheckResult(false, ex.message ?: "Failed to send email over VPN")
        }
    }
}
