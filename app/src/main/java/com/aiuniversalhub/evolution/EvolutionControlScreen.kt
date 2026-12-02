package com.aiuniversalhub.evolution

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.aiuniversalhub.brain.HubKnowledgeStore
import com.aiuniversalhub.data.SecureStore
import com.aiuniversalhub.integrations.GitHubApiClient
import com.aiuniversalhub.personal.InstalledAppsBridge
import com.aiuniversalhub.personal.PrivateCodeVault
import com.aiuniversalhub.personal.TermuxBridgeManager
import com.aiuniversalhub.personal.WebResearchBridge
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun EvolutionControlScreen(
    onBack: () -> Unit,
    isArabic: Boolean = true
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val knowledgeStore = remember { HubKnowledgeStore(context) }
    val storagePool = remember { StoragePoolManager(context, knowledgeStore) }
    val multiEmail = remember { MultiEmailManager(context, knowledgeStore, storagePool) }
    val secureStore = remember { SecureStore(context) }

    var spaces by remember { mutableStateOf(storagePool.listSpaces()) }
    var pendingCount by remember { mutableIntStateOf(knowledgeStore.pendingSyncCount()) }
    var emailAccounts by remember { mutableStateOf(multiEmail.listAccounts()) }

    // حقول إضافة مساحة تخزين جديدة
    var spaceName by remember { mutableStateOf("") }
    var spaceType by remember { mutableStateOf("rest-json") }
    var spaceUrl by remember { mutableStateOf("") }
    var spaceSecret by remember { mutableStateOf("") }

    // حقول إضافة حساب بريد جديد
    var emailLabel by remember { mutableStateOf("") }
    var emailAddr by remember { mutableStateOf("") }
    var emailSecret by remember { mutableStateOf("") }
    var imapHost by remember { mutableStateOf("imap.gmail.com") }

    // حقول جلب أدوات GitHub
    var ghQuery by remember { mutableStateOf("kotlin android agent tool") }
    var ghResults by remember { mutableStateOf<List<String>>(emptyList()) }

    // حقول تعديل ملف Kotlin آمن
    var ktRelPath by remember { mutableStateOf("") }
    var ktTarget by remember { mutableStateOf("") }
    var ktReplacement by remember { mutableStateOf("") }

    var statusLog by remember {
        mutableStateOf(
            if (isArabic) "جاهز لإدارة المساحات والبريد وأدوات GitHub وتعديل Kotlin."
            else "Ready for storage federation, multi-email, GitHub tools, and Kotlin evolution."
        )
    }
    val clipboard = LocalClipboardManager.current
    val codeVault = remember { PrivateCodeVault(context, knowledgeStore, storagePool) }
    val appsBridge = remember { InstalledAppsBridge(context) }
    val webResearch = remember { WebResearchBridge(knowledgeStore, storagePool) }
    val termuxBridge = remember { TermuxBridgeManager(context, knowledgeStore, storagePool) }
    var termuxEntries by remember { mutableStateOf(termuxBridge.listSavedEntries()) }

    var busy by remember { mutableStateOf(false) }
    var vaultTitle by remember { mutableStateOf("") }
    var vaultLang by remember { mutableStateOf("kotlin") }
    var vaultCode by remember { mutableStateOf("") }
    var savedCodes by remember { mutableStateOf(codeVault.listCodes()) }

    var webQuery by remember { mutableStateOf("") }
    var installedApps by remember { mutableStateOf(appsBridge.listInstalledApps(includeSystemApps = false)) }
    var autoRunEnabled by remember { mutableStateOf(false) }
    var intervalSecText by remember { mutableStateOf("60") }
    var autoCycleCount by remember { mutableIntStateOf(0) }

    suspend fun runAutoCycleOnce(triggerSource: String): String = withContext(Dispatchers.IO) {
        storagePool.fetchSpacesFromSupabase()
        storagePool.linkSpacesTopology()
        val flushed = storagePool.flushPendingSync()

        val accounts = multiEmail.fetchAccountsFromSupabase()
        val emailSummary = if (accounts.any { it.enabled }) {
            val r = multiEmail.scanAllEnabledAccounts()
            "Mail ${r.succeededAccounts}/${r.accountsChecked} (${r.totalSubjectsCollected} subj)"
        } else {
            "Mail: no active accounts"
        }

        val ghToken = "".orEmpty()
        val ghStatus = if (ghToken.isNotBlank() && ghQuery.isNotBlank()) {
            runCatching {
                val repos = GitHubApiClient(ghToken).searchRepositories(ghQuery.trim(), perPage = 5)
                if (repos.isNotEmpty()) {
                    storagePool.storeKnowledgeResilient(
                        category = "auto-github-tools",
                        title = "Auto discovery: ${ghQuery.trim()}",
                        body = repos.joinToString("\n") { "${it.fullName} (${it.defaultBranch})" },
                        source = triggerSource
                    )
                }
                "GitHub: ${repos.size} tools"
            }.getOrElse { "GitHub: ${it.message ?: "err"}" }
        } else {
            "GitHub: skipped"
        }

        "[$triggerSource] Flushed ${flushed.flushedPending} (rem ${flushed.remainingPending}) | $emailSummary | $ghStatus"
    }

    LaunchedEffect(autoRunEnabled, intervalSecText) {
        if (!autoRunEnabled) return@LaunchedEffect
        val sec = intervalSecText.trim().toIntOrNull()?.coerceIn(15, 3600) ?: 60
        while (autoRunEnabled) {
            val msg = runAutoCycleOnce("auto-loop")
            autoCycleCount++
            refreshCounters()
            statusLog = msg
            delay(sec * 1000L)
        }
    }

    fun refreshCounters() {
        spaces = storagePool.listSpaces()
        pendingCount = knowledgeStore.pendingSyncCount()
        emailAccounts = multiEmail.listAccounts()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (isArabic) "مركز التطوير الذاتي والمساحات" else "Self-Evolution & Federation Hub",
                style = MaterialTheme.typography.titleMedium
            )
            OutlinedButton(onClick = onBack) {
                Text(if (isArabic) "رجوع" else "Back")
            }
        }

        Surface(
            tonalElevation = 2.dp,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = if (isArabic)
                        "المساحات النشطة: ${spaces.count { it.enabled }}/${spaces.size} | طابور مزامنة VPN: $pendingCount | حسابات البريد: ${emailAccounts.size}"
                    else
                        "Active spaces: ${spaces.count { it.enabled }}/${spaces.size} | VPN pending queue: $pendingCount | Email accounts: ${emailAccounts.size}",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(statusLog, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
        }

        // 1. مساحات التخزين والمزامنة المقاومة لـ VPN
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (isArabic) "1. مساحات التخزين المتعددة ومزامنة VPN" else "1. Storage Spaces & VPN Sync Queue",
                    style = MaterialTheme.typography.titleSmall
                )
                spaces.forEach { sp ->
                    Text(
                        text = "• ${sp.name} (${sp.providerType}) — ${if (sp.enabled) "مفعّل" else "معطّل"}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                OutlinedTextField(
                    value = spaceName,
                    onValueChange = { spaceName = it },
                    label = { Text(if (isArabic) "اسم المساحة الجديدة" else "Space name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = spaceType,
                    onValueChange = { spaceType = it },
                    label = { Text(if (isArabic) "النوع (مثل rest-json أو supabase)" else "Provider type") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = spaceUrl,
                    onValueChange = { spaceUrl = it },
                    label = { Text(if (isArabic) "رابط المساحة / نقطة النهاية" else "Endpoint URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = spaceSecret,
                    onValueChange = { spaceSecret = it },
                    label = { Text(if (isArabic) "مفتاح/رمز المساحة (SecureStore)" else "Space token/key") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        enabled = !busy && spaceName.isNotBlank() && spaceUrl.isNotBlank(),
                        modifier = Modifier.weight(1f),
                        onClick = {
                            val newSpace = StorageSpace(
                                id = "space-${spaceName.trim().lowercase().replace(Regex("[^a-z0-9]+"), "-")}-${System.currentTimeMillis() % 10000}",
                                name = spaceName.trim(),
                                providerType = spaceType.trim().ifEmpty { "rest-json" },
                                endpointUrl = spaceUrl.trim(),
                                enabled = true,
                                priority = spaces.size + 1
                            )
                            storagePool.upsertSpace(newSpace, spaceSecret.ifBlank { null })
                            storagePool.linkSpacesTopology()
                            spaceName = ""
                            spaceUrl = ""
                            spaceSecret = ""
                            refreshCounters()
                            statusLog = if (isArabic) "تمت إضافة المساحة وربطها في الشبكة الموحدة." else "Space added and linked into unified mesh."
                        }
                    ) {
                        Text(if (isArabic) "إضافة وربط" else "Add & Link")
                    }
                    OutlinedButton(
                        enabled = !busy,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            busy = true
                            scope.launch {
                                val summary = withContext(Dispatchers.IO) {
                                    storagePool.linkSpacesTopology()
                                    storagePool.flushPendingSync()
                                }
                                refreshCounters()
                                statusLog = if (isArabic)
                                    "تمت المزامنة: أُرسل ${summary.flushedPending}، المتبقي في الطابور ${summary.remainingPending}."
                                else
                                    "Flushed ${summary.flushedPending}, remaining in queue: ${summary.remainingPending}."
                                busy = false
                            }
                        }
                    ) {
                        Text(if (isArabic) "مزامنة الطابور" else "Flush Queue")
                    }
                }
            }
        }

        // 2. إدارة حسابات البريد المتعددة
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (isArabic) "2. حسابات البريد الإلكتروني المتعددة" else "2. Multi-Email Accounts",
                    style = MaterialTheme.typography.titleSmall
                )
                emailAccounts.forEach { acc ->
                    Text(
                        text = "• ${acc.label} (${acc.emailAddress}) -> ${acc.linkedSpaceId}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                OutlinedTextField(
                    value = emailLabel,
                    onValueChange = { emailLabel = it },
                    label = { Text(if (isArabic) "اسم الحساب/المساحة" else "Account label") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = emailAddr,
                    onValueChange = { emailAddr = it },
                    label = { Text(if (isArabic) "البريد الإلكتروني" else "Email address") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = imapHost,
                    onValueChange = { imapHost = it },
                    label = { Text(if (isArabic) "خادم IMAP" else "IMAP host") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = emailSecret,
                    onValueChange = { emailSecret = it },
                    label = { Text(if (isArabic) "كلمة مرور التطبيق App Password" else "App Password") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        enabled = !busy && emailAddr.isNotBlank(),
                        modifier = Modifier.weight(1f),
                        onClick = {
                            val profile = EmailAccountProfile(
                                id = "mail-${System.currentTimeMillis()}",
                                label = emailLabel.trim().ifEmpty { emailAddr.trim() },
                                emailAddress = emailAddr.trim(),
                                imapHost = imapHost.trim().ifEmpty { "imap.gmail.com" },
                                enabled = true,
                                linkedSpaceId = spaces.firstOrNull()?.id ?: "supabase-primary"
                            )
                            multiEmail.upsertAccount(profile, emailSecret.ifBlank { null })
                            emailLabel = ""
                            emailAddr = ""
                            emailSecret = ""
                            refreshCounters()
                            statusLog = if (isArabic) "تم حفظ حساب البريد وربطه بالمساحة." else "Email account saved and linked."
                        }
                    ) {
                        Text(if (isArabic) "حفظ الحساب" else "Save Account")
                    }
                    OutlinedButton(
                        enabled = !busy,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            busy = true
                            scope.launch {
                                val res = withContext(Dispatchers.IO) { multiEmail.scanAllEnabledAccounts() }
                                refreshCounters()
                                statusLog = if (isArabic)
                                    "فحص البريد: نجح ${res.succeededAccounts}/${res.accountsChecked}، العناوين المجمّعة: ${res.totalSubjectsCollected}."
                                else
                                    "Email scan: ${res.succeededAccounts}/${res.accountsChecked} succeeded, subjects: ${res.totalSubjectsCollected}."
                                busy = false
                            }
                        }
                    ) {
                        Text(if (isArabic) "فحص الحسابات" else "Scan All")
                    }
                }
            }
        }

        // 3. جلب أدوات GitHub
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (isArabic) "3. جلب واكتشاف أدوات GitHub" else "3. Discover GitHub Tools",
                    style = MaterialTheme.typography.titleSmall
                )
                OutlinedTextField(
                    value = ghQuery,
                    onValueChange = { ghQuery = it },
                    label = { Text(if (isArabic) "كلمات البحث عن أداة أو مستودع" else "Search query") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    enabled = !busy && ghQuery.isNotBlank(),
                    onClick = {
                        busy = true
                        scope.launch {
                            val token = "".orEmpty()
                            val outcome = withContext(Dispatchers.IO) {
                                runCatching {
                                    val client = GitHubApiClient(token)
                                    val repos = client.searchRepositories(ghQuery.trim(), perPage = 8)
                                    val formatted = repos.map { "${it.fullName} (${it.defaultBranch})" }
                                    if (formatted.isNotEmpty()) {
                                        storagePool.storeKnowledgeResilient(
                                            category = "github-tools",
                                            title = "GitHub tools for: ${ghQuery.trim()}",
                                        title = "GitHub tools for: ${ghQuery.trim()}",
                                        body = formatted.joinToString("\n"),
                                        source = "EvolutionControlScreen"
                                        )
                                    }
                                    formatted
                                }
                            }
                            outcome.onSuccess { list ->
                                ghResults = list
                                refreshCounters()
                                statusLog = if (isArabic) "تم جلب ${list.size} مستودع/أداة وحفظها." else "Fetched ${list.size} repositories/tools."
                            }.onFailure { err ->
                                statusLog = err.message ?: "GitHub search failed"
                            }
                            busy = false
                        }
                    }
                ) {
                    Text(if (isArabic) "بحث وجلب الأدوات" else "Search & Store")
                }
                ghResults.forEach { line ->
                    Text("• $line", style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        // 5. ربط الأدوات وتشغيل المهام تلقائياً (AutoTaskRunner)
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (isArabic) "5. ربط الأدوات وتشغيل المهام تلقائياً" else "5. Linked Tools & Auto Task Runner",
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    text = if (isArabic)
                        "يربط المساحات وحسابات البريد وأدوات GitHub ويفريغ طابور VPN تلقائياً. الدورات المنفذة: $autoCycleCount"
                    else
                        "Links spaces, multi-email, GitHub tools, and flushes VPN queue. Cycles run: $autoCycleCount",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = intervalSecText,
                    onValueChange = { intervalSecText = it },
                    label = { Text(if (isArabic) "الفترة بالثواني (الحد الأدنى 15)" else "Interval in seconds (min 15)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        enabled = !busy,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            busy = true
                            scope.launch {
                                val msg = runAutoCycleOnce("manual-run")
                                autoCycleCount++
                                refreshCounters()
                                statusLog = msg
                                busy = false
                            }
                        }
                    ) {
                        Text(if (isArabic) "تشغيل الدورة الآن" else "Run Cycle Now")
                    }
                    OutlinedButton(
                        modifier = Modifier.weight(1f),
                        onClick = {
                            autoRunEnabled = !autoRunEnabled
                            statusLog = if (autoRunEnabled) {
                                if (isArabic) "تم تفعيل التشغيل التلقائي الدوري." else "Auto loop enabled."
                            } else {
                                if (isArabic) "تم إيقاف التشغيل التلقائي الدوري." else "Auto loop paused."
                            }
                        }
                    ) {
                        Text(
                            if (autoRunEnabled) {
                                if (isArabic) "إيقاف التلقائي" else "Stop Auto"
                            } else {
                                if (isArabic) "تشغيل تلقائي" else "Start Auto"
                            }
                        )
                    }
                }
            }
        }

        // 6. المزود الخاص للأكواد والذاكرة (PrivateCodeVault) + نسخ ولصق
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (isArabic) "6. المزود الخاص للرد وحفظ الأكواد (${savedCodes.size})" else "6. Custom Provider Code Vault (${savedCodes.size})",
                    style = MaterialTheme.typography.titleSmall
                )
                OutlinedTextField(
                    value = vaultTitle,
                    onValueChange = { vaultTitle = it },
                    label = { Text(if (isArabic) "عنوان الكود / الأداة الخاصة" else "Snippet / tool title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = vaultLang,
                    onValueChange = { vaultLang = it },
                    label = { Text(if (isArabic) "اللغة أو الوسم (مثل kotlin / custom-provider)" else "Language / tag") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = vaultCode,
                    onValueChange = { vaultCode = it },
                    label = { Text(if (isArabic) "الكود أو التعليمات الخاصة للمزود" else "Code or custom provider instruction") },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        enabled = !busy && vaultCode.isNotBlank(),
                        modifier = Modifier.weight(1f),
                        onClick = {
                            val saved = codeVault.saveCodeForProvider(
                                title = vaultTitle,
                                language = vaultLang,
                                code = vaultCode,
                                providerTag = "custom-provider",
                                source = "personal-ai"
                            )
                            savedCodes = codeVault.listCodes()
                            vaultTitle = ""
                            vaultCode = ""
                            refreshCounters()
                            statusLog = if (isArabic) "تم حفظ الكود (${saved.title}) في المزود الخاص للرد." else "Saved (${saved.title}) to custom provider vault."
                        }
                    ) {
                        Text(if (isArabic) "حفظ للمزود" else "Save to Vault")
                    }
                    OutlinedButton(
                        modifier = Modifier.weight(1f),
                        onClick = {
                            val clipText = clipboard.getText()?.text.orEmpty()
                            if (clipText.isNotBlank()) {
                                vaultCode = clipText
                                statusLog = if (isArabic) "تم لصق النص من الحافظة." else "Pasted from clipboard."
                            }
                        }
                    ) {
                        Text(if (isArabic) "لصق" else "Paste")
                    }
                    OutlinedButton(
                        modifier = Modifier.weight(1f),
                        onClick = {
                            val targetText = vaultCode.ifBlank { statusLog }
                            clipboard.setText(AnnotatedString(targetText))
                            statusLog = if (isArabic) "تم النسخ إلى الحافظة." else "Copied to clipboard."
                        }
                    ) {
                        Text(if (isArabic) "نسخ" else "Copy")
                    }
                }
            }
        }

        // 7. التحرك على الإنترنت لزيادة القاعدة حسب المطلوب
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (isArabic) "7. البحث والتحرك على الإنترنت لزيادة القاعدة" else "7. Live Web Research to Grow Knowledge Base",
                    style = MaterialTheme.typography.titleSmall
                )
                OutlinedTextField(
                    value = webQuery,
                    onValueChange = { webQuery = it },
                    label = { Text(if (isArabic) "ما الذي تريد أن يبحث عنه التطبيق ويزيد به قاعدته؟" else "Research topic to expand knowledge base") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    enabled = !busy && webQuery.isNotBlank(),
                    onClick = {
                        busy = true
                        scope.launch {
                            val out = withContext(Dispatchers.IO) {
                                webResearch.researchAndGrowBase(webQuery.trim())
                            }
                            refreshCounters()
                            statusLog = if (out.ok) out.summary.take(500) else out.summary
                            busy = false
                        }
                    }
                ) {
                    Text(if (isArabic) "بحث وإضافة للقاعدة" else "Research & Grow")
                }
            }
        }

        // 8. التطبيقات المثبتة على الهاتف واستخدامها
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (isArabic) "8. التطبيقات المثبتة على الهاتف (${installedApps.size})" else "8. Installed Phone Apps (${installedApps.size})",
                    style = MaterialTheme.typography.titleSmall
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            installedApps = appsBridge.listInstalledApps(includeSystemApps = false)
                            statusLog = if (isArabic) "تم تحديث قائمة التطبيقات المثبتة (${installedApps.size})." else "Refreshed installed apps (${installedApps.size})."
                        }
                    ) {
                        Text(if (isArabic) "تحديث القائمة" else "Refresh Apps")
                    }
                    OutlinedButton(
                        onClick = {
                            val dump = appsBridge.summarizeForPrompt(60)
                            storagePool.storeKnowledgeResilient(
                                category = "installed-apps",
                                title = "Installed phone apps inventory (${installedApps.size})",
                                body = dump,
                                source = "InstalledAppsBridge"
                            )
                            refreshCounters()
                            statusLog = if (isArabic) "تم حفظ قائمة التطبيقات في قاعدة المعرفة." else "Saved installed apps inventory to knowledge store."
                        }
                    ) {
                        Text(if (isArabic) "حفظ بالقاعدة" else "Store in Base")
                    }
                }
                installedApps.take(8).forEach { app ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${app.appName} (${app.packageName})",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = {
                                val launched = appsBridge.launchApp(app.packageName)
                                statusLog = if (launched) "Launched ${app.appName}" else "Cannot launch ${app.packageName}"
                            }
                        ) {
                            Text(if (isArabic) "فتح" else "Launch")
                        }
                    }
                }
            }
        }

        // 9. ربط وحفظ أدوات ونماذج Termux تلقائياً دون إعادة تنزيل
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (isArabic) "9. ربط وحفظ أدوات ونماذج Termux (${termuxEntries.size})" else "9. Termux Tools & Models Link (${termuxEntries.size})",
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    text = if (isArabic)
                        "يحفظ ويحدّث مسارات وطرق الربط مع Termux تلقائياً عند التشغيل ولا يطلب إعادة التنزيل."
                    else
                        "Saves and updates Termux tool/model routes automatically on startup without re-downloading.",
                    style = MaterialTheme.typography.bodySmall
                )
                Button(
                    enabled = !busy,
                    onClick = {
                        busy = true
                        scope.launch {
                            val rep = withContext(Dispatchers.IO) {
                                termuxBridge.bootstrapOnAppStart(forceRefresh = true)
                            }
                            termuxEntries = termuxBridge.listSavedEntries()
                            refreshCounters()
                            statusLog = "${rep.readyCount}/${rep.checkedCount} ready | ${rep.missingCount} route-saved"
                            busy = false
                        }
                    }
                ) {
                    Text(if (isArabic) "تحديث وفحص ربط Termux" else "Refresh Termux Links")
                }
                    Button(
                        enabled = !busy,
                        onClick = {
                            busy = true
                            scope.launch {
                                val summary = withContext(Dispatchers.IO) {
                                    val launchNote = termuxBridge.startOllamaAndFreeLLMImmediate()
                                    val rep = termuxBridge.bootstrapOnAppStart(forceRefresh = true, autoStartServices = false)
                                    val bestStr = rep.bestModel?.let { "${it.provider}:${it.modelName}" } ?: "none"
                                    "$launchNote | Best: $bestStr"
                                }
                                termuxEntries = termuxBridge.listSavedEntries()
                                refreshCounters()
                                statusLog = summary
                                busy = false
                            }
                        }
                    ) {
                        Text(if (isArabic) "تشغيل Ollama/FreeLLMAPI واختيار أفضل نموذج" else "Start Ollama/FreeLLMAPI & Pick Best Model")
                    }
                termuxEntries.take(8).forEach { entry ->
                    Text(
                        text = "• [${entry.kind}] ${entry.name} (${entry.linkMethod}) — ${if (entry.isAvailableLocally) "متاح" else "محفوظ"}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        // 4. تعديل ملفات Kotlin بأمان
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (isArabic) "4. تعديل ملفات Kotlin بأمان" else "4. Safe Kotlin Code Editor",
                    style = MaterialTheme.typography.titleSmall
                )
                OutlinedTextField(
                    value = ktRelPath,
                    onValueChange = { ktRelPath = it },
                    label = { Text(if (isArabic) "المسار النسبي داخل app/src/main/java/com/aiuniversalhub/..." else "Relative .kt path") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = ktTarget,
                    onValueChange = { ktTarget = it },
                    label = { Text(if (isArabic) "المقطع المطلوب استبداله بدقة" else "Exact target snippet") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = ktReplacement,
                    onValueChange = { ktReplacement = it },
                    label = { Text(if (isArabic) "المقطع الجديد" else "Replacement snippet") },
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    enabled = !busy && ktRelPath.isNotBlank() && ktTarget.isNotBlank(),
                    onClick = {
                        busy = true
                        scope.launch {
                            val res = withContext(Dispatchers.IO) {
                                val rootDir = resolveProjectRoot(context)
                                val engine = KotlinCodeEvolutionEngine(rootDir, knowledgeStore, storagePool)
                                engine.replaceExactSnippet(ktRelPath, ktTarget, ktReplacement, actor = "ui-evolution")
                            }
                            refreshCounters()
                            statusLog = res.message
                            busy = false
                        }
                    }
                ) {
                    Text(if (isArabic) "تطبيق التعديل الآمن" else "Apply Safe Edit")
                }
            }
        }
    }
}

private fun resolveProjectRoot(context: Context): File {
    val candidates = listOf(
        File("/data/data/com.termux/files/home/AI-Universal-Hub"),
        File(context.filesDir, "AI-Universal-Hub"),
        context.filesDir
    )
    return candidates.firstOrNull { File(it, "app/src/main/java/com/aiuniversalhub").exists() } ?: context.filesDir
}
