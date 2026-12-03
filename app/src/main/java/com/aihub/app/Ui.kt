package com.aihub.app

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel

enum class AppScreen { CHAT, LIBRARY, TOOLS, SETTINGS }

private val MenuBg = Color(0xFF141414)

// ---------------- الثيم ----------------
@Composable
fun AppTheme(gold: Boolean, content: @Composable () -> Unit) {
    val accent = if (gold) Color(0xFFD4AF37) else Color(0xFFC0C0C0)
    val dim = if (gold) Color(0xFF6B5A1E) else Color(0xFF5A5A5A)
    val text = if (gold) Color(0xFFF3E5B5) else Color(0xFFE8E8E8)
    val container = if (gold) Color(0xFF2A2210) else Color(0xFF2A2A2A)
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = accent,
            onPrimary = Color.Black,
            primaryContainer = container,
            onPrimaryContainer = text,
            secondary = Color(0xFFC0C0C0),
            onSecondary = Color.Black,
            background = Color.Black,
            onBackground = text,
            surface = MenuBg,
            onSurface = text,
            surfaceVariant = Color(0xFF1C1C1C),
            onSurfaceVariant = Color(0xFFB8B8B8),
            outline = dim,
            outlineVariant = dim,
            error = Color(0xFFFF6B6B)
        ),
        content = content
    )
}

// ---------------- الجذر ----------------
@Composable
fun App(vm: HubVM) {
    val tools: ToolsVM = viewModel()
    var screen by remember { mutableStateOf(AppScreen.CHAT) }
    var gold by rememberSaveable { mutableStateOf(true) }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        AppTheme(gold) {
            BackHandler(enabled = screen != AppScreen.CHAT) { screen = AppScreen.CHAT }
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                when (screen) {
                    AppScreen.CHAT -> ChatScreen(
                        vm = vm,
                        onToggleTheme = { gold = !gold },
                        onNavigate = { screen = it }
                    )
                    AppScreen.LIBRARY -> SubScreen("مكتبتي", { screen = AppScreen.CHAT }) { LibraryScreen(vm) }
                    AppScreen.TOOLS -> SubScreen("الأدوات", { screen = AppScreen.CHAT }) { ToolsScreen(tools) }
                    AppScreen.SETTINGS -> SubScreen("الإعدادات", { screen = AppScreen.CHAT }) { SettingsScreen(vm) }
                }
            }
        }
    }
}

@Composable
fun SubScreen(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "رجوع",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        Box(Modifier.weight(1f).fillMaxWidth()) { content() }
    }
}

// ---------------- المحادثة ----------------
@Composable
fun ChatScreen(vm: HubVM, onToggleTheme: () -> Unit, onNavigate: (AppScreen) -> Unit) {
    val ctx = LocalContext.current
    val clip = LocalClipboardManager.current
    val accent = MaterialTheme.colorScheme.primary
    val listState = rememberLazyListState()

    var input by remember { mutableStateOf("") }
    var modelMenu by remember { mutableStateOf(false) }
    var mainMenu by remember { mutableStateOf(false) }
    var attachMenu by remember { mutableStateOf(false) }
    var showAdd by remember { mutableStateOf(false) }

    val importFiles = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) {
        vm.importFiles(it)
    }
    val speech = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val t = r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (r.resultCode == Activity.RESULT_OK && t != null) {
            input = if (input.isBlank()) t else input + " " + t
        }
    }

    LaunchedEffect(vm.messages.size) {
        if (vm.messages.isNotEmpty()) listState.animateScrollToItem(vm.messages.size - 1)
    }

    Column(Modifier.fillMaxSize()) {
        // ----- الشريط العلوي -----
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.weight(1f)) {
                OutlinedButton(
                    onClick = { modelMenu = true },
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.dp, accent),
                    modifier = Modifier.widthIn(max = 220.dp)
                ) {
                    Text(vm.currentLabel(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                DropdownMenu(
                    expanded = modelMenu,
                    onDismissRequest = { modelMenu = false },
                    modifier = Modifier.background(MenuBg)
                ) {
                    DropdownMenuItem(
                        text = { Text((if (vm.auto) "✓ " else "") + "🧠 تلقائي") },
                        onClick = { vm.auto = true; modelMenu = false }
                    )
                    vm.models.forEach { m ->
                        DropdownMenuItem(
                            text = { Text((if (!vm.auto && vm.selectedId == m.id) "✓ " else "") + m.name) },
                            onClick = { vm.selectedId = m.id; vm.auto = false; modelMenu = false }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("＋ إضافة نموذج") },
                        onClick = { modelMenu = false; showAdd = true }
                    )
                }
            }

            IconButton(
                onClick = { vm.auto = !vm.auto },
                modifier = if (vm.auto) Modifier.border(1.dp, accent, CircleShape) else Modifier
            ) {
                Icon(Icons.Filled.SmartToy, contentDescription = "الموجه التلقائي", tint = accent)
            }
            IconButton(onClick = onToggleTheme) {
                Icon(Icons.Filled.Palette, contentDescription = "اللون", tint = accent)
            }
            IconButton(onClick = { vm.clearChat() }) {
                Icon(Icons.Filled.History, contentDescription = "مسح المحادثة", tint = accent)
            }
            Box {
                IconButton(onClick = { mainMenu = true }) {
                    Icon(Icons.Filled.Settings, contentDescription = "القائمة", tint = accent)
                }
                DropdownMenu(
                    expanded = mainMenu,
                    onDismissRequest = { mainMenu = false },
                    modifier = Modifier.background(MenuBg)
                ) {
                    DropdownMenuItem(
                        text = { Text("مكتبتي") },
                        onClick = { mainMenu = false; onNavigate(AppScreen.LIBRARY) }
                    )
                    DropdownMenuItem(
                        text = { Text("الأدوات") },
                        onClick = { mainMenu = false; onNavigate(AppScreen.TOOLS) }
                    )
                    DropdownMenuItem(
                        text = { Text("الإعدادات") },
                        onClick = { mainMenu = false; onNavigate(AppScreen.SETTINGS) }
                    )
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

        // ----- منطقة الرسائل -----
        if (vm.messages.isEmpty()) {
            Column(
                Modifier.weight(1f).fillMaxWidth().padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("AI", fontSize = 84.sp, fontWeight = FontWeight.Black, color = accent)
                Spacer(Modifier.height(8.dp))
                if (vm.models.isEmpty()) {
                    Text(
                        "لا يوجد نموذج بعد. أضف نموذجًا للبدء.",
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = { showAdd = true }) { Text("＋ إضافة نموذج") }
                } else {
                    Text(
                        "اكتب رسالتك بالأسفل",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp),
                state = listState,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 8.dp)
            ) {
                items(vm.messages.size) { i ->
                    val m = vm.messages[i]
                    val mine = m.role == "user"
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = if (mine) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant
                        ),
                        border = BorderStroke(
                            1.dp,
                            if (mine) MaterialTheme.colorScheme.outline else Color(0xFF4A4A4A)
                        )
                    ) {
                        Column(Modifier.padding(10.dp)) {
                            if (m.label.isNotEmpty()) {
                                Text(
                                    m.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                            SelectionContainer { Text(m.content) }
                            if (!mine) {
                                TextButton(onClick = { clip.setText(AnnotatedString(m.content)) }) {
                                    Text("نسخ")
                                }
                            }
                        }
                    }
                }
                if (vm.busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            }
        }

        vm.attached?.let {
            AssistChip(
                modifier = Modifier.padding(horizontal = 12.dp),
                onClick = { vm.attached = null },
                label = { Text("📎 " + it.name + "  ✕") }
            )
        }

        // ----- شريط الإدخال -----
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box {
                IconButton(onClick = { attachMenu = true }) {
                    Icon(Icons.Filled.AttachFile, contentDescription = "مرفق", tint = accent)
                }
                DropdownMenu(
                    expanded = attachMenu,
                    onDismissRequest = { attachMenu = false },
                    modifier = Modifier.background(MenuBg)
                ) {
                    DropdownMenuItem(
                        text = { Text("استيراد ملف جديد") },
                        onClick = { attachMenu = false; importFiles.launch(arrayOf("*/*")) }
                    )
                    vm.library.filter { it.isText }.take(10).forEach { f ->
                        DropdownMenuItem(
                            text = { Text("📎 " + f.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            onClick = { vm.attached = f; attachMenu = false }
                        )
                    }
                }
            }
            IconButton(onClick = {
                try {
                    val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                        .putExtra(
                            RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                            RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                        )
                        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar")
                    speech.launch(i)
                } catch (e: Exception) {
                    Toast.makeText(ctx, "الإدخال الصوتي غير متاح على هذا الجهاز", Toast.LENGTH_SHORT).show()
                }
            }) {
                Icon(Icons.Filled.Mic, contentDescription = "صوت", tint = accent)
            }
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp),
                placeholder = { Text("اكتب رسالتك...") },
                maxLines = 5
            )
            IconButton(
                enabled = !vm.busy && input.isNotBlank(),
                onClick = { vm.send(input); input = "" }
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.Send,
                    contentDescription = "إرسال",
                    tint = if (!vm.busy && input.isNotBlank()) accent else MaterialTheme.colorScheme.outline
                )
            }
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
        containerColor = MaterialTheme.colorScheme.surface,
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
            HorizontalDivider(Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outline)
            if (vm.library.isEmpty()) Text("المكتبة فارغة")
        }
        items(vm.library, key = { it.id }) { item ->
            var open by remember { mutableStateOf(false) }
            Card(
                Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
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
            containerColor = MaterialTheme.colorScheme.surface,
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
        containerColor = MaterialTheme.colorScheme.surface,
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
            Card(
                Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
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
            HorizontalDivider(Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outline)
            Text("البرامج المثبتة", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { vm.loadApps() }) { Text("عرض البرامج") }
                if (vm.apps.isNotEmpty()) {
                    OutlinedButton(onClick = { clip.setText(AnnotatedString(vm.apps.joinToString(System.lineSeparator()))) }) {
                        Text("نسخ الكل " + vm.apps.size)
                    }
                }
            }
        }
        items(vm.apps) { Text(it, style = MaterialTheme.typography.bodySmall) }
    }
}
