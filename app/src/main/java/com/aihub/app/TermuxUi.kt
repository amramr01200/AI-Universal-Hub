package com.aihub.app

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

@Composable
fun ToolsScreen(t: ToolsVM) {
    val ctx = LocalContext.current
    val clip = LocalClipboardManager.current
    val installed = remember { Termux.installed(ctx) }
    var permOk by remember { mutableStateOf(Termux.hasPermission(ctx)) }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { permOk = it }
    var cmd by remember { mutableStateOf("") }
    var showAdd by remember { mutableStateOf(false) }
    var showLog by remember { mutableStateOf(false) }
    val setupLine = "mkdir -p ~/.termux && echo 'allow-external-apps=true' >> ~/.termux/termux.properties"

    LazyColumn(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("حالة Termux", style = MaterialTheme.typography.titleSmall)
                    Text(if (installed) "✅ مثبّت" else "⛔ غير مثبّت (استخدم نسخة F-Droid أو GitHub)")
                    Text(if (permOk) "✅ الإذن ممنوح" else "⛔ الإذن غير ممنوح")
                    if (installed && !permOk)
                        Button(onClick = { permLauncher.launch(Termux.PERM) }) { Text("منح الإذن") }
                    Text("مرة واحدة في Termux: نفّذ السطر التالي ثم أعد تشغيل Termux:",
                        style = MaterialTheme.typography.labelSmall)
                    SelectionContainer { Text(setupLine, fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.labelSmall) }
                    TextButton(onClick = { clip.setText(AnnotatedString(setupLine)) }) { Text("نسخ السطر") }
                }
            }
        }

        item {
            Text("تنفيذ أمر", style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(cmd, { cmd = it }, modifier = Modifier.fillMaxWidth(),
                label = { Text("أمر (ubuntu: في البداية للتشغيل داخل Ubuntu)") })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(enabled = cmd.isNotBlank() && !t.running,
                    onClick = { t.ask("أمر يدوي", cmd.trim()) }) { Text("تنفيذ") }
                OutlinedButton(enabled = !t.running, onClick = { t.listTermuxPackages() }) { Text("برامج Termux") }
            }
        }

        if (t.running || t.output.isNotEmpty()) item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(10.dp)) {
                    if (t.running) LinearProgressIndicator(Modifier.fillMaxWidth())
                    SelectionContainer { Text(t.output, fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodySmall) }
                    TextButton(onClick = { clip.setText(AnnotatedString(t.output)) }) { Text("نسخ الناتج") }
                }
            }
        }

        item {
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("وصفات الأدوات", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                TextButton(onClick = { showAdd = true }) { Text("＋ وصفة") }
            }
        }
        items(t.recipes, key = { it.id }) { r ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(10.dp)) {
                    Text(r.name, style = MaterialTheme.typography.titleSmall)
                    if (r.port > 0) Text("المنفذ ${r.port}", style = MaterialTheme.typography.labelSmall)
                    Row {
                        TextButton(enabled = r.install.isNotBlank() && !t.running,
                            onClick = { t.installRecipe(r) }) { Text("تثبيت") }
                        TextButton(enabled = r.run.isNotBlank() && !t.running,
                            onClick = { t.runRecipe(r) }) { Text("تشغيل") }
                        TextButton(enabled = !t.running, onClick = { t.checkRecipe(r) }) { Text("فحص") }
                        TextButton(onClick = { t.deleteRecipe(r.id) }) { Text("حذف") }
                    }
                }
            }
        }

        item {
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            TextButton(onClick = { showLog = !showLog }) {
                Text(if (showLog) "إخفاء سجل الأوامر" else "سجل الأوامر (${t.log.size})")
            }
            if (showLog) SelectionContainer {
                Text(t.log.joinToString("\n").ifBlank { "السجل فارغ" },
                    style = MaterialTheme.typography.bodySmall)
            }
        }
    }

    t.pending?.let { p ->
        val danger = Safety.isDangerous(p.cmd)
        AlertDialog(
            onDismissRequest = { t.cancel() },
            title = { Text(if (danger) "⚠️ أمر خطير" else "تأكيد التنفيذ") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(p.title)
                    SelectionContainer { Text(p.cmd, fontFamily = FontFamily.Monospace,
                        color = if (danger) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurface) }
                    if (danger) Text("يطابق نمطًا خطيرًا (حذف شامل أو تنزيل وتنفيذ مباشر أو تهيئة أقراص). تأكد قبل المتابعة.",
                        color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                    if (p.background) Text("سيعمل في الخلفية" + if (p.port > 0) " وينتظر المنفذ ${p.port}" else "",
                        style = MaterialTheme.typography.labelSmall)
                }
            },
            confirmButton = { TextButton(onClick = { t.confirm() }) { Text("تنفيذ") } },
            dismissButton = { TextButton(onClick = { t.cancel() }) { Text("إلغاء") } }
        )
    }

    if (showAdd) {
        var n by remember { mutableStateOf("") }
        var ins by remember { mutableStateOf("") }
        var run by remember { mutableStateOf("") }
        var port by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("وصفة جديدة") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(n, { n = it }, label = { Text("الاسم") }, singleLine = true)
                    OutlinedTextField(ins, { ins = it }, label = { Text("أمر التثبيت") })
                    OutlinedTextField(run, { run = it }, label = { Text("أمر التشغيل") })
                    OutlinedTextField(port, { port = it.filter(Char::isDigit) }, label = { Text("المنفذ (اختياري)") },
                        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                }
            },
            confirmButton = {
                TextButton(enabled = n.isNotBlank(), onClick = {
                    t.addRecipe(n, ins, run, port.toIntOrNull() ?: 0); showAdd = false
                }) { Text("حفظ") }
            },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text("إلغاء") } }
        )
    }
}
