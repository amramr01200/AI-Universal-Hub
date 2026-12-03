package com.aihub.app

import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat

private const val TERMUX_PKG = "com.termux"
private const val TERMUX_PERM = "com.termux.permission.RUN_COMMAND"

@Composable
fun SettingsScreen(vm: HubVM) {
    val ctx = LocalContext.current
    val accent = if (vm.gold) GoldColor else SilverColor
    var tick by remember { mutableStateOf(0) }
    var appQ by remember { mutableStateOf("") }

    val installed = remember(tick) {
        try {
            ctx.packageManager.getPackageInfo(TERMUX_PKG, 0)
            true
        } catch (e: Exception) {
            false
        }
    }
    val granted = remember(tick) {
        ContextCompat.checkSelfPermission(ctx, TERMUX_PERM) == PackageManager.PERMISSION_GRANTED
    }
    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { tick++ }

    val apps = vm.apps.filter {
        appQ.isBlank() || it.label.contains(appQ.trim(), true) || it.pkg.contains(appQ.trim(), true)
    }.take(60)

    Column(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("⚙ الإعدادات", color = accent, fontSize = 20.sp, fontWeight = FontWeight.Bold)

        // ===== المظهر والموجّه =====
        LCard {
            Text("عام", color = accent, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                LBtn(if (vm.gold) "🎨 الثيم: ذهبي" else "🎨 الثيم: فضي", accent) { vm.toggleGold() }
                LBtn(if (vm.routerOn) "🤖 الموجّه: يعمل" else "🤖 الموجّه: متوقف", accent) { vm.toggleRouter() }
            }
            Text(
                "الموجّه: عند فشل النموذج المختار يجرب نماذج أخرى. في الوضع التلقائي يختار الأفضل حسب إحصاءات النجاح.",
                color = SilverColor,
                fontSize = 12.sp
            )
        }

        // ===== الشبكة =====
        LCard {
            Text("الشبكة و VPN", color = accent, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Text(
                "الإنترنت: " + (if (vm.online) "متصل" else "غير متصل") +
                    " | VPN: " + (if (vm.vpn) "يعمل" else "متوقف"),
                color = TextColor,
                fontSize = 13.sp
            )
            Text(
                "التطبيق يتبع النظام تلقائياً. الأدوات المحلية (127.0.0.1) لا تتأثر بـ VPN.",
                color = SilverColor,
                fontSize = 12.sp
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                LBtn("🔄 تحديث", accent) { vm.refreshNet() }
                LBtn("إعدادات VPN", accent) { vm.openVpn() }
            }
        }

        // ===== Termux =====
        LCard {
            Text("Termux", color = accent, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Text("التثبيت: " + (if (installed) "مثبّت" else "غير مثبّت"), color = TextColor, fontSize = 13.sp)
            Text("إذن التنفيذ: " + (if (granted) "ممنوح" else "غير ممنوح"), color = TextColor, fontSize = 13.sp)
            if (installed && !granted) {
                LBtn("منح إذن RUN_COMMAND", accent) { permLauncher.launch(TERMUX_PERM) }
            }
            Text("لتفعيل التنفيذ من التطبيق، شغّل هذا الأمر داخل Termux ثم أعد تشغيله:", color = SilverColor, fontSize = 12.sp)
            SelectionContainer {
                Text(
                    "mkdir -p ~/.termux && echo 'allow-external-apps=true' >> ~/.termux/termux.properties",
                    color = TextColor,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF0A0A0A), RoundedCornerShape(8.dp))
                        .padding(8.dp)
                )
            }
            LBtn("نسخ الأمر", accent) {
                copyTo(ctx, "mkdir -p ~/.termux && echo 'allow-external-apps=true' >> ~/.termux/termux.properties")
            }
            LBtn("🔄 إعادة فحص", accent) { tick++ }
        }

        // ===== الحسابات السحابية =====
        LCard { CloudSection(vm, accent) }

        // ===== التطبيقات المثبتة =====
        LCard {
            Text("التطبيقات المثبتة", color = accent, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Text(
                "زر التحليل يرسل اسم التطبيق وحزمته للنموذج في المحادثة. افتح المحادثة لرؤية الرد.",
                color = SilverColor,
                fontSize = 12.sp
            )
            LBtn("📱 تحميل القائمة", accent) { vm.loadApps() }
            if (vm.apps.isNotEmpty()) {
                Text("العدد: ${vm.apps.size}", color = SilverColor, fontSize = 12.sp)
                Field("بحث", appQ, { appQ = it })
                apps.forEach { a ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .background(Panel2Color, RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SelectionContainer(Modifier.weight(1f)) {
                            Column {
                                Text(a.label, color = TextColor, fontSize = 13.sp, maxLines = 1)
                                Text(a.pkg, color = SilverColor, fontSize = 10.sp, maxLines = 1)
                            }
                        }
                        LBtn("تحليل", accent) { vm.analyzeApp(a) }
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}
