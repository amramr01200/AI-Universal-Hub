package com.aihub.app

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
private fun ToolCard(
    vm: HubVM,
    t: ToolItem,
    accent: Color,
    onEdit: () -> Unit,
    onDel: () -> Unit
) {
    val ctx = LocalContext.current
    LCard {
        SelectionContainer {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(t.name, color = accent, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(t.command, color = TextColor, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                if (t.note.isNotBlank()) {
                    Text(t.note, color = SilverColor, fontSize = 12.sp)
                }
                if (t.port > 0 || t.background) {
                    Text(
                        (if (t.background) "خلفية " else "") + (if (t.port > 0) "المنفذ ${t.port}" else ""),
                        color = SilverColor,
                        fontSize = 11.sp
                    )
                }
            }
        }
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            LBtn("▶ تشغيل", accent) { vm.runTool(t) }
            LBtn("نسخ الأمر", accent) { copyTo(ctx, t.command) }
            LBtn("تعديل", accent) { onEdit() }
            LBtn("حذف", accent) { onDel() }
        }
    }
}

@Composable
private fun ToolEditDialog(vm: HubVM, t: ToolItem?, onDismiss: () -> Unit) {
    val accent = if (vm.gold) GoldColor else SilverColor
    var name by remember { mutableStateOf(t?.name ?: "") }
    var cmd by remember { mutableStateOf(t?.command ?: "") }
    var note by remember { mutableStateOf(t?.note ?: "") }
    var port by remember { mutableStateOf(if ((t?.port ?: 0) > 0) t!!.port.toString() else "") }
    var bg by remember { mutableStateOf(t?.background ?: false) }
    val ok = name.isNotBlank() && cmd.isNotBlank()
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PanelColor,
        titleContentColor = accent,
        textContentColor = TextColor,
        title = { Text(if (t == null) "أداة أو أمر جديد" else "تعديل") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Field("الاسم", name, { name = it })
                Field("الأمر (Termux)", cmd, { cmd = it }, single = false, minLines = 2)
                Field("ملاحظة", note, { note = it })
                Field("المنفذ (اختياري)", port, { port = it.filter { c -> c.isDigit() } })
                Row(
                    Modifier.clickable { bg = !bg },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = bg,
                        onCheckedChange = { bg = it },
                        colors = CheckboxDefaults.colors(checkedColor = accent)
                    )
                    Text("يعمل في الخلفية (خادم)", color = TextColor, fontSize = 13.sp)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = ok,
                onClick = {
                    vm.saveTool(t?.id, name.trim(), cmd.trim(), note.trim(), port.toIntOrNull() ?: 0, bg)
                    onDismiss()
                }
            ) { Text("حفظ", color = if (ok) accent else LineColor) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء", color = SilverColor) } }
    )
}

@Composable
fun ToolsSection(vm: HubVM, accent: Color) {
    var adding by remember { mutableStateOf(false) }
    var edit by remember { mutableStateOf<ToolItem?>(null) }
    var del by remember { mutableStateOf<ToolItem?>(null) }

    LBtn("＋ أداة أو أمر جديد", accent) { adding = true }
    if (vm.tools.isEmpty()) {
        Text("لا توجد أدوات.", color = SilverColor, fontSize = 13.sp)
    }
    vm.tools.forEach { t ->
        key(t.id) {
            ToolCard(vm, t, accent, { edit = t }, { del = t })
        }
    }

    if (adding) ToolEditDialog(vm, null) { adding = false }
    edit?.let { t -> ToolEditDialog(vm, t) { edit = null } }
    del?.let { t ->
        AskDelete(t.name, accent, {
            vm.deleteTool(t.id)
            del = null
        }, { del = null })
    }
}

@Composable
private fun NoteCard(
    item: LibItem,
    accent: Color,
    onEdit: () -> Unit,
    onDel: () -> Unit
) {
    val ctx = LocalContext.current
    var open by remember { mutableStateOf(false) }
    val long = item.content.length > 240
    val shown = if (open || !long) item.content else item.content.take(240) + " …"
    LCard {
        SelectionContainer {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(item.title, color = accent, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(shown, color = TextColor, fontSize = 13.sp)
            }
        }
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (long) LBtn(if (open) "إخفاء" else "عرض الكل", accent) { open = !open }
            LBtn("نسخ", accent) { copyTo(ctx, item.content) }
            LBtn("تعديل", accent) { onEdit() }
            LBtn("حذف", accent) { onDel() }
        }
    }
}

@Composable
private fun NoteEditDialog(vm: HubVM, item: LibItem?, onDismiss: () -> Unit) {
    val accent = if (vm.gold) GoldColor else SilverColor
    var title by remember { mutableStateOf(item?.title ?: "") }
    var body by remember { mutableStateOf(item?.content ?: "") }
    val ok = title.isNotBlank()
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PanelColor,
        titleContentColor = accent,
        textContentColor = TextColor,
        title = { Text(if (item == null) "ملف أو ملاحظة جديدة" else "تعديل") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Field("العنوان", title, { title = it })
                Field("المحتوى", body, { body = it }, single = false, minLines = 8)
            }
        },
        confirmButton = {
            TextButton(
                enabled = ok,
                onClick = {
                    vm.saveLibItem(item?.id, title.trim(), body)
                    onDismiss()
                }
            ) { Text("حفظ", color = if (ok) accent else LineColor) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء", color = SilverColor) } }
    )
}

@Composable
fun NotesSection(vm: HubVM, accent: Color) {
    var adding by remember { mutableStateOf(false) }
    var edit by remember { mutableStateOf<LibItem?>(null) }
    var del by remember { mutableStateOf<LibItem?>(null) }

    LBtn("＋ ملف أو ملاحظة", accent) { adding = true }
    if (vm.lib.isEmpty()) {
        Text("لا توجد ملفات أو ملاحظات.", color = SilverColor, fontSize = 13.sp)
    }
    vm.lib.forEach { item ->
        key(item.id) {
            NoteCard(item, accent, { edit = item }, { del = item })
        }
    }

    if (adding) NoteEditDialog(vm, null) { adding = false }
    edit?.let { i -> NoteEditDialog(vm, i) { edit = null } }
    del?.let { i ->
        AskDelete(i.title, accent, {
            vm.deleteLib(i.id)
            del = null
        }, { del = null })
    }
}
