package com.masar.ui.app

import android.content.Context
import android.media.AudioManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Volume du téléphone (flux média, celui de la voix de guidage) : trop bas ? Logique pure, testée. */
object VolumeCheck {
    /** En dessous de 30 % du maximum, la voix se perd dans le bruit de la route. */
    const val LOW_SHARE = 0.3
    const val TARGET_SHARE = 0.6

    fun isLow(current: Int, max: Int): Boolean = max > 0 && current < max * LOW_SHARE

    /** Niveau proposé par « Monter le son » : 60 % du maximum, jamais moins que maintenant. */
    fun target(current: Int, max: Int): Int = maxOf(current, kotlin.math.ceil(max * TARGET_SHARE).toInt())
}

/** Au départ du guidage, prévient si le volume est trop bas et le monte sur demande. */
class VolumeAdvisor(context: Context) {
    private val audio = context.applicationContext.getSystemService(AudioManager::class.java)
    private val _low = MutableStateFlow(false)
    val low: StateFlow<Boolean> = _low.asStateFlow()

    fun check(voiceOn: Boolean) {
        val manager = audio ?: return
        _low.value = voiceOn &&
            VolumeCheck.isLow(
                manager.getStreamVolume(AudioManager.STREAM_MUSIC),
                manager.getStreamMaxVolume(AudioManager.STREAM_MUSIC),
            )
    }

    fun raise() {
        _low.value = false
        val manager = audio ?: return
        val max = manager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val current = manager.getStreamVolume(AudioManager.STREAM_MUSIC)
        runCatching {
            manager.setStreamVolume(
                AudioManager.STREAM_MUSIC,
                VolumeCheck.target(current, max),
                AudioManager.FLAG_SHOW_UI,
            )
        }
    }

    fun dismiss() {
        _low.value = false
    }
}
