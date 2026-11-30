package com.aiuniversalhub.intelligence

import android.net.Uri
import android.util.Base64
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Read-only public GitHub repository analyzer.
 * Downloaded repositories are never executed.
 */
class GitHubProjectAnalyzer {

    private val http = OkHttpClient.Builder()
        .callTimeout(25, TimeUnit.SECONDS)
        .build()

    fun analyze(input: String): RepositoryReport {
        val uri = Uri.parse(input.trim())

        require(uri.host.equals("github.com", true)) {
            "أدخل رابط مستودع GitHub صحيحاً"
        }

        val parts = uri.pathSegments.filter { it.isNotBlank() }

        require(parts.size >= 2) {
            "الرابط يجب أن يحتوي اسم المستخدم والمستودع"
        }

        val owner = parts[0]
        val repo = parts[1].removeSuffix(".git")

        val api = "https://api.github.com/repos/$owner/$repo"

        val metadata = get(api)

        val readme = runCatching {
            get("$api/readme")
        }.getOrNull()

        val readmeText = readme?.let {
            runCatching {
                val encoded = it.optString("content")
                    .replace("\n", "")
                String(
                    Base64.decode(encoded, Base64.DEFAULT),
                    Charsets.UTF_8
                )
            }.getOrDefault("")
        }.orEmpty()

        val languages = runCatching {
            get("$api/languages")
        }.getOrNull()

        val tech: List<String> =
            languages?.keys()?.asSequence()?.toList().orEmpty()

        val files = runCatching {
            getArray("$api/contents")
        }.getOrNull()

        val names = mutableListOf<String>()

        if (files != null) {
            for (i in 0 until files.length()) {
                val item = files.optJSONObject(i)
                val name = item?.optString("name").orEmpty()
                if (name.isNotBlank()) names.add(name)
            }
        }

        val signals: List<Pair<String, Boolean>> = listOf(
            "Android" to (
                "build.gradle" in names ||
                "build.gradle.kts" in names ||
                "app" in names
            ),
            "Kotlin" to (
                tech.contains("Kotlin") ||
                readmeText.contains("kotlin", true)
            ),
            "Python" to (
                "requirements.txt" in names ||
                "pyproject.toml" in names
            ),
            "Node.js" to ("package.json" in names),
            "Termux" to readmeText.contains("termux", true)
        )

        val compatibility = buildList {
            if (signals.first { it.first == "Android" }.second) {
                add("يحتوي مؤشرات مشروع Android")
            } else {
                add("لا يظهر هيكل Android واضح في المستوى الأعلى")
            }

            if (signals.first { it.first == "Termux" }.second) {
                add("يشير README إلى Termux")
            }

            add("يلزم فحص ملفات البناء والاعتماديات قبل تأكيد التوافق")
        }.joinToString("؛ ")

        return RepositoryReport(
            fullName = "$owner/$repo",
            description = metadata.optString("description"),
            stars = metadata.optInt("stargazers_count"),
            defaultBranch = metadata.optString("default_branch"),
            languages = tech,
            rootFiles = names,
            signals = signals,
            compatibility = compatibility,
            readmeExcerpt = readmeText.take(12000)
        )
    }

    private fun get(url: String): JSONObject {
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "AI-Universal-Hub")
            .build()

        http.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()

            if (!response.isSuccessful) {
                error("GitHub API HTTP ${response.code}: ${body.take(180)}")
            }

            return JSONObject(body)
        }
    }

    private fun getArray(url: String): JSONArray {
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "AI-Universal-Hub")
            .build()

        http.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()

            if (!response.isSuccessful) {
                error("GitHub API HTTP ${response.code}: ${body.take(180)}")
            }

            return JSONArray(body)
        }
    }
}

data class RepositoryReport(
    val fullName: String,
    val description: String,
    val stars: Int,
    val defaultBranch: String,
    val languages: List<String>,
    val rootFiles: List<String>,
    val signals: List<Pair<String, Boolean>>,
    val compatibility: String,
    val readmeExcerpt: String
)
