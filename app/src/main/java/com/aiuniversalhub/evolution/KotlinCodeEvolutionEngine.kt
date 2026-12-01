package com.aiuniversalhub.evolution

import com.aiuniversalhub.brain.HubKnowledgeStore
import java.io.File

data class CodeEditResult(
    val success: Boolean,
    val relativePath: String,
    val message: String,
    val backupPath: String? = null
)

class KotlinCodeEvolutionEngine(
    private val projectRoot: File,
    private val knowledgeStore: HubKnowledgeStore,
    private val storagePool: StoragePoolManager? = null
) {
    private val allowedBaseDir: File = File(projectRoot, "app/src/main/java/com/aiuniversalhub").canonicalFile

    private fun resolveSafeKotlinFile(relativePath: String): File {
        val cleaned = relativePath.trim().removePrefix("/")
        require(cleaned.endsWith(".kt")) { "Only .kt files can be modified by KotlinCodeEvolutionEngine" }
        val target = File(projectRoot, cleaned).canonicalFile
        val basePath = allowedBaseDir.path
        val targetPath = target.path
        require(targetPath.startsWith(basePath + File.separator)) {
            "Path outside allowed Kotlin package directory: $cleaned"
        }
        return target
    }

    fun hasBalancedDelimiters(kotlinSource: String): Boolean {
        var curly = 0
        var paren = 0
        var bracket = 0
        var inString = false
        var escaped = false
        for (ch in kotlinSource) {
            if (escaped) {
                escaped = false
                continue
            }
            if (ch == '\\' && inString) {
                escaped = true
                continue
            }
            if (ch == '"') {
                inString = !inString
                continue
            }
            if (inString) continue
            when (ch) {
                '{' -> curly++
                '}' -> curly--
                '(' -> paren++
                ')' -> paren--
                '[' -> bracket++
                ']' -> bracket--
            }
            if (curly < 0 || paren < 0 || bracket < 0) return false
        }
        return curly == 0 && paren == 0 && bracket == 0
    }

    fun replaceExactSnippet(
        relativePath: String,
        targetSnippet: String,
        replacementSnippet: String,
        actor: String = "evolution-engine"
    ): CodeEditResult {
        return try {
            require(targetSnippet.isNotEmpty()) { "Target snippet cannot be empty" }
            val file = resolveSafeKotlinFile(relativePath)
            require(file.exists() && file.isFile) { "Kotlin file does not exist: $relativePath" }
            val original = file.readText(Charsets.UTF_8)
            val occurrences = original.split(targetSnippet).size - 1
            require(occurrences == 1) { "Expected exact single match for snippet, found: $occurrences" }

            val updated = original.replaceFirst(targetSnippet, replacementSnippet)
            require(hasBalancedDelimiters(updated)) { "Unbalanced braces/parentheses/brackets after edit" }

            val backupFile = File(file.parentFile, "${file.name}.evo.bak")
            backupFile.writeText(original, Charsets.UTF_8)
            file.writeText(updated, Charsets.UTF_8)

            knowledgeStore.audit(
                actor = actor,
                action = "replace_snippet",
                target = relativePath,
                outcome = "success",
                detail = "Updated snippet safely with backup at ${backupFile.name}"
            )
            storagePool?.storeKnowledgeResilient(
                category = "code-evolution",
                title = "Edited $relativePath",
                body = "Safe snippet update applied to $relativePath (backup: ${backupFile.name})",
                source = actor
            )
            CodeEditResult(
                success = true,
                relativePath = relativePath,
                message = "Updated $relativePath safely",
                backupPath = backupFile.absolutePath
            )
        } catch (ex: Exception) {
            knowledgeStore.audit(
                actor = actor,
                action = "replace_snippet",
                target = relativePath,
                outcome = "failed",
                detail = ex.message ?: "Unknown edit error"
            )
            CodeEditResult(
                success = false,
                relativePath = relativePath,
                message = ex.message ?: "Failed to edit $relativePath"
            )
        }
    }
}
