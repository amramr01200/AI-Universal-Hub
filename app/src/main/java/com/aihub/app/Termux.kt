package com.aihub.app

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume

data class CmdResult(val stdout: String, val stderr: String, val exit: Int?, val error: String?)

object Termux {
    private const val PKG = "com.termux"
    const val PERM = "com.termux.permission.RUN_COMMAND"
    private const val BASH = "/data/data/com.termux/files/usr/bin/bash"
    private const val HOME = "/data/data/com.termux/files/home"
    private val counter = AtomicInteger(0)

    fun installed(ctx: Context) =
        runCatching { ctx.packageManager.getPackageInfo(PKG, 0); true }.getOrDefault(false)

    fun hasPermission(ctx: Context) =
        ContextCompat.checkSelfPermission(ctx, PERM) == PackageManager.PERMISSION_GRANTED

    suspend fun run(ctx: Context, cmd: String, timeoutMs: Long = 120_000): CmdResult {
        val app = ctx.applicationContext
        if (!installed(app)) return CmdResult("", "", null, "Termux غير مثبّت (استخدم نسخة F-Droid أو GitHub)")
        if (!hasPermission(app)) return CmdResult("", "", null, "إذن RUN_COMMAND غير ممنوح")

        val id = counter.incrementAndGet()
        val action = "com.aihub.app.TERMUX_RESULT.$id"

        val res = withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine<CmdResult> { cont ->
                val receiver = object : BroadcastReceiver() {
                    override fun onReceive(c: Context, i: Intent) {
                        runCatching { app.unregisterReceiver(this) }
                        val b = i.getBundleExtra("result")
                        val r = if (b == null) CmdResult("", "", null, "لم يصل ناتج من Termux")
                        else CmdResult(
                            b.getString("stdout").orEmpty(),
                            b.getString("stderr").orEmpty(),
                            if (b.containsKey("exitCode")) b.getInt("exitCode") else null,
                            b.getString("errmsg")?.takeIf { it.isNotBlank() }
                        )
                        if (cont.isActive) cont.resume(r)
                    }
                }
                ContextCompat.registerReceiver(
                    app, receiver, IntentFilter(action), ContextCompat.RECEIVER_NOT_EXPORTED
                )
                cont.invokeOnCancellation { runCatching { app.unregisterReceiver(receiver) } }

                var flags = PendingIntent.FLAG_ONE_SHOT
                if (Build.VERSION.SDK_INT >= 31) flags = flags or PendingIntent.FLAG_MUTABLE
                val pi = PendingIntent.getBroadcast(
                    app, id, Intent(action).setPackage(app.packageName), flags
                )

                val i = Intent()
                    .setClassName(PKG, "com.termux.app.RunCommandService")
                    .setAction("com.termux.RUN_COMMAND")
                    .putExtra("com.termux.RUN_COMMAND_PATH", BASH)
                    .putExtra("com.termux.RUN_COMMAND_ARGUMENTS", arrayOf("-c", cmd))
                    .putExtra("com.termux.RUN_COMMAND_WORKDIR", HOME)
                    .putExtra("com.termux.RUN_COMMAND_BACKGROUND", true)
                    .putExtra("com.termux.RUN_COMMAND_PENDING_INTENT", pi)
                try {
                    app.startService(i)
                } catch (e: Exception) {
                    runCatching { app.unregisterReceiver(receiver) }
                    if (cont.isActive) cont.resume(CmdResult("", "", null, "تعذّر تشغيل الأمر: ${e.message}"))
                }
            }
        }
        return res ?: CmdResult("", "", null, "انتهت المهلة (قد يكون الأمر ما زال يعمل في Termux)")
    }
}

/** تحذير فقط. التأكيد مطلوب قبل كل أمر على أي حال. */
object Safety {
    private val patterns = listOf(
        Regex("""\brm\s+(-[a-zA-Z]+\s+)*(/|~/?|\*)(\s|\z)"""),
        Regex("""\b(curl|wget)\b[^\n|]*\|\s*(sudo\s+)?(ba|z)?sh\b"""),
        Regex("""\bmkfs(\.\w+)?\b"""),
        Regex("""\bdd\b[^\n]*\bof=/dev/"""),
        Regex(""":\(\)\s*\{"""),
        Regex("""\bchmod\s+(-R\s+)?777\s+/"""),
        Regex(""">\s*/dev/(sd|mmcblk|block)""")
    )
    fun isDangerous(cmd: String) = patterns.any { it.containsMatchIn(cmd) }
}
