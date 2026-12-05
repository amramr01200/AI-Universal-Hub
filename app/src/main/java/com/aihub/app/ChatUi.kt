package com.aihub.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun EmptyLogo(accent: Color, ready: Boolean) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("◇", fontSize = 64.sp, color = accent, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text("AI Hub", fontSize = 22.sp, color = accent, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        Text(
            if (ready) "اختر نموذجًا من الأعلى وابدأ المحادثة"
            else "لا يوجد مزوّد مُعد بعد — أضف مفتاح API من ⚙ الإعدادات",
            color = SilverColor,
            fontSize = 13.sp
        )
    }
}

@Composable
fun MessageBubble(role: String, label: String?, content: String, accent: Color) {
    val user = role == "user"
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = if (user) Alignment.End else Alignment.Start
    ) {
        Text(
            if (user) "أنا" else (label ?: "المساعد"),
            color = if (user) accent else SilverColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(4.dp))
        Box(
            Modifier
                .widthIn(max = 320.dp)
                .background(if (user) Panel2Color else PanelColor, RoundedCornerShape(14.dp))
                .border(
                    1.dp,
                    if (user) accent.copy(alpha = 0.4f) else LineColor,
                    RoundedCornerShape(14.dp)
                )
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Text(content, color = TextColor, fontSize = 15.sp)
        }
    }
}

@Composable
fun AttachChips(vm: HubVM, accent: Color) {
    LazyRow(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        items(vm.attachments.size) { i ->
            Box(
                Modifier
                    .background(Panel2Color, RoundedCornerShape(14.dp))
                    .border(1.dp, accent.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text("📎 مرفق ${i + 1}", color = TextColor, fontSize = 12.sp)
            }
        }
    }
}
