package com.aiuniversalhub.intelligence

import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import org.json.JSONArray
import java.util.concurrent.TimeUnit

/** Read-only public GitHub repository reconnaissance. Never executes downloaded code. */
class GitHubProjectAnalyzer {
    private val http=OkHttpClient.Builder().callTimeout(25,TimeUnit.SECONDS).build()
    fun analyze(input:String):RepositoryReport {
        val uri=android.net.Uri.parse(input.trim())
        require(uri.host.equals("github.com",true)) { "أدخل رابط مستودع GitHub صحيحاً" }
        val parts=uri.pathSegments.filter { it.isNotBlank() }
        require(parts.size>=2) { "الرابط يجب أن يحتوي اسم المستخدم والمستودع" }
        val owner=parts[0]; val repo=parts[1].removeSuffix(".git")
        val api="https://api.github.com/repos/$owner/$repo"
        val metadata=get(api); val readme=runCatching { get("https://api.github.com/repos/$owner/$repo/readme") }.getOrNull()
        val readmeText=readme?.let { runCatching { String(android.util.Base64.decode(it.optString("content").replace("\n",""),android.util.Base64.DEFAULT)) }.getOrDefault("") }.orEmpty()
        val languages=runCatching { get("https://api.github.com/repos/$owner/$repo/languages") }.getOrNull()
        val tech=languages?.keys()?.asSequence()?.toList().orEmpty()
        val files=runCatching { getArray("https://api.github.com/repos/$owner/$repo/contents") }.getOrNull()
        val names=mutableListOf<String>(); if(files!=null) for(i in 0 until files.length()) names+=files.optJSONObject(i)?.optString("name").orEmpty()
        val signals=listOf("Android" to ("build.gradle" in names || "app" in names),"Kotlin" to (tech.contains("Kotlin") || readmeText.contains("kotlin",true)),"Python" to ("requirements.txt" in names || "pyproject.toml" in names),"Node.js" to ("package.json" in names),"Termux" to readmeText.contains("termux",true))
        val compatibility=buildList { if(signals.first { it.first=="Android" }.second) add("يحتوي مؤشرات مشروع Android") else add("لا يظهر هيكل Android واضح في المستوى الأعلى"); if(signals.first { it.first=="Termux" }.second) add("يشير README إلى Termux"); add("يلزم فحص ملفات البناء والاعتماديات قبل تأكيد التوافق") }.joinToString("؛ ")
        return RepositoryReport("$owner/$repo",metadata.optString("description"),metadata.optInt("stargazers_count"),metadata.optString("default_branch"),tech,names,signals,compatibility,readmeText.take(12000))
    }
    private fun get(url:String):JSONObject { val req=Request.Builder().url(url).header("Accept","application/vnd.github+json").header("User-Agent","AI-Universal-Hub").build(); http.newCall(req).execute().use { r -> val body=r.body?.string().orEmpty(); if(!r.isSuccessful) error("GitHub API HTTP ${r.code}: ${body.take(180)}"); return JSONObject(body) } }
}
data class RepositoryReport(val fullName:String,val description:String,val stars:Int,val defaultBranch:String,val languages:List<String>,val rootFiles:List<String>,val signals:List<Pair<String,Boolean>>,val compatibility:String,val readmeExcerpt:String)
