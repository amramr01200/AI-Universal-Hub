package com.aiuniversalhub.personal

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build

data class InstalledAppInfo(
    val appName: String,
    val packageName: String,
    val isSystemApp: Boolean
)

class InstalledAppsBridge(context: Context) {
    private val appContext = context.applicationContext
    private val pm: PackageManager = appContext.packageManager

    fun listInstalledApps(includeSystemApps: Boolean = false): List<InstalledAppInfo> {
        val apps = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.getInstalledApplications(0)
        }
        return apps.mapNotNull { info ->
            val sys = (info.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0
            if (!includeSystemApps && sys) return@mapNotNull null
            val label = pm.getApplicationLabel(info)?.toString()?.trim().orEmpty()
            InstalledAppInfo(
                appName = label.ifEmpty { info.packageName },
                packageName = info.packageName,
                isSystemApp = sys
            )
        }.sortedBy { it.appName.lowercase() }
    }

    fun launchApp(packageName: String): Boolean {
        val cleanPkg = packageName.trim()
        if (cleanPkg.isBlank()) return false
        val launchIntent = pm.getLaunchIntentForPackage(cleanPkg) ?: return false
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            appContext.startActivity(launchIntent)
            true
        }.getOrDefault(false)
    }

    fun summarizeForPrompt(limit: Int = 60): String {
        val list = listInstalledApps(includeSystemApps = false).take(limit)
        if (list.isEmpty()) return "No user apps found or package visibility restricted."
        return list.joinToString("\n") { "• ${it.appName} (${it.packageName})" }
    }
}
