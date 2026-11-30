package com.aiuniversalhub.brain

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.aiuniversalhub.intelligence.GitHubProjectAnalyzer
import com.aiuniversalhub.data.SecureStore
import com.aiuniversalhub.cloud.SupabaseAuthClient
import com.aiuniversalhub.cloud.SupabaseSession
import com.aiuniversalhub.cloud.SupabaseRestClient
import com.aiuniversalhub.cloud.CloudKnowledgeSync

@Composable
fun BrainControlScreen(isArabic:Boolean) {
    val context= LocalContext.current
    val memory= remember { HubKnowledgeStore(context) }
    val brain= remember { MasterBrain(memory) }
    val secureStore = remember { SecureStore(context) }
    var task by remember { mutableStateOf("") }
    var repo by remember { mutableStateOf("") }
    var plan by remember { mutableStateOf<BrainPlan?>(null) }
    var report by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var fusionPrompt by remember { mutableStateOf("") }
    var fusionResult by remember { mutableStateOf("") }
    var fusionBusy by remember { mutableStateOf(false) }
    val scope= rememberCoroutineScope()
    val counts= remember { mutableStateOf(memory.counts()) }
    LazyColumn(Modifier.fillMaxSize().padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        item { Text(if(isArabic) "العقل المركزي | MASTER BRAIN" else "MASTER BRAIN",style=MaterialTheme.typography.headlineSmall) }
        item { Text(if(isArabic) "مركز التخطيط والذاكرة وتنسيق الأدوات. التنفيذ الخارجي يظل مرتبطاً بالصلاحيات والموافقات المطلوبة." else "Planning, memory and tool orchestration. External actions remain permission- and approval-bound.") }
        item { Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
            Text(if(isArabic) "حالة الذاكرة المحلية" else "Local memory",style=MaterialTheme.typography.titleMedium)
            Text(counts.value.entries.joinToString("  •  ") { "${it.key}: ${it.value}" })
            OutlinedTextField(value=task,onValueChange={task=it},modifier=Modifier.fillMaxWidth(),label={Text(if(isArabic) "اكتب المهمة التي تريد من العقل تنفيذها" else "Describe a task")},minLines=2)
            Button(onClick={runCatching { plan=brain.plan(task); brain.record(plan!!,"planned","Plan generated"); status="تم إنشاء خطة؛ لم يتم تشغيل إجراءات خارجية." }.onFailure { status=it.message.orEmpty() }},enabled=task.isNotBlank()) { Text(if(isArabic) "حلّل المهمة وأنشئ خطة" else "Plan task") }
            plan?.let { p -> Text("الخطة:",style=MaterialTheme.typography.titleMedium); p.steps.forEachIndexed { i,s -> Text("${i+1}. $s") }; if(p.relevantMemory.isNotEmpty()) Text("معرفة مرتبطة: ${p.relevantMemory.size}") }
            if(status.isNotBlank()) Text(status,color=MaterialTheme.colorScheme.secondary)
        } } }
        item { SupabaseCloudMemoryPanel(isArabic = isArabic, memory = memory, secureStore = secureStore) }
        item { Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Text(if(isArabic) "Brain Fusion — تشغيل عدة نماذج حقيقية" else "Brain Fusion — live multi-model run",style=MaterialTheme.typography.titleMedium)
            Text(if(isArabic) "يستخدم المزودين المحفوظين وموديل كل مزود المحدد. لا يتم احتساب الحصة أو السعة إلا إذا أبلغ المزود عنها." else "Uses saved providers and their selected models. Quota/context capacity is never invented.")
            OutlinedTextField(value=fusionPrompt,onValueChange={fusionPrompt=it},modifier=Modifier.fillMaxWidth(),label={Text(if(isArabic) "المهمة المراد مقارنتها" else "Prompt to compare")},minLines=2)
            Button(enabled=fusionPrompt.isNotBlank()&&!fusionBusy,onClick={fusionBusy=true; scope.launch { val result=withContext(Dispatchers.IO) { runCatching { BrainFusion(OpenAiCompatibleFusionEngine(secureStore).configuredEngines()).run(fusionPrompt) } }; fusionResult=result.fold({ it.comparison },{ "تعذر تشغيل Brain Fusion: ${it.message}" }); fusionBusy=false } }) { Text(if(fusionBusy) "جارٍ تشغيل النماذج…" else "شغّل النماذج وقارن النتائج") }
            if(fusionResult.isNotBlank()) SelectionContainer { Text(fusionResult) }
        } } }
        item { Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Text(if(isArabic) "مستكشف مستودعات GitHub" else "GitHub repository analyzer",style=MaterialTheme.typography.titleMedium)
            OutlinedTextField(value=repo,onValueChange={repo=it},modifier=Modifier.fillMaxWidth(),label={Text("https://github.com/owner/repository")})
            Button(enabled=repo.isNotBlank()&&!busy,onClick={busy=true; report=""; scope.launch { val result=withContext(Dispatchers.IO) { runCatching { GitHubProjectAnalyzer().analyze(repo) } }; report=result.fold({ r -> "${r.fullName}\n${r.description}\nStars: ${r.stars}\nBranch: ${r.defaultBranch}\nLanguages: ${r.languages.joinToString()}\nFiles: ${r.rootFiles.joinToString()}\nCompatibility: ${r.compatibility}\n\nREADME:\n${r.readmeExcerpt}" },{ "فشل التحليل: ${it.message}" }); busy=false } }) { Text(if(busy) "جارٍ التحليل…" else "حلّل المستودع") }
            if(report.isNotBlank()) Text(report)
        } } }
        item { Text(if(isArabic) "وحدات المنظومة" else "System capabilities",style=MaterialTheme.typography.titleLarge) }
        items(CapabilityCatalog.all) { c -> Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(3.dp)) { Text(c.titleAr,style=MaterialTheme.typography.titleMedium); Text(c.statusAr); Text(c.requirementAr,style=MaterialTheme.typography.bodySmall) } } }
        item { OutlinedButton(onClick={ memory.put("note","ملاحظة يدوية","تم حفظ هذه الملاحظة من شاشة العقل المركزي."); counts.value=memory.counts() }) { Text(if(isArabic) "اختبار حفظ الذاكرة" else "Test memory") } }
    }
}


@Composable
private fun SupabaseCloudMemoryPanel(
    isArabic: Boolean,
    memory: HubKnowledgeStore,
    secureStore: SecureStore
) {
    val scope = rememberCoroutineScope()
    var projectUrl by remember { mutableStateOf(secureStore.getSupabaseProjectUrl().ifBlank { "https://rfijihdhsceefoyhuyer.supabase.co" }) }
    var publishableKey by remember { mutableStateOf(secureStore.getSupabasePublishableKey()) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var session by remember { mutableStateOf(secureStore.getSupabaseSession()) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(if (isArabic) "ذاكرة سحابية آمنة — Supabase" else "Secure cloud memory — Supabase", style = MaterialTheme.typography.titleMedium)
            Text(
                if (isArabic) "المزامنة اختيارية وبالضغط اليدوي، وتشمل الملاحظات المحفوظة فقط. لا ترفع سجل المحادثات أو مفاتيح مزودي الذكاء الاصطناعي." else "Sync is optional and manual. It includes saved knowledge notes only; chat transcripts and AI provider keys are excluded.",
                style = MaterialTheme.typography.bodySmall
            )
            OutlinedTextField(projectUrl, { projectUrl = it }, modifier = Modifier.fillMaxWidth(), label = { Text(if (isArabic) "رابط مشروع Supabase" else "Supabase project URL") }, singleLine = true, enabled = session == null)
            OutlinedTextField(
                publishableKey, { publishableKey = it }, modifier = Modifier.fillMaxWidth(),
                label = { Text("Publishable key") }, singleLine = true, enabled = session == null,
                visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation()
            )
            if (session == null) {
                OutlinedTextField(email, { email = it }, modifier = Modifier.fillMaxWidth(), label = { Text(if (isArabic) "البريد الإلكتروني" else "Email") }, singleLine = true)
                OutlinedTextField(
                    password, { password = it }, modifier = Modifier.fillMaxWidth(),
                    label = { Text(if (isArabic) "كلمة مرور حساب Supabase" else "Supabase account password") }, singleLine = true,
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation()
                )
                Button(
                    enabled = !busy && email.isNotBlank() && password.isNotBlank() && publishableKey.isNotBlank(),
                    onClick = {
                        busy = true
                        status = ""
                        scope.launch {
                            try {
                                secureStore.saveSupabaseConfig(projectUrl, publishableKey)
                                val auth = SupabaseAuthClient(projectUrl, publishableKey)
                                val signedIn = auth.signIn(email, password)
                                secureStore.saveSupabaseSession(signedIn.accessToken, signedIn.refreshToken, signedIn.expiresAtMillis)
                                session = secureStore.getSupabaseSession()
                                password = ""
                                status = if (isArabic) "تم تسجيل الدخول. يمكنك الآن مزامنة الملاحظات المحفوظة يدويًا." else "Signed in. You can now manually sync saved notes."
                            } catch (error: Exception) {
                                status = error.message ?: if (isArabic) "تعذر تسجيل الدخول." else "Sign-in failed."
                            } finally {
                                busy = false
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (busy) (if (isArabic) "جارٍ تسجيل الدخول…" else "Signing in…") else (if (isArabic) "تسجيل الدخول إلى Supabase" else "Sign in to Supabase")) }
                Text(if (isArabic) "كلمة المرور لا تُحفظ في التطبيق؛ تُستخدم لطلب جلسة من Supabase Auth فقط." else "Your password is not stored; it is used only to request a session from Supabase Auth.", style = MaterialTheme.typography.bodySmall)
            } else {
                Text(if (isArabic) "جلسة Supabase محفوظة بشكل مشفّر على الجهاز." else "Supabase session is stored encrypted on this device.")
                Button(
                    enabled = !busy,
                    onClick = {
                        busy = true
                        status = ""
                        scope.launch {
                            try {
                                val auth = SupabaseAuthClient(projectUrl, publishableKey)
                                var valid = secureStore.getSupabaseSession() ?: error("Sign in again to continue.")
                                if (valid.expiresAtMillis <= System.currentTimeMillis() + 60_000L) {
                                    val refreshed = auth.refresh(valid.refreshToken)
                                    secureStore.saveSupabaseSession(refreshed.accessToken, refreshed.refreshToken, refreshed.expiresAtMillis)
                                    valid = secureStore.getSupabaseSession() ?: error("Could not save refreshed session.")
                                }
                                val client = SupabaseRestClient(SupabaseSession(projectUrl, publishableKey, valid.accessToken))
                                val syncReport = CloudKnowledgeSync(memory, client).sync(100)
                                status = if (isArabic) {
                                    "اكتمل الفحص: رفع ${syncReport.uploaded}، تنزيل ${syncReport.downloaded}، تعارضات ${syncReport.conflicts}."
                                } else {
                                    "Sync checked: uploaded ${syncReport.uploaded}, downloaded ${syncReport.downloaded}, conflicts ${syncReport.conflicts}."
                                }
                            } catch (error: Exception) {
                                status = error.message ?: if (isArabic) "فشلت المزامنة." else "Sync failed."
                            } finally {
                                busy = false
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (busy) (if (isArabic) "جارٍ فحص المزامنة…" else "Syncing…") else (if (isArabic) "مزامنة الذاكرة المحفوظة" else "Sync saved knowledge")) }
                OutlinedButton(
                    enabled = !busy,
                    onClick = {
                        busy = true
                        scope.launch {
                            try {
                                val current = secureStore.getSupabaseSession()
                                if (current != null) {
                                    runCatching { SupabaseAuthClient(projectUrl, publishableKey).signOut(current.accessToken) }
                                }
                                secureStore.clearSupabaseSession()
                                session = null
                                status = if (isArabic) "تم تسجيل الخروج من هذا الجهاز." else "Signed out on this device."
                            } finally {
                                busy = false
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (isArabic) "تسجيل الخروج" else "Sign out") }
            }
            if (status.isNotBlank()) Text(status, color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.bodySmall)
        }
    }
}
