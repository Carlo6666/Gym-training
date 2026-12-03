package it.kore.training.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale

enum class VoicePhase { OFF, STARTING, SPEAKING, LISTENING, PAUSED }

data class VoiceUi(
    val phase: VoicePhase = VoicePhase.OFF,
    val trainer: Trainer = Trainer.LORA,
    /** Ultima frase capita dal telefono. */
    val heard: String = "",
    /** Ultima frase detta dal coach. */
    val said: String = "",
    /** Problema da mostrare (microfono, lingua non installata...). */
    val problem: String? = null,
    /** Nome della voce di sintesi in uso, per "Cambia voce". */
    val voiceName: String? = null
) {
    val active: Boolean get() = phase != VoicePhase.OFF
}

/**
 * Modalità vocale a mani libere: il coach parla (sintesi vocale del telefono, in italiano) e poi ascolta
 * (riconoscimento vocale del telefono, offline quando la lingua è scaricata). Ogni frase ascoltata passa a
 * [onHeard], che risponde con il testo da dire; poi si torna ad ascoltare finché l'utente non dice "stop".
 *
 * Tutto resta sul telefono: l'app non ha il permesso INTERNET. Il riconoscimento lo fa il servizio vocale di
 * sistema (di solito Google), che con EXTRA_PREFER_OFFLINE lavora sul dispositivo se il pacchetto italiano è installato.
 */
class VoiceCoach(
    private val ctx: Context,
    private val onHeard: (alternatives: List<String>) -> String
) {
    private val main = Handler(Looper.getMainLooper())
    private val prefs = ctx.getSharedPreferences("kore_voice", Context.MODE_PRIVATE)

    private val _ui = MutableStateFlow(VoiceUi(trainer = savedTrainer()))
    val ui: StateFlow<VoiceUi> = _ui

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var recognizer: SpeechRecognizer? = null
    private var pendingSpeech: Pair<String, Boolean>? = null
    private var hardErrors = 0
    private var utterance = 0
    private var stopAfter = false

    private fun savedTrainer(): Trainer =
        runCatching { Trainer.valueOf(prefs.getString("trainer", Trainer.LORA.name)!!) }.getOrDefault(Trainer.LORA)

    // ------------------------------------------------------------------ start / stop

    fun start(greeting: String) {
        if (_ui.value.active) { say(greeting); return }
        hardErrors = 0
        _ui.value = _ui.value.copy(phase = VoicePhase.STARTING, problem = null, heard = "", said = "")
        if (!SpeechRecognizer.isRecognitionAvailable(ctx)) {
            _ui.value = _ui.value.copy(problem = "Su questo telefono non c'è un servizio di riconoscimento vocale. Installa o attiva l'app Google.")
        }
        ensureTts { say(greeting) }
    }

    fun stop() {
        stopAfter = false
        main.removeCallbacksAndMessages(null)
        recognizer?.let { runCatching { it.cancel(); it.destroy() } }
        recognizer = null
        tts?.stop()
        _ui.value = _ui.value.copy(phase = VoicePhase.OFF)
    }

    /** Chiusura definitiva (ViewModel distrutto). */
    fun release() {
        stop()
        tts?.shutdown()
        tts = null
        ttsReady = false
    }

    /** Ferma l'ascolto finché l'utente non tocca di nuovo il microfono. */
    fun pause() {
        if (!_ui.value.active) return
        main.removeCallbacksAndMessages(null)
        recognizer?.cancel()
        tts?.stop()
        _ui.value = _ui.value.copy(phase = VoicePhase.PAUSED)
    }

    fun resume(text: String) {
        if (!_ui.value.active) return
        hardErrors = 0
        say(text)
    }

    // ------------------------------------------------------------------ trainer & voce

    fun setTrainer(t: Trainer) {
        prefs.edit().putString("trainer", t.name).apply()
        _ui.value = _ui.value.copy(trainer = t)
        if (ttsReady) applyVoice()
    }

    /** Passa alla voce italiana successiva installata e la ricorda per il coach scelto. */
    fun nextVoice() {
        val t = tts ?: return
        val list = italianVoices(t)
        if (list.isEmpty()) return
        val cur = list.indexOfFirst { it.name == _ui.value.voiceName }
        val v = list[(cur + 1) % list.size]
        prefs.edit().putString("voice_" + _ui.value.trainer.name, v.name).apply()
        applyVoice()
    }

    private fun italianVoices(t: TextToSpeech): List<Voice> = runCatching {
        t.voices.orEmpty().filter {
            it.locale.language == "it" && !it.features.orEmpty().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)
        }.sortedWith(compareBy({ it.isNetworkConnectionRequired }, { it.name }))
    }.getOrDefault(emptyList())

    private fun applyVoice() {
        val t = tts ?: return
        val trainer = _ui.value.trainer
        val voices = italianVoices(t)
        val saved = prefs.getString("voice_" + trainer.name, null)
        val chosen = voices.firstOrNull { it.name == saved }
            ?: voices.firstOrNull { guessFemale(it.name) == trainer.female }
            ?: voices.firstOrNull()
        if (chosen != null) runCatching { t.voice = chosen } else t.language = Locale.ITALY
        // se il motore ha una sola voce, il tono la rende più femminile o più maschile
        val gendered = chosen != null && guessFemale(chosen.name) != null && saved == null
        t.setPitch(if (gendered) 1.0f else if (trainer.female) 1.12f else 0.85f)
        t.setSpeechRate(1.0f)
        _ui.value = _ui.value.copy(voiceName = chosen?.name)
    }

    /** true = voce femminile, false = maschile, null = non si sa dal nome. */
    private fun guessFemale(name: String): Boolean? {
        val n = name.lowercase()
        return when {
            "female" in n || "femmin" in n || "donna" in n -> true
            "male" in n || "uomo" in n || "maschi" in n -> false
            else -> null
        }
    }

    private fun ensureTts(then: () -> Unit) {
        if (ttsReady) { then(); return }
        if (tts != null) { main.postDelayed({ ensureTts(then) }, 300); return }
        tts = TextToSpeech(ctx.applicationContext) { status ->
            main.post {
                if (status == TextToSpeech.SUCCESS) {
                    val r = tts?.setLanguage(Locale.ITALY) ?: TextToSpeech.LANG_NOT_SUPPORTED
                    if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
                        _ui.value = _ui.value.copy(problem = "La voce italiana non è installata: Impostazioni › Sistema › Lingue › Sintesi vocale.")
                    }
                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(id: String?) {}
                        override fun onDone(id: String?) { main.post { afterSpeech(id) } }
                        @Deprecated("Deprecated in Java")
                        override fun onError(id: String?) { main.post { afterSpeech(id) } }
                        override fun onError(id: String?, errorCode: Int) { main.post { afterSpeech(id) } }
                    })
                    ttsReady = true
                    applyVoice()
                    then()
                } else {
                    _ui.value = _ui.value.copy(problem = "Sintesi vocale non disponibile su questo telefono.")
                    then()
                }
            }
        }
    }

    // ------------------------------------------------------------------ parlare

    /** Dice [text] e poi (se [listenAfter]) torna ad ascoltare. Interrompe l'ascolto in corso. */
    fun say(text: String, listenAfter: Boolean = true) {
        if (!_ui.value.active) return
        if (listenAfter) stopAfter = false
        main.removeCallbacksAndMessages(null)
        recognizer?.cancel()
        _ui.value = _ui.value.copy(phase = VoicePhase.SPEAKING, said = text)
        val t = tts
        if (!ttsReady || t == null) {
            // senza sintesi vocale si mostra solo il testo
            if (listenAfter) main.postDelayed({ listen() }, 800)
            return
        }
        val id = "kore-${++utterance}"
        pendingSpeech = text to listenAfter
        val params = Bundle()
        t.speak(text, TextToSpeech.QUEUE_FLUSH, params, id)
    }

    /** Saluta e spegne la modalità vocale quando ha finito di parlare. */
    fun sayAndStop(text: String) {
        if (!_ui.value.active) return
        stopAfter = true
        say(text, listenAfter = false)
        if (!ttsReady) stop()
    }

    private fun afterSpeech(id: String?) {
        if (id != "kore-$utterance") return // frase interrotta da una più nuova
        if (stopAfter) { stopAfter = false; stop(); return }
        val p = pendingSpeech ?: return
        pendingSpeech = null
        if (!_ui.value.active || _ui.value.phase == VoicePhase.PAUSED) return
        if (p.second) main.postDelayed({ listen() }, 250)
    }

    // ------------------------------------------------------------------ ascoltare

    private fun recognizerIntent() = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "it-IT")
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "it-IT")
        putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 4)
        putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, ctx.packageName)
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
    }

    private fun listen() {
        if (!_ui.value.active || _ui.value.phase == VoicePhase.PAUSED) return
        val r = recognizer ?: runCatching { SpeechRecognizer.createSpeechRecognizer(ctx) }.getOrNull()?.also {
            it.setRecognitionListener(listener)
            recognizer = it
        }
        if (r == null) {
            _ui.value = _ui.value.copy(phase = VoicePhase.PAUSED, problem = "Riconoscimento vocale non disponibile.")
            return
        }
        _ui.value = _ui.value.copy(phase = VoicePhase.LISTENING)
        runCatching { r.startListening(recognizerIntent()) }.onFailure { retry(800, recreate = true) }
    }

    private fun retry(delayMs: Long, recreate: Boolean = false) {
        if (recreate) {
            recognizer?.let { runCatching { it.destroy() } }
            recognizer = null
        }
        main.postDelayed({ listen() }, delayMs)
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onPartialResults(partialResults: Bundle?) {}
        override fun onEvent(eventType: Int, params: Bundle?) {}

        override fun onResults(results: Bundle?) {
            hardErrors = 0
            val list = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty().filter { it.isNotBlank() }
            if (list.isEmpty()) { retry(200); return }
            _ui.value = _ui.value.copy(heard = list.first(), problem = null)
            val reply = onHeard(list)
            if (_ui.value.active && reply.isNotBlank()) say(reply)
        }

        override fun onError(error: Int) {
            if (!_ui.value.active || _ui.value.phase != VoicePhase.LISTENING) return
            when (error) {
                SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> retry(150)
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY, SpeechRecognizer.ERROR_CLIENT -> retry(700, recreate = true)
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                    _ui.value = _ui.value.copy(phase = VoicePhase.PAUSED, problem = "Serve il permesso del microfono per i comandi vocali.")
                }
                else -> {
                    // rete / lingua offline mancante / server: riprova qualche volta, poi metti in pausa
                    hardErrors++
                    if (hardErrors >= 3) {
                        _ui.value = _ui.value.copy(
                            phase = VoicePhase.PAUSED,
                            problem = "Non riesco ad ascoltare (errore $error). Per usarlo senza rete scarica l'italiano nel riconoscimento vocale offline di Google, poi tocca Riprendi."
                        )
                    } else retry(1000L * hardErrors, recreate = true)
                }
            }
        }
    }
}
