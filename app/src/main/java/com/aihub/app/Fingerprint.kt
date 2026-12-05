package com.aihub.app

import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipFile

object Fingerprint {

    private fun hex(b: ByteArray): String =
        b.joinToString(":") { String.format(Locale.US, "%02X", it.toInt() and 0xFF) }

    private fun bytesHash(algo: String, data: ByteArray): String =
        hex(MessageDigest.getInstance(algo).digest(data))

    private fun fileHash(f: File, algo: String): String {
        val md = MessageDigest.getInstance(algo)
        FileInputStream(f).use { s ->
            val buf = ByteArray(65536)
            while (true) {
                val n = s.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return hex(md.digest())
    }

    private fun date(ms: Long): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(ms))

    private fun sizeText(b: Long): String {
        val kb = 1024.0
        val mb = kb * 1024
        val gb = mb * 1024
        return when {
            b >= gb -> String.format(Locale.US, "%.2f GB", b / gb)
            b >= mb -> String.format(Locale.US, "%.2f MB", b / mb)
            b >= kb -> String.format(Locale.US, "%.1f KB", b / kb)
            else -> "$b B"
        }
    }

    @Suppress("DEPRECATION")
    private fun signatures(pm: PackageManager, pkg: String): List<Signature> {
        return if (Build.VERSION.SDK_INT >= 28) {
            val si = pm.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo
            if (si == null) emptyList()
            else if (si.hasMultipleSigners()) si.apkContentsSigners.toList()
            else si.signingCertificateHistory.toList()
        } else {
            (pm.getPackageInfo(pkg, PackageManager.GET_SIGNATURES).signatures ?: emptyArray()).toList()
        }
    }

    private fun scanApk(path: String): List<String> {
        val out = ArrayList<String>()
        try {
            ZipFile(path).use { z ->
                val names = ArrayList<String>()
                val e = z.entries()
                while (e.hasMoreElements()) names.add(e.nextElement().name)
                fun has(s: String) = names.any { it.contains(s, true) }

                val fw = ArrayList<String>()
                if (has("libflutter.so")) fw.add("Flutter")
                if (has("libreactnativejni.so") || has("index.android.bundle")) fw.add("React Native")
                if (has("libunity.so")) fw.add("Unity")
                if (has("libil2cpp.so")) fw.add("IL2CPP")
                if (has("libmonodroid.so") || has("assemblies/")) fw.add("Xamarin/.NET")
                if (has("assets/www/") || has("cordova")) fw.add("Cordova/WebView")
                if (has("kotlin/")) fw.add("Kotlin")
                if (has("libgodot")) fw.add("Godot")
                out.add(
                    "الإطار المكتشف: " +
                        (if (fw.isEmpty()) "Java/Kotlin أصلي أو غير معروف" else fw.joinToString("، "))
                )

                val dex = names.count { it.startsWith("classes") && it.endsWith(".dex") }
                out.add("ملفات dex: $dex")

                val abis = LinkedHashSet<String>()
                names.forEach {
                    if (it.startsWith("lib/")) {
                        val p = it.split("/")
                        if (p.size >= 3) abis.add(p[1])
                    }
                }
                out.add("معماريات المعالج: " + (if (abis.isEmpty()) "لا مكتبات أصلية" else abis.joinToString(", ")))
                out.add("عدد الملفات داخل الحزمة: ${names.size}")
            }
        } catch (e: Exception) {
            out.add("تعذر فحص محتوى الحزمة: ${e.message}")
        }
        return out
    }

    private val SENSITIVE = listOf(
        "CAMERA", "RECORD_AUDIO", "READ_SMS", "SEND_SMS", "RECEIVE_SMS",
        "READ_CONTACTS", "READ_CALL_LOG", "ACCESS_FINE_LOCATION",
        "ACCESS_BACKGROUND_LOCATION", "SYSTEM_ALERT_WINDOW",
        "REQUEST_INSTALL_PACKAGES", "BIND_ACCESSIBILITY_SERVICE",
        "QUERY_ALL_PACKAGES", "MANAGE_EXTERNAL_STORAGE", "READ_PHONE_STATE"
    )

    @Suppress("DEPRECATION")
    fun app(ctx: Context, pkg: String): String {
        val pm = ctx.packageManager
        val lines = ArrayList<String>()
        try {
            val pi = pm.getPackageInfo(pkg, PackageManager.GET_PERMISSIONS)
            val ai = pi.applicationInfo
            lines.add("التطبيق: " + (if (ai != null) pm.getApplicationLabel(ai).toString() else pkg))
            lines.add("الحزمة: $pkg")
            lines.add("الإصدار: ${pi.versionName} (${PackageInfoCompat.getLongVersionCode(pi)})")
            lines.add("تاريخ التثبيت: ${date(pi.firstInstallTime)}")
            lines.add("آخر تحديث: ${date(pi.lastUpdateTime)}")
            val installer = try {
                pm.getInstallerPackageName(pkg)
            } catch (e: Exception) {
                null
            }
            lines.add("مصدر التثبيت: " + (installer ?: "غير معروف / تثبيت يدوي"))

            if (ai != null) {
                lines.add("الأندرويد المستهدف: ${ai.targetSdkVersion} | الأدنى: ${ai.minSdkVersion}")
                val sys = (ai.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0
                val dbg = (ai.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
                lines.add(
                    "تطبيق نظام: " + (if (sys) "نعم" else "لا") +
                        " | قابل للتنقيح: " + (if (dbg) "نعم" else "لا")
                )
            }

            lines.add("")
            lines.add("— التوقيع —")
            val sigs = try {
                signatures(pm, pkg)
            } catch (e: Exception) {
                emptyList()
            }
            if (sigs.isEmpty()) lines.add("لا توقيع متاح")
            sigs.forEachIndexed { i, s ->
                val raw = s.toByteArray()
                lines.add("شهادة ${i + 1}:")
                try {
                    val cert = CertificateFactory.getInstance("X.509")
                        .generateCertificate(ByteArrayInputStream(raw)) as X509Certificate
                    lines.add("  الموقِّع: ${cert.subjectX500Principal.name}")
                    lines.add("  صالحة حتى: ${date(cert.notAfter.time)}")
                } catch (e: Exception) {
                    lines.add("  تعذر قراءة الشهادة")
                }
                lines.add("  SHA-256: ${bytesHash("SHA-256", raw)}")
                lines.add("  SHA-1: ${bytesHash("SHA-1", raw)}")
            }

            if (ai != null) {
                lines.add("")
                lines.add("— ملف الـ APK —")
                val f = File(ai.sourceDir)
                lines.add("الحجم: ${sizeText(f.length())}")
                try {
                    lines.add("SHA-256: ${fileHash(f, "SHA-256")}")
                    lines.add("MD5: ${fileHash(f, "MD5")}")
                } catch (e: Exception) {
                    lines.add("تعذر حساب بصمة الملف: ${e.message}")
                }
                lines.add("")
                lines.add("— المحتوى —")
                lines.addAll(scanApk(ai.sourceDir))
            }

            val perms = pi.requestedPermissions?.toList() ?: emptyList()
            lines.add("")
            lines.add("— الصلاحيات —")
            lines.add("المطلوبة: ${perms.size}")
            val hits = perms.filter { p -> SENSITIVE.any { p.endsWith(it) } }
            lines.add("الحساسة: " + (if (hits.isEmpty()) "لا شيء" else ""))
            hits.forEach { lines.add("  • ${it.substringAfterLast('.')}") }
        } catch (e: PackageManager.NameNotFoundException) {
            lines.add("التطبيق غير موجود: $pkg")
        } catch (e: Exception) {
            lines.add("خطأ: ${e.message}")
        }
        return lines.joinToString("\n")
    }

    fun device(): String {
        val lines = ArrayList<String>()
        lines.add("الجهاز: ${Build.MANUFACTURER} ${Build.MODEL}")
        lines.add("أندرويد: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
        lines.add("تحديث الأمان: ${Build.VERSION.SECURITY_PATCH}")
        lines.add("المعالج: ${Build.SUPPORTED_ABIS.joinToString(", ")}")
        lines.add("اللوحة: ${Build.BOARD} | الجهاز: ${Build.DEVICE}")
        lines.add("Build fingerprint:")
        lines.add(Build.FINGERPRINT)
        return lines.joinToString("\n")
    }
}
