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

@Composable
fun ToolsScreen(vm: HubVM, openChat: () -> Unit) {
    val ctx = LocalContext.current
    val accent = if (vm.gold) GoldColor else SilverColor
    var q by remember { mutableStateOf("") }
    val logText = vm.log.joinToString("\n") { it.toString() }
    val pkgs = vm.termuxPkgs.map { it.toString() }
    val shown = pkgs.filter { q.isBlank() || it.contains(q.trim(), true) }.take(60)

    Column(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("🛠 الأدوات", color = accent, fontSize = 20.sp, fontWeight = FontWeight.Bold)

        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            LBtn("💬 المحادثة", accent) { openChat() }
            LBtn("🔍 اكتشاف الخدمات المحلية", accent) { vm.discover() }
        }

        if (vm.working) {
            Text("⏳ جارٍ التنفيذ…", color = SilverColor, fontSize = 13.sp)
        }

        // ===== أدواتي =====
        Text("أدواتي وأوامري (تشغيل فوري)", color = accent, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        if (vm.tools.isEmpty()) {
            Text("لا توجد أدوات. أضفها من المكتبة.", color = SilverColor, fontSize = 13.sp)
        }
        vm.tools.forEach { t ->
            key(t.id) {
                LCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            SelectionContainer {
                                Column {
                                    Text(t.name, color = TextColor, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                    Text(
                                        t.command,
                                        color = SilverColor,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp,
                                        maxLines = 2
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        LBtn("▶ تشغيل", accent) { vm.runTool(t) }
                    }
                }
            }
        }

        // ===== حزم Termux =====
        Text("حزم Termux", color = accent, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            LBtn("⬇ جلب الحزم من Termux", accent) { vm.fetchTermuxPackages() }
            if (pkgs.isNotEmpty()) {
                LBtn("إضافة الكل للمكتبة", accent) { vm.addAllPkgTools() }
            }
        }
        if (pkgs.isNotEmpty()) {
            Text("عدد الحزم: ${pkgs.size}", color = SilverColor, fontSize = 12.sp)
            Field("بحث في الحزم", q, { q = it })
            shown.forEach { p ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(PanelColor, RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SelectionContainer(Modifier.weight(1f)) {
                        Text(p, color = TextColor, fontSize = 13.sp)
                    }
                    LBtn("＋ للمكتبة", accent) { vm.addPkgTool(p) }
                }
            }
            if (pkgs.size > shown.size && q.isBlank()) {
                Text("يظهر أول 60 فقط. استخدم البحث لبقية الحزم.", color = SilverColor, fontSize = 11.sp)
            }
        }

        // ===== السجل =====
        Text("السجل", color = accent, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        if (logText.isBlank()) {
            Text("لا يوجد سجل بعد.", color = SilverColor, fontSize = 13.sp)
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                LBtn("نسخ السجل", accent) { copyTo(ctx, logText) }
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 300.dp)
                    .background(Color(0xFF0A0A0A), RoundedCornerShape(8.dp))
                    .border(1.dp, LineColor, RoundedCornerShape(8.dp))
                    .verticalScroll(rememberScrollState())
                    .padding(8.dp)
            ) {
                SelectionContainer {
                    Text(logText, color = TextColor, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}
