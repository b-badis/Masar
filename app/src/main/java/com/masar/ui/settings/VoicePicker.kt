package com.masar.ui.settings

import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.masar.R
import com.masar.navigation.InstructionLanguage

/**
 * Choix de la voix de guidage parmi celles installées pour la langue (dont les voix « naturelles » de Google) :
 * un toucher fait entendre un exemple, « Choisir » garde la voix.
 */
@Composable
internal fun VoicePicker(selected: String?, onSelect: (String?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Text(
        stringResource(if (selected == null) R.string.settings_voice_default else R.string.settings_voice_custom),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        Text(stringResource(R.string.settings_voice_choose))
    }
    if (open) {
        VoiceDialog(selected, onDismiss = { open = false }, onSelect = {
            onSelect(it)
            open = false
        })
    }
}

@Composable
private fun VoiceDialog(selected: String?, onDismiss: () -> Unit, onSelect: (String?) -> Unit) {
    val context = LocalContext.current
    var voices by remember { mutableStateOf<List<Voice>>(emptyList()) }
    var current by remember { mutableStateOf(selected) }
    val sample = stringResource(R.string.settings_voice_sample)
    val tts = remember {
        arrayOfNulls<TextToSpeech>(1).also { holder ->
            holder[0] = TextToSpeech(context.applicationContext) { status ->
                val engine = holder[0] ?: return@TextToSpeech
                if (status != TextToSpeech.SUCCESS) return@TextToSpeech
                val language = InstructionLanguage.locale().language
                voices = runCatching { engine.voices.orEmpty() }.getOrDefault(emptySet())
                    .filter { it.locale.language == language && !it.features.contains("notInstalled") }
                    .sortedWith(compareByDescending<Voice> { it.quality }.thenBy { it.isNetworkConnectionRequired })
                    .take(MAX_VOICES)
            }
        }
    }
    DisposableEffect(Unit) { onDispose { tts[0]?.shutdown() } }
    fun play(voice: Voice?) {
        val engine = tts[0] ?: return
        if (voice != null) engine.voice = voice else engine.language = InstructionLanguage.locale()
        engine.speak(sample, TextToSpeech.QUEUE_FLUSH, null, "sample")
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_voice_choose)) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
            ) {
                VoiceOption(stringResource(R.string.settings_voice_default), current == null) {
                    current = null
                    play(null)
                }
                voices.forEachIndexed { i, voice ->
                    val label = voiceLabel(voice, i + 1)
                    VoiceOption(label, current == voice.name) {
                        current = voice.name
                        play(voice)
                    }
                }
                if (voices.isEmpty()) {
                    Text(stringResource(R.string.settings_voice_none), style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSelect(current) }) { Text(stringResource(R.string.settings_voice_keep)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun voiceLabel(voice: Voice, number: Int): String {
    val name = stringResource(
        if (voice.isNetworkConnectionRequired) R.string.settings_voice_online else R.string.settings_voice_n,
        number,
    )
    val quality = stringResource(R.string.settings_voice_hq)
    return if (voice.quality >= Voice.QUALITY_HIGH) "$name · $quality" else name
}

@Composable
private fun VoiceOption(label: String, selected: Boolean, onClick: () -> Unit) {
    androidx.compose.material3.FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
    )
}

private const val MAX_VOICES = 12
