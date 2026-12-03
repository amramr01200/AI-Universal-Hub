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
     تستطيع قراءه مشروع
claude-sonnet-5-5-high
المشكلة
المرة دي خطأ حقيقي في الكود، مش مشكلة شبكة زي المرة اللي فاتت. الشبكة اشتغلت والمكتبات اتحمّلت، ووصل البناء لمرحلة compileDebugKotlin وفشل فيها.

الخطأ الأساسي هو السطر ده:

text

Ui.kt:470:108 Expecting ')'
Ui.kt:470:108 Expecting '}'
يعني في Ui.kt عند السطر 470 قوس أو أقواس ناقصة. باقي الأخطاء نتيجة لهذا الخطأ:

Unresolved reference: SettingsScreen: الدالة ما اتقرتش لأن الملف مكسور قبل ما تنتهي.
None of the following functions can be called عند Card: نفس السبب.
الخطأ الأول يقول إن الملف انتهى قبل ما تتقفل الأقواس، وده بيحصل غالباً لأن اللصق على الموبايل قطع آخر الملف أو بوّظ سطر. حصل نفس الشيء قبل كده في Ui.kt:138.

اللي محتاجه منك
أنا مش شايف الملف اللي في الريبو، ومش عايز أبعت ملف كامل جديد بدون ما أتأكد من أسماء الدوال في HubVM.kt، عشان ما نقع في أخطاء جديدة. اعمل واحدة من الاتنين:

افتح app/src/main/java/com/aihub/app/Ui.kt على GitHub، انزل لآخر الملف، وابعتلي لقطة شاشة أو نص من السطر 455 لحد آخر سطر.
أو قولّي رقم آخر سطر في الملف. المفروض يكون أكبر بكثير من 470 لو الملف كامل، فلو آخر سطر هو 470 تقريباً يبقى الملف اتقطع فعلاً.
لو الملف اتقطع، هبعتلك Ui.kt كامل من أوله لآخره مع ملف HubVM.kt لو لزم، عشان كل حاجة تتطابق. ولو الخطأ في سطر واحد بس، هبعتلك الملف كامل بعد التصحيح زي ما اتفقنا.

ملاحظة على build.yml
حلقة إعادة المحاولة اللي أضفتها مفيدة لأخطاء الشبكة بس، ومع أخطاء الكود بتكرر نفس الفشل 3 مرات وتضيّع 6 دقائق. بعد ما نصلح الكود ممكن نخليها تعيد المحاولة فقط عند أخطاء الشبكة.





Screenshot_٢٠٢٦١٢٠٣-٢٠٤٥٣٣.png
Screenshot_٢٠٢٦١٢٠٣-٢٠٤٥٢٣.png
ايه المشكله


claude-sonnet-5-5-high
ما حدث
هذا ليس خطأ في الكود، وكل ملفات الواجهة الجديدة لم تُفحص أصلاً. الفشل حدث قبل ترجمة أي ملف، أثناء تحميل مكتبات Gradle نفسه.

السبب في السطر المتكرر: Received status code 429 from server: Too Many Requests. خادم Maven Central رفض الطلبات مؤقتاً لأن عدداً كبيراً منها جاء من عناوين GitHub Actions في نفس الوقت. هذا يحدث أحياناً ويزول وحده.

الحل الأول: إعادة التشغيل
افتح تبويب Actions في المستودع.
افتح التشغيل الفاشل.
اضغط Re-run all jobs (أو Re-run failed jobs) في الأعلى.
إذا لم يظهر الزر، افتح Run workflow يدوياً من الصفحة اليسرى.
انتظر 10 إلى 15 دقيقة قبل المحاولة إن أمكن. غالباً ينجح هذا وحده.

الحل الثاني: إذا تكرر الفشل
استبدل ملف .github/workflows/build.yml بالكامل بما يلي. يضيف إعادة محاولة تلقائية (3 مرات مع انتظار دقيقة بين كل محاولة) وتخزين المكتبات مؤقتاً، فتقل الطلبات في المرات القادمة.

YAML

name: Build APK

on:
  push:
    branches: [ main ]
  workflow_dispatch:

jobs:
  build:
    runs-on: ubuntu-latest
    steps:
      - name: Checkout
        uses: actions/checkout@v4

      - name: Setup JDK 17
        uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: 17

      - name: Setup Gradle
        uses: gradle/actions/setup-gradle@v3
        with:
          gradle-version: 8.7

      - name: Build debug APK with retry
        run: |
          for i in 1 2 3; do
            echo "Attempt $i"
            if gradle :app:assembleDebug --no-daemon; then
              exit 0
            fi
            echo "Failed, waiting 60 seconds"
            sleep 60
          done
          exit 1

      - name: Upload APK
        uses: actions/upload-artifact@v4
        with:
          name: app-debug
          path: app/build/outputs/apk/debug/app-debug.apk
نقطتان مهمتان:

الملف يعتمد على المسافات البادئة. إذا نسخته على الهاتف فتأكد أن المسافات بقيت كما هي.
إذا ظهر خطأ بعد التعديل في سطر داخل build.yml نفسه، أرسل لي الخطأ.
بعد نجاح البناء
ثبّت التطبيق الجديد. قد يرفض التحديث فوق القديم لأن مفتاح التوقيع يتغير مع كل بناء، وفي هذه الحالة يلزم حذف القديم أولاً.
قبل الحذف افتح المكتبة ثم تصدير المفاتيح واحفظ الملف المشفّر، حتى لا تضيع مفاتيح النماذج.
أرسل لي لقطة شاشة للواجهة السوداء والذهبية لنعدّل التفاصيل.



failed 9 minutes ago in 3m 13s
4s
5s
1s
5s
2m 52s
Run gradle :app:assembleDebug --no-daemon

Welcome to Gradle 8.7!

Here are the highlights of this release:

 - Compiling and testing with Java 22

 - Cacheable Groovy script compilation

 - New methods in lazy collection properties

For more details see https://docs.gradle.org/8.7/release-notes.html

To honour the JVM settings for this build a single-use Daemon process will be forked. For more on this, please refer to https://docs.gradle.org/8.7/userguide/gradle_daemon.html#sec:disabling_the_daemon in the Gradle documentation.

Daemon will be stopped at the end of the build 

FAILURE: Build failed with an exception.

* What went wrong:

A problem occurred configuring root project 'AIUniversalHub'.

> Could not resolve all artifacts for configuration ':classpath'.

   > Could not resolve org.jetbrains.kotlin:kotlin-reflect:1.9.22.

     Required by:

         project :

      > Could not resolve org.jetbrains.kotlin:kotlin-reflect:1.9.22.

         > Could not get resource 'https://repo.maven.apache.org/maven2/org/jetbrains/kotlin/kotlin-reflect/1.9.22/kotlin-reflect-1.9.22.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/org/jetbrains/kotlin/kotlin-reflect/1.9.22/kotlin-reflect-1.9.22.pom'. Received status code 429 from server: Too Many Requests

      > Could not resolve org.jetbrains.kotlin:kotlin-reflect:1.9.22.

         > Could not get resource 'https://plugins.gradle.org/m2/org/jetbrains/kotlin/kotlin-reflect/1.9.22/kotlin-reflect-1.9.22.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/org/jetbrains/kotlin/kotlin-reflect/1.9.22/kotlin-reflect-1.9.22.pom'. Received status code 429 from server: Too Many Requests

   > Could not resolve org.jetbrains:annotations:13.0.

     Required by:

         project :

      > Could not resolve org.jetbrains:annotations:13.0.

         > Could not get resource 'https://repo.maven.apache.org/maven2/org/jetbrains/annotations/13.0/annotations-13.0.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/org/jetbrains/annotations/13.0/annotations-13.0.pom'. Received status code 429 from server: Too Many Requests

      > Could not resolve org.jetbrains:annotations:13.0.

         > Could not get resource 'https://plugins.gradle.org/m2/org/jetbrains/annotations/13.0/annotations-13.0.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/org/jetbrains/annotations/13.0/annotations-13.0.pom'. Received status code 429 from server: Too Many Requests

   > Could not resolve org.jetbrains.kotlin:kotlin-stdlib:1.9.22.

     Required by:

         project :

      > Could not resolve org.jetbrains.kotlin:kotlin-stdlib:1.9.22.

         > Could not get resource 'https://repo.maven.apache.org/maven2/org/jetbrains/kotlin/kotlin-stdlib/1.9.22/kotlin-stdlib-1.9.22.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/org/jetbrains/kotlin/kotlin-stdlib/1.9.22/kotlin-stdlib-1.9.22.pom'. Received status code 429 from server: Too Many Requests

      > Could not resolve org.jetbrains.kotlin:kotlin-stdlib:1.9.22.

         > Could not get resource 'https://plugins.gradle.org/m2/org/jetbrains/kotlin/kotlin-stdlib/1.9.22/kotlin-stdlib-1.9.22.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/org/jetbrains/kotlin/kotlin-stdlib/1.9.22/kotlin-stdlib-1.9.22.pom'. Received status code 429 from server: Too Many Requests

   > Could not resolve org.jetbrains.kotlin:kotlin-gradle-plugin:1.9.24.

     Required by:

         project : > org.jetbrains.kotlin.android:org.jetbrains.kotlin.android.gradle.plugin:1.9.24

      > Could not resolve org.jetbrains.kotlin:kotlin-gradle-plugin:1.9.24.

         > Could not get resource 'https://repo.maven.apache.org/maven2/org/jetbrains/kotlin/kotlin-gradle-plugin/1.9.24/kotlin-gradle-plugin-1.9.24.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/org/jetbrains/kotlin/kotlin-gradle-plugin/1.9.24/kotlin-gradle-plugin-1.9.24.pom'. Received status code 429 from server: Too Many Requests

      > Could not resolve org.jetbrains.kotlin:kotlin-gradle-plugin:1.9.24.

         > Could not parse POM https://plugins.gradle.org/m2/org/jetbrains/kotlin/kotlin-gradle-plugin/1.9.24/kotlin-gradle-plugin-1.9.24.pom

            > Could not resolve org.jetbrains.kotlin:kotlin-gradle-plugins-bom:1.9.24.

               > Could not resolve org.jetbrains.kotlin:kotlin-gradle-plugins-bom:1.9.24.

                  > Could not get resource 'https://repo.maven.apache.org/maven2/org/jetbrains/kotlin/kotlin-gradle-plugins-bom/1.9.24/kotlin-gradle-plugins-bom-1.9.24.pom'.

                     > Could not GET 'https://repo.maven.apache.org/maven2/org/jetbrains/kotlin/kotlin-gradle-plugins-bom/1.9.24/kotlin-gradle-plugins-bom-1.9.24.pom'. Received status code 429 from server: Too Many Requests

               > Could not resolve org.jetbrains.kotlin:kotlin-gradle-plugins-bom:1.9.24.

                  > Could not get resource 'https://plugins.gradle.org/m2/org/jetbrains/kotlin/kotlin-gradle-plugins-bom/1.9.24/kotlin-gradle-plugins-bom-1.9.24.pom'.

                     > Could not GET 'https://repo.maven.apache.org/maven2/org/jetbrains/kotlin/kotlin-gradle-plugins-bom/1.9.24/kotlin-gradle-plugins-bom-1.9.24.pom'. Received status code 429 from server: Too Many Requests

   > Could not resolve org.jetbrains.kotlin:kotlin-stdlib-jdk8:1.9.20.

     Required by:

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.build:gradle-settings-api:8.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools:sdk-common:31.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools:repository:31.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.build:aaptcompiler:8.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.analytics-library:shared:31.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.lint:lint-model:31.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > androidx.databinding:databinding-compiler-common:8.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.utp:android-test-plugin-host-emulator-control-proto:31.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.utp:android-test-plugin-host-retention-proto:31.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.build:builder:8.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.build:builder-model:8.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.build:gradle-api:8.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools:sdk-common:31.5.0 > com.android.tools:common:31.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.build:builder:8.5.0 > com.android.tools.analytics-library:tracker:31.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.build:builder:8.5.0 > com.android.tools.build:manifest-merger:31.5.0

      > Could not resolve org.jetbrains.kotlin:kotlin-stdlib-jdk8:1.9.20.

         > Could not get resource 'https://repo.maven.apache.org/maven2/org/jetbrains/kotlin/kotlin-stdlib-jdk8/1.9.20/kotlin-stdlib-jdk8-1.9.20.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/org/jetbrains/kotlin/kotlin-stdlib-jdk8/1.9.20/kotlin-stdlib-jdk8-1.9.20.pom'. Received status code 429 from server: Too Many Requests

      > Could not resolve org.jetbrains.kotlin:kotlin-stdlib-jdk8:1.9.20.

         > Could not get resource 'https://plugins.gradle.org/m2/org/jetbrains/kotlin/kotlin-stdlib-jdk8/1.9.20/kotlin-stdlib-jdk8-1.9.20.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/org/jetbrains/kotlin/kotlin-stdlib-jdk8/1.9.20/kotlin-stdlib-jdk8-1.9.20.pom'. Received status code 429 from server: Too Many Requests

   > Could not resolve org.apache.httpcomponents:httpmime:4.5.6.

     Required by:

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools:sdklib:31.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.analytics-library:crash:31.5.0

      > Could not resolve org.apache.httpcomponents:httpmime:4.5.6.

         > Could not get resource 'https://repo.maven.apache.org/maven2/org/apache/httpcomponents/httpmime/4.5.6/httpmime-4.5.6.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/org/apache/httpcomponents/httpmime/4.5.6/httpmime-4.5.6.pom'. Received status code 429 from server: Too Many Requests

      > Could not resolve org.apache.httpcomponents:httpmime:4.5.6.

         > Could not get resource 'https://plugins.gradle.org/m2/org/apache/httpcomponents/httpmime/4.5.6/httpmime-4.5.6.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/org/apache/httpcomponents/httpmime/4.5.6/httpmime-4.5.6.pom'. Received status code 429 from server: Too Many Requests

   > Could not resolve commons-io:commons-io:2.13.0.

     Required by:

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > androidx.databinding:databinding-compiler-common:8.5.0

      > Could not resolve commons-io:commons-io:2.13.0.

         > Could not get resource 'https://repo.maven.apache.org/maven2/commons-io/commons-io/2.13.0/commons-io-2.13.0.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/commons-io/commons-io/2.13.0/commons-io-2.13.0.pom'. Received status code 429 from server: Too Many Requests

      > Could not resolve commons-io:commons-io:2.13.0.

         > Could not get resource 'https://plugins.gradle.org/m2/commons-io/commons-io/2.13.0/commons-io-2.13.0.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/commons-io/commons-io/2.13.0/commons-io-2.13.0.pom'. Received status code 429 from server: Too Many Requests

   > Could not resolve org.ow2.asm:asm:9.6.

     Required by:

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.lint:lint-typedef-remover:31.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.build:gradle-api:8.5.0

      > Could not resolve org.ow2.asm:asm:9.6.

         > Could not get resource 'https://repo.maven.apache.org/maven2/org/ow2/asm/asm/9.6/asm-9.6.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/org/ow2/asm/asm/9.6/asm-9.6.pom'. Received status code 429 from server: Too Many Requests

      > Could not resolve org.ow2.asm:asm:9.6.

         > Could not get resource 'https://plugins.gradle.org/m2/org/ow2/asm/asm/9.6/asm-9.6.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/org/ow2/asm/asm/9.6/asm-9.6.pom'. Received status code 429 from server: Too Many Requests

   > Could not resolve org.ow2.asm:asm-analysis:9.6.

     Required by:

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0

      > Could not resolve org.ow2.asm:asm-analysis:9.6.

         > Could not get resource 'https://repo.maven.apache.org/maven2/org/ow2/asm/asm-analysis/9.6/asm-analysis-9.6.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/org/ow2/asm/asm-analysis/9.6/asm-analysis-9.6.pom'. Received status code 429 from server: Too Many Requests

      > Could not resolve org.ow2.asm:asm-analysis:9.6.

         > Could not get resource 'https://plugins.gradle.org/m2/org/ow2/asm/asm-analysis/9.6/asm-analysis-9.6.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/org/ow2/asm/asm-analysis/9.6/asm-analysis-9.6.pom'. Received status code 429 from server: Too Many Requests

   > Could not resolve org.ow2.asm:asm-commons:9.6.

     Required by:

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.build:builder:8.5.0

      > Could not resolve org.ow2.asm:asm-commons:9.6.

         > Could not get resource 'https://repo.maven.apache.org/maven2/org/ow2/asm/asm-commons/9.6/asm-commons-9.6.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/org/ow2/asm/asm-commons/9.6/asm-commons-9.6.pom'. Received status code 429 from server: Too Many Requests

      > Could not resolve org.ow2.asm:asm-commons:9.6.

         > Could not get resource 'https://plugins.gradle.org/m2/org/ow2/asm/asm-commons/9.6/asm-commons-9.6.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/org/ow2/asm/asm-commons/9.6/asm-commons-9.6.pom'. Received status code 429 from server: Too Many Requests

   > Could not resolve org.ow2.asm:asm-util:9.6.

     Required by:

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0

      > Could not resolve org.ow2.asm:asm-util:9.6.

         > Could not get resource 'https://repo.maven.apache.org/maven2/org/ow2/asm/asm-util/9.6/asm-util-9.6.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/org/ow2/asm/asm-util/9.6/asm-util-9.6.pom'. Received status code 429 from server: Too Many Requests

      > Could not resolve org.ow2.asm:asm-util:9.6.

         > Could not get resource 'https://plugins.gradle.org/m2/org/ow2/asm/asm-util/9.6/asm-util-9.6.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/org/ow2/asm/asm-util/9.6/asm-util-9.6.pom'. Received status code 429 from server: Too Many Requests

   > Could not resolve org.bouncycastle:bcpkix-jdk18on:1.77.

     Required by:

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools:sdk-common:31.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.build:builder:8.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.build:builder:8.5.0 > com.android.tools.build:apkzlib:8.5.0

      > Could not resolve org.bouncycastle:bcpkix-jdk18on:1.77.

         > Could not get resource 'https://repo.maven.apache.org/maven2/org/bouncycastle/bcpkix-jdk18on/1.77/bcpkix-jdk18on-1.77.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/org/bouncycastle/bcpkix-jdk18on/1.77/bcpkix-jdk18on-1.77.pom'. Received status code 429 from server: Too Many Requests

      > Could not resolve org.bouncycastle:bcpkix-jdk18on:1.77.

         > Could not get resource 'https://plugins.gradle.org/m2/org/bouncycastle/bcpkix-jdk18on/1.77/bcpkix-jdk18on-1.77.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/org/bouncycastle/bcpkix-jdk18on/1.77/bcpkix-jdk18on-1.77.pom'. Received status code 429 from server: Too Many Requests

   > Could not resolve org.glassfish.jaxb:jaxb-runtime:2.3.2.

     Required by:

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools:sdk-common:31.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools:sdklib:31.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools:repository:31.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > androidx.databinding:databinding-compiler-common:8.5.0

      > Could not resolve org.glassfish.jaxb:jaxb-runtime:2.3.2.

         > Could not get resource 'https://repo.maven.apache.org/maven2/org/glassfish/jaxb/jaxb-runtime/2.3.2/jaxb-runtime-2.3.2.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/org/glassfish/jaxb/jaxb-runtime/2.3.2/jaxb-runtime-2.3.2.pom'. Received status code 429 from server: Too Many Requests

      > Could not resolve org.glassfish.jaxb:jaxb-runtime:2.3.2.

         > Could not get resource 'https://plugins.gradle.org/m2/org/glassfish/jaxb/jaxb-runtime/2.3.2/jaxb-runtime-2.3.2.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/org/glassfish/jaxb/jaxb-runtime/2.3.2/jaxb-runtime-2.3.2.pom'. Received status code 429 from server: Too Many Requests

   > Could not resolve net.sf.jopt-simple:jopt-simple:4.9.

     Required by:

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0

      > Could not resolve net.sf.jopt-simple:jopt-simple:4.9.

         > Could not get resource 'https://repo.maven.apache.org/maven2/net/sf/jopt-simple/jopt-simple/4.9/jopt-simple-4.9.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/net/sf/jopt-simple/jopt-simple/4.9/jopt-simple-4.9.pom'. Received status code 429 from server: Too Many Requests

      > Could not resolve net.sf.jopt-simple:jopt-simple:4.9.

         > Could not get resource 'https://plugins.gradle.org/m2/net/sf/jopt-simple/jopt-simple/4.9/jopt-simple-4.9.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/net/sf/jopt-simple/jopt-simple/4.9/jopt-simple-4.9.pom'. Received status code 429 from server: Too Many Requests

   > Could not resolve com.squareup:javapoet:1.10.0.

     Required by:

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > androidx.databinding:databinding-compiler-common:8.5.0

      > Could not resolve com.squareup:javapoet:1.10.0.

         > Could not get resource 'https://repo.maven.apache.org/maven2/com/squareup/javapoet/1.10.0/javapoet-1.10.0.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/com/squareup/javapoet/1.10.0/javapoet-1.10.0.pom'. Received status code 429 from server: Too Many Requests

      > Could not resolve com.squareup:javapoet:1.10.0.

         > Could not get resource 'https://plugins.gradle.org/m2/com/squareup/javapoet/1.10.0/javapoet-1.10.0.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/com/squareup/javapoet/1.10.0/javapoet-1.10.0.pom'. Received status code 429 from server: Too Many Requests

   > Could not resolve com.google.protobuf:protobuf-java:3.22.3.

     Required by:

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools:sdk-common:31.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.ddms:ddmlib:31.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.build:aapt2-proto:8.5.0-11315950

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.build:aaptcompiler:8.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.utp:android-device-provider-ddmlib-proto:31.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.utp:android-device-provider-gradle-proto:31.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.utp:android-test-plugin-host-additional-test-output-proto:31.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.utp:android-test-plugin-host-coverage-proto:31.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.utp:android-test-plugin-host-emulator-control-proto:31.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.utp:android-test-plugin-host-logcat-proto:31.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.utp:android-test-plugin-host-apk-installer-proto:31.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.utp:android-test-plugin-host-retention-proto:31.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.utp:android-test-plugin-result-listener-gradle-proto:31.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.build:bundletool:1.16.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.analytics-library:shared:31.5.0 > com.android.tools.analytics-library:protos:31.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.build:builder:8.5.0 > com.android.tools.analytics-library:tracker:31.5.0

      > Could not resolve com.google.protobuf:protobuf-java:3.22.3.

         > Could not get resource 'https://repo.maven.apache.org/maven2/com/google/protobuf/protobuf-java/3.22.3/protobuf-java-3.22.3.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/com/google/protobuf/protobuf-java/3.22.3/protobuf-java-3.22.3.pom'. Received status code 429 from server: Too Many Requests

      > Could not resolve com.google.protobuf:protobuf-java:3.22.3.

         > Could not get resource 'https://plugins.gradle.org/m2/com/google/protobuf/protobuf-java/3.22.3/protobuf-java-3.22.3.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/com/google/protobuf/protobuf-java/3.22.3/protobuf-java-3.22.3.pom'. Received status code 429 from server: Too Many Requests

   > Could not resolve com.google.protobuf:protobuf-java-util:3.22.3.

     Required by:

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.build:bundletool:1.16.0

      > Could not resolve com.google.protobuf:protobuf-java-util:3.22.3.

         > Could not get resource 'https://repo.maven.apache.org/maven2/com/google/protobuf/protobuf-java-util/3.22.3/protobuf-java-util-3.22.3.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/com/google/protobuf/protobuf-java-util/3.22.3/protobuf-java-util-3.22.3.pom'. Received status code 429 from server: Too Many Requests

      > Could not resolve com.google.protobuf:protobuf-java-util:3.22.3.

         > Could not get resource 'https://plugins.gradle.org/m2/com/google/protobuf/protobuf-java-util/3.22.3/protobuf-java-util-3.22.3.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/com/google/protobuf/protobuf-java-util/3.22.3/protobuf-java-util-3.22.3.pom'. Received status code 429 from server: Too Many Requests

   > Could not resolve com.google.code.gson:gson:2.10.1.

     Required by:

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools:sdk-common:31.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools:sdklib:31.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.analytics-library:shared:31.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > androidx.databinding:databinding-compiler-common:8.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.utp:android-test-plugin-result-listener-gradle-proto:31.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.build:builder:8.5.0 > com.android.tools.build:manifest-merger:31.5.0

      > Could not resolve com.google.code.gson:gson:2.10.1.

         > Could not get resource 'https://repo.maven.apache.org/maven2/com/google/code/gson/gson/2.10.1/gson-2.10.1.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/com/google/code/gson/gson/2.10.1/gson-2.10.1.pom'. Received status code 429 from server: Too Many Requests

      > Could not resolve com.google.code.gson:gson:2.10.1.

         > Could not get resource 'https://plugins.gradle.org/m2/com/google/code/gson/gson/2.10.1/gson-2.10.1.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/com/google/code/gson/gson/2.10.1/gson-2.10.1.pom'. Received status code 429 from server: Too Many Requests

   > Could not resolve io.grpc:grpc-core:1.57.0.

     Required by:

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.utp:android-test-plugin-result-listener-gradle-proto:31.5.0

      > Could not resolve io.grpc:grpc-core:1.57.0.

         > Could not get resource 'https://repo.maven.apache.org/maven2/io/grpc/grpc-core/1.57.0/grpc-core-1.57.0.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/io/grpc/grpc-core/1.57.0/grpc-core-1.57.0.pom'. Received status code 429 from server: Too Many Requests

      > Could not resolve io.grpc:grpc-core:1.57.0.

         > Could not get resource 'https://plugins.gradle.org/m2/io/grpc/grpc-core/1.57.0/grpc-core-1.57.0.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/io/grpc/grpc-core/1.57.0/grpc-core-1.57.0.pom'. Received status code 429 from server: Too Many Requests

   > Could not resolve io.grpc:grpc-netty:1.57.0.

     Required by:

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.utp:android-test-plugin-result-listener-gradle-proto:31.5.0

      > Could not resolve io.grpc:grpc-netty:1.57.0.

         > Could not get resource 'https://repo.maven.apache.org/maven2/io/grpc/grpc-netty/1.57.0/grpc-netty-1.57.0.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/io/grpc/grpc-netty/1.57.0/grpc-netty-1.57.0.pom'. Received status code 429 from server: Too Many Requests

      > Could not resolve io.grpc:grpc-netty:1.57.0.

         > Could not get resource 'https://plugins.gradle.org/m2/io/grpc/grpc-netty/1.57.0/grpc-netty-1.57.0.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/io/grpc/grpc-netty/1.57.0/grpc-netty-1.57.0.pom'. Received status code 429 from server: Too Many Requests

   > Could not resolve io.grpc:grpc-protobuf:1.57.0.

     Required by:

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.utp:android-test-plugin-result-listener-gradle-proto:31.5.0

      > Could not resolve io.grpc:grpc-protobuf:1.57.0.

         > Could not get resource 'https://repo.maven.apache.org/maven2/io/grpc/grpc-protobuf/1.57.0/grpc-protobuf-1.57.0.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/io/grpc/grpc-protobuf/1.57.0/grpc-protobuf-1.57.0.pom'. Received status code 429 from server: Too Many Requests

      > Could not resolve io.grpc:grpc-protobuf:1.57.0.

         > Could not get resource 'https://plugins.gradle.org/m2/io/grpc/grpc-protobuf/1.57.0/grpc-protobuf-1.57.0.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/io/grpc/grpc-protobuf/1.57.0/grpc-protobuf-1.57.0.pom'. Received status code 429 from server: Too Many Requests

   > Could not resolve io.grpc:grpc-stub:1.57.0.

     Required by:

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.utp:android-test-plugin-result-listener-gradle-proto:31.5.0

      > Could not resolve io.grpc:grpc-stub:1.57.0.

         > Could not get resource 'https://repo.maven.apache.org/maven2/io/grpc/grpc-stub/1.57.0/grpc-stub-1.57.0.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/io/grpc/grpc-stub/1.57.0/grpc-stub-1.57.0.pom'. Received status code 429 from server: Too Many Requests

      > Could not resolve io.grpc:grpc-stub:1.57.0.

         > Could not get resource 'https://plugins.gradle.org/m2/io/grpc/grpc-stub/1.57.0/grpc-stub-1.57.0.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/io/grpc/grpc-stub/1.57.0/grpc-stub-1.57.0.pom'. Received status code 429 from server: Too Many Requests

   > Could not resolve com.google.crypto.tink:tink:1.7.0.

     Required by:

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0

      > Could not resolve com.google.crypto.tink:tink:1.7.0.

         > Could not get resource 'https://repo.maven.apache.org/maven2/com/google/crypto/tink/tink/1.7.0/tink-1.7.0.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/com/google/crypto/tink/tink/1.7.0/tink-1.7.0.pom'. Received status code 429 from server: Too Many Requests

      > Could not resolve com.google.crypto.tink:tink:1.7.0.

         > Could not get resource 'https://plugins.gradle.org/m2/com/google/crypto/tink/tink/1.7.0/tink-1.7.0.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/com/google/crypto/tink/tink/1.7.0/tink-1.7.0.pom'. Received status code 429 from server: Too Many Requests

   > Could not resolve net.sf.kxml:kxml2:2.3.0.

     Required by:

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools:sdk-common:31.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.ddms:ddmlib:31.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.lint:lint-model:31.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.layoutlib:layoutlib-api:31.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.build:builder:8.5.0 > com.android.tools.build:manifest-merger:31.5.0

      > Could not resolve net.sf.kxml:kxml2:2.3.0.

         > Could not get resource 'https://repo.maven.apache.org/maven2/net/sf/kxml/kxml2/2.3.0/kxml2-2.3.0.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/net/sf/kxml/kxml2/2.3.0/kxml2-2.3.0.pom'. Received status code 429 from server: Too Many Requests

      > Could not resolve net.sf.kxml:kxml2:2.3.0.

         > Could not get resource 'https://plugins.gradle.org/m2/net/sf/kxml/kxml2/2.3.0/kxml2-2.3.0.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/net/sf/kxml/kxml2/2.3.0/kxml2-2.3.0.pom'. Received status code 429 from server: Too Many Requests

   > Could not resolve com.google.flatbuffers:flatbuffers-java:1.12.0.

     Required by:

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0

      > Could not resolve com.google.flatbuffers:flatbuffers-java:1.12.0.

         > Could not get resource 'https://repo.maven.apache.org/maven2/com/google/flatbuffers/flatbuffers-java/1.12.0/flatbuffers-java-1.12.0.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/com/google/flatbuffers/flatbuffers-java/1.12.0/flatbuffers-java-1.12.0.pom'. Received status code 429 from server: Too Many Requests

      > Could not resolve com.google.flatbuffers:flatbuffers-java:1.12.0.

         > Could not get resource 'https://plugins.gradle.org/m2/com/google/flatbuffers/flatbuffers-java/1.12.0/flatbuffers-java-1.12.0.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/com/google/flatbuffers/flatbuffers-java/1.12.0/flatbuffers-java-1.12.0.pom'. Received status code 429 from server: Too Many Requests

   > Could not resolve org.tensorflow:tensorflow-lite-metadata:0.1.0-rc2.

     Required by:

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0

      > Could not resolve org.tensorflow:tensorflow-lite-metadata:0.1.0-rc2.

         > Could not get resource 'https://repo.maven.apache.org/maven2/org/tensorflow/tensorflow-lite-metadata/0.1.0-rc2/tensorflow-lite-metadata-0.1.0-rc2.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/org/tensorflow/tensorflow-lite-metadata/0.1.0-rc2/tensorflow-lite-metadata-0.1.0-rc2.pom'. Received status code 429 from server: Too Many Requests

      > Could not resolve org.tensorflow:tensorflow-lite-metadata:0.1.0-rc2.

         > Could not get resource 'https://plugins.gradle.org/m2/org/tensorflow/tensorflow-lite-metadata/0.1.0-rc2/tensorflow-lite-metadata-0.1.0-rc2.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/org/tensorflow/tensorflow-lite-metadata/0.1.0-rc2/tensorflow-lite-metadata-0.1.0-rc2.pom'. Received status code 429 from server: Too Many Requests

   > Could not resolve com.google.guava:guava:32.0.1-jre.

     Required by:

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools:sdk-common:31.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.build:aaptcompiler:8.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.analytics-library:crash:31.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.analytics-library:shared:31.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.lint:lint-typedef-remover:31.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > androidx.databinding:databinding-compiler-common:8.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.build:builder-test-api:8.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.utp:android-test-plugin-result-listener-gradle-proto:31.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.build:bundletool:1.16.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.build:gradle-api:8.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools:sdk-common:31.5.0 > com.android.tools:common:31.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.build:builder:8.5.0 > com.android.tools.analytics-library:tracker:31.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.build:builder:8.5.0 > com.android.tools.build:apkzlib:8.5.0

      > Could not resolve com.google.guava:guava:32.0.1-jre.

         > Could not get resource 'https://repo.maven.apache.org/maven2/com/google/guava/guava/32.0.1-jre/guava-32.0.1-jre.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/com/google/guava/guava/32.0.1-jre/guava-32.0.1-jre.pom'. Received status code 429 from server: Too Many Requests

      > Could not resolve com.google.guava:guava:32.0.1-jre.

         > Could not get resource 'https://plugins.gradle.org/m2/com/google/guava/guava/32.0.1-jre/guava-32.0.1-jre.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/com/google/guava/guava/32.0.1-jre/guava-32.0.1-jre.pom'. Received status code 429 from server: Too Many Requests

   > Could not resolve javax.inject:javax.inject:1.

     Required by:

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools:sdk-common:31.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.build:bundletool:1.16.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.build:builder:8.5.0

      > Could not resolve javax.inject:javax.inject:1.

         > Could not get resource 'https://repo.maven.apache.org/maven2/javax/inject/javax.inject/1/javax.inject-1.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/javax/inject/javax.inject/1/javax.inject-1.pom'. Received status code 429 from server: Too Many Requests

      > Could not resolve javax.inject:javax.inject:1.

         > Could not get resource 'https://plugins.gradle.org/m2/javax/inject/javax.inject/1/javax.inject-1.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/javax/inject/javax.inject/1/javax.inject-1.pom'. Received status code 429 from server: Too Many Requests

   > Could not resolve org.bouncycastle:bcprov-jdk18on:1.77.

     Required by:

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools:sdk-common:31.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.build:builder:8.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.build:builder:8.5.0 > com.android.tools.build:apkzlib:8.5.0

      > Could not resolve org.bouncycastle:bcprov-jdk18on:1.77.

         > Could not get resource 'https://repo.maven.apache.org/maven2/org/bouncycastle/bcprov-jdk18on/1.77/bcprov-jdk18on-1.77.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/org/bouncycastle/bcprov-jdk18on/1.77/bcprov-jdk18on-1.77.pom'. Received status code 429 from server: Too Many Requests

      > Could not resolve org.bouncycastle:bcprov-jdk18on:1.77.

         > Could not get resource 'https://plugins.gradle.org/m2/org/bouncycastle/bcprov-jdk18on/1.77/bcprov-jdk18on-1.77.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/org/bouncycastle/bcprov-jdk18on/1.77/bcprov-jdk18on-1.77.pom'. Received status code 429 from server: Too Many Requests

   > Could not resolve org.jetbrains.intellij.deps:trove4j:1.0.20200330.

     Required by:

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools:sdk-common:31.5.0

      > Could not resolve org.jetbrains.intellij.deps:trove4j:1.0.20200330.

         > Could not get resource 'https://repo.maven.apache.org/maven2/org/jetbrains/intellij/deps/trove4j/1.0.20200330/trove4j-1.0.20200330.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/org/jetbrains/intellij/deps/trove4j/1.0.20200330/trove4j-1.0.20200330.pom'. Received status code 429 from server: Too Many Requests

      > Could not resolve org.jetbrains.intellij.deps:trove4j:1.0.20200330.

         > Could not get resource 'https://plugins.gradle.org/m2/org/jetbrains/intellij/deps/trove4j/1.0.20200330/trove4j-1.0.20200330.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/org/jetbrains/intellij/deps/trove4j/1.0.20200330/trove4j-1.0.20200330.pom'. Received status code 429 from server: Too Many Requests

   > Could not resolve org.jetbrains.kotlin:kotlin-reflect:1.9.22.

     Required by:

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools:sdk-common:31.5.0

      > Could not resolve org.jetbrains.kotlin:kotlin-reflect:1.9.22.

         > Could not get resource 'https://repo.maven.apache.org/maven2/org/jetbrains/kotlin/kotlin-reflect/1.9.22/kotlin-reflect-1.9.22.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/org/jetbrains/kotlin/kotlin-reflect/1.9.22/kotlin-reflect-1.9.22.pom'. Received status code 429 from server: Too Many Requests

      > Could not resolve org.jetbrains.kotlin:kotlin-reflect:1.9.22.

         > Could not get resource 'https://plugins.gradle.org/m2/org/jetbrains/kotlin/kotlin-reflect/1.9.22/kotlin-reflect-1.9.22.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/org/jetbrains/kotlin/kotlin-reflect/1.9.22/kotlin-reflect-1.9.22.pom'. Received status code 429 from server: Too Many Requests

   > Could not resolve org.apache.commons:commons-compress:1.21.

     Required by:

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools:sdklib:31.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools:repository:31.5.0

      > Could not resolve org.apache.commons:commons-compress:1.21.

         > Could not get resource 'https://repo.maven.apache.org/maven2/org/apache/commons/commons-compress/1.21/commons-compress-1.21.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/org/apache/commons/commons-compress/1.21/commons-compress-1.21.pom'. Received status code 429 from server: Too Many Requests

      > Could not resolve org.apache.commons:commons-compress:1.21.

         > Could not get resource 'https://plugins.gradle.org/m2/org/apache/commons/commons-compress/1.21/commons-compress-1.21.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/org/apache/commons/commons-compress/1.21/commons-compress-1.21.pom'. Received status code 429 from server: Too Many Requests

   > Could not resolve org.apache.httpcomponents:httpcore:4.4.16.

     Required by:

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools:sdklib:31.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.analytics-library:crash:31.5.0

      > Could not resolve org.apache.httpcomponents:httpcore:4.4.16.

         > Could not get resource 'https://repo.maven.apache.org/maven2/org/apache/httpcomponents/httpcore/4.4.16/httpcore-4.4.16.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/org/apache/httpcomponents/httpcore/4.4.16/httpcore-4.4.16.pom'. Received status code 429 from server: Too Many Requests

      > Could not resolve org.apache.httpcomponents:httpcore:4.4.16.

         > Could not get resource 'https://plugins.gradle.org/m2/org/apache/httpcomponents/httpcore/4.4.16/httpcore-4.4.16.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/org/apache/httpcomponents/httpcore/4.4.16/httpcore-4.4.16.pom'. Received status code 429 from server: Too Many Requests

   > Could not resolve com.google.jimfs:jimfs:1.1.

     Required by:

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools:repository:31.5.0

      > Could not resolve com.google.jimfs:jimfs:1.1.

         > Could not get resource 'https://repo.maven.apache.org/maven2/com/google/jimfs/jimfs/1.1/jimfs-1.1.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/com/google/jimfs/jimfs/1.1/jimfs-1.1.pom'. Received status code 429 from server: Too Many Requests

      > Could not resolve com.google.jimfs:jimfs:1.1.

         > Could not get resource 'https://plugins.gradle.org/m2/com/google/jimfs/jimfs/1.1/jimfs-1.1.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/com/google/jimfs/jimfs/1.1/jimfs-1.1.pom'. Received status code 429 from server: Too Many Requests

   > Could not resolve com.sun.activation:javax.activation:1.2.0.

     Required by:

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools:repository:31.5.0

      > Could not resolve com.sun.activation:javax.activation:1.2.0.

         > Could not get resource 'https://repo.maven.apache.org/maven2/com/sun/activation/javax.activation/1.2.0/javax.activation-1.2.0.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/com/sun/activation/javax.activation/1.2.0/javax.activation-1.2.0.pom'. Received status code 429 from server: Too Many Requests

      > Could not resolve com.sun.activation:javax.activation:1.2.0.

         > Could not get resource 'https://plugins.gradle.org/m2/com/sun/activation/javax.activation/1.2.0/javax.activation-1.2.0.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/com/sun/activation/javax.activation/1.2.0/javax.activation-1.2.0.pom'. Received status code 429 from server: Too Many Requests

   > Could not resolve org.jetbrains:annotations:13.0.

     Required by:

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.ddms:ddmlib:31.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.layoutlib:layoutlib-api:31.5.0

      > Could not resolve org.jetbrains:annotations:13.0.

         > Could not get resource 'https://repo.maven.apache.org/maven2/org/jetbrains/annotations/13.0/annotations-13.0.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/org/jetbrains/annotations/13.0/annotations-13.0.pom'. Received status code 429 from server: Too Many Requests

      > Could not resolve org.jetbrains:annotations:13.0.

         > Could not get resource 'https://plugins.gradle.org/m2/org/jetbrains/annotations/13.0/annotations-13.0.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/org/jetbrains/annotations/13.0/annotations-13.0.pom'. Received status code 429 from server: Too Many Requests

   > Could not resolve org.apache.httpcomponents:httpclient:4.5.14.

     Required by:

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.analytics-library:crash:31.5.0

      > Could not resolve org.apache.httpcomponents:httpclient:4.5.14.

         > Could not get resource 'https://repo.maven.apache.org/maven2/org/apache/httpcomponents/httpclient/4.5.14/httpclient-4.5.14.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/org/apache/httpcomponents/httpclient/4.5.14/httpclient-4.5.14.pom'. Received status code 429 from server: Too Many Requests

      > Could not resolve org.apache.httpcomponents:httpclient:4.5.14.

         > Could not get resource 'https://plugins.gradle.org/m2/org/apache/httpcomponents/httpclient/4.5.14/httpclient-4.5.14.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/org/apache/httpcomponents/httpclient/4.5.14/httpclient-4.5.14.pom'. Received status code 429 from server: Too Many Requests

   > Could not resolve net.java.dev.jna:jna-platform:5.6.0.

     Required by:

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.analytics-library:shared:31.5.0

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools:sdk-common:31.5.0 > com.android.tools:common:31.5.0

      > Could not resolve net.java.dev.jna:jna-platform:5.6.0.

         > Could not get resource 'https://repo.maven.apache.org/maven2/net/java/dev/jna/jna-platform/5.6.0/jna-platform-5.6.0.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/net/java/dev/jna/jna-platform/5.6.0/jna-platform-5.6.0.pom'. Received status code 429 from server: Too Many Requests

      > Could not resolve net.java.dev.jna:jna-platform:5.6.0.

         > Could not get resource 'https://plugins.gradle.org/m2/net/java/dev/jna/jna-platform/5.6.0/jna-platform-5.6.0.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/net/java/dev/jna/jna-platform/5.6.0/jna-platform-5.6.0.pom'. Received status code 429 from server: Too Many Requests

   > Could not resolve com.googlecode.juniversalchardet:juniversalchardet:1.0.3.

     Required by:

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > androidx.databinding:databinding-compiler-common:8.5.0

      > Could not resolve com.googlecode.juniversalchardet:juniversalchardet:1.0.3.

         > Could not get resource 'https://repo.maven.apache.org/maven2/com/googlecode/juniversalchardet/juniversalchardet/1.0.3/juniversalchardet-1.0.3.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/com/googlecode/juniversalchardet/juniversalchardet/1.0.3/juniversalchardet-1.0.3.pom'. Received status code 429 from server: Too Many Requests

      > Could not resolve com.googlecode.juniversalchardet:juniversalchardet:1.0.3.

         > Could not get resource 'https://plugins.gradle.org/m2/com/googlecode/juniversalchardet/juniversalchardet/1.0.3/juniversalchardet-1.0.3.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/com/googlecode/juniversalchardet/juniversalchardet/1.0.3/juniversalchardet-1.0.3.pom'. Received status code 429 from server: Too Many Requests

   > Could not resolve javax.annotation:javax.annotation-api:1.3.2.

     Required by:

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.utp:android-test-plugin-result-listener-gradle-proto:31.5.0

      > Could not resolve javax.annotation:javax.annotation-api:1.3.2.

         > Could not get resource 'https://repo.maven.apache.org/maven2/javax/annotation/javax.annotation-api/1.3.2/javax.annotation-api-1.3.2.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/javax/annotation/javax.annotation-api/1.3.2/javax.annotation-api-1.3.2.pom'. Received status code 429 from server: Too Many Requests

      > Could not resolve javax.annotation:javax.annotation-api:1.3.2.

         > Could not get resource 'https://plugins.gradle.org/m2/javax/annotation/javax.annotation-api/1.3.2/javax.annotation-api-1.3.2.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/javax/annotation/javax.annotation-api/1.3.2/javax.annotation-api-1.3.2.pom'. Received status code 429 from server: Too Many Requests

   > Could not resolve com.google.auto.value:auto-value-annotations:1.6.2.

     Required by:

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.build:bundletool:1.16.0

      > Could not resolve com.google.auto.value:auto-value-annotations:1.6.2.

         > Could not get resource 'https://repo.maven.apache.org/maven2/com/google/auto/value/auto-value-annotations/1.6.2/auto-value-annotations-1.6.2.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/com/google/auto/value/auto-value-annotations/1.6.2/auto-value-annotations-1.6.2.pom'. Received status code 429 from server: Too Many Requests

      > Could not resolve com.google.auto.value:auto-value-annotations:1.6.2.

         > Could not get resource 'https://plugins.gradle.org/m2/com/google/auto/value/auto-value-annotations/1.6.2/auto-value-annotations-1.6.2.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/com/google/auto/value/auto-value-annotations/1.6.2/auto-value-annotations-1.6.2.pom'. Received status code 429 from server: Too Many Requests

   > Could not resolve com.google.errorprone:error_prone_annotations:2.3.1.

     Required by:

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.build:bundletool:1.16.0

      > Could not resolve com.google.errorprone:error_prone_annotations:2.3.1.

         > Could not get resource 'https://repo.maven.apache.org/maven2/com/google/errorprone/error_prone_annotations/2.3.1/error_prone_annotations-2.3.1.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/com/google/errorprone/error_prone_annotations/2.3.1/error_prone_annotations-2.3.1.pom'. Received status code 429 from server: Too Many Requests

      > Could not resolve com.google.errorprone:error_prone_annotations:2.3.1.

         > Could not get resource 'https://plugins.gradle.org/m2/com/google/errorprone/error_prone_annotations/2.3.1/error_prone_annotations-2.3.1.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/com/google/errorprone/error_prone_annotations/2.3.1/error_prone_annotations-2.3.1.pom'. Received status code 429 from server: Too Many Requests

   > Could not resolve com.google.dagger:dagger:2.28.3.

     Required by:

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.build:bundletool:1.16.0

      > Could not resolve com.google.dagger:dagger:2.28.3.

         > Could not get resource 'https://repo.maven.apache.org/maven2/com/google/dagger/dagger/2.28.3/dagger-2.28.3.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/com/google/dagger/dagger/2.28.3/dagger-2.28.3.pom'. Received status code 429 from server: Too Many Requests

      > Could not resolve com.google.dagger:dagger:2.28.3.

         > Could not get resource 'https://plugins.gradle.org/m2/com/google/dagger/dagger/2.28.3/dagger-2.28.3.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/com/google/dagger/dagger/2.28.3/dagger-2.28.3.pom'. Received status code 429 from server: Too Many Requests

   > Could not resolve org.bitbucket.b_c:jose4j:0.9.5.

     Required by:

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.build:bundletool:1.16.0

      > Could not resolve org.bitbucket.b_c:jose4j:0.9.5.

         > Could not get resource 'https://repo.maven.apache.org/maven2/org/bitbucket/b_c/jose4j/0.9.5/jose4j-0.9.5.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/org/bitbucket/b_c/jose4j/0.9.5/jose4j-0.9.5.pom'. Received status code 429 from server: Too Many Requests

      > Could not resolve org.bitbucket.b_c:jose4j:0.9.5.

         > Could not get resource 'https://plugins.gradle.org/m2/org/bitbucket/b_c/jose4j/0.9.5/jose4j-0.9.5.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/org/bitbucket/b_c/jose4j/0.9.5/jose4j-0.9.5.pom'. Received status code 429 from server: Too Many Requests

   > Could not resolve org.slf4j:slf4j-api:1.7.30.

     Required by:

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.build:bundletool:1.16.0

      > Could not resolve org.slf4j:slf4j-api:1.7.30.

         > Could not get resource 'https://repo.maven.apache.org/maven2/org/slf4j/slf4j-api/1.7.30/slf4j-api-1.7.30.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/org/slf4j/slf4j-api/1.7.30/slf4j-api-1.7.30.pom'. Received status code 429 from server: Too Many Requests

      > Could not resolve org.slf4j:slf4j-api:1.7.30.

         > Could not get resource 'https://plugins.gradle.org/m2/org/slf4j/slf4j-api/1.7.30/slf4j-api-1.7.30.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/org/slf4j/slf4j-api/1.7.30/slf4j-api-1.7.30.pom'. Received status code 429 from server: Too Many Requests

   > Could not resolve com.google.code.gson:gson:2.10.1.

     Required by:

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.build.jetifier:jetifier-core:1.0.0-beta10

      > Could not resolve com.google.code.gson:gson:2.10.1.

         > Could not get resource 'https://repo.maven.apache.org/maven2/com/google/code/gson/gson/2.10.1/gson-2.10.1.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/com/google/code/gson/gson/2.10.1/gson-2.10.1.pom'. Received status code 429 from server: Too Many Requests

      > Could not resolve com.google.code.gson:gson:2.10.1.

         > Could not get resource 'https://plugins.gradle.org/m2/com/google/code/gson/gson/2.10.1/gson-2.10.1.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/com/google/code/gson/gson/2.10.1/gson-2.10.1.pom'. Received status code 429 from server: Too Many Requests

   > Could not resolve org.jetbrains.kotlin:kotlin-stdlib:1.9.22.

     Required by:

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.build.jetifier:jetifier-core:1.0.0-beta10

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.build.jetifier:jetifier-processor:1.0.0-beta10

      > Could not resolve org.jetbrains.kotlin:kotlin-stdlib:1.9.22.

         > Could not get resource 'https://repo.maven.apache.org/maven2/org/jetbrains/kotlin/kotlin-stdlib/1.9.22/kotlin-stdlib-1.9.22.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/org/jetbrains/kotlin/kotlin-stdlib/1.9.22/kotlin-stdlib-1.9.22.pom'. Received status code 429 from server: Too Many Requests

      > Could not resolve org.jetbrains.kotlin:kotlin-stdlib:1.9.22.

         > Could not get resource 'https://plugins.gradle.org/m2/org/jetbrains/kotlin/kotlin-stdlib/1.9.22/kotlin-stdlib-1.9.22.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/org/jetbrains/kotlin/kotlin-stdlib/1.9.22/kotlin-stdlib-1.9.22.pom'. Received status code 429 from server: Too Many Requests

   > Could not resolve org.ow2.asm:asm:9.6.

     Required by:

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.build.jetifier:jetifier-processor:1.0.0-beta10

      > Could not resolve org.ow2.asm:asm:9.6.

         > Could not get resource 'https://repo.maven.apache.org/maven2/org/ow2/asm/asm/9.6/asm-9.6.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/org/ow2/asm/asm/9.6/asm-9.6.pom'. Received status code 429 from server: Too Many Requests

      > Could not resolve org.ow2.asm:asm:9.6.

         > Could not get resource 'https://plugins.gradle.org/m2/org/ow2/asm/asm/9.6/asm-9.6.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/org/ow2/asm/asm/9.6/asm-9.6.pom'. Received status code 429 from server: Too Many Requests

   > Could not resolve org.ow2.asm:asm-util:9.6.

     Required by:

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.build.jetifier:jetifier-processor:1.0.0-beta10

      > Could not resolve org.ow2.asm:asm-util:9.6.

         > Could not get resource 'https://repo.maven.apache.org/maven2/org/ow2/asm/asm-util/9.6/asm-util-9.6.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/org/ow2/asm/asm-util/9.6/asm-util-9.6.pom'. Received status code 429 from server: Too Many Requests

      > Could not resolve org.ow2.asm:asm-util:9.6.

         > Could not get resource 'https://plugins.gradle.org/m2/org/ow2/asm/asm-util/9.6/asm-util-9.6.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/org/ow2/asm/asm-util/9.6/asm-util-9.6.pom'. Received status code 429 from server: Too Many Requests

   > Could not resolve org.ow2.asm:asm-commons:9.6.

     Required by:

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.build.jetifier:jetifier-processor:1.0.0-beta10

      > Could not resolve org.ow2.asm:asm-commons:9.6.

         > Could not get resource 'https://repo.maven.apache.org/maven2/org/ow2/asm/asm-commons/9.6/asm-commons-9.6.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/org/ow2/asm/asm-commons/9.6/asm-commons-9.6.pom'. Received status code 429 from server: Too Many Requests

      > Could not resolve org.ow2.asm:asm-commons:9.6.

         > Could not get resource 'https://plugins.gradle.org/m2/org/ow2/asm/asm-commons/9.6/asm-commons-9.6.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/org/ow2/asm/asm-commons/9.6/asm-commons-9.6.pom'. Received status code 429 from server: Too Many Requests

   > Could not resolve org.jdom:jdom2:2.0.6.

     Required by:

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.build.jetifier:jetifier-processor:1.0.0-beta10

      > Could not resolve org.jdom:jdom2:2.0.6.

         > Could not get resource 'https://repo.maven.apache.org/maven2/org/jdom/jdom2/2.0.6/jdom2-2.0.6.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/org/jdom/jdom2/2.0.6/jdom2-2.0.6.pom'. Received status code 429 from server: Too Many Requests

      > Could not resolve org.jdom:jdom2:2.0.6.

         > Could not get resource 'https://plugins.gradle.org/m2/org/jdom/jdom2/2.0.6/jdom2-2.0.6.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/org/jdom/jdom2/2.0.6/jdom2-2.0.6.pom'. Received status code 429 from server: Too Many Requests

   > Could not resolve commons-codec:commons-codec:1.10.

     Required by:

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.build:builder:8.5.0

      > Could not resolve commons-codec:commons-codec:1.10.

         > Could not get resource 'https://repo.maven.apache.org/maven2/commons-codec/commons-codec/1.10/commons-codec-1.10.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/commons-codec/commons-codec/1.10/commons-codec-1.10.pom'. Received status code 429 from server: Too Many Requests

      > Could not resolve commons-codec:commons-codec:1.10.

         > Could not get resource 'https://plugins.gradle.org/m2/commons-codec/commons-codec/1.10/commons-codec-1.10.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/commons-codec/commons-codec/1.10/commons-codec-1.10.pom'. Received status code 429 from server: Too Many Requests

   > Could not resolve com.squareup:javawriter:2.5.0.

     Required by:

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.build:builder:8.5.0

      > Could not resolve com.squareup:javawriter:2.5.0.

         > Could not get resource 'https://repo.maven.apache.org/maven2/com/squareup/javawriter/2.5.0/javawriter-2.5.0.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/com/squareup/javawriter/2.5.0/javawriter-2.5.0.pom'. Received status code 429 from server: Too Many Requests

      > Could not resolve com.squareup:javawriter:2.5.0.

         > Could not get resource 'https://plugins.gradle.org/m2/com/squareup/javawriter/2.5.0/javawriter-2.5.0.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/com/squareup/javawriter/2.5.0/javawriter-2.5.0.pom'. Received status code 429 from server: Too Many Requests

   > Could not resolve com.google.code.findbugs:jsr305:3.0.2.

     Required by:

         project : > com.android.application:com.android.application.gradle.plugin:8.5.0 > com.android.tools.build:gradle:8.5.0 > com.android.tools.build:builder:8.5.0 > com.android.tools.build:apkzlib:8.5.0

      > Could not resolve com.google.code.findbugs:jsr305:3.0.2.

         > Could not get resource 'https://repo.maven.apache.org/maven2/com/google/code/findbugs/jsr305/3.0.2/jsr305-3.0.2.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/com/google/code/findbugs/jsr305/3.0.2/jsr305-3.0.2.pom'. Received status code 429 from server: Too Many Requests

      > Could not resolve com.google.code.findbugs:jsr305:3.0.2.

         > Could not get resource 'https://plugins.gradle.org/m2/com/google/code/findbugs/jsr305/3.0.2/jsr305-3.0.2.pom'.

            > Could not GET 'https://repo.maven.apache.org/maven2/com/google/code/findbugs/jsr305/3.0.2/jsr305-3.0.2.pom'. Received status code 429 from server: Too Many Requests

* Try:

> Run with --stacktrace option to get the stack trace.

> Run with --info or --debug option to get more log output.

> Run with --scan to get full insights.

> Get more help at https://help.gradle.org.

BUILD FAILED in 2m 51s

Error: Process completed with exit code 1.

0s
0s
0s
1s
0s
Footer
© 2026 GitHub, Inc.
Footer navigation
Terms
Privacy
Security
Status
Community
Docs
Contact
Manage cookies
Do not share my personal information

claude-sonnet-5-5-high
الخطأ السابق كان نحويًا وقد انتهى، وهذه الشاشة الثانية هي النسخة الجديدة بتصميمها الافتراضي البنفسجي. سأعطيك الآن تصميمًا أسود وذهبيًا وفضيًا على نمط التطبيق المرجعي. لم أبنِ الكود، فإن ظهر خطأ ألصق أسطر e: وسأصلحه.

ما سيتغير
ثيم أسود بأيقونات وحدود ذهبية، وزر 🎨 يبدّل اللون بين الذهبي والفضي.
شريط علوي يضم: ⚙ قائمة (مكتبتي، الأدوات، الإعدادات)، 🕘 مسح المحادثة، 🎨 اللون، 🤖 تشغيل الموجّه التلقائي، وبجانبها شريحة اسم النموذج.
شعار AI في منتصف الشاشة الفارغة، وإذا لم يوجد نموذج يظهر زر إضافة نموذج مباشرة.
شريط الإدخال: 📎 مرفقات من المكتبة أو استيراد ملف، 🎤 إدخال صوتي بالعربية، وحقل نص، وسهم الإرسال.
التبويبات الأربعة القديمة صارت شاشات فرعية بزر رجوع.
1) app/build.gradle.kts
أضفت مكتبة الأيقونات الكاملة. هذا قد يزيد وقت البناء قليلًا.

Kotlin

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.aihub.app"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.aihub.app"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
    }
    buildFeatures { compose = true }
    composeOptions { kotlinCompilerExtensionVersion = "1.5.14" }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.06.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.2")
    implementation("androidx.core:core-ktx:1.13.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
}
2) AndroidManifest.xml
غيّرت السمة إلى الداكنة ليصبح شريط الحالة أسود.

XML

<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android">
    <uses-permission android:name="android.permission.INTERNET"/>
    <uses-permission android:name="android.permission.QUERY_ALL_PACKAGES"/>
    <uses-permission android:name="com.termux.permission.RUN_COMMAND"/>

    <queries>
        <package android:name="com.termux"/>
    </queries>

    <application
        android:label="AI Universal Hub"
        android:usesCleartextTraffic="true"
        android:theme="@android:style/Theme.Material.NoActionBar">
        <activity android:name=".MainActivity" android:exported="true"
            android:windowSoftInputMode="adjustResize">
            <intent-filter>
                <action android:name="android.intent.action.MAIN"/>
                <category android:name="android.intent.category.LAUNCHER"/>
            </intent-filter>
        </activity>
    </application>
</manifest>
3) MainActivity.kt
Kotlin

package com.aihub.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.core.view.WindowCompat

class MainActivity : ComponentActivity() {
    private val vm: HubVM by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.BLACK
        window.navigationBarColor = android.graphics.Color.BLACK
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
        setContent { App(vm) }
    }
}
4) Ui.kt (استبدله كاملًا)
Kotlin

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
                    OutlinedButton(onClick = { clip.setText(AnnotatedString(vm.apps.joinToString("\n"))) }) {
                        Text("نسخ الكل " + vm.apps.size)
                    }
                }
            }
        }
        items(vm.apps) { Text(it, style = MaterialTheme.typography.bodySmall) }
    }
}
