@file:Suppress("MatchingDeclarationName")

package com.masar.ui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.masar.R
import com.masar.ui.components.IconBadge

/** Actions proposées pendant les premiers pas. */
data class OnboardingActions(
    val onAllowLocation: () -> Unit,
    val onSetHome: () -> Unit,
    val onSetWork: () -> Unit,
    val onOfflineData: () -> Unit,
    val onDone: () -> Unit,
)

/**
 * Premiers pas (3 écrans, une seule fois) : ce que fait Masar et la position, Maison et Travail, les données
 * hors ligne. Chaque étape peut être passée ; tout se retrouve ensuite dans les réglages.
 */
@Composable
fun OnboardingScreen(actions: OnboardingActions, modifier: Modifier = Modifier) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .padding(24.dp),
    ) {
        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when (step) {
                0 -> Step(
                    Icons.Rounded.Navigation,
                    R.string.onboarding_welcome_title,
                    R.string.onboarding_welcome_text,
                ) {
                    Button(
                        onClick = actions.onAllowLocation,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                    ) {
                        Text(stringResource(R.string.onboarding_allow_location))
                    }
                }
                1 -> Step(Icons.Rounded.Home, R.string.onboarding_places_title, R.string.onboarding_places_text) {
                    OutlinedButton(
                        onClick = actions.onSetHome,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                    ) {
                        Text(stringResource(R.string.onboarding_set_home))
                    }
                    OutlinedButton(
                        onClick = actions.onSetWork,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                    ) {
                        Text(stringResource(R.string.onboarding_set_work))
                    }
                }
                else -> Step(
                    Icons.Rounded.CloudDownload,
                    R.string.onboarding_offline_title,
                    R.string.onboarding_offline_text,
                ) {
                    OutlinedButton(
                        onClick = actions.onOfflineData,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                    ) {
                        Text(stringResource(R.string.offline_open))
                    }
                }
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
        ) {
            TextButton(onClick = actions.onDone, modifier = Modifier.testTag("onboarding_skip")) {
                Text(stringResource(R.string.onboarding_skip))
            }
            Spacer(Modifier.weight(1f))
            Dots(step)
            Spacer(Modifier.weight(1f))
            Button(onClick = { if (step < LAST_STEP) step++ else actions.onDone() }) {
                Text(stringResource(if (step < LAST_STEP) R.string.onboarding_next else R.string.onboarding_start))
            }
        }
    }
}

@Composable
private fun Step(icon: ImageVector, title: Int, text: Int, content: @Composable () -> Unit) {
    IconBadge(icon, size = 88.dp)
    Text(stringResource(title), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
    Text(
        stringResource(text),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
    content()
}

@Composable
private fun Dots(step: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        repeat(LAST_STEP + 1) { index ->
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(
                        if (index ==
                            step
                        ) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        },
                        CircleShape,
                    ),
            )
        }
    }
}

private const val LAST_STEP = 2
