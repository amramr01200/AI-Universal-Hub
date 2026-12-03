package com.aihub.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

private val PRESETS = listOf(
    Pair("Groq", "https://api.groq.com/openai/v1"),
    Pair("OpenRouter", "https://openrouter.ai/api/v1"),
    Pair("OpenAI", "https://api.openai.com/v1"),
    Pair("Gemini", "https://generativelanguage.googleapis.com/v1beta/openai"),
    Pair("Ollama", "http://127.0.0.1:11434/v1")
)

@Composable
fun StatusBanner(vm: HubVM, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    LaunchedEffect(vm.status) {
        if (vm.status.isNotBlank()) {
            delay(12000)
            if (!vm.working) vm.clearStatus()
        }
    }
    if (vm.status.isNotBlank()) {
        Surface(
            modifier = modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, bottom = 84.dp),
            shape = RoundedCornerShape(12.dp),
            color = Panel2Color,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
            tonalElevation = 6.dp
        ) {
            Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    SelectionContainer {
                        Text(vm.status, color = TextColor, fontSize = 13.sp)
                    }
                    if (vm.working) {
                        LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 6.dp))
                    }
                }
                TextButton(onClick = { copyTo(ctx, vm.status) }) { Text("نسخ") }
                TextButton(onClick = { vm.clearStatus() }) { Text("إغلاق") }
            }
        }
    }
}

@Composable
fun Dialogs(vm: HubVM) {
    val d = vm.danger
    if (d != null) {
        AlertDialog(
            onDismissRequest = { vm.answerDanger(false) },
            containerColor = Panel2Color,
            title = { Text("⚠ أمر خطير") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text("السبب: " + d.reason)
                    Spacer(Modifier.height(8.dp))
                    SelectionContainer {
                        Text(d.command, fontFamily = FontFamily.Monospace, fontSize = 13.sp)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("هل تريد تنفيذه فعلا؟")
                }
            },
            confirmButton = {
                TextButton(onClick = { vm.answerDanger(true) }) { Text("نفّذ") }
            },
            dismissButton = {
                TextButton(onClick = { vm.answerDanger(false) }) { Text("إلغاء") }
            }
        )
    }
    val w = vm.importWarn
    if (w != null) {
        AlertDialog(
            onDismissRequest = { vm.importWarn = null },
            containerColor = Panel2Color,
            title = { Text("⚠ أوامر خطيرة في الملف") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text("الملف فيه أوامر قد تضر الجهاز. هل أضيفها للمكتبة؟ لن تُنفَّذ إلا عند ضغطك عليها.")
                    Spacer(Modifier.height(8.dp))
                    for (pair in w.items) {
                        Text(pair.first.name + " : " + pair.second, fontSize = 13.sp)
                        SelectionContainer {
                            Text(
                                pair.first.command,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { vm.resolveImport(true) }) { Text("أضف الكل") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { vm.resolveImport(false) }) { Text("تخطَّ الخطيرة") }
                    TextButton(onClick = { vm.importWarn = null }) { Text("إلغاء") }
                }
            }
        )
    }
}

@Composable
fun AddProviderDialog(vm: HubVM, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("https://openrouter.ai/api/v1") }
    var key by remember { mutableStateOf("") }
    var models by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Panel2Color,
        title = { Text("إضافة مزود") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    for (p in PRESETS) {
                        OutlinedButton(onClick = {
                            name = p.first
                            url = p.second
                        }) { Text(p.first, maxLines = 1) }
                    }
                }
                Field("الاسم", name, { name = it })
                Field("الرابط", url, { url = it })
                Field("المفتاح", key, { key = it })
                Field("نماذج يدوية اختياري", models, { models = it }, single = false, minLines = 2)
                Text(
                    "النماذج تُجلب تلقائيا من الرابط وتظهر في قائمة الاختيار",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                vm.addProvider(name, url, key, models)
                onDismiss()
            }) { Text("إضافة") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}
