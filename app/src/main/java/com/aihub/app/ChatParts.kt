package com.aihub.app

import android.content.Intent
import android.net.Uri
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
private fun HeaderBtn(label: String, active: Boolean, accent: Color, onClick: () -> Unit) {
    Box(
        Modifier
            .size(34.dp)
            .background(if (active) Panel2Color else Color.Transparent, RoundedCornerShape(10.dp))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(label, fontSize = 17.sp, color = if (active) accent else SilverColor)
    }
}

@Composable
private fun ModeChip(label: String, on: Boolean, accent: Color, mod: Modifier, onClick: () -> Unit) {
    Box(
        mod
            .background(if (on) accent else Panel2Color, RoundedCornerShape(16.dp))
            .border(1.dp, if (on) accent else LineColor, RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label + (if (on) "  ●" else "  ○"),
            color = if (on) Color.Black else SilverColor,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

@Composable
fun ChatScreen(vm: HubVM, go: (AppScreen) -> Unit) {
    val ctx = LocalContext.current
    val accent = if (vm.gold) GoldColor else SilverColor

    var text by remember { mutableStateOf("") }
    var showAdd by remember { mutableStateOf(false) }
    var showLib by remember { mutableStateOf(false) }
    var showVoice by remember { mutableStateOf(false) }
    var menuMain by remember { mutableStateOf(false) }
    var menuModel by remember { mutableStateOf(false) }
    var menuAttach by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    // مرايا حالة الأوضاع — تضمن إعادة الرسم حتى لو الحقول مش observable
    var writeOn by remember { mutableStateOf(ChatModes.write) }
    var talkOn by remember { mutableStateOf(ChatModes.talk) }
    var speakerOn by remember { mutableStateOf(Speaker.enabled) }

    LaunchedEffect(Unit) {
        Speaker.init(ctx)
        ChatModes.init(ctx)
        writeOn = ChatModes.write
        talkOn = ChatModes.talk
        speakerOn = Speaker.enabled
    }

    val filePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) vm.attach(uri)
    }

    val mic = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { r ->
        val s = r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!s.isNullOrBlank()) {
            if (talkOn && !vm.busy) {
                text = ""
                Speaker.stop()
                vm.send(s)
            } else {
                text = if (text.isBlank()) s else "$text $s"
            }
        }
    }

    fun startMic() {
        Speaker.stop()
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, Speaker.lang)
        try {
            mic.launch(i)
        } catch (e: Exception) {
            Toast.makeText(ctx, "التعرف على الصوت غير متاح على هذا الجهاز", Toast.LENGTH_LONG).show()
        }
    }

    // تمرير آمن لآخر رسالة
    LaunchedEffect(vm.chat.size, vm.busy) {
        if (vm.chat.isEmpty()) return@LaunchedEffect
        val target = if (vm.busy) vm.chat.size else vm.chat.size - 1
        if (target >= 0) listState.animateScrollToItem(target)
    }

    // النطق التلقائي للردود
    LaunchedEffect(vm.chat.size, vm.busy) {
        if (vm.busy) return@LaunchedEffect
        val last = vm.chat.lastOrNull()
        val key = vm.chat.size.toString() + ":" + (last?.content?.hashCode() ?: 0)
        val first = Speaker.lastKey.isEmpty()
        val changed = key != Speaker.lastKey
        Speaker.lastKey = key
        if (!first && changed && Speaker.enabled && last != null && last.role != "user") {
            Speaker.speak(last.content)
        }
    }

    val writeMode = writeOn || !talkOn
    val canSend = !vm.busy && (text.isNotBlank() || vm.attachments.isNotEmpty())
    val showSend = writeMode || vm.attachments.isNotEmpty()

    Column(Modifier.fillMaxSize().background(Color.Black)) {

        // ===== الرأس =====
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Box {
                HeaderBtn("⚙", false, accent) { menuMain = true }
                DropdownMenu(
                    expanded = menuMain,
                    onDismissRequest = { menuMain = false },
                    modifier = Modifier.background(Panel2Color)
                ) {
                    DropdownMenuItem(
                        text = { Text("📚 مكتبتي", color = TextColor) },
                        onClick = { menuMain = false; go(AppScreen.LIBRARY) }
                    )
                    DropdownMenuItem(
                        text = { Text("🛠 الأدوات", color = TextColor) },
                        onClick = { menuMain = false; go(AppScreen.TOOLS) }
                    )
                    DropdownMenuItem(
                        text = { Text("⚙ الإعدادات", color = TextColor) },
                        onClick = { menuMain = false; go(AppScreen.SETTINGS) }
                    )
                    DropdownMenuItem(
                        text = { Text("🎙 إعدادات الصوت", color = TextColor) },
                        onClick = { menuMain = false; showVoice = true }
                    )
                    DropdownMenuItem(
                        text = { Text("📋 نسخ المحادثة كاملة", color = TextColor) },
                        onClick = {
                            menuMain = false
                            val all = vm.chat.joinToString("\n\n") {
                                val who = if (it.role == "user") "أنا" else (it.label ?: "المساعد")
                                "$who:\n${it.content}"
                            }
                            copyTo(ctx, all)
                        }
                    )
                }
            }

            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Box(
                    Modifier
                        .border(1.dp, accent, RoundedCornerShape(18.dp))
                        .clickable { menuModel = true }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        vm.selectedLabel() + " ▾",
                        color = accent,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 170.dp)
                    )
                }
                DropdownMenu(
                    expanded = menuModel,
                    onDismissRequest = { menuModel = false },
                    modifier = Modifier.background(Panel2Color).heightIn(max = 420.dp)
                ) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                (if (vm.selected == "auto") "✓ " else "") + "🧠 تلقائي",
                                color = TextColor
                            )
                        },
                        onClick = { vm.select("auto"); menuModel = false }
                    )
                    vm.refs.forEach { ref ->
                        val sel = vm.keyOf(ref) == vm.selected
                        DropdownMenuItem(
                            text = {
                                Column(Modifier.widthIn(max = 240.dp)) {
                                    Text(
                                        (if (sel) "✓ " else "") + ref.label,
                                        color = if (sel) accent else TextColor,
                                        fontSize = 14.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        ref.providerName,
                                        color = SilverColor,
                                        fontSize = 10.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            },
                            onClick = { vm.select(vm.keyOf(ref)); menuModel = false }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("＋ إضافة مزود", color = accent) },
                        onClick = { menuModel = false; showAdd = true }
                    )
                }
            }

            HeaderBtn("🤖", vm.routerOn, accent) { vm.toggleRouter() }
            HeaderBtn("🎨", false, accent) { vm.toggleGold() }
            HeaderBtn("🕘", false, accent) { vm.newChat() }
        }

        // ===== شريط الأوضاع =====
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ModeChip("✍ كتابة", writeOn, accent, Modifier.weight(1f)) {
                ChatModes.toggleWrite(); writeOn = ChatModes.write; talkOn = ChatModes.talk
            }
            ModeChip("🎤 تحدث", talkOn, accent, Modifier.weight(1f)) {
                ChatModes.toggleTalk(); writeOn = ChatModes.write; talkOn = ChatModes.talk
            }
            ModeChip("🔊 سماع", speakerOn, accent, Modifier.weight(1f)) {
                Speaker.toggle(); speakerOn = Speaker.enabled
            }
        }

        // ===== الرسائل =====
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (vm.chat.isEmpty()) {
                EmptyLogo(accent, vm.refs.isNotEmpty())
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(vm.chat.size) { idx ->
                        val m = vm.chat[idx]
                        Column(Modifier.fillMaxWidth()) {
                            MessageBubble(m, accent)
                            if (m.role != "user") {
                                Text(
                                    "🔊 استماع",
                                    color = SilverColor,
                                    fontSize = 12.sp,
                                    modifier = Modifier
                                        .clickable { Speaker.speak(m.content) }
                                        .padding(horizontal = 6.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                    item {
                        if (vm.busy) {
                            Text("⏳ جارٍ التفكير…", color = SilverColor, fontSize = 13.sp)
                        }
                    }
                }
            }
        }

        // ===== المرفقات =====
        if (vm.attachments.isNotEmpty()) {
            AttachChips(vm, accent)
        }

        // ===== شريط الإدخال =====
        Row(
            Modifier.fillMaxWidth().padding(8.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            Box {
                IconButton(onClick = { menuAttach = true }) {
                    Icon(Icons.Default.AttachFile, contentDescription = "إرفاق", tint = accent)
                }
                DropdownMenu(
                    expanded = menuAttach,
                    onDismissRequest = { menuAttach = false },
                    modifier = Modifier.background(Panel2Color)
                ) {
                    DropdownMenuItem(
                        text = { Text("📁 ملف أو صورة من الجهاز", color = TextColor) },
                        onClick = {
                            menuAttach = false
                            filePicker.launch(arrayOf("*/*"))
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("📚 من مكتبتي", color = TextColor) },
                        onClick = { menuAttach = false; showLib = true }
                    )
                }
            }

            if (writeMode) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("اكتب رسالتك…", color = SilverColor) },
                    maxLines = 5,
                    shape = RoundedCornerShape(22.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = TextColor,
                        unfocusedTextColor = TextColor,
                        cursorColor = accent,
                        focusedBorderColor = accent,
                        unfocusedBorderColor = LineColor
                    )
                )
            } else {
                Box(
                    Modifier
                        .weight(1f)
                        .height(52.dp)
                        .background(Panel2Color, RoundedCornerShape(26.dp))
                        .border(1.dp, accent, RoundedCornerShape(26.dp))
                        .clickable { startMic() },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "🎤 اضغط وتحدّث",
                        color = accent,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (talkOn && writeMode) {
                IconButton(onClick = { startMic() }) {
                    Icon(Icons.Default.Mic, contentDescription = "تحدث", tint = accent)
                }
            }

            if (showSend) {
                IconButton(
                    enabled = canSend,
                    onClick = {
                        val t = text
                        text = ""
                        Speaker.stop()
                        vm.send(t)
                    }
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.Send,
                        contentDescription = "إرسال",
                        tint = if (canSend) accent else LineColor
                    )
                }
            }
        }
    }

    if (showAdd) {
        AddProviderDialog(vm) { showAdd = false }
    }

    if (showVoice) {
        VoiceDialog(accent) { showVoice = false }
    }

    if (showLib) {
        AlertDialog(
            onDismissRequest = { showLib = false },
            containerColor = PanelColor,
            titleContentColor = accent,
            textContentColor = TextColor,
            title = { Text("اختر من المكتبة") },
            confirmButton = {
                TextButton(onClick = { showLib = false }) { Text("إغلاق", color = accent) }
            },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    if (vm.lib.isEmpty()) {
                        Text("المكتبة فارغة", color = SilverColor)
                    }
                    vm.lib.forEach { item ->
                        Text(
                            "📄 ${item.title}",
                            color = TextColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    vm.attachFromLib(item)
                                    showLib = false
                                }
                                .padding(10.dp)
                        )
                    }
                }
            }
        )
    }
}         modifier = Modifier
                                        .clickable { Speaker.speak(m.content) }
                                        .padding(horizontal = 6.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                    item {
                        if (vm.busy) {
                            Text("⏳ جارٍ التفكير…", color = SilverColor, fontSize = 13.sp)
                        }
                    }
                }
            }
        }

        // ===== المرفقات =====
        if (vm.attachments.isNotEmpty()) {
            AttachChips(vm, accent)
        }

        // ===== شريط الإدخال =====
        Row(
            Modifier.fillMaxWidth().padding(8.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            Box {
                IconButton(onClick = { menuAttach = true }) {
                    Icon(Icons.Default.AttachFile, contentDescription = "إرفاق", tint = accent)
                }
                DropdownMenu(
                    expanded = menuAttach,
                    onDismissRequest = { menuAttach = false },
                    modifier = Modifier.background(Panel2Color)
                ) {
                    DropdownMenuItem(
                        text = { Text("📁 ملف أو صورة من الجهاز", color = TextColor) },
                        onClick = {
                            menuAttach = false
                            filePicker.launch(arrayOf("*/*"))
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("📚 من مكتبتي", color = TextColor) },
                        onClick = { menuAttach = false; showLib = true }
                    )
                }
            }

            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("اكتب رسالتك…", color = SilverColor) },
                maxLines = 5,
                shape = RoundedCornerShape(22.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = TextColor,
                    unfocusedTextColor = TextColor,
                    cursorColor = accent,
                    focusedBorderColor = accent,
                    unfocusedBorderColor = LineColor
                )
            )

            IconButton(onClick = { startMic() }) {
                Icon(Icons.Default.Mic, contentDescription = "صوت", tint = accent)
            }

            IconButton(
                enabled = canSend,
                onClick = {
                    val t = text
                    text = ""
                    Speaker.stop()
                    vm.send(t)
                }
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.Send,
                    contentDescription = "إرسال",
                    tint = if (canSend) accent else LineColor
                )
            }
        }
    }

    if (showAdd) {
        AddProviderDialog(vm) { showAdd = false }
    }

    if (showVoice) {
        VoiceDialog(accent) { showVoice = false }
    }

    if (showLib) {
        AlertDialog(
            onDismissRequest = { showLib = false },
            containerColor = PanelColor,
            titleContentColor = accent,
            textContentColor = TextColor,
            title = { Text("اختر من المكتبة") },
            confirmButton = {
                TextButton(onClick = { showLib = false }) { Text("إغلاق", color = accent) }
            },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    if (vm.lib.isEmpty()) {
                        Text("المكتبة فارغة", color = SilverColor)
                    }
                    vm.lib.forEach { item ->
                        Text(
                            "📄 ${item.title}",
                            color = TextColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    vm.attachFromLib(item)
                                    showLib = false
                                }
                                .padding(10.dp)
                        )
                    }
                }
            }
        )
    }
}
