package com.aiuniversalhub.personal

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

data class ParsedAttachment(
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val isImage: Boolean,
    val base64Data: String? = null,
    val extractedText: String
)

class ChatAttachmentReader(context: Context) {
    private val resolver = context.applicationContext.contentResolver

    private fun queryDisplayName(uri: Uri): String {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) {
                    val name = c.getString(idx)
                    if (!name.isNullOrBlank()) return name
                }
            }
        }
        return uri.lastPathSegment ?: "attachment"
    }

    fun readUri(uri: Uri): ParsedAttachment {
        val name = queryDisplayName(uri)
        val mime = resolver.getType(uri) ?: "application/octet-stream"
        val rawBytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: ByteArray(0)
        val size = rawBytes.size.toLong()
        val lowerName = name.lowercase()
        val isImage = mime.startsWith("image/") || lowerName.endsWith(".png") || lowerName.endsWith(".jpg") || lowerName.endsWith(".jpeg") || lowerName.endsWith(".webp")

        if (isImage) {
            val b64 = Base64.encodeToString(rawBytes, Base64.NO_WRAP)
            return ParsedAttachment(
                fileName = name,
                mimeType = mime,
                sizeBytes = size,
                isImage = true,
                base64Data = b64,
                extractedText = "[Image attached: $name ($size bytes)]"
            )
        }

        if (lowerName.endsWith(".zip") || mime.contains("zip")) {
            val zipSummary = extractZipContent(rawBytes)
            return ParsedAttachment(
                fileName = name,
                mimeType = mime,
                sizeBytes = size,
                isImage = false,
                extractedText = "[ZIP Archive: $name ($size bytes)]\n$zipSummary"
            )
        }

        val textContent = runCatching {
            val decoded = rawBytes.toString(Charsets.UTF_8)
            if (decoded.any { it == '\u0000' }) {
                "[Binary file: $name ($size bytes)]"
            } else {
                "[File: $name ($size bytes)]\n${decoded.take(8000)}"
            }
        }.getOrElse {
            "[File: $name ($size bytes)]"
        }

        return ParsedAttachment(
            fileName = name,
            mimeType = mime,
            sizeBytes = size,
            isImage = false,
            extractedText = textContent
        )
    }

    private fun extractZipContent(zipBytes: ByteArray, maxEntries: Int = 25): String {
        return try {
            val entries = mutableListOf<String>()
            val previewTexts = StringBuilder()
            ZipInputStream(zipBytes.inputStream()).use { zis ->
                var count = 0
                while (count < maxEntries) {
                    val entry = zis.nextEntry ?: break
                    count++
                    val entryName = entry.name
                    if (entry.isDirectory) {
                        entries.add("📁 $entryName")
                    } else {
                        val out = ByteArrayOutputStream()
                        val buf = ByteArray(4096)
                        while (true) {
                            val r = zis.read(buf)
                            if (r <= 0) break
                            if (out.size() < 200_000) out.write(buf, 0, r)
                        }
                        entries.add("📄 $entryName (${out.size()} B)")
                        val lower = entryName.lowercase()
                        if (lower.endsWith(".kt") || lower.endsWith(".py") || lower.endsWith(".json") ||
                            lower.endsWith(".txt") || lower.endsWith(".md") || lower.endsWith(".xml") ||
                            lower.endsWith(".gradle") || lower.endsWith(".kts") || lower.endsWith(".sql")
                        ) {
                            val snippet = out.toByteArray().toString(Charsets.UTF_8).take(2000)
                            previewTexts.appendLine("--- Inside ZIP: $entryName ---")
                            previewTexts.appendLine(snippet)
                        }
                    }
                    zis.closeEntry()
                }
            }
            "Entries:\n${entries.joinToString("\n")}\n${previewTexts}"
        } catch (ex: Exception) {
            "Failed to inspect zip: ${ex.message}"
        }
    }
}
