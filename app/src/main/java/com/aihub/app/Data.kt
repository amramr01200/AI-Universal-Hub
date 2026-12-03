package com.aihub.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class Provider(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val baseUrl: String,
    val apiKey: String = "",
    val models: List<String> = emptyList(),
    val bypassVpn: Boolean = false
)

data class ModelRef(
    val providerId: String,
    val providerName: String,
    val model: String,
    val label: String
)

data class ToolItem(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val command: String,
    val note: String = "",
    val port: Int = 0,
    val background: Boolean = false
)

data class LibItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val content: String
)

data class Msg(
    val role: String,
    val content: String,
    val label: String = "",
    val images: List<String> = emptyList()
)

data class AppInfo(val label: String, val pkg: String)

data class Stat(val ok: Int = 0, val fail: Int = 0, val totalMs: Long = 0L) {
    val total: Int get() = ok + fail
    val rate: Double get() = if (total == 0) 0.5 else ok.toDouble() / total
    val avgMs: Long get() = if (ok == 0) 0L else totalMs / ok
}

class Report(var added: Int = 0, var updated: Int = 0, var same: Int = 0) {
    fun text(what: String): String =
        what + ": جديد " + added + " ، محدّث " + updated + " ، بدون تغيير " + same
}

class Bundle(
    val providers: List<Provider>,
    val tools: List<ToolItem>,
    val lib: List<LibItem>
)

fun norm(s: String): String = s.trim().lowercase().replace(Regex("\\s+"), " ")

fun normUrl(s: String): String = s.trim().trimEnd('/').lowercase()

fun <T> mapArr(a: JSONArray?, f: (JSONObject) -> T): List<T> {
    val out = ArrayList<T>()
    if (a == null) return out
    for (i in 0 until a.length()) {
        val o = a.optJSONObject(i)
        if (o != null) out.add(f(o))
    }
    return out
}

fun <T> parseList(s: String, f: (JSONObject) -> T): List<T> {
    val arr: JSONArray? = try {
        JSONArray(s)
    } catch (e: Exception) {
        null
    }
    return mapArr(arr, f)
}

fun Provider.toJson(withKey: Boolean): JSONObject {
    val o = JSONObject()
    o.put("id", id)
    o.put("name", name)
    o.put("baseUrl", baseUrl)
    o.put("apiKey", if (withKey) apiKey else "")
    o.put("models", JSONArray(models))
    o.put("bypassVpn", bypassVpn)
    return o
}

fun providerFrom(o: JSONObject): Provider {
    val ms = ArrayList<String>()
    val a = o.optJSONArray("models")
    if (a != null) {
        for (i in 0 until a.length()) {
            val s = a.optString(i, "")
            if (s.isNotBlank()) ms.add(s)
        }
    }
    val single = o.optString("model", "")
    if (single.isNotBlank() && !ms.contains(single)) ms.add(single)
    return Provider(
        id = o.optString("id", "").ifBlank { UUID.randomUUID().toString() },
        name = o.optString("name", "").ifBlank { "مزود" },
        baseUrl = o.optString("baseUrl", o.optString("url", "")),
        apiKey = o.optString("apiKey", o.optString("key", "")),
        models = ms,
        bypassVpn = o.optBoolean("bypassVpn", false)
    )
}

fun ToolItem.toJson(): JSONObject {
    val o = JSONObject()
    o.put("id", id)
    o.put("name", name)
    o.put("command", command)
    o.put("note", note)
    o.put("port", port)
    o.put("background", background)
    return o
}

fun toolFrom(o: JSONObject): ToolItem = ToolItem(
    id = o.optString("id", "").ifBlank { UUID.randomUUID().toString() },
    name = o.optString("name", "").ifBlank { "أداة" },
    command = o.optString("command", o.optString("cmd", "")),
    note = o.optString("note", ""),
    port = o.optInt("port", 0),
    background = o.optBoolean("background", false)
)

fun LibItem.toJson(): JSONObject {
    val o = JSONObject()
    o.put("id", id)
    o.put("title", title)
    o.put("content", content)
    return o
}

fun libFrom(o: JSONObject): LibItem = LibItem(
    id = o.optString("id", "").ifBlank { UUID.randomUUID().toString() },
    title = o.optString("title", "").ifBlank { "عنصر" },
    content = o.optString("content", "")
)

fun parseBundle(text: String): Bundle? {
    val t = text.trim()
    if (!t.startsWith("{")) return null
    return try {
        val o = JSONObject(t)
        if (!o.has("providers") && !o.has("tools") && !o.has("library")) {
            null
        } else {
            Bundle(
                mapArr(o.optJSONArray("providers")) { providerFrom(it) },
                mapArr(o.optJSONArray("tools")) { toolFrom(it) },
                mapArr(o.optJSONArray("library")) { libFrom(it) }
            )
        }
    } catch (e: Exception) {
        null
    }
}

object Merge {
    fun providers(old: List<Provider>, inc: List<Provider>): Pair<List<Provider>, Report> {
        val list = old.toMutableList()
        val rep = Report()
        for (p in inc) {
            if (p.baseUrl.isBlank()) continue
            val i = list.indexOfFirst {
                normUrl(it.baseUrl) == normUrl(p.baseUrl) && norm(it.name) == norm(p.name)
            }
            if (i < 0) {
                list.add(p)
                rep.added++
            } else {
                val o = list[i]
                val key = if (p.apiKey.isBlank()) o.apiKey else p.apiKey
                val n = o.copy(
                    apiKey = key,
                    models = (o.models + p.models).distinct(),
                    bypassVpn = o.bypassVpn || p.bypassVpn
                )
                if (n == o) {
                    rep.same++
                } else {
                    list[i] = n
                    rep.updated++
                }
            }
        }
        return Pair(list, rep)
    }

    fun tools(old: List<ToolItem>, inc: List<ToolItem>): Pair<List<ToolItem>, Report> {
        val list = old.toMutableList()
        val rep = Report()
        for (t in inc) {
            if (t.command.isBlank()) continue
            val i = list.indexOfFirst {
                norm(it.command) == norm(t.command) || norm(it.name) == norm(t.name)
            }
            if (i < 0) {
                list.add(t)
                rep.added++
            } else {
                val o = list[i]
                val n = o.copy(
                    name = t.name,
                    command = t.command,
                    note = if (t.note.isBlank()) o.note else t.note,
                    port = t.port,
                    background = t.background
                )
                if (n == o) {
                    rep.same++
                } else {
                    list[i] = n
                    rep.updated++
                }
            }
        }
        return Pair(list, rep)
    }

    fun lib(old: List<LibItem>, inc: List<LibItem>): Pair<List<LibItem>, Report> {
        val list = old.toMutableList()
        val rep = Report()
        for (x in inc) {
            val i = list.indexOfFirst { norm(it.title) == norm(x.title) }
            if (i < 0) {
                list.add(x)
                rep.added++
            } else {
                val o = list[i]
                if (o.content == x.content) {
                    rep.same++
                } else {
                    list[i] = o.copy(content = x.content)
                    rep.updated++
                }
            }
        }
        return Pair(list, rep)
    }
}

fun buildModelRefs(providers: List<Provider>): List<ModelRef> {
    val seen = HashMap<String, Int>()
    val out = ArrayList<ModelRef>()
    for (p in providers) {
        for (m in p.models.distinct()) {
            val key = m.lowercase()
            val n = seen[key] ?: 0
            seen[key] = n + 1
            val label = if (n == 0) m else m + " إضافة" + n
            out.add(ModelRef(p.id, p.name, m, label))
        }
    }
    return out
}

object Exporter {
    private val F = "\u0060\u0060\u0060"

    fun json(p: List<Provider>, t: List<ToolItem>, l: List<LibItem>, withKeys: Boolean): String {
        val o = JSONObject()
        o.put("app", "AIUniversalHub")
        o.put("version", 2)
        o.put("providers", JSONArray(p.map { it.toJson(withKeys) }))
        o.put("tools", JSONArray(t.map { it.toJson() }))
        o.put("library", JSONArray(l.map { it.toJson() }))
        return o.toString(2)
    }

    fun markdown(p: List<Provider>, t: List<ToolItem>, l: List<LibItem>, withKeys: Boolean): String {
        val sb = StringBuilder()
        sb.append("# AI Universal Hub\n\n## المزودون\n\n")
        for (x in p) {
            sb.append("### ").append(x.name).append("\n")
            sb.append("- الرابط: ").append(x.baseUrl).append("\n")
            if (withKeys) sb.append("- المفتاح: ").append(x.apiKey).append("\n")
            sb.append("- النماذج: ").append(x.models.joinToString(", ")).append("\n\n")
        }
        sb.append("## الأدوات والأوامر\n\n")
        for (x in t) {
            sb.append("### ").append(x.name).append("\n")
            if (x.note.isNotBlank()) sb.append(x.note).append("\n")
            if (x.port > 0) sb.append("المنفذ: ").append(x.port).append("\n")
            sb.append(F).append("\n").append(x.command).append("\n").append(F).append("\n\n")
        }
        sb.append("## الملفات والملاحظات\n\n")
        for (x in l) {
            sb.append("### ").append(x.title).append("\n")
            sb.append(F).append("\n").append(x.content).append("\n").append(F).append("\n\n")
        }
        return sb.toString()
    }

    fun text(p: List<Provider>, t: List<ToolItem>, l: List<LibItem>, withKeys: Boolean): String {
        val sb = StringBuilder()
        sb.append("المزودون\n=======\n")
        for (x in p) {
            sb.append("\n").append(x.name).append("\n")
            sb.append("الرابط: ").append(x.baseUrl).append("\n")
            if (withKeys) sb.append("المفتاح: ").append(x.apiKey).append("\n")
            sb.append("النماذج: ").append(x.models.joinToString(", ")).append("\n")
        }
        sb.append("\nالأدوات والأوامر\n===============\n")
        for (x in t) {
            sb.append("\n").append(x.name).append("\n")
            if (x.note.isNotBlank()) sb.append(x.note).append("\n")
            if (x.port > 0) sb.append("المنفذ: ").append(x.port).append("\n")
            sb.append(x.command).append("\n")
        }
        sb.append("\nالملفات والملاحظات\n=================\n")
        for (x in l) {
            sb.append("\n").append(x.title).append("\n").append(x.content).append("\n")
        }
        return sb.toString()
    }
}

fun defaultTools(): List<ToolItem> = listOf(
    ToolItem(
        name = "تشغيل Ollama",
        command = "ollama serve",
        note = "يشغل خادم Ollama في الخلفية على المنفذ 11434",
        port = 11434,
        background = true
    ),
    ToolItem(
        name = "تحديث حزم Termux",
        command = "pkg update -y && pkg upgrade -y",
        note = "تحديث كل الحزم"
    )
)

class Store(ctx: Context) {
    private val sp = ctx.getSharedPreferences("aihub_v2", Context.MODE_PRIVATE)

    fun providers(): List<Provider> =
        parseList(sp.getString("providers", "[]") ?: "[]") { providerFrom(it) }

    fun saveProviders(l: List<Provider>) {
        sp.edit().putString("providers", JSONArray(l.map { it.toJson(true) }).toString()).apply()
    }

    fun tools(): List<ToolItem> {
        if (!sp.getBoolean("tools_seeded", false)) {
            saveTools(defaultTools())
            sp.edit().putBoolean("tools_seeded", true).apply()
        }
        return parseList(sp.getString("tools", "[]") ?: "[]") { toolFrom(it) }
    }

    fun saveTools(l: List<ToolItem>) {
        sp.edit().putString("tools", JSONArray(l.map { it.toJson() }).toString()).apply()
    }

    fun lib(): List<LibItem> =
        parseList(sp.getString("lib", "[]") ?: "[]") { libFrom(it) }

    fun saveLib(l: List<LibItem>) {
        sp.edit().putString("lib", JSONArray(l.map { it.toJson() }).toString()).apply()
    }

    var selected: String
        get() = sp.getString("selected", "auto") ?: "auto"
        set(v) {
            sp.edit().putString("selected", v).apply()
        }

    var gold: Boolean
        get() = sp.getBoolean("gold", true)
        set(v) {
            sp.edit().putBoolean("gold", v).apply()
        }

    var routerOn: Boolean
        get() = sp.getBoolean("router_on", true)
        set(v) {
            sp.edit().putBoolean("router_on", v).apply()
        }

    private fun statsObj(): JSONObject = try {
        JSONObject(sp.getString("stats", "{}") ?: "{}")
    } catch (e: Exception) {
        JSONObject()
    }

    fun stat(task: String, pid: String, model: String): Stat {
        val a = statsObj().optJSONArray(task + "|" + pid + "|" + model) ?: return Stat()
        return Stat(a.optInt(0), a.optInt(1), a.optLong(2))
    }

    fun record(task: String, pid: String, model: String, ok: Boolean, ms: Long) {
        val o = statsObj()
        val s = stat(task, pid, model)
        val n = if (ok) Stat(s.ok + 1, s.fail, s.totalMs + ms) else Stat(s.ok, s.fail + 1, s.totalMs)
        val arr = JSONArray()
        arr.put(n.ok)
        arr.put(n.fail)
        arr.put(n.totalMs)
        o.put(task + "|" + pid + "|" + model, arr)
        sp.edit().putString("stats", o.toString()).apply()
    }
}
