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
 * Synthèse vocale, prioritaire sur la musique : la musique baisse (ou se met en pause, au choix) pendant
 * l'annonce et revient seulement après la dernière phrase. Pendant un appel téléphonique, Masar se tait.
 * Doit être fermée avec [shutdown] à la fin du trajet (sinon le moteur TTS reste chargé en mémoire).
 */
class VoiceGuide(context: Context, private val locale: Locale) : TextToSpeech.OnInitListener {

    private val appContext = context.applicationContext
    private val audioManager = ContextCompat.getSystemService(appContext, AudioManager::class.java)
    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()
    private val duckRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(attributes)
        .build()

    /** Musique et podcasts en pause pendant l'annonce (réglage « Mettre la musique en pause »). */
    private val pauseRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        .setAudioAttributes(attributes)
        .build()

    @Volatile private var heldRequest: AudioFocusRequest? = null

    /** Vrai : la musique se met en pause pendant les annonces ; faux : elle baisse. */
    @Volatile var pauseMusic: () -> Boolean = { false }

    private val focus = VoiceFocus()

    /** Masar parle (l'écoute « OK Masar » attend la fin). */
    val isSpeaking: Boolean get() = focus.isSpeaking()
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private val release = Runnable { if (!focus.isSpeaking()) abandonFocus() }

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
                override fun onDone(utteranceId: String?) = finished(utteranceId)

                @Suppress("OVERRIDE_DEPRECATION") // Méthode abstraite encore obligatoire.
                override fun onError(utteranceId: String?) = finished(utteranceId)

                override fun onError(utteranceId: String?, errorCode: Int) = finished(utteranceId)

                override fun onStop(utteranceId: String?, interrupted: Boolean) = finished(utteranceId)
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
        // Au téléphone : pas d'annonce par-dessus la conversation (elle reste affichée à l'écran).
        if (inCall()) return
        say(text, flush = !afterCurrent)
    }

    /** Demandé par l'utilisateur (toucher le bandeau) : dit même si la voix est coupée. */
    fun speakAlways(text: String) {
        if (!ready || text.isBlank()) return
        say(text, flush = true)
    }

    private fun say(text: String, flush: Boolean) {
        handler.removeCallbacks(release)
        val id = focus.begin(flush)
        requestFocus()
        tts.speak(text, if (flush) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, params, id)
    }

    /** Dernière phrase finie : la musique revient après un court silence (pas de « pompage » entre deux annonces). */
    private fun finished(id: String?) {
        if (focus.end(id)) handler.postDelayed(release, RELEASE_DELAY_MS)
    }

    private fun inCall(): Boolean = when (audioManager?.mode) {
        AudioManager.MODE_IN_CALL, AudioManager.MODE_IN_COMMUNICATION -> true
        else -> false
    }

    fun shutdown() {
        ready = false
        tts.stop()
        tts.shutdown()
        runCatching { enhancer?.release() }
        handler.removeCallbacks(release)
        abandonFocus()
    }

    private fun requestFocus() {
        val wanted = if (pauseMusic()) pauseRequest else duckRequest
        val held = heldRequest
        if (held === wanted) return
        held?.let { audioManager?.abandonAudioFocusRequest(it) }
        audioManager?.requestAudioFocus(wanted)
        heldRequest = wanted
    }

    private fun abandonFocus() {
        heldRequest?.let { audioManager?.abandonAudioFocusRequest(it) }
        heldRequest = null
    }

    private companion object {
        const val RELEASE_DELAY_MS = 400L
        private const val REPEAT_GUARD_MS = 20_000L
    }
}
