package com.aihub.app

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

private val IMAGE_EXT = setOf("png", "jpg", "jpeg", "webp", "gif", "bmp")

private val BINARY_EXT = setOf(
    "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "zip", "rar", "7z",
    "apk", "dex", "so", "jar", "class", "gz", "tar", "bz2", "xz", "mp3",
    "mp4", "mkv", "avi", "wav", "ogg", "bin", "exe", "iso", "db", "sqlite"
)

open class HubChat(app: Application) : HubProviders(app) {

    fun newChat() {
        chat.clear()
        extras.clear()
        attachments.clear()
    }

    fun removeAttachment(i: Int) {
        if (i in 0 until attachments.size) attachments.removeAt(i)
    }

    fun attachFromLib(item: LibItem) {
        attachments.add(Attach(item.title, item.content.length.toLong(), text = item.content.take(300000)))
    }

    private fun history(): List<Msg> {
        val src = chat.filter { it.label != "خطأ" }.takeLast(20)
        val out = ArrayList<Msg>()
        for ((i, m) in src.withIndex()) {
            val full = extras[m] ?: m.content
            val imgs = if (i == src.lastIndex) m.images else emptyList()
            out.add(Msg(m.role, full, m.label, imgs))
        }
        return out
    }

    fun send(text: String) {
        val t = text.trim()
        if (busy) return
        if (t.isEmpty() && attachments.isEmpty()) return
        val all = refs
        if (all.isEmpty()) {
            status = "أضف مزودًا أولاً من القائمة العلوية"
            return
        }
        val atts = attachments.toList()
        val images = atts.filter { it.image.isNotEmpty() }.map { it.image }
        val needVision = images.isNotEmpty()
        val sel = selectedRef()

        var pool = all
        if (needVision) {
            val v = all.filter { Router.supportsVision(it.model) }
            if (v.isNotEmpty()) {
                pool = v
            } else {
                status = "تنبيه: لا أعرف نموذجًا يدعم الصور في قائمتك، قد لا تُقرأ الصورة"
            }
            if (sel != null && !Router.supportsVision(sel.model)) {
                status = "تنبيه: النموذج المختار قد لا يدعم الصور"
            }
        }

        val task = Router.classify(t)
        val ranked = if (routerOn) Router.rank(store, task, pool) else pool
        val cand: List<ModelRef> = if (sel != null) {
            if (routerOn) {
                listOf(sel) + ranked.filter { keyOf(it) != keyOf(sel) }.take(2)
            } else {
                listOf(sel)
            }
        } else {
            ranked.take(3)
        }

        val shown = StringBuilder(t)
        if (atts.isNotEmpty()) {
            if (shown.isNotEmpty()) shown.append("\n")
            shown.append("📎 ").append(atts.joinToString("، ") { it.name })
        }
        val full = StringBuilder(t)
        for (a in atts) {
            if (a.text.isNotEmpty()) {
                full.append("\n\n[ملف: ").append(a.name).append("]\n").append(a.text)
            } else if (a.image.isEmpty()) {
                full.append("\n\n[مرفق: ").append(a.name).append("، الحجم ").append(a.size)
                    .append(" بايت. لا يمكن قراءة محتواه]")
            }
        }
        if (full.isBlank()) full.append("انظر المرفقات")

        val userMsg = Msg("user", shown.toString(), "", images)
        chat.add(userMsg)
        extras[userMsg] = full.toString()
        attachments.clear()

        viewModelScope.launch {
            busy = true
            var answered = false
            var lastErr = ""
            var localFailed = false
            for (r in cand) {
                val p = providers.firstOrNull { it.id == r.providerId } ?: continue
                val start = System.currentTimeMillis()
                try {
                    val msgs = history()
                    val ans = withContext(Dispatchers.IO) { Api.chat(p, r.model, msgs) }
                    store.record(task, p.id, r.model, true, System.currentTimeMillis() - start)
                    chat.add(Msg("assistant", ans, r.providerName + " / " + r.model))
                    answered = true
                    break
                } catch (e: Exception) {
                    store.record(task, p.id, r.model, false, 0L)
                    if (Net.isLocal(p.baseUrl)) localFailed = true
                    lastErr = lastErr + r.label + ": " + (e.message ?: e.javaClass.simpleName) + "\n"
                }
            }
            if (!answered) {
                chat.add(Msg("assistant", "تعذر الحصول على رد.\n" + lastErr.trim(), "خطأ"))
                refreshNet()
                if (!online) status = "لا يوجد اتصال بالإنترنت"
                if (localFailed) {
                    val n = discoverNow(0)
                    if (n > 0) status = "أعدت فحص المنافذ المحلية وحدّثت القائمة. جرّب الإرسال مرة أخرى"
                }
            }
            busy = false
        }
    }

    private fun readBytes(uri: Uri, max: Int): ByteArray {
        val cr = ctx().contentResolver
        val ins = cr.openInputStream(uri) ?: return ByteArray(0)
        return ins.use { s ->
            val bos = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            var total = 0
            while (total < max) {
                val n = s.read(buf, 0, minOf(buf.size, max - total))
                if (n < 0) break
                bos.write(buf, 0, n)
                total += n
            }
            bos.toByteArray()
        }
    }

    protected fun readAttach(uri: Uri): Attach {
        val cr = ctx().contentResolver
        var name = "file"
        var size = -1L
        try {
            cr.query(uri, null, null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val ni = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val si = c.getColumnIndex(OpenableColumns.SIZE)
                    if (ni >= 0) name = c.getString(ni) ?: name
                    if (si >= 0 && !c.isNull(si)) size = c.getLong(si)
                }
            }
        } catch (e: Exception) {
            // نكمل بالاسم الافتراضي
        }
        val mime = cr.getType(uri) ?: ""
        val ext = name.substringAfterLast('.', "").lowercase()

        if (mime.startsWith("image/") || ext in IMAGE_EXT) {
            val limit = 6000000
            val bytes = readBytes(uri, limit + 1)
            if (bytes.size > limit) return Attach(name, size, binary = true)
            val sub = if (mime.startsWith("image/")) mime else "image/" + (if (ext == "jpg") "jpeg" else ext)
            val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
            return Attach(name, size, image = "data:" + sub + ";base64," + b64)
        }

        if (ext in BINARY_EXT) return Attach(name, size, binary = true)

        val max = 300000
        val bytes = readBytes(uri, max)
        if (bytes.isEmpty()) return Attach(name, size, text = "")
        var zero = false
        val head = minOf(bytes.size, 4000)
        for (i in 0 until head) {
            if (bytes[i].toInt() == 0) {
                zero = true
                break
            }
        }
        if (zero) return Attach(name, size, binary = true)
        var s = String(bytes, Charsets.UTF_8)
        val bad = s.count { it == '\uFFFD' }
        if (bad > s.length / 50 + 2) return Attach(name, size, binary = true)
        if (bytes.size >= max) s = s + "\n…(قُطع الملف بعد 300 ألف بايت)"
        return Attach(name, size, text = s)
    }

    protected fun binaryNote(a: Attach): String =
        "ملف غير نصي أو كبير. الاسم: " + a.name + " ، الحجم: " + a.size + " بايت. لم يُقرأ محتواه."

    fun attach(uri: Uri) {
        if (attachments.size >= 6) {
            status = "الحد الأقصى 6 مرفقات في الرسالة"
            return
        }
        viewModelScope.launch {
            working = true
            val a = withContext(Dispatchers.IO) {
                try {
                    readAttach(uri)
                } catch (e: Exception) {
                    null
                }
            }
            if (a == null) {
                status = "تعذر قراءة الملف"
            } else {
                attachments.add(a)
                if (a.binary) {
                    val res = Merge.lib(lib.toList(), listOf(LibItem(title = "ملف: " + a.name, content = binaryNote(a))))
                    setLib(res.first)
                    status = "ملف غير نصي: سيُرسل اسمه وحجمه فقط وحُفظ في المكتبة"
                }
            }
            working = false
        }
    }
}
