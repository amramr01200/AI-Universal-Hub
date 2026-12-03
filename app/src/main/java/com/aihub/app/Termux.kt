package com.aihub.app

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

class TermuxResult(
    val ok: Boolean,
    val out: String,
    val err: String,
    val code: Int,
    val error: String
)

object Safety {
    private val rules: List<Pair<Regex, String>> = listOf(
        Pair(
            Regex("rm\\s+(-\\S+\\s+)*(/|~|\\\$HOME|/data|/sdcard|/storage|\\*)/?(\\s|\$)"),
            "حذف شامل للمجلد الرئيسي أو التخزين أو كل الملفات"
        ),
        Pair(Regex("\\bmkfs(\\.|\\s)"), "تهيئة قسم أو قرص"),
        Pair(Regex("\\bdd\\s+[^|;&]*of=/dev/"), "كتابة مباشرة على قرص"),
        Pair(Regex(">\\s*/dev/(sd|mmcb|block)"), "كتابة مباشرة على قرص"),
        Pair(Regex(":\\(\\)\\s*\\{"), "قنبلة عمليات تعطل الجهاز"),
        Pair(Regex("chmod\\s+-R\\s+\\S+\\s+/(\\s|\$)"), "تغيير صلاحيات كل النظام")
    )

    fun check(cmd: String): String? {
        for (r in rules) {
            if (r.first.containsMatchIn(cmd)) return r.second
        }
        return null
    }
}

object Termux {
    const val PKG = "com.termux"
    const val PERM = "com.termux.permission.RUN_COMMAND"
    private const val SERVICE = "com.termux.app.RunCommandService"
    private const val ACTION = "com.termux.RUN_COMMAND"
    private const val RESULT = "com.aihub.app.TERMUX_RESULT"
    private const val BASH = "/data/data/com.termux/files/usr/bin/bash"
    private const val HOME = "/data/data/com.termux/files/home"

    private val callbacks = HashMap<Int, (TermuxResult) -> Unit>()
    private var counter = 1000
    private var registered = false

    fun installed(ctx: Context): Boolean = try {
        ctx.packageManager.getPackageInfo(PKG, 0)
        true
    } catch (e: Exception) {
        false
    }

    fun hasPermission(ctx: Context): Boolean =
        ctx.checkSelfPermission(PERM) == PackageManager.PERMISSION_GRANTED

    fun quote(s: String): String = "'" + s.replace("'", "'\\''") + "'"

    private fun prepare(command: String): String {
        val c = command.trim()
        return if (c.startsWith("ubuntu:")) {
            "proot-distro login ubuntu -- bash -lc " + quote(c.removePrefix("ubuntu:").trim())
        } else {
            c
        }
    }

    fun background(command: String, logName: String): String =
        "nohup bash -c " + quote(prepare(command)) + " > ~/" + logName + " 2>&1 &\nsleep 1\necho started"

    private fun ensureReceiver(app: Context) {
        if (registered) return
        val rc = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                val id = i.getIntExtra("aihub_id", -1)
                val cb = callbacks.remove(id) ?: return
                val b = i.getBundleExtra("result")
                if (b == null) {
                    cb(TermuxResult(false, "", "", -1, "لم يرجع Termux نتيجة"))
                    return
                }
                val out = b.getString("stdout", "") ?: ""
                val err = b.getString("stderr", "") ?: ""
                val msg = b.getString("errmsg", "") ?: ""
                val code = if (b.containsKey("exitCode")) b.getInt("exitCode") else 0
                cb(TermuxResult(msg.isBlank() && code == 0, out, err, code, msg))
            }
        }
        ContextCompat.registerReceiver(
            app, rc, IntentFilter(RESULT), ContextCompat.RECEIVER_NOT_EXPORTED
        )
        registered = true
    }

    fun run(ctx: Context, command: String, cb: ((TermuxResult) -> Unit)?) {
        val app = ctx.applicationContext
        if (!installed(app)) {
            cb?.invoke(TermuxResult(false, "", "", -1, "Termux غير مثبت"))
            return
        }
        if (!hasPermission(app)) {
            cb?.invoke(TermuxResult(false, "", "", -1, "صلاحية تشغيل الأوامر في Termux غير ممنوحة"))
            return
        }
        ensureReceiver(app)
        counter++
        val id = counter
        if (cb != null) callbacks[id] = cb
        try {
            val svc = Intent(ACTION)
            svc.setClassName(PKG, SERVICE)
            svc.putExtra("com.termux.RUN_COMMAND_PATH", BASH)
            svc.putExtra("com.termux.RUN_COMMAND_ARGUMENTS", arrayOf("-lc", prepare(command)))
            svc.putExtra("com.termux.RUN_COMMAND_WORKDIR", HOME)
            svc.putExtra("com.termux.RUN_COMMAND_BACKGROUND", true)
            val ri = Intent(RESULT)
            ri.setPackage(app.packageName)
            ri.putExtra("aihub_id", id)
            var flags = PendingIntent.FLAG_UPDATE_CURRENT
            if (Build.VERSION.SDK_INT >= 31) flags = flags or PendingIntent.FLAG_MUTABLE
            val pi = PendingIntent.getBroadcast(app, id, ri, flags)
            svc.putExtra("com.termux.RUN_COMMAND_PENDING_INTENT", pi)
            app.startService(svc)
        } catch (e: Exception) {
            callbacks.remove(id)
            cb?.invoke(TermuxResult(false, "", "", -1, e.message ?: "فشل تشغيل الأمر"))
        }
    }
}
