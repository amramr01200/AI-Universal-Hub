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
            plan?.let { p -> Text("الخطة:",style=MaterialTheme.typography.titleMedium); p.steps.forEachIndexed { i,s -> Text("${i+1}. $s") }; val memText = p.relevantMemory?.toString().orEmpty(); if(memText.isNotEmpty()) Text("معرفة مرتبطة: ${memText.length}") }
            if(status.isNotBlank()) Text(status,color=MaterialTheme.colorScheme.secondary)
        } } }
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
