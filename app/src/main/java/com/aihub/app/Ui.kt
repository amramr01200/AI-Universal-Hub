package com.aihub.app

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel

@Composable
fun App(vm: HubVM) {
    val tools: ToolsVM = viewModel()
    var tab by remember { mutableIntStateOf(0) }
    val tabs = listOf("المحادثة", "المكتبة", "الأدوات", "الإعدادات")
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme {
            Scaffold(
                topBar = {
                    Column {
                        Spacer(Modifier.statusBarsPadding())
                        TabRow(selectedTabIndex = tab) {
                            tabs.forEachIndexed { i, t ->
                                Tab(selected = tab == i, onClick = { tab = i }, text = { Text(t) })
                            }
                        }
                    }
                }
            ) { pad ->
                Box(Modifier.padding(pad).fillMaxSize()) {
                    when (tab) {
                        0 -> ChatScreen(vm)
                        1 -> LibraryScreen(vm)
                        2 -> ToolsScreen(tools)
                        else -> SettingsScreen(vm)
                    }
                }
            }
        }
    }
}

// ---------------- المحادثة ----------------
@Composable
fun ChatScreen(vm: HubVM) {
    var input by remember { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }
    var showAdd by remember { mutableStateOf(false) }
    val clip = LocalClipboardManager.current
    val listState = rememberLazyListState()

    LaunchedEffect(vm.messages.size) {
        if (vm.messages.isNotEmpty()) listState.animateScrollToItem(vm.messages.size - 1)
    }

    Column(Modifier.fillMaxSize().padding(12.dp).imePadding()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box {
                OutlinedButton(onClick = { menu = true }) { Text(vm.currentLabel() + " ▾") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text("🧠 تلقائي") },
                        onClick = { vm.auto = true; menu = false }
                    )
                    vm.models.forEach { m ->
                        DropdownMenuItem(
                            text = { Text(m.name) },
                            onClick = { vm.selectedId = m.id; vm.auto = false; menu = false }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("＋ إضافة نموذج") },
                        onClick = { menu = false; showAdd = true }
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { vm.clearChat() }) { Text("مسح") }
        }

        if (vm.models.isEmpty()) {
            Text(
                "لا يوجد نموذج. افتح القائمة أعلاه واختر إضافة نموذج.",
                color = MaterialTheme.colorScheme.error
            )
        }

        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            state = listState,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(vm.messages.size) { i ->
                val m = vm.messages[i]
                val mine = m.role == "user"
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (mine) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant
                    )
                ) {
                    Column(Modifier.padding(10.dp)) {
                        if (m.label.isNotEmpty()) Text(m.label, style = MaterialTheme.typography.labelSmall)
                        SelectionContainer { Text(m.content) }
                        if (!mine) {
                            TextButton(onClick = { clip.setText(AnnotatedString(m.content)) }) { Text("نسخ") }
                        }
                    }
                }
            }
            if (vm.busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        }

        vm.attached?.let {
            AssistChip(onClick = { vm.attached = null }, label = { Text("📎 " + it.name + "  ✕") })
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("اكتب رسالتك...") },
                maxLines = 5
            )
            Spacer(Modifier.width(8.dp))
            Button(onClick = { vm.send(input); input = "" }, enabled = !vm.busy) { Text("إرسال") }
        }
    }

    if (showAdd) {
        AddModelDialog(onDismiss = { showAdd = false }) { n, u, k, m ->
            vm.addModel(n, u, k, m)
            showAdd = false
        }
    }
}

@Composable
fun AddModelDialog(onDismiss: () -> Unit, onAdd: (String, String, String, String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("https://openrouter.ai/api/v1") }
    var key by remember { mutableStateOf("") }
    var model by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("إضافة نموذج") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("الاسم") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("رابط الخدمة") }
                )
                OutlinedTextField(
                    value = key,
                    onValueChange = { key = it },
                    label = { Text("المفتاح") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = model,
                    onValueChange = { model = it },
                    label = { Text("معرف النموذج") },
                    singleLine = true
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank() && url.isNotBlank() && model.isNotBlank(),
                onClick = { onAdd(name, url, key, model) }
            ) { Text("إضافة") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

// ---------------- المكتبة ----------------
@Composable
fun LibraryScreen(vm: HubVM) {
    val clip = LocalClipboardManager.current
    var showNote by remember { mutableStateOf(false) }
    var pendingExport by remember { mutableStateOf<ByteArray?>(null) }
    var askExportPass by remember { mutableStateOf(false) }
    var importUri by remember { mutableStateOf<Uri?>(null) }

    val importFiles = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) {
        vm.importFiles(it)
    }
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        val data = pendingExport
        if (uri != null && data != null) vm.writeTo(uri, data)
        pendingExport = null
    }
    val keysPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        importUri = it
    }

    LazyColumn(
        Modifier.fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { importFiles.launch(arrayOf("*/*")) }) { Text("استيراد ملفات") }
                OutlinedButton(onClick = { showNote = true }) { Text("＋ ملاحظة") }
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { askExportPass = true }) { Text("تصدير المفاتيح") }
                OutlinedButton(onClick = { keysPicker.launch(arrayOf("*/*")) }) { Text("استيراد مفاتيح") }
            }
            if (vm.info.isNotEmpty()) Text(vm.info, color = MaterialTheme.colorScheme.primary)
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            if (vm.library.isEmpty()) Text("المكتبة فارغة")
        }
        items(vm.library, key = { it.id }) { item ->
            var open by remember { mutableStateOf(false) }
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(10.dp)) {
                    Text(item.name, style = MaterialTheme.typography.titleSmall)
                    Text(
                        (item.size / 1024).toString() + " KB - " + item.mime,
                        style = MaterialTheme.typography.labelSmall
                    )
                    Row {
                        if (item.isText) {
                            TextButton(onClick = { open = !open }) { Text(if (open) "إخفاء" else "عرض") }
                            TextButton(onClick = { clip.setText(AnnotatedString(vm.readText(item))) }) { Text("نسخ") }
                            TextButton(onClick = { vm.attached = item }) { Text("📎 للمحادثة") }
                        }
                        TextButton(onClick = { vm.deleteItem(item) }) { Text("حذف") }
                    }
                    if (open && item.isText) {
                        val txt = remember(item.id) { vm.readText(item) }
                        SelectionContainer { Text(txt) }
                    }
                }
            }
        }
    }

    if (showNote) {
        var t by remember { mutableStateOf("") }
        var body by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNote = false },
            title = { Text("ملاحظة جديدة") },
            text = {
                Column {
                    OutlinedTextField(
                        value = t,
                        onValueChange = { t = it },
                        label = { Text("العنوان") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = body,
                        onValueChange = { body = it },
                        label = { Text("النص") },
                        minLines = 4
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { vm.addNote(t, body); showNote = false }) { Text("حفظ") }
            },
            dismissButton = { TextButton(onClick = { showNote = false }) { Text("إلغاء") } }
        )
    }

    if (askExportPass) {
        PasswordDialog("كلمة مرور التشفير", { askExportPass = false }) { p ->
            pendingExport = vm.encryptedKeys(p.toCharArray())
            askExportPass = false
            exportLauncher.launch("aihub-keys.enc")
        }
    }

    importUri?.let { uri ->
        PasswordDialog("كلمة مرور فك التشفير", { importUri = null }) { p ->
            vm.importKeys(uri, p.toCharArray())
            importUri = null
        }
    }
}

@Composable
fun PasswordDialog(title: String, onDismiss: () -> Unit, onOk: (String) -> Unit) {
    var p by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = p,
                onValueChange = { p = it },
                singleLine = true,
                label = { Text("كلمة المرور") }
            )
        },
        confirmButton = {
            TextButton(enabled = p.length >= 6, onClick = { onOk(p) }) { Text("موافق") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

// ---------------- الإعدادات ----------------
@Composable
fun SettingsScreen(vm: HubVM) {
    val clip = LocalClipboardManager.current
    LazyColumn(
        Modifier.fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item { Text("النماذج", style = MaterialTheme.typography.titleMedium) }
        items(vm.models, key = { it.id }) { m ->
            Card(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(m.name)
                        Text(m.model + " - " + m.baseUrl, style = MaterialTheme.typography.labelSmall)
                    }
                    TextButton(onClick = { vm.deleteModel(m.id) }) { Text("حذف") }
                }
            }
        }
        item {
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            Text("البرامج المثبتة", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { vm.loadApps() }) { Text("عرض البرامج") }
                if (vm.apps.isNotEmpty()) {
                    OutlinedButton(onClick = { clip.setText(AnnotatedString(vm.apps.joinToString("\n"))) }) {
                        Text("نسخ الكل " + vm.apps.size)
                    }
                }
            }
        }
        items(vm.apps) { Text(it, style = MaterialTheme.typography.bodySmall) }
    }
}
