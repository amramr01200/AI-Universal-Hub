package com.aihub.app

import android.app.Application
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class HubVM(app: Application) : AndroidViewModel(app) {
    private val store = Store(app)
    private val ctx = app

    var models by mutableStateOf(store.models())
        private set
    var selectedId by mutableStateOf<String?>(models.firstOrNull()?.id)
    var auto by mutableStateOf(false)
    var busy by mutableStateOf(false)
    var library by mutableStateOf(store.library())
        private set
    var attached by mutableStateOf<LibItem?>(null)
    var info by mutableStateOf("")
    val messages = mutableStateListOf<Msg>()
    val apps = mutableStateListOf<String>()

    // ---------- النماذج ----------
    fun addModel(name: String, url: String, key: String, model: String) {
        val m = ModelCfg(UUID.randomUUID().toString(), name.trim(), url.trim(), key.trim(), model.trim())
        models = models + m
        store.saveModels(models)
        selectedId = m.id
        auto = false
    }

    fun deleteModel(id: String) {
        models = models.filterNot { it.id == id }
        store.saveModels(models)
        if (selectedId == id) selectedId = models.firstOrNull()?.id
    }

    fun currentLabel(): String =
        if (auto) "🧠 تلقائي" else models.find { it.id == selectedId }?.name ?: "لا يوجد نموذج"

    // ---------- المحادثة ----------
    fun send(text: String) {
        if (text.isBlank() || busy) return
        val att = attached
        val prompt = if (att != null && att.isText)
            "الملف ${att.name}:\n${File(att.path).readText().take(8000)}\n\n$text" else text
        messages.add(Msg("user", text))
        val history = messages.dropLast(1).takeLast(10).map { Msg(it.role, it.content) } + Msg("user", prompt)
        busy = true
        viewModelScope.launch {
            val task = Router.classify(text)
            val cands = if (auto) Router.rank(models, store.stats(), task).take(3)
            else listOfNotNull(models.find { it.id == selectedId })
            if (cands.isEmpty()) {
                messages.add(Msg("assistant", "⚠️ أضف نموذجًا أولًا من قائمة النماذج"))
                busy = false
                return@launch
            }
            var done = false
            var lastErr = ""
            for (m in cands) {
                val t0 = System.currentTimeMillis()
                val r = withContext(Dispatchers.IO) { runCatching { Api.chat(m, history) } }
                store.record(task, m.id, r.isSuccess, System.currentTimeMillis() - t0)
                if (r.isSuccess) {
                    messages.add(Msg("assistant", r.getOrThrow(), m.name))
                    done = true
                    break
                } else lastErr = "${m.name}: ${r.exceptionOrNull()?.message}"
            }
            if (!done) messages.add(Msg("assistant", "⚠️ فشلت كل المحاولات\n$lastErr"))
            busy = false
        }
    }

    fun clearChat() = messages.clear()

    // ---------- المكتبة ----------
    private val textExt = setOf("txt", "md", "json", "xml", "kt", "java", "py", "js", "ts", "html", "css",
        "csv", "yml", "yaml", "sh", "sql", "gradle", "kts", "c", "cpp", "h", "rs", "go", "log", "ini", "toml")

    private fun displayName(uri: Uri): String =
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
            ?: "file_${System.currentTimeMillis()}"

    fun importFiles(uris: List<Uri>) {
        viewModelScope.launch(Dispatchers.IO) {
            val added = mutableListOf<LibItem>()
            uris.forEach { uri ->
                runCatching {
                    val name = displayName(uri)
                    val id = UUID.randomUUID().toString()
                    val dir = File(ctx.filesDir, "library").apply { mkdirs() }
                    val dest = File(dir, "${id}_$name")
                    ctx.contentResolver.openInputStream(uri)?.use { i -> dest.outputStream().use { i.copyTo(it) } }
                    val mime = ctx.contentResolver.getType(uri) ?: "application/octet-stream"
                    val isText = mime.startsWith("text") || mime.contains("json") ||
                            name.substringAfterLast('.', "").lowercase() in textExt
                    added.add(LibItem(id, name, dest.path, mime, dest.length(), isText))
                }
            }
            withContext(Dispatchers.Main) {
                library = library + added
                store.saveLibrary(library)
                info = "تم استيراد ${added.size} من ${uris.size} ملف"
            }
        }
    }

    fun addNote(title: String, text: String) {
        val id = UUID.randomUUID().toString()
        val name = title.ifBlank { "ملاحظة" } + ".txt"
        val dir = File(ctx.filesDir, "library").apply { mkdirs() }
        val f = File(dir, "${id}_$name")
        f.writeText(text)
        library = library + LibItem(id, name, f.path, "text/plain", f.length(), true)
        store.saveLibrary(library)
    }

    fun deleteItem(it: LibItem) {
        File(it.path).delete()
        library = library.filterNot { x -> x.id == it.id }
        store.saveLibrary(library)
        if (attached?.id == it.id) attached = null
    }

    fun readText(it: LibItem): String =
        runCatching { File(it.path).readText().take(20000) }.getOrDefault("تعذرت القراءة")

    // ---------- تصدير/استيراد المفاتيح ----------
    fun encryptedKeys(pass: CharArray): ByteArray = Crypto.encrypt(modelsJson(models), pass)

    fun writeTo(uri: Uri, data: ByteArray) {
        ctx.contentResolver.openOutputStream(uri)?.use { it.write(data) }
        info = "تم التصدير"
    }

    fun importKeys(uri: Uri, pass: CharArray) {
        info = runCatching {
            val data = ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
            val list = parseModels(Crypto.decrypt(data, pass))
            val known = models.map { it.id }.toSet()
            val fresh = list.filter { it.id !in known }
            models = models + fresh
            store.saveModels(models)
            if (selectedId == null) selectedId = models.firstOrNull()?.id
            "تم استيراد ${fresh.size} نموذج"
        }.getOrElse { "فشل الاستيراد: كلمة المرور خاطئة أو الملف تالف" }
    }

    // ---------- البرامج ----------
    fun loadApps() {
        viewModelScope.launch(Dispatchers.IO) {
            val pm = ctx.packageManager
            val list = pm.getInstalledPackages(0)
                .filter { pm.getLaunchIntentForPackage(it.packageName) != null }
                .map { "${it.applicationInfo.loadLabel(pm)} | ${it.packageName} | ${it.versionName ?: "?"}" }
                .sorted()
            withContext(Dispatchers.Main) { apps.clear(); apps.addAll(list) }
        }
    }
}
