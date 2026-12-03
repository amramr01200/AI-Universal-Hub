package com.aihub.app

import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun IoSection(vm: HubVM, accent: Color) {
    val ctx = LocalContext.current
    var paste by remember { mutableStateOf("") }
    var fmt by remember { mutableStateOf("json") }
    var withKeys by remember { mutableStateOf(true) }
    var out by remember { mutableStateOf("") }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) vm.importUri(uri)
    }

    val saver = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("*/*")
    ) { uri: Uri? ->
        if (uri != null) vm.writeTo(uri, out)
    }

    // ===== استيراد =====
    Text("⬇ استيراد", color = accent, fontSize = 17.sp, fontWeight = FontWeight.Bold)
    Text(
        "ملف أو نص يحتوي مزودين وأدوات وأوامر. المكرر يُحدَّث ولا يُضاف مرتين.",
        color = SilverColor,
        fontSize = 12.sp
    )
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        LBtn("📁 اختيار ملف", accent) { picker.launch(arrayOf("*/*")) }
        LBtn("📋 لصق من الحافظة", accent) {
            val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val s = cm.primaryClip?.getItemAt(0)?.coerceToText(ctx)?.toString()
            if (!s.isNullOrBlank()) paste = s
        }
    }
    Field("أو الصق النص هنا", paste, { paste = it }, single = false, minLines = 5)
    LBtn("استيراد من النص", accent) {
        if (paste.isNotBlank()) {
            vm.importText(paste)
            paste = ""
        }
    }

    Spacer(Modifier.height(10.dp))

    // ===== تصدير =====
    Text("⬆ تصدير", color = accent, fontSize = 17.sp, fontWeight = FontWeight.Bold)
    Text(
        "كل المزودين والأدوات والأوامر والملفات.",
        color = SilverColor,
        fontSize = 12.sp
    )
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("json" to "JSON", "md" to "Markdown", "txt" to "نص").forEach { f ->
            Text(
                f.second,
                color = if (fmt == f.first) Color.Black else accent,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .background(if (fmt == f.first) accent else Panel2Color, RoundedCornerShape(16.dp))
                    .clickable { fmt = f.first }
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            )
        }
    }
    Row(
        Modifier.clickable { withKeys = !withKeys },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = withKeys,
            onCheckedChange = { withKeys = it },
            colors = CheckboxDefaults.colors(checkedColor = accent)
        )
        Text("تضمين مفاتيح API", color = TextColor, fontSize = 13.sp)
    }
    if (withKeys) {
        Text(
            "⚠ المفاتيح ستكون بنص صريح. لا ترفع الملف إلى GitHub ولا تشاركه مع أحد.",
            color = Color(0xFFFF6B6B),
            fontSize = 12.sp
        )
    }
    LBtn("إنشاء التصدير", accent) {
        out = vm.exportText(fmt, withKeys)
    }

    if (out.isNotBlank()) {
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            LBtn("نسخ الكل", accent) { copyTo(ctx, out) }
            LBtn("💾 حفظ كملف", accent) { saver.launch("aihub-library.$fmt") }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 320.dp)
                .background(Color(0xFF0A0A0A), RoundedCornerShape(8.dp))
                .border(1.dp, LineColor, RoundedCornerShape(8.dp))
                .verticalScroll(rememberScrollState())
                .padding(8.dp)
        ) {
            SelectionContainer {
                Text(out, color = TextColor, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
            }
        }
    }
}
