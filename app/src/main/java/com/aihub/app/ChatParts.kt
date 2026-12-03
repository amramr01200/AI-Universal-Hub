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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

fun sizeText(n: Number): String {
    val b = n.toLong()
    return when {
        b < 1024L -> "$b B"
        b < 1024L * 1024L -> "${b / 1024} KB"
        else -> String.format("%.1f MB", b / 1048576.0)
    }
}

private fun cleanCode(raw: String): String {
    val nl = raw.indexOf('\n')
    var body = raw
    if (nl in 0..20) {
        val first = raw.substring(0, nl).trim()
        if (first.all { it.isLetterOrDigit() || it in "+-#_." }) {
            body = raw.substring(nl + 1)
        }
    }
    return body.trimEnd()
}

private fun splitBlocks(text: String): List<Pair<Boolean, String>> {
    val out = ArrayList<Pair<Boolean, String>>()
    val parts = text.split("```")
    parts.forEachIndexed { i, p ->
        if (i % 2 == 0) {
            if (p.isNotBlank()) out.add(Pair(false, p.trim()))
        } else {
            out.add(Pair(true, cleanCode(p)))
        }
    }
    return out
}

@Composable
fun CodeBlock(code: String, accent: Color) {
    val ctx = LocalContext.current
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(
            Modifier
                .fillMaxWidth()
                .background(Color(0xFF0A0A0A), RoundedCornerShape(8.dp))
                .border(1.dp, LineColor, RoundedCornerShape(8.dp))
                .padding(8.dp)
        ) {
            Text(
                code,
                color = TextColor,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                modifier = Modifier.horizontalScroll(rememberScrollState())
            )
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Text(
                    "نسخ الكود",
                    color = accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clickable { copyTo(ctx, code) }
                        .padding(4.dp)
                )
            }
        }
    }
}

@Composable
fun MessageBubble(m: Msg, accent: Color) {
    val ctx = LocalContext.current
    val mine = m.role == "user"
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = if (mine) Alignment.Start else Alignment.End
    ) {
        Column(
            Modifier
                .fillMaxWidth(0.94f)
                .background(if (mine) Panel2Color else PanelColor, RoundedCornerShape(14.dp))
                .border(1.dp, if (mine) accent else LineColor, RoundedCornerShape(14.dp))
                .padding(10.dp)
        ) {
            if (!mine && !m.label.isNullOrBlank()) {
                Text("🤖 ${m.label}", color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
            }
            if (m.images.isNotEmpty()) {
                Text("🖼 ${m.images.size} صورة مرفقة", color = SilverColor, fontSize = 12.sp)
                Spacer(Modifier.height(4.dp))
            }
            SelectionContainer {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    splitBlocks(m.content).forEach { b ->
                        if (b.first) {
                            CodeBlock(b.second, accent)
                        } else {
                            Text(b.second, color = TextColor, fontSize = 15.sp, lineHeight = 22.sp)
                        }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "نسخ الرسالة",
                color = SilverColor,
                fontSize = 12.sp,
                modifier = Modifier
                    .clickable { copyTo(ctx, m.content) }
                    .padding(vertical = 4.dp)
            )
        }
    }
}

@Composable
fun EmptyLogo(accent: Color, hasModels: Boolean) {
    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            "AI",
            color = accent,
            fontSize = 96.sp,
            fontWeight = FontWeight.Black
        )
        Spacer(Modifier.height(8.dp))
        Text(
            if (hasModels) "اكتب طلبك أو اختر نموذجاً من الأعلى"
            else "لا توجد نماذج بعد. أضف مزوداً من القائمة العلوية",
            color = SilverColor,
            fontSize = 14.sp
        )
    }
}

@Composable
fun AttachChips(vm: HubVM, accent: Color) {
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        vm.attachments.forEachIndexed { i, a ->
            Row(
                Modifier
                    .background(Panel2Color, RoundedCornerShape(16.dp))
                    .border(1.dp, accent, RoundedCornerShape(16.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "📎 ${a.name} (${sizeText(a.size)})",
                    color = TextColor,
                    fontSize = 12.sp,
                    maxLines = 1
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "✕",
                    color = accent,
                    fontSize = 14.sp,
                    modifier = Modifier.clickable { vm.removeAttachment(i) }
                )
            }
        }
    }
}
