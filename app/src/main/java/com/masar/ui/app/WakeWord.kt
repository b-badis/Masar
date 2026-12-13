package com.masar.ui.app

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.masar.data.search.SearchRepository

/**
 * « OK Masar » : la phrase commence par le nom de l'appli, la suite est la commande
 * (« OK Masar, il reste combien ? »). Logique pure, testée.
 */
object WakeWord {
    private val NAMES = listOf("masar", "massar", "مسار")

    /** Prononciations approchantes, acceptées seulement en mode sensible. */
    private val LOOSE_NAMES = NAMES + listOf("mesar", "messar", "masard", "massard")
    private val PREFIXES = listOf("ok", "okay", "o k", "hey", "eh", "dis", "يا")

    /**
     * Ce qui suit « OK Masar » (vide : juste l'appel) ; null si la phrase ne m'est pas adressée.
     * Mode normal : « OK », « Hey », « Dis » ou « يا » avant le nom (la radio dit rarement « OK Masar »).
     * Mode [sensitive] : le nom seul en tête suffit, et les prononciations approchantes sont acceptées.
     */
    fun command(heard: String, sensitive: Boolean = false): String? {
        val words = SearchRepository.normalize(heard).replace(Regex("[,.!?؟،]"), " ")
            .split(' ').filter { it.isNotBlank() }
        val names = if (sensitive) LOOSE_NAMES else NAMES
        val at = words.indexOfFirst { it in names }
        if (at < 0) return null
        val before = words.take(at).joinToString(" ")
        val addressed = if (at == 0) sensitive else before in PREFIXES
        return if (addressed) words.drop(at + 1).joinToString(" ") else null
    }
}

/**
 * Écoute « OK Masar » pendant le guidage, avec la reconnaissance vocale du téléphone, hors ligne seulement
 * (rien n'est envoyé sur Internet). Se met en veille pendant que Masar parle. Sans reconnaissance hors ligne
 * (Android 11 et avant, ou langue non téléchargée), [start] renvoie faux.
 */
class WakeWordListener(
    private val context: Context,
    private val language: String,
    private val busy: () -> Boolean,
    private val onCommand: (String) -> Unit,
    private val onCalled: () -> Unit,
    /** Mode sensible (Réglages) : « Masar » seul suffit. */
    private val sensitive: Boolean = false,
) {
    private val handler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var running = false

    /** Appelé (« OK Masar ») sans commande : la phrase suivante, dans les 8 s, est la commande. */
    private var awaitingUntil = 0L

    fun start(): Boolean {
        if (running) return true
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
        if (!SpeechRecognizer.isOnDeviceRecognitionAvailable(context)) return false
        recognizer =
            runCatching { SpeechRecognizer.createOnDeviceSpeechRecognizer(context) }.getOrNull() ?: return false
        recognizer?.setRecognitionListener(listener)
        running = true
        listen()
        return true
    }

    fun stop() {
        running = false
        handler.removeCallbacksAndMessages(null)
        runCatching { recognizer?.destroy() }
        recognizer = null
    }

    private fun listen() {
        if (!running) return
        if (busy()) {
            handler.postDelayed(::listen, BUSY_RETRY_MS)
            return
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
            .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        runCatching { recognizer?.startListening(intent) }.onFailure { again(ERROR_RETRY_MS) }
    }

    private fun again(delayMs: Long) {
        if (running) handler.postDelayed(::listen, delayMs)
    }

    private fun heard(texts: List<String>, confidence: FloatArray?) {
        val now = android.os.SystemClock.elapsedRealtime()
        // Mode normal : une reconnaissance peu sûre d'elle (bruit, musique) est ignorée.
        val sure = sensitive ||
            confidence == null ||
            confidence.isEmpty() ||
            confidence[0] < 0f ||
            confidence[0] >= MIN_CONFIDENCE
        val command = if (sure) texts.firstNotNullOfOrNull { WakeWord.command(it, sensitive) } else null
        when {
            command != null && command.isNotBlank() -> onCommand(command)
            command != null -> {
                awaitingUntil = now + AWAIT_MS
                onCalled()
            }
            now < awaitingUntil && texts.isNotEmpty() -> {
                awaitingUntil = 0L
                onCommand(texts.first())
            }
        }
    }

    private val listener = object : RecognitionListener {
        override fun onResults(results: Bundle?) {
            heard(
                results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty(),
                results?.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES),
            )
            again(RESTART_MS)
        }

        override fun onError(error: Int) {
            // Silence ou phrase non comprise : normal en écoute continue ; le reste est noté dans le journal.
            if (error != SpeechRecognizer.ERROR_NO_MATCH && error != SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                com.masar.core.crash.DiagnosticLog.count("micro OK Masar : erreur $error")
            }
            again(if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) ERROR_RETRY_MS else RESTART_MS)
        }

        override fun onReadyForSpeech(params: Bundle?) = Unit
        override fun onBeginningOfSpeech() = Unit
        override fun onRmsChanged(rmsdB: Float) = Unit
        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() = Unit
        override fun onPartialResults(partialResults: Bundle?) = Unit
        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    private companion object {
        const val RESTART_MS = 250L
        const val ERROR_RETRY_MS = 2_000L
        const val BUSY_RETRY_MS = 500L
        const val AWAIT_MS = 8_000L
        const val MIN_CONFIDENCE = 0.4f
    }
}
