package com.aihub.app

import android.app.Application
import android.content.Intent
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import java.util.IdentityHashMap

class Attach(
    val name: String,
    val size: Long,
    val text: String = "",
    val image: String = "",
    val binary: Boolean = false
)

class DangerAsk(
    val command: String,
    val reason: String,
    val name: String,
    val port: Int,
    val bg: Boolean
)

class ImportWarn(
    val bundle: Bundle,
    val items: List<Pair<ToolItem, String>>
)

open class HubBase(app: Application) : AndroidViewModel(app) {

    protected val store = Store(app)
    protected val extras = IdentityHashMap<Msg, String>()

    val providers = mutableStateListOf<Provider>()
    val tools = mutableStateListOf<ToolItem>()
    val lib = mutableStateListOf<LibItem>()
    val chat = mutableStateListOf<Msg>()
    val apps = mutableStateListOf<AppInfo>()
    val attachments = mutableStateListOf<Attach>()
    val log = mutableStateListOf<String>()
    val termuxPkgs = mutableStateListOf<String>()

    var selected by mutableStateOf(store.selected)
    var gold by mutableStateOf(store.gold)
    var routerOn by mutableStateOf(store.routerOn)
    var busy by mutableStateOf(false)
    var working by mutableStateOf(false)
    var status by mutableStateOf("")
    var vpn by mutableStateOf(false)
    var online by mutableStateOf(true)
    var danger by mutableStateOf<DangerAsk?>(null)
    var importWarn by mutableStateOf<ImportWarn?>(null)

    init {
        Net.init(app)
        providers.addAll(store.providers())
        tools.addAll(store.tools())
        lib.addAll(store.lib())
        refreshNet()
    }

    protected fun ctx(): Application = getApplication<Application>()

    fun clearStatus() {
        status = ""
    }

    fun refreshNet() {
        vpn = Net.vpnActive()
        online = Net.online()
    }

    fun openVpn() {
        try {
            val i = Intent(Settings.ACTION_VPN_SETTINGS)
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx().startActivity(i)
        } catch (e: Exception) {
            status = "تعذر فتح إعدادات VPN"
        }
    }

    fun toggleGold() {
        gold = !gold
        store.gold = gold
    }

    fun toggleRouter() {
        routerOn = !routerOn
        store.routerOn = routerOn
    }

    protected fun setProviders(l: List<Provider>) {
        providers.clear()
        providers.addAll(l)
        store.saveProviders(l)
    }

    protected fun setTools(l: List<ToolItem>) {
        tools.clear()
        tools.addAll(l)
        store.saveTools(l)
    }

    protected fun setLib(l: List<LibItem>) {
        lib.clear()
        lib.addAll(l)
        store.saveLib(l)
    }

    val refs: List<ModelRef> get() = buildModelRefs(providers)

    fun keyOf(r: ModelRef): String = r.providerId + "|" + r.model

    fun selectedRef(): ModelRef? {
        if (selected == "auto") return null
        return refs.firstOrNull { keyOf(it) == selected }
    }

    fun selectedLabel(): String {
        val r = selectedRef()
        return if (r == null) "🧠 تلقائي" else r.label
    }

    fun select(key: String) {
        selected = key
        store.selected = key
    }
}
