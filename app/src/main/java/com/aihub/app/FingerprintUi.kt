package com.aihub.app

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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun FingerprintSection(vm: HubVM, accent: Color) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var q by remember { mutableStateOf("") }
    var result by remember { mutableStateOf("") }
    var running by remember { mutableStateOf(false) }

    val list = vm.apps.filter {
        q.isNotBlank() && (it.label.contains(q.trim(), true) || it.pkg.contains(q.trim(), true))
    }.take(15)

    Text("🔎 البصمة (Fingerprinting)", color = accent, fontWeight = FontWeight.Bold, fontSize = 15.sp)
    Text(
        "بصمة تطبيق مثبّت على جهازك: التوقيع والـ APK والإطار والصلاحيات. اكتب اسم التطبيق في البحث.",
        color = SilverColor,
        fontSize = 12.sp
    )
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        LBtn("📱 بصمة جهازي", accent) { result = Fingerprint.device() }
        if (vm.apps.isEmpty()) {
            LBtn("تحميل قائمة التطبيقات", accent) { vm.loadApps() }
        }
    }
    if (vm.apps.isNotEmpty()) {
        Field("ابحث عن تطبيق", q, { q = it })
    }
    list.forEach { a ->
        Row(
            Modifier
                .fillMaxWidth()
                .background(Panel2Color, RoundedCornerShape(8.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(a.label, color = TextColor, fontSize = 13.sp, maxLines = 1)
                Text(a.pkg, color = SilverColor, fontSize = 10.sp, maxLines = 1)
            }
            LBtn("بصمة", accent) {
                if (!running) {
                    running = true
                    result = "⏳ جارٍ الفحص…"
                    scope.launch {
                        val r = withContext(Dispatchers.IO) { Fingerprint.app(ctx, a.pkg) }
                        result = r
                        running = false
                    }
                }
            }
        }
    }

    if (result.isNotBlank()) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            LBtn("نسخ", accent) { copyTo(ctx, result) }
            LBtn("🤖 حلّل بالنموذج", accent) {
                vm.send("حلّل بصمة التطبيق التالي، وأخبرني عن أمان التوقيع والصلاحيات الحساسة وأي ملاحظات مهمة:\n\n" + result)
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 360.dp)
                .background(Color(0xFF0A0A0A), RoundedCornerShape(8.dp))
                .border(1.dp, LineColor, RoundedCornerShape(8.dp))
                .verticalScroll(rememberScrollState())
                .padding(8.dp)
        ) {
            SelectionContainer {
                Text(result, color = TextColor, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
            }
        }
    }
}
