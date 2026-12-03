package com.aihub.app

object Router {
    fun classify(t: String): String = when {
        Regex("كود|برمج|function|class |bug|خطأ|error|```|kotlin|python|java", RegexOption.IGNORE_CASE).containsMatchIn(t) -> "code"
        Regex("ترجم|translate", RegexOption.IGNORE_CASE).containsMatchIn(t) -> "translate"
        Regex("لخص|ملخص|summar", RegexOption.IGNORE_CASE).containsMatchIn(t) -> "summary"
        Regex("حلل|فكر|استنتج|reason|prove", RegexOption.IGNORE_CASE).containsMatchIn(t) -> "reasoning"
        else -> "chat"
    }

    fun rank(models: List<ModelCfg>, stats: Map<String, Stat>, task: String): List<ModelCfg> =
        models.sortedByDescending { m ->
            val s = stats["$task|${m.id}"]
            if (s == null) 0.5 else {
                val rate = (s.ok + 1.0) / (s.ok + s.fail + 2.0)
                val avg = if (s.ok > 0) s.ms.toDouble() / s.ok else 0.0
                rate - avg / 200_000.0
            }
        }
}
