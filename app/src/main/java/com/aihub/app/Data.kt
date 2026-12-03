package com.aihub.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class ModelCfg(val id: String, val name: String, val baseUrl: String, val apiKey: String, val model: String)
data class LibItem(val id: String, val name: String, val path: String, val mime: String, val size: Long, val isText: Boolean)
data class Msg(val role: String, val content: String, val label: String = "")
data class Stat(val ok: Int, val fail: Int, val ms: Long)

class Store(ctx: Context) {
    private val sp = ctx.getSharedPreferences("hub", Context.MODE_PRIVATE)

    fun models(): List<ModelCfg> = parseModels(sp.getString("models", "[]") ?: "[]")
    fun saveModels(l: List<ModelCfg>) = sp.edit().putString("models", modelsJson(l)).apply()

    fun library(): List<LibItem> {
        val a = JSONArray(sp.getString("lib", "[]"))
        return (0 until a.length()).map {
            val o = a.getJSONObject(it)
            LibItem(o.getString("id"), o.getString("name"), o.getString("path"),
                o.getString("mime"), o.getLong("size"), o.getBoolean("isText"))
        }
    }
    fun saveLibrary(l: List<LibItem>) {
        val a = JSONArray()
        l.forEach {
            a.put(JSONObject().put("id", it.id).put("name", it.name).put("path", it.path)
                .put("mime", it.mime).put("size", it.size).put("isText", it.isText))
        }
        sp.edit().putString("lib", a.toString()).apply()
    }

    fun stats(): Map<String, Stat> {
        val o = JSONObject(sp.getString("stats", "{}") ?: "{}")
        return o.keys().asSequence().associateWith {
            val s = o.getJSONObject(it)
            Stat(s.getInt("ok"), s.getInt("fail"), s.getLong("ms"))
        }
    }
    fun record(task: String, modelId: String, ok: Boolean, ms: Long) {
        val o = JSONObject(sp.getString("stats", "{}") ?: "{}")
        val k = "$task|$modelId"
        val old = o.optJSONObject(k)
        val s = JSONObject()
            .put("ok", (old?.getInt("ok") ?: 0) + if (ok) 1 else 0)
            .put("fail", (old?.getInt("fail") ?: 0) + if (ok) 0 else 1)
            .put("ms", (old?.getLong("ms") ?: 0L) + if (ok) ms else 0L)
        o.put(k, s)
        sp.edit().putString("stats", o.toString()).apply()
    }
}

fun modelsJson(l: List<ModelCfg>): String {
    val a = JSONArray()
    l.forEach {
        a.put(JSONObject().put("id", it.id).put("name", it.name).put("baseUrl", it.baseUrl)
            .put("apiKey", it.apiKey).put("model", it.model))
    }
    return a.toString()
}

fun parseModels(json: String): List<ModelCfg> {
    val a = JSONArray(json)
    return (0 until a.length()).map {
        val o = a.getJSONObject(it)
        ModelCfg(o.getString("id"), o.getString("name"), o.getString("baseUrl"),
            o.getString("apiKey"), o.getString("model"))
    }
}
