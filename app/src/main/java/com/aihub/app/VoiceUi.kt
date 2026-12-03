package com.aihub.app

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private fun openTtsSettings(ctx: Context) {
    try {
        val i = Intent("com.android.settings.TTS_SETTINGS")
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(i)
    } catch (e: Exception) {
        try {
            val i = Intent(Settings.ACTION_SETTINGS)
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(i)
        } catch (e2: Exception) {
        }
    }
}

@Composable
fun VoiceDialog(accent: Color, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val voices = remember(Speaker.lang, Speaker.ready) { Speaker.voices() }
    val langs = listOf("ar" to "العربية", "en" to "English", "fr" to "Français", "tr" to "Türkçe")

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PanelColor,
        titleContentColor = accent,
        textContentColor = TextColor,
        title = { Text("🎙 الصوت") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    Modifier.clickable { Speaker.toggle() },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = Speaker.enabled,
                        onCheckedChange = { Speaker.toggle() },
                        colors = CheckboxDefaults.colors(checkedColor = accent)
                    )
                    Text("قراءة الردود تلقائياً", color = TextColor, fontSize = 14.sp)
                }

                Text("اللغة", color = accent, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    langs.forEach { l ->
                        val on = Speaker.lang == l.first
                        Text(
                            l.second,
                            color = if (on) Color.Black else accent,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .background(if (on) accent else Panel2Color, RoundedCornerShape(16.dp))
                                .clickable { Speaker.setLang(l.first) }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }

                Text("السرعة: ${String.format("%.1f", Speaker.rate)}", color = TextColor, fontSize = 13.sp)
                Slider(
                    value = Speaker.rate,
                    onValueChange = { Speaker.rate = it },
                    onValueChangeFinished = { Speaker.save(); Speaker.refresh() },
                    valueRange = 0.5f..1.5f,
                    colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
                )
                Text("درجة الصوت: ${String.format("%.1f", Speaker.pitch)}", color = TextColor, fontSize = 13.sp)
                Slider(
                    value = Speaker.pitch,
                    onValueChange = { Speaker.pitch = it },
                    onValueChangeFinished = { Speaker.save(); Speaker.refresh() },
                    valueRange = 0.5f..1.5f,
                    colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
                )

                Text("الأصوات المتاحة (${voices.size})", color = accent, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text(
                    "اضغط 🔊 لتجربة الصوت واختياره. جرّب عدة أصوات حتى تجد الأنثوي المناسب.",
                    color = SilverColor,
                    fontSize = 11.sp
                )
                Text(
                    (if (Speaker.voiceName.isBlank()) "✓ " else "") + "تلقائي (صوت النظام)",
                    color = TextColor,
                    fontSize = 13.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { Speaker.select("") }
                        .padding(6.dp)
                )
                voices.forEachIndexed { i, v ->
                    val sel = Speaker.voiceName == v.name
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .background(Panel2Color, RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            (if (sel) "✓ " else "") + "صوت ${i + 1}" +
                                (if (v.isNetworkConnectionRequired) " (سحابي)" else " (محلي)") +
                                "\n" + v.name,
                            color = if (sel) accent else TextColor,
                            fontSize = 12.sp,
                            modifier = Modifier.weight(1f)
                        )
                        LBtn("🔊", accent) {
                            Speaker.select(v.name)
                            Speaker.speak(Speaker.sample())
                        }
                    }
                }
                if (voices.isEmpty()) {
                    Text("لا توجد أصوات لهذه اللغة بعد.", color = SilverColor, fontSize = 12.sp)
                }
                if (Speaker.error.isNotBlank()) {
                    Text(Speaker.error, color = Color(0xFFFF6B6B), fontSize = 12.sp)
                }
                LBtn("⚙ إعدادات صوت النظام (لتثبيت أصوات)", accent) { openTtsSettings(ctx) }
                LBtn("▶ تجربة", accent) { Speaker.speak(Speaker.sample()) }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("تم", color = accent) }
        }
    )
}
