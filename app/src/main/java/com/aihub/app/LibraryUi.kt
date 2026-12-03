package com.aihub.app

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun LBtn(text: String, accent: Color, onClick: () -> Unit) {
    Text(
        text,
        color = accent,
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .border(1.dp, LineColor, RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 6.dp)
    )
}

@Composable
fun LCard(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(PanelColor, RoundedCornerShape(12.dp))
            .border(1.dp, LineColor, RoundedCornerShape(12.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        content = content
    )
}

@Composable
fun AskDelete(what: String, accent: Color, onYes: () -> Unit, onNo: () -> Unit) {
    AlertDialog(
        onDismissRequest = onNo,
        containerColor = PanelColor,
        titleContentColor = accent,
        textContentColor = TextColor,
        title = { Text("حذف") },
        text = { Text("حذف \"$what\" من المكتبة؟") },
        confirmButton = { TextButton(onClick = onYes) { Text("حذف", color = accent) } },
        dismissButton = { TextButton(onClick = onNo) { Text("إلغاء", color = SilverColor) } }
    )
}

@Composable
private fun ProviderCard(
    vm: HubVM,
    p: Provider,
    accent: Color,
    onEdit: () -> Unit,
    onDel: () -> Unit
) {
    val ctx = LocalContext.current
    var open by remember { mutableStateOf(false) }
    val shown = if (open) p.models else p.models.take(5)
    val modelsText = shown.joinToString(", ") + (if (!open && p.models.size > 5) " …" else "")
    LCard {
        SelectionContainer {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(p.name, color = accent, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(p.baseUrl, color = TextColor, fontSize = 13.sp)
                Text(
                    "المفتاح: " + (if (p.apiKey.isBlank()) "(بدون)" else p.apiKey),
                    color = TextColor,
                    fontSize = 13.sp
                )
                Text("النماذج (${p.models.size}): $modelsText", color = SilverColor, fontSize = 12.sp)
            }
        }
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (p.models.size > 5) {
                LBtn(if (open) "إخفاء" else "كل النماذج", accent) { open = !open }
            }
            LBtn("🔄 تحديث النماذج", accent) { vm.refreshProvider(p.id) }
            LBtn("نسخ", accent) {
                copyTo(
                    ctx,
                    p.name + "\n" + p.baseUrl + "\n" + p.apiKey + "\n" + p.models.joinToString(", ")
                )
            }
            LBtn("تعديل", accent) { onEdit() }
            LBtn("حذف", accent) { onDel() }
        }
    }
}

@Composable
private fun ProviderEditDialog(vm: HubVM, p: Provider, onDismiss: () -> Unit) {
    val accent = if (vm.gold) GoldColor else SilverColor
    var name by remember { mutableStateOf(p.name) }
    var url by remember { mutableStateOf(p.baseUrl) }
    var key by remember { mutableStateOf(p.apiKey) }
    var models by remember { mutableStateOf(p.models.joinToString(", ")) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PanelColor,
        titleContentColor = accent,
        textContentColor = TextColor,
        title = { Text("تعديل المزود") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Field("الاسم", name, { name = it })
                Field("الرابط", url, { url = it })
                Field("المفتاح", key, { key = it })
                Field("النماذج (مفصولة بفاصلة)", models, { models = it }, single = false, minLines = 3)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                vm.updateProvider(p.id, name.trim(), url.trim(), key.trim(), models)
                onDismiss()
            }) { Text("حفظ", color = accent) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء", color = SilverColor) } }
    )
}

@Composable
fun ProvidersSection(vm: HubVM, accent: Color) {
    var add by remember { mutableStateOf(false) }
    var edit by remember { mutableStateOf<Provider?>(null) }
    var del by remember { mutableStateOf<Provider?>(null) }

    LBtn("＋ إضافة مزود", accent) { add = true }
    if (vm.providers.isEmpty()) {
        Text("لا يوجد مزودون بعد.", color = SilverColor, fontSize = 13.sp)
    }
    vm.providers.forEach { p ->
        key(p.id) {
            ProviderCard(vm, p, accent, { edit = p }, { del = p })
        }
    }

    if (add) AddProviderDialog(vm) { add = false }
    edit?.let { p -> ProviderEditDialog(vm, p) { edit = null } }
    del?.let { p ->
        AskDelete(p.name, accent, {
            vm.deleteProvider(p.id)
            del = null
        }, { del = null })
    }
}

@Composable
fun LibraryScreen(vm: HubVM) {
    val accent = if (vm.gold) GoldColor else SilverColor
    var tab by remember { mutableStateOf(0) }
    val names = listOf("المزودون", "الأوامر والأدوات", "الملفات", "استيراد/تصدير")

    Column(Modifier.fillMaxSize().background(Color.Black)) {
        Text(
            "📚 مكتبتي",
            color = accent,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 4.dp)
        )
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            names.forEachIndexed { i, n ->
                Text(
                    n,
                    color = if (tab == i) Color.Black else accent,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .background(if (tab == i) accent else Panel2Color, RoundedCornerShape(16.dp))
                        .clickable { tab = i }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }
        }
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (tab) {
                0 -> ProvidersSection(vm, accent)
                1 -> ToolsSection(vm, accent)
                2 -> NotesSection(vm, accent)
                else -> IoSection(vm, accent)
            }
        }
    }
}
