package com.aihub.app

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private class Svc(val name: String, val keyUrl: String, val host: String)

private val SERVICES = listOf(
    Svc("Groq", "https://console.groq.com/keys", "groq.com"),
    Svc("OpenRouter", "https://openrouter.ai/keys", "openrouter.ai"),
    Svc("Gemini", "https://aistudio.google.com/apikey", "googleapis.com"),
    Svc("OpenAI", "https://platform.openai.com/api-keys", "openai.com")
)

private fun hostOf(p: Provider): String {
    return try {
        Uri.parse(p.baseUrl).host ?: p.baseUrl
    } catch (e: Exception) {
        p.baseUrl
    }
}

private fun isLocalHost(h: String): Boolean {
    return h == "127.0.0.1" || h == "localhost" || h.startsWith("192.168.") || h.startsWith("10.")
}

@Composable
fun CloudSection(vm: HubVM, accent: Color) {
    val ctx = LocalContext.current
    var add by remember { mutableStateOf(false) }

    fun openPage(url: String) {
        try {
            val i = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(i)
        } catch (e: Exception) {
            Toast.makeText(ctx, "تعذر فتح المتصفح", Toast.LENGTH_SHORT).show()
        }
    }

    Text("☁ الحسابات السحابية", color = accent, fontSize = 17.sp, fontWeight = FontWeight.Bold)
    Text(
        "أضف أكثر من حساب لنفس الخدمة (بريد آخر ومفتاح آخر). اكتب البريد في اسم المزود، مثل: Groq - بريدك. كل الحسابات تظهر في قائمة النماذج.",
        color = SilverColor,
        fontSize = 12.sp
    )
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        LBtn("＋ إضافة حساب", accent) { add = true }
    }

    val groups = vm.providers.groupBy { hostOf(it) }
    if (groups.isEmpty()) {
        Text("لا توجد حسابات بعد.", color = SilverColor, fontSize = 13.sp)
    }
    groups.forEach { entry ->
        val host = entry.key
        val list = entry.value
        val all = list.flatMap { it.models }.distinct().size
        LCard {
            Text(
                (if (isLocalHost(host)) "🏠 " else "☁ ") + host,
                color = accent,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp
            )
            Text(
                "الحسابات: ${list.size} | النماذج المميزة: $all",
                color = SilverColor,
                fontSize = 12.sp
            )
            list.forEach { p ->
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                ) {
                    Text(
                        "• ${p.name} (${p.models.size})",
                        color = TextColor,
                        fontSize = 13.sp,
                        modifier = Modifier.weight(1f),
                        maxLines = 1
                    )
                    LBtn("🔄", accent) { vm.refreshProvider(p.id) }
                }
            }
        }
    }

    Text("إنشاء حساب أو مفتاح جديد (تسجّل أنت ببريدك)", color = TextColor, fontSize = 13.sp)
    Row(
        Modifier.then(Modifier),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        SERVICES.take(2).forEach { s -> LBtn(s.name, accent) { openPage(s.keyUrl) } }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        SERVICES.drop(2).forEach { s -> LBtn(s.name, accent) { openPage(s.keyUrl) } }
    }

    if (add) AddProviderDialog(vm) { add = false }
}
