package com.aiuniversalhub

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object SupabaseHelper {
    private const val SUPABASE_URL = "https://rfijihdhsceefoyhuyer.supabase.co"
    private const val SUPABASE_KEY = "sb_publishable_p6SaNiMzo-EnLDJ1l5mpvg_80y-vCRL"

    suspend fun syncChat(threadId: Int, title: String, messages: List<Pair<String, String>>): Boolean {
        return withContext(Dispatchers.IO) {
            try {
                val url = URL("$SUPABASE_URL/rest/v1/ai_hub_chats")
                val conn = url.openConnection() as HttpURLConnection
                conn.requestMethod = "POST"
                conn.setRequestProperty("apikey", SUPABASE_KEY)
                conn.setRequestProperty("Authorization", "Bearer $SUPABASE_KEY")
                conn.setRequestProperty("Content-Type", "application/json")
                conn.setRequestProperty("Prefer", "return=minimal")
                conn.doOutput = true

                val messagesJson = JSONArray()
                messages.forEach { (role, content) ->
                    messagesJson.put(JSONObject().put("role", role).put("content", content))
                }

                val jsonBody = JSONObject().apply {
                    put("thread_id", threadId)
                    put("title", title)
                    put("messages", messagesJson)
                }

                conn.outputStream.write(jsonBody.toString().toByteArray())
                val responseCode = conn.responseCode
                conn.disconnect()
                responseCode in 200..299
            } catch (e: Exception) {
                e.printStackTrace()
                false
            }
        }
    }
}
