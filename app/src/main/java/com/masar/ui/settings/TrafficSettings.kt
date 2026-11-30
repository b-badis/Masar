package com.masar.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.masar.R

/**
 * Clé TomTom (facultative) : avec elle, trafic en direct en France et en Tunisie ; sans elle, Bison Futé et les
 * chantiers de la Ville de Paris. La clé reste dans les préférences du téléphone (sauvegarde Android désactivée).
 */
@Composable
fun TrafficKeySection(savedKey: String, onSave: (String) -> Unit) {
    var key by rememberSaveable(savedKey) { mutableStateOfString(savedKey) }
    val uriHandler = LocalUriHandler.current
    val context = androidx.compose.ui.platform.LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(
                if (savedKey.isBlank()) R.string.traffic_open_data_active else R.string.traffic_tomtom_active,
            ),
            style = MaterialTheme.typography.bodyMedium,
        )
        OutlinedTextField(
            value = key,
            onValueChange = { key = it.trim() },
            label = { Text(stringResource(R.string.traffic_tomtom_key)) },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // Un toucher : la clé copiée sur le site de TomTom est collée et enregistrée.
            androidx.compose.material3.OutlinedButton(onClick = {
                clipboardText(context)?.let {
                    key = it
                    onSave(it)
                }
            }) { Text(stringResource(R.string.traffic_tomtom_paste)) }
            Button(onClick = { onSave(key) }, enabled = key != savedKey) { Text(stringResource(R.string.save)) }
            if (savedKey.isNotBlank()) {
                TextButton(onClick = {
                    key = ""
                    onSave("")
                }) { Text(stringResource(R.string.remove)) }
            }
        }
        Text(
            stringResource(R.string.traffic_tomtom_steps),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            stringResource(R.string.traffic_tomtom_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(onClick = {
            uriHandler.openUri(TOMTOM_SIGNUP)
        }) { Text(stringResource(R.string.traffic_tomtom_get_key)) }
    }
}

private const val TOMTOM_SIGNUP = "https://developer.tomtom.com/user/register"

/** Texte copié (la clé TomTom), sans espaces ; null si le presse-papiers est vide. */
private fun clipboardText(context: android.content.Context): String? {
    val clipboard = androidx.core.content.ContextCompat.getSystemService(
        context,
        android.content.ClipboardManager::class.java,
    ) ?: return null
    return clipboard.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)
        ?.toString()?.trim()?.takeIf { it.isNotEmpty() && !it.contains(' ') }
}

private fun mutableStateOfString(value: String) = androidx.compose.runtime.mutableStateOf(value)
