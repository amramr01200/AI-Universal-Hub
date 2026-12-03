package com.aihub.app

import android.app.Application
import android.net.Uri
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

open class HubLibrary(app: Application) : HubChat(app) {

    fun importUri(uri: Uri) {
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
            } else if (a.image.isNotEmpty()) {
                val d = "صورة: " + a.name + " ، الحجم: " + a.size + " بايت. حُفظ الاسم فقط."
                setLib(Merge.lib(lib.toList(), listOf(LibItem(title = "صورة: " + a.name, content = d))).first)
                status = "أُضيفت الصورة للمكتبة (الاسم فقط). لإرسالها لنموذج استخدم زر المرفقات في الدردشة"
            } else if (a.binary) {
                setLib(Merge.lib(lib.toList(), listOf(LibItem(title = "ملف: " + a.name, content = binaryNote(a)))).first)
                status = "أُضيف الملف للمكتبة (الاسم والحجم فقط)"
            } else {
                importContent(a.name, a.text)
            }
            working = false
        }
    }

    fun importText(text: String) {
        if (text.isBlank()) return
        importContent("ملاحظة", text)
    }

    private fun importContent(title: String, text: String) {
        val b = parseBundle(text)
        if (b == null) {
            val res = Merge.lib(lib.toList(), listOf(LibItem(title = title, content = text)))
            setLib(res.first)
            status = res.second.text("المكتبة")
            return
        }
        val bad = ArrayList<Pair<ToolItem, String>>()
        for (t in b.tools) {
            val why = Safety.check(t.command)
            if (why != null) bad.add(Pair(t, why))
        }
        if (bad.isEmpty()) {
            applyBundle(b, true)
        } else {
            importWarn = ImportWarn(b, bad)
        }
    }

    fun resolveImport(addDangerous: Boolean) {
        val w = importWarn ?: return
        importWarn = null
        applyBundle(w.bundle, addDangerous)
    }

    private fun applyBundle(b: Bundle, withDanger: Boolean) {
        val incTools = if (withDanger) b.tools else b.tools.filter { Safety.check(it.command) == null }
        val pr = Merge.providers(providers.toList(), b.providers)
        setProviders(pr.first)
        val tr = Merge.tools(tools.toList(), incTools)
        setTools(tr.first)
        val lr = Merge.lib(lib.toList(), b.lib)
        setLib(lr.first)
        status = pr.second.text("المزودون") + "\n" +
            tr.second.text("الأدوات") + "\n" +
            lr.second.text("الملفات")
        viewModelScope.launch { refreshEmpty() }
    }

    fun exportText(fmt: String, withKeys: Boolean): String {
        val p = providers.toList()
        val t = tools.toList()
        val l = lib.toList()
        return when (fmt) {
            "json" -> Exporter.json(p, t, l, withKeys)
            "md" -> Exporter.markdown(p, t, l, withKeys)
            else -> Exporter.text(p, t, l, withKeys)
        }
    }

    fun writeTo(uri: Uri, text: String) {
        try {
            val os = ctx().contentResolver.openOutputStream(uri, "wt")
            if (os == null) {
                status = "تعذر فتح الملف للكتابة"
                return
            }
            os.use { it.write(text.toByteArray(Charsets.UTF_8)) }
            status = "تم حفظ الملف"
        } catch (e: Exception) {
            status = "فشل الحفظ: " + (e.message ?: "")
        }
    }

    fun saveLibItem(id: String?, title: String, content: String) {
        if (title.isBlank() && content.isBlank()) return
        val t = title.trim().ifBlank { "عنصر" }
        val l = lib.toMutableList()
        val i = if (id == null) -1 else l.indexOfFirst { it.id == id }
        if (i >= 0) {
            l[i] = l[i].copy(title = t, content = content)
            setLib(l)
            status = "تم الحفظ"
        } else {
            val res = Merge.lib(l, listOf(LibItem(title = t, content = content)))
            setLib(res.first)
            status = res.second.text("المكتبة")
        }
    }

    fun deleteLib(id: String) {
        setLib(lib.toList().filter { it.id != id })
    }

    fun saveTool(id: String?, name: String, command: String, note: String, port: Int, bg: Boolean) {
        if (command.isBlank()) {
            status = "اكتب الأمر"
            return
        }
        val n = name.trim().ifBlank { command.trim().take(30) }
        val l = tools.toMutableList()
        val i = if (id == null) -1 else l.indexOfFirst { it.id == id }
        if (i >= 0) {
            l[i] = l[i].copy(name = n, command = command.trim(), note = note, port = port, background = bg)
            setTools(l)
            status = "تم الحفظ"
        } else {
            val res = Merge.tools(
                l,
                listOf(ToolItem(name = n, command = command.trim(), note = note, port = port, background = bg))
            )
            setTools(res.first)
            status = res.second.text("الأدوات")
        }
    }

    fun deleteTool(id: String) {
        setTools(tools.toList().filter { it.id != id })
    }
}
