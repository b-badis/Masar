package com.masar.navigation

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.content.ContextCompat
import java.util.Locale

/**
 * Synthèse vocale : baisse la musique pendant l'annonce (audio ducking) puis la remet.
 * Doit être fermée avec [shutdown] à la fin du trajet (sinon le moteur TTS reste chargé en mémoire).
 */
class VoiceGuide(context: Context, private val locale: Locale) : TextToSpeech.OnInitListener {

    private val appContext = context.applicationContext
    private val audioManager = ContextCompat.getSystemService(appContext, AudioManager::class.java)
    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()
    private val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(attributes)
        .build()

    private val tts = TextToSpeech(appContext, this)

    /**
     * Voix plus forte que le volume du téléphone : les annonces passent par une session audio à elles, renforcée
     * par un LoudnessEnhancer (la musique et les autres sons ne changent pas). Sans session, la voix reste normale.
     */
    private val sessionId = audioManager?.generateAudioSessionId() ?: AudioManager.ERROR
    private val enhancer = if (sessionId > 0) {
        runCatching { android.media.audiofx.LoudnessEnhancer(sessionId) }.getOrNull()
    } else {
        null
    }

    /** Renfort de la voix en millibels (0 = normal, 600 = fort, 1200 = très fort). */
    @Volatile var boostMb: Int = 0
        set(value) {
            field = value
            enhancer?.let { e ->
                runCatching {
                    e.setTargetGain(value)
                    e.enabled = value > 0
                }
            }
        }

    private val params = android.os.Bundle().apply {
        if (sessionId > 0) putInt(TextToSpeech.Engine.KEY_PARAM_SESSION_ID, sessionId)
    }

    @Volatile private var ready = false

    @Volatile private var pending: String? = null

    @Volatile var muted: Boolean = false

    /** Voix choisie dans les réglages (nom Android) ; null : la voix par défaut de la langue. */
    @Volatile var voiceName: String? = null

    /** Vitesse de la voix (1 = normale). */
    @Volatile var rate: Float = 1f
        set(value) {
            field = value
            if (ready) tts.setSpeechRate(value)
        }

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) return
        val result = tts.setLanguage(locale)
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            tts.setLanguage(Locale.getDefault())
        }
        voiceName?.let { name ->
            runCatching { tts.voices?.firstOrNull { it.name == name } }.getOrNull()?.let { tts.voice = it }
        }
        tts.setAudioAttributes(attributes)
        tts.setSpeechRate(rate)
        tts.setOnUtteranceProgressListener(
            object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = Unit
                override fun onDone(utteranceId: String?) = abandonFocus()

                @Suppress("OVERRIDE_DEPRECATION") // Méthode abstraite encore obligatoire.
                override fun onError(utteranceId: String?) = abandonFocus()

                override fun onError(utteranceId: String?, errorCode: Int) = abandonFocus()
            },
        )
        ready = true
        pending?.let { speak(it) }
        pending = null
    }

    /** [afterCurrent] : à la suite de l'annonce en cours au lieu de l'interrompre. */
    private var lastText: String? = null
    private var lastAtMs = 0L

    fun speak(text: String, afterCurrent: Boolean = false) {
        if (muted || text.isBlank()) return
        // Filet de sécurité : la même phrase n'est jamais répétée dans les 20 s.
        val now = android.os.SystemClock.elapsedRealtime()
        if (text == lastText && now - lastAtMs < REPEAT_GUARD_MS) return
        lastText = text
        lastAtMs = now
        if (!ready) {
            pending = if (afterCurrent) listOfNotNull(pending, text).joinToString(" ") else text
            return
        }
        requestFocus()
        tts.speak(text, if (afterCurrent) TextToSpeech.QUEUE_ADD else TextToSpeech.QUEUE_FLUSH, params, UTTERANCE_ID)
    }

    /** Demandé par l'utilisateur (toucher le bandeau) : dit même si la voix est coupée. */
    fun speakAlways(text: String) {
        if (!ready || text.isBlank()) return
        requestFocus()
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, params, UTTERANCE_ID)
    }

    fun shutdown() {
        ready = false
        tts.stop()
        tts.shutdown()
        runCatching { enhancer?.release() }
        abandonFocus()
    }

    private fun requestFocus() {
        audioManager?.requestAudioFocus(focusRequest)
    }

    private fun abandonFocus() {
        audioManager?.abandonAudioFocusRequest(focusRequest)
    }

    private companion object {
        const val UTTERANCE_ID = "masar"
        private const val REPEAT_GUARD_MS = 20_000L
    }
}
