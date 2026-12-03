package com.aihub.app

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.InetSocketAddress
import java.net.Socket
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class Recipe(val id: String, val name: String, val install: String, val run: String,
                  val port: Int, val check: String)

data class PendingCmd(val title: String, val cmd: String, val background: Boolean = false,
                      val port: Int = 0, val timeoutMs: Long = 120_000)

class ToolsVM(app: Application) : AndroidViewModel(app) {
    private val ctx: Application = app
    private val sp = app.getSharedPreferences("tools", Context.MODE_PRIVATE)

    var recipes by mutableStateOf(loadRecipes())
        private set
    var pending by mutableStateOf<PendingCmd?>(null)
        private set
    var running by mutableStateOf(false)
        private set
    var output by mutableStateOf("")
        private set
    val log = mutableStateListOf<String>().apply { addAll(loadLog()) }

    // ---------- الوصفات ----------
    private fun presets() = listOf(
        Recipe("p-ollama", "Ollama", "pkg install -y ollama", "ollama serve", 11434, ""),
        Recipe("p-update", "تحديث حزم Termux", "pkg update -y && pkg upgrade -y", "", 0, "")
    )

    private fun loadRecipes(): List<Recipe> {
        val s = sp.getString("recipes", null) ?: return presets()
        val a = JSONArray(s)
        return (0 until a.length()).map {
            val o = a.getJSONObject(it)
            Recipe(o.getString("id"), o.getString("name"), o.getString("install"),
                o.getString("run"), o.getInt("port"), o.getString("check"))
        }
    }

    private fun saveRecipes() {
        val a = JSONArray()
        recipes.forEach {
            a.put(JSONObject().put("id", it.id).put("name", it.name).put("install", it.install)
                .put("run", it.run).put("port", it.port).put("check", it.check))
        }
        sp.edit().putString("recipes", a.toString()).apply()
    }

    fun addRecipe(name: String, install: String, run: String, port: Int) {
        recipes = recipes + Recipe(UUID.randomUUID().toString(), name.trim(),
            install.trim(), run.trim(), port, "")
        saveRecipes()
    }

    fun deleteRecipe(id: String) {
        recipes = recipes.filterNot { it.id == id }
        saveRecipes()
    }

    // ---------- السجل ----------
    private fun loadLog(): List<String> {
        val a = JSONArray(sp.getString("log", "[]"))
        return (0 until a.length()).map { a.getString(it) }
    }

    private fun addLog(title: String, status: String) {
        val t = SimpleDateFormat("MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
        log.add(0, "$t | $title | $status")
        while (log.size > 30) log.removeAt(log.size - 1)
        sp.edit().putString("log", JSONArray(log.toList()).toString()).apply()
    }

    // ---------- التنفيذ (دائمًا بعد تأكيد) ----------
    fun ask(title: String, cmd: String, background: Boolean = false, port: Int = 0,
            timeoutMs: Long = 120_000) {
        if (cmd.isBlank()) return
        pending = PendingCmd(title, cmd, background, port, timeoutMs)
    }

    fun cancel() { pending = null }

    fun installRecipe(r: Recipe) = ask("تثبيت ${r.name}", r.install, timeoutMs = 600_000)
    fun runRecipe(r: Recipe) = ask("تشغيل ${r.name}", r.run, background = true, port = r.port)

    fun checkRecipe(r: Recipe) {
        if (r.check.isNotBlank()) { ask("فحص ${r.name}", r.check); return }
        if (r.port <= 0) { output = "لا يوجد منفذ أو أمر فحص لهذه الوصفة"; return }
        viewModelScope.launch {   // فحص المنفذ لا ينفذ أي أمر، فلا يحتاج تأكيدًا
            val ok = portOpen(r.port)
            output = if (ok) "✅ ${r.name}: المنفذ ${r.port} يعمل" else "⛔ ${r.name}: المنفذ ${r.port} مغلق"
            addLog("فحص ${r.name}", if (ok) "يعمل" else "مغلق")
        }
    }

    fun listTermuxPackages() = ask("برامج Termux المثبتة", "pkg list-installed 2>/dev/null")

    fun confirm() {
        val p = pending ?: return
        pending = null
        if (running) return
        running = true
        output = "⏳ ${p.title} ..."
        viewModelScope.launch {
            val r = if (p.background) runBackground(p) else Termux.run(ctx, wrap(p.cmd), p.timeoutMs)
            output = format(r)
            addLog(p.title, when {
                r.error != null -> "فشل"
                r.exit == null || r.exit == 0 -> "نجح"
                else -> "exit=${r.exit}"
            })
            running = false
        }
    }

    private suspend fun runBackground(p: PendingCmd): CmdResult {
        val bg = "nohup bash -c ${shq(wrap(p.cmd))} > \"\$HOME/aihub-bg.log\" 2>&1 &"
        val started = Termux.run(ctx, bg, 20_000)
        if (started.error != null) return started
        if (p.port <= 0) return CmdResult("بدأ التشغيل في الخلفية", "", 0, null)
        repeat(45) {
            if (portOpen(p.port)) return CmdResult("✅ المنفذ ${p.port} يعمل", "", 0, null)
            delay(2000)
        }
        return CmdResult("", "", null,
            "لم يظهر المنفذ ${p.port} خلال 90 ثانية. راجع الملف ~/aihub-bg.log في Termux")
    }

    private suspend fun portOpen(port: Int) = withContext(Dispatchers.IO) {
        runCatching {
            Socket().use { it.connect(InetSocketAddress("127.0.0.1", port), 500); true }
        }.getOrDefault(false)
    }

    /** الأمر الذي يبدأ بـ ubuntu: يعمل داخل Ubuntu عبر proot-distro */
    private fun wrap(cmd: String): String =
        if (cmd.trimStart().startsWith("ubuntu:"))
            "proot-distro login ubuntu -- bash -c ${shq(cmd.trimStart().removePrefix("ubuntu:").trim())}"
        else cmd

    private fun shq(s: String) = "'" + s.replace("'", "'\\''") + "'"

    private fun format(r: CmdResult) = buildString {
        if (r.error != null) append("❌ ${r.error}\n")
        if (r.stdout.isNotBlank()) append(r.stdout.trim().takeLast(6000)).append('\n')
        if (r.stderr.isNotBlank()) append("stderr:\n").append(r.stderr.trim().takeLast(3000)).append('\n')
        r.exit?.let { append("exit=$it") }
    }.ifBlank { "تم (لا يوجد ناتج)" }
}
