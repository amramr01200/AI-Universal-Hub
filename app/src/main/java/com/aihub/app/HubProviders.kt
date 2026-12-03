package com.aihub.app

import android.app.Application
import android.net.Uri
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val SCAN_PORTS = listOf(
    11434, 1234, 3000, 4000, 8000, 8080, 8081, 5000, 5001,
    7860, 8787, 1337, 3001, 4141, 9000, 8888
)

open class HubProviders(app: Application) : HubBase(app) {

    fun addProvider(name: String, url: String, key: String, manualModels: String) {
        val u = url.trim()
        if (!u.startsWith("http")) {
            status = "الرابط يجب أن يبدأ بـ http أو https"
            return
        }
        val n = name.trim().ifBlank { Uri.parse(u).host ?: u }
        viewModelScope.launch {
            working = true
            var fetched: List<String> = emptyList()
            var err = ""
            try {
                fetched = withContext(Dispatchers.IO) { Api.listModels(u, key, false) }
            } catch (e: Exception) {
                err = e.message ?: e.javaClass.simpleName
            }
            val manual = manualModels.split(",", "\n").map { it.trim() }.filter { it.isNotEmpty() }
            val all = (fetched + manual).distinct()
            val inc = Provider(name = n, baseUrl = u, apiKey = key.trim(), models = all)
            val res = Merge.providers(providers.toList(), listOf(inc))
            setProviders(res.first)
            status = if (all.isEmpty()) {
                "أُضيف " + n + " لكن تعذر جلب النماذج. " + err + "\nاكتب اسم نموذج يدويًا من تعديل المزود"
            } else {
                n + ": " + all.size + " نموذج ظهرت في القائمة"
            }
            working = false
        }
    }

    fun updateProvider(id: String, name: String, url: String, key: String, modelsCsv: String) {
        val ms = modelsCsv.split(",", "\n").map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val l = providers.toList().map {
            if (it.id == id) {
                it.copy(
                    name = name.trim().ifBlank { it.name },
                    baseUrl = url.trim().ifBlank { it.baseUrl },
                    apiKey = key.trim(),
                    models = ms
                )
            } else {
                it
            }
        }
        setProviders(l)
        status = "تم الحفظ"
    }

    fun deleteProvider(id: String) {
        setProviders(providers.toList().filter { it.id != id })
        if (selected.startsWith(id + "|")) select("auto")
    }

    fun refreshProvider(id: String) {
        val p = providers.firstOrNull { it.id == id } ?: return
        viewModelScope.launch {
            working = true
            try {
                val ms = withContext(Dispatchers.IO) { Api.listModels(p.baseUrl, p.apiKey, p.bypassVpn) }
                val l = providers.toList().map {
                    if (it.id == id) it.copy(models = (it.models + ms).distinct()) else it
                }
                setProviders(l)
                status = p.name + ": " + ms.size + " نموذج"
            } catch (e: Exception) {
                status = p.name + ": تعذر جلب النماذج. " + (e.message ?: "")
                if (Net.isLocal(p.baseUrl)) {
                    discoverNow(0)
                }
            }
            working = false
        }
    }

    protected suspend fun refreshEmpty() {
        val empty = providers.toList().filter { it.models.isEmpty() }
        for (p in empty) {
            try {
                val ms = withContext(Dispatchers.IO) { Api.listModels(p.baseUrl, p.apiKey, p.bypassVpn) }
                if (ms.isNotEmpty()) {
                    val l = providers.toList().map {
                        if (it.id == p.id) it.copy(models = ms) else it
                    }
                    setProviders(l)
                }
            } catch (e: Exception) {
                // نتجاهل ونكمل
            }
        }
    }

    protected suspend fun discoverNow(extraPort: Int): Int {
        val found = ArrayList<Provider>()
        val ports = (listOf(extraPort) + SCAN_PORTS).filter { it > 0 }.distinct()
        withContext(Dispatchers.IO) {
            for (port in ports) {
                val bases = listOf(
                    "http://127.0.0.1:" + port + "/v1",
                    "http://127.0.0.1:" + port
                )
                for (base in bases) {
                    val code = Api.probe(base + "/models")
                    if (code != 200) continue
                    val ms = try {
                        Api.listModels(base, "", false)
                    } catch (e: Exception) {
                        emptyList()
                    }
                    if (ms.isNotEmpty()) {
                        val nm = if (port == 11434) "Ollama" else "محلي " + port
                        found.add(Provider(name = nm, baseUrl = base, models = ms))
                        break
                    }
                }
            }
        }
        if (found.isEmpty()) return 0
        val res = Merge.providers(providers.toList(), found)
        setProviders(res.first)
        return found.size
    }

    fun discover() {
        viewModelScope.launch {
            working = true
            status = "جارٍ فحص المنافذ المحلية..."
            val n = discoverNow(0)
            status = if (n == 0) {
                "لم يتم العثور على واجهة متوافقة مع OpenAI على هذا الجهاز"
            } else {
                "تم العثور على " + n + " واجهة محلية وأُضيفت نماذجها"
            }
            working = false
        }
    }

    protected fun watchPort(port: Int) {
        viewModelScope.launch {
            working = true
            var ready = port <= 0
            if (port > 0) {
                status = "بانتظار فتح المنفذ " + port + " (حتى 90 ثانية)"
                for (i in 1..45) {
                    val code = withContext(Dispatchers.IO) {
                        Api.probe("http://127.0.0.1:" + port + "/")
                    }
                    if (code > 0) {
                        ready = true
                        break
                    }
                    delay(2000)
                }
            } else {
                status = "جارٍ فحص المنافذ المحلية..."
                delay(4000)
            }
            if (!ready) {
                status = "لم يفتح المنفذ " + port + ". راجع السجل في الأدوات"
            } else {
                val n = discoverNow(port)
                status = if (n > 0) {
                    "تم ربط " + n + " واجهة محلية، ونماذجها في القائمة"
                } else {
                    "الأداة تعمل لكن لم أجد فيها واجهة OpenAI"
                }
            }
            working = false
        }
    }
}
