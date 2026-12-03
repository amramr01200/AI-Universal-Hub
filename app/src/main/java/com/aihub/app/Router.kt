package com.aihub.app

object Router {
    private val codeWords = listOf(
        "كود", "برمج", "دالة", "سكربت", "اكتب برنامج", "تطبيق", "خطأ",
        "function", "class", "bug", "error", "script", "kotlin", "python",
        "java", "javascript", "html", "css", "sql", "regex", "compile",
        "gradle", "apk", "bash", "termux", "git", "json", "api"
    )
    private val translateWords = listOf("ترجم", "ترجمة", "translate", "translation")
    private val summaryWords = listOf("لخص", "تلخيص", "اختصر", "summarize", "summary", "tl;dr")
    private val reasoningWords = listOf(
        "احسب", "حل المسألة", "لماذا", "اشرح السبب", "منطق", "برهن",
        "solve", "calculate", "prove", "reason", "step by step", "math"
    )
    private val visionWords = listOf(
        "vision", "gpt-4o", "gpt-4.1", "gpt-4-turbo", "gemini", "claude",
        "llava", "pixtral", "qwen-vl", "qwen2-vl", "qwen2.5-vl", "-vl",
        "llama-3.2-11b", "llama-3.2-90b", "llama-4", "minicpm-v", "moondream",
        "gemma-3", "vl-"
    )

    fun classify(text: String): String {
        val t = text.lowercase()
        if (t.contains("\u0060\u0060\u0060")) return "code"
        if (translateWords.any { t.contains(it) }) return "translate"
        if (summaryWords.any { t.contains(it) }) return "summary"
        if (codeWords.any { t.contains(it) }) return "code"
        if (reasoningWords.any { t.contains(it) }) return "reasoning"
        return "chat"
    }

    fun supportsVision(model: String): Boolean {
        val m = model.lowercase()
        return visionWords.any { m.contains(it) }
    }

    fun score(store: Store, task: String, r: ModelRef): Double {
        val s = store.stat(task, r.providerId, r.model)
        val rate = (s.ok + 1.0) / (s.total + 2.0)
        val penalty = minOf(s.avgMs / 60000.0, 0.3)
        return rate - penalty
    }

    fun rank(store: Store, task: String, refs: List<ModelRef>): List<ModelRef> =
        refs.sortedByDescending { score(store, task, it) }
}
