package com.aihub.app

import android.content.Context
import android.content.SharedPreferences
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice as TtsVoice
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

object Speaker {
    private var tts: TextToSpeech? = null
    private var prefs: SharedPreferences? = null

    var ready by mutableStateOf(false)
    var enabled by mutableStateOf(false)
    var voiceName by mutableStateOf("")
    var rate by mutableStateOf(1.0f)
    var pitch by mutableStateOf(1.0f)
    var lang by mutableStateOf("ar")
    var error by mutableStateOf("")
    var lastKey: String = ""

    fun init(ctx: Context) {
        if (tts != null) return
        val app = ctx.applicationContext
        val p = app.getSharedPreferences("aihub_voice", Context.MODE_PRIVATE)
        prefs = p
        enabled = p.getBoolean("on", false)
        voiceName = p.getString("voice", "") ?: ""
        rate = p.getFloat("rate", 1.0f)
        pitch = p.getFloat("pitch", 1.0f)
        lang = p.getString("lang", "ar") ?: "ar"
        tts = TextToSpeech(app) { st ->
            if (st == TextToSpeech.SUCCESS) {
                ready = true
                refresh()
            } else {
                error = "محرك الصوت غير متاح على هذا الجهاز"
            }
        }
    }

    fun save() {
        val e = prefs?.edit() ?: return
        e.putBoolean("on", enabled)
        e.putString("voice", voiceName)
        e.putFloat("rate", rate)
        e.putFloat("pitch", pitch)
        e.putString("lang", lang)
        e.apply()
    }

    fun refresh() {
        val t = tts ?: return
        t.setSpeechRate(rate)
        t.setPitch(pitch)
        val all: Set<TtsVoice>? = try {
            t.voices
        } catch (e: Exception) {
            null
        }
        val v = all?.firstOrNull { it.name == voiceName }
        if (v != null) {
            t.setVoice(v)
            error = ""
        } else {
            val r = t.setLanguage(Locale.forLanguageTag(lang))
            error = if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
                "هذه اللغة غير مثبّتة في محرك الصوت. ثبّت بيانات الصوت من إعدادات الصوت."
            } else {
                ""
            }
        }
    }

    fun voices(): List<TtsVoice> {
        val t = tts ?: return emptyList()
        val all: Set<TtsVoice>? = try {
            t.voices
        } catch (e: Exception) {
            null
        }
        if (all == null) return emptyList()
        val code = Locale.forLanguageTag(lang).language
        return all.filter { it.locale.language == code }.sortedBy { it.name }
    }

    fun select(name: String) {
        voiceName = name
        save()
        refresh()
    }

    fun setLang(code: String) {
        lang = code
        voiceName = ""
        save()
        refresh()
    }

    fun toggle() {
        enabled = !enabled
        if (!enabled) stop()
        save()
    }

    fun stop() {
        try {
            tts?.stop()
        } catch (e: Exception) {
        }
    }

    fun sample(): String {
        return if (lang == "ar") "مرحباً، أنا مساعدك الذكي. كيف أخدمك اليوم؟"
        else "Hello, I am your smart assistant. How can I help you today?"
    }

    fun speakable(raw: String): String {
        var s = raw
        s = Regex("```[\\s\\S]*?```").replace(s, " ، كود ، ")
        s = Regex("https?://\\S+").replace(s, " رابط ")
        s = Regex("[*#`>|~_]").replace(s, " ")
        s = Regex("\\s+").replace(s, " ")
        return s.trim()
    }

    fun speak(raw: String) {
        val t = tts ?: return
        if (!ready) return
        val clean = speakable(raw)
        if (clean.isBlank()) return
        t.stop()
        clean.chunked(3000).forEachIndexed { i, part ->
            val mode = if (i == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            t.speak(part, mode, null, "aihub$i")
        }
    }
}
