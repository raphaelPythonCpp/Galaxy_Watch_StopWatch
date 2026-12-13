package com.example.chrono

import android.content.Context
import android.speech.tts.TextToSpeech
import android.widget.Toast
import java.util.Locale

/**
 * Lecture à voix haute du chinois (mandarin) par la synthèse vocale du système (TextToSpeech, Locale.CHINA). Aucun son embarqué.
 * Si aucune voix chinoise n'est disponible : message « voix chinoise indisponible ». Un seul moteur, créé à la première lecture.
 */
object ZhSpeech {
    private var tts: TextToSpeech? = null
    private var ready = false
    private var failed = false
    private val pending = ArrayList<String>()

    private fun clean(s: String) = s.replace("−", " moins ").replace("×", " ").replace("▲", "").replace("▼", "").trim()

    /** Lit [lines] à la suite (remplace une lecture en cours). */
    fun speak(c: Context, lines: List<String>) {
        val app = c.applicationContext
        val texts = lines.map { clean(it) }.filter { it.isNotBlank() }
        if (texts.isEmpty()) return
        val t = tts
        if (t != null && ready) { play(t, texts); return }
        if (failed) { unavailable(app); return }
        synchronized(pending) { pending.clear(); pending.addAll(texts) }
        if (t != null) return                                   // initialisation en cours : la lecture partira à la fin
        tts = TextToSpeech(app) { status ->
            val e = tts
            val ok = status == TextToSpeech.SUCCESS && e != null && try {
                val r = e.setLanguage(Locale.CHINA)
                r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED
            } catch (x: Exception) { false }
            if (ok) {
                ready = true
                val todo = synchronized(pending) { pending.toList().also { pending.clear() } }
                if (e != null && todo.isNotEmpty()) play(e, todo)
            } else {
                failed = true
                try { e?.shutdown() } catch (x: Exception) { }
                tts = null
                unavailable(app)
            }
        }
    }

    private fun play(t: TextToSpeech, texts: List<String>) {
        try {
            t.stop()
            texts.forEachIndexed { i, s ->
                t.speak(s, if (i == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, null, "zh$i")
            }
        } catch (x: Exception) { }
    }

    fun stop() { try { if (ready) tts?.stop() } catch (x: Exception) { }; synchronized(pending) { pending.clear() } }

    /** Remet à zéro l'état « indisponible » (par exemple après installation d'une voix). */
    fun retry() { failed = false }

    private fun unavailable(c: Context) {
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            try { Toast.makeText(c, "中文语音不可用 · voix chinoise indisponible · Chinese voice unavailable", Toast.LENGTH_LONG).show() } catch (x: Exception) { }
        }
    }
}
