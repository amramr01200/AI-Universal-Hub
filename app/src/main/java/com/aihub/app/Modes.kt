package com.aihub.app

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

object ChatModes {
    private var prefs: SharedPreferences? = null
    private var started = false

    var write by mutableStateOf(true)
    var talk by mutableStateOf(false)

    fun init(ctx: Context) {
        if (started) return
        started = true
        val p = ctx.applicationContext.getSharedPreferences("aihub_modes", Context.MODE_PRIVATE)
        prefs = p
        write = p.getBoolean("write", true)
        talk = p.getBoolean("talk", false)
        if (!write && !talk) write = true
    }

    private fun save() {
        val e = prefs?.edit() ?: return
        e.putBoolean("write", write)
        e.putBoolean("talk", talk)
        e.apply()
    }

    fun toggleWrite() {
        write = !write
        if (!write && !talk) talk = true
        save()
    }

    fun toggleTalk() {
        talk = !talk
        if (!talk && !write) write = true
        save()
    }
}
