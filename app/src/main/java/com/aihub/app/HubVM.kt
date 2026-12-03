package com.aihub.app

import android.app.Application
import android.content.pm.PackageManager
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class HubVM(app: Application) : HubLibrary(app) {

    private fun addLog(s: String) {
        log.add(0, s)
        while (log.size > 30) log.removeAt(log.size - 1)
    }

    private fun fmt(r: TermuxResult): String {
        val sb = StringBuilder()
        sb.append(if (r.ok) "✔ " else "✖ ")
        if (r.out.isNotBlank()) sb.append(r.out.trim().take(3000))
        if (r.err.isNotBlank()) sb.append("\n").append(r.err.trim().take(1500))
        if (r.error.isNotBlank()) sb.append("\n").append(r.error)
        sb.append("\n(كود الخروج ").append(r.code).append(")")
        return sb.toString().trim()
    }

    fun runTool(t: ToolItem) {
        runCommand(t.command, t.name, t.port, t.background)
    }

    fun runCommand(cmd: String, name: String, port: Int, bg: Boolean) {
        val c = cmd.trim()
        if (c.isEmpty()) return
        val why = Safety.check(c)
        if (why != null) {
            danger = DangerAsk(c, why, name, port, bg)
            return
        }
        exec(c, name, port, bg)
    }

    fun answerDanger(yes: Boolean) {
        val d = danger ?: return
        danger = null
        if (yes) exec(d.command, d.name, d.port, d.bg)
    }

    private fun exec(cmd: String, name: String, port: Int, bg: Boolean) {
        val title = if (name.isBlank()) cmd else name
        if (bg) {
            addLog("▶ " + title + " (في الخلفية)")
            Termux.run(ctx(), Termux.background(cmd, "aihub-bg.log")) { r ->
                if (!r.ok) {
                    addLog("✖ " + r.error.ifBlank { r.err.ifBlank { "فشل التشغيل" } })
                } else {
                    addLog("بدأ التشغيل. السجل في ~/aihub-bg.log")
                    watchPort(port)
                }
            }
        } else {
            addLog("▶ " + title)
            Termux.run(ctx(), cmd) { r ->
                addLog(fmt(r))
            }
        }
    }

    fun fetchTermuxPackages() {
        status = "جارٍ جلب الحزم من Termux..."
        val cmd = "pkg list-installed 2>/dev/null | cut -d/ -f1 | grep -v Listing"
        Termux.run(ctx(), cmd) { r ->
            if (!r.ok) {
                status = r.error.ifBlank { r.err.ifBlank { "فشل جلب الحزم" } }
            } else {
                val names = r.out.lines().map { it.trim() }.filter { it.isNotEmpty() }
                termuxPkgs.clear()
                termuxPkgs.addAll(names)
                status = "تم جلب " + names.size + " حزمة"
            }
        }
    }

    fun addPkgTool(pkg: String) {
        val res = Merge.tools(
            tools.toList(),
            listOf(ToolItem(name = pkg, command = pkg + " --help", note = "أداة من Termux"))
        )
        setTools(res.first)
        status = res.second.text("الأدوات")
    }

    fun addAllPkgTools() {
        val inc = termuxPkgs.map { ToolItem(name = it, command = it + " --help", note = "أداة من Termux") }
        val res = Merge.tools(tools.toList(), inc)
        setTools(res.first)
        status = res.second.text("الأدوات")
    }

    @Suppress("DEPRECATION")
    fun loadApps() {
        viewModelScope.launch {
            working = true
            val list = withContext(Dispatchers.IO) {
                try {
                    val pm = ctx().packageManager
                    pm.getInstalledApplications(0)
                        .map { AppInfo(pm.getApplicationLabel(it).toString(), it.packageName) }
                        .sortedBy { it.label.lowercase() }
                } catch (e: Exception) {
                    emptyList()
                }
            }
            apps.clear()
            apps.addAll(list)
            working = false
        }
    }

    @Suppress("DEPRECATION")
    fun analyzeApp(a: AppInfo) {
        viewModelScope.launch {
            val rep = withContext(Dispatchers.IO) {
                try {
                    val pm = ctx().packageManager
                    val pi = pm.getPackageInfo(a.pkg, PackageManager.GET_PERMISSIONS)
                    val sb = StringBuilder()
                    sb.append("الاسم: ").append(a.label).append("\n")
                    sb.append("الحزمة: ").append(a.pkg).append("\n")
                    sb.append("الإصدار: ").append(pi.versionName ?: "؟").append("\n")
                    sb.append("targetSdk: ").append(pi.applicationInfo?.targetSdkVersion ?: 0).append("\n")
                    sb.append("الصلاحيات:\n")
                    val perms = pi.requestedPermissions
                    if (perms == null || perms.isEmpty()) {
                        sb.append("لا يوجد\n")
                    } else {
                        for (p in perms) sb.append("- ").append(p).append("\n")
                    }
                    sb.toString()
                } catch (e: Exception) {
                    "تعذر قراءة معلومات التطبيق: " + (e.message ?: "")
                }
            }
            send("حلل هذا التطبيق من ناحية الصلاحيات والمخاطر المحتملة:\n" + rep)
        }
    }
}
