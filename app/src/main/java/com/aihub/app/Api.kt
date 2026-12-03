package com.aihub.app

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

object Api {
    private val JSON_TYPE = "application/json; charset=utf-8".toMediaType()

    private fun root(base: String): String = base.trim().trimEnd('/')

    private fun req(url: String, key: String): Request.Builder {
        val b = Request.Builder().url(url)
        if (key.isNotBlank()) b.header("Authorization", "Bearer " + key.trim())
        return b
    }

    fun parseModelIds(body: String): List<String> {
        val out = ArrayList<String>()
        val t = body.trim()
        val arr: JSONArray? = try {
            if (t.startsWith("[")) {
                JSONArray(t)
            } else {
                val o = JSONObject(t)
                o.optJSONArray("data") ?: o.optJSONArray("models")
            }
        } catch (e: Exception) {
            null
        }
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val x = arr.get(i)
                val id = when (x) {
                    is JSONObject -> x.optString("id", x.optString("name", ""))
                    is String -> x
                    else -> ""
                }
                if (id.isNotBlank()) out.add(id)
            }
        }
        return out.distinct()
    }

    fun listModels(baseUrl: String, key: String, bypass: Boolean): List<String> {
        val r = root(baseUrl)
        val request = req("$r/models", key).get().build()
        return Net.client(bypass, r).newCall(request).execute().use { resp ->
            val body = resp.body?.string() ?: ""
            if (!resp.isSuccessful) {
                throw IllegalStateException("HTTP " + resp.code + " " + body.take(200))
            }
            parseModelIds(body)
        }
    }

    fun probe(url: String): Int {
        return try {
            val c = Net.client(false, url).newBuilder()
                .connectTimeout(1, TimeUnit.SECONDS)
                .readTimeout(2, TimeUnit.SECONDS)
                .build()
            c.newCall(Request.Builder().url(url).get().build()).execute().use { it.code }
        } catch (e: Exception) {
            -1
        }
    }

    fun chat(p: Provider, model: String, msgs: List<Msg>): String {
        val r = root(p.baseUrl)
        val arr = JSONArray()
        for (m in msgs) {
            val o = JSONObject()
            o.put("role", m.role)
            if (m.images.isEmpty()) {
                o.put("content", m.content)
            } else {
                val parts = JSONArray()
                val tp = JSONObject()
                tp.put("type", "text")
                tp.put("text", m.content)
                parts.put(tp)
                for (img in m.images) {
                    val iu = JSONObject()
                    iu.put("url", img)
                    val ip = JSONObject()
                    ip.put("type", "image_url")
                    ip.put("image_url", iu)
                    parts.put(ip)
                }
                o.put("content", parts)
            }
            arr.put(o)
        }
        val payload = JSONObject()
        payload.put("model", model)
        payload.put("messages", arr)
        val request = req("$r/chat/completions", p.apiKey)
            .post(payload.toString().toRequestBody(JSON_TYPE))
            .build()
        return Net.client(p.bypassVpn, r).newCall(request).execute().use { resp ->
            val txt = resp.body?.string() ?: ""
            if (!resp.isSuccessful) {
                throw IllegalStateException("HTTP " + resp.code + ": " + txt.take(300))
            }
            val o = JSONObject(txt)
            val ch = o.optJSONArray("choices")
            if (ch == null || ch.length() == 0) throw IllegalStateException("رد فارغ")
            val msg = ch.getJSONObject(0).optJSONObject("message")
            val content = if (msg == null || msg.isNull("content")) "" else msg.getString("content")
            if (content.isBlank()) throw IllegalStateException("رد فارغ")
            content
        }
    }
}
