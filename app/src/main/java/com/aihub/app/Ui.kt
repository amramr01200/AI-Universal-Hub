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
                OutlinedButton(onClick = { menu = true }) { Text("${vm.currentLabel()} ▾") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("🧠 تلقائي (الموجّه)") },
                        onClick = { vm.auto = true; menu = false })
                    vm.models.forEach { m ->
                        DropdownMenuItem(text = { Text(m.name) },
                            onClick = { vm.selectedId = m.id; vm.auto = false; menu = false })
                    }
                    DropdownMenuItem(text = { Text("＋ إضافة نموذج") },
                        onClick = { menu = false; showAdd = true })
                }
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { vm.clearChat() }) { Text("مسح") }
        }

        if (vm.models.isEmpty()) {
            Text("لا يوجد نموذج. افتح القائمة أعلاه واختر «إضافة نموذج».",
                color = MaterialTheme.colorScheme.error)
        }

        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = listState,
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(vm.messages.size) { i ->
                val m = vm.messages[i]
                val mine = m.role == "user"
                Card(colors = CardDefaults.cardColors(
                    containerColor = if (mine) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(Modifier.padding(10.dp)) {
                        if (m.label.isNotEmpty()) Text(m.label, style = MaterialTheme.typography.labelSmall)
                        SelectionContainer { Text(m.content) }
                        if (!mine) TextButton(onClick = { clip.setText(AnnotatedString(m.content)) }) { Text("نسخ") }
                    }
                }
            }
            if (vm.busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        }

        vm.attached?.let {
            AssistChip(onClick = { vm.attached = null }, label = { Text("📎 ${it.name}  ✕") })
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(value = input, onValueChange = { input = it },
                modifier = Modifier.weight(1f), placeholder = { Text("اكتب رسالتك...") }, maxLines = 5)
            Spacer(Modifier.width(8.dp))
            Button(onClick = { vm.send(input); input = "" }, enabled = !vm.busy) { Text("إرسال") }
        }
    }

    if (showAdd) AddModelDialog(onDismiss = { showAdd = false }) { n, u, k, m ->
        vm.addModel(n, u, k, m); showAdd = false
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
                OutlinedTextField(name, { name = it }, label = { Text("الاسم") }, singleLine = true)
                OutlinedTextField(url, { url = it }, label = { Text("عنوان API 
