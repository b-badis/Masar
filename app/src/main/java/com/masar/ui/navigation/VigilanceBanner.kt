package com.masar.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.masar.R
import com.masar.navigation.Vigilance
import com.masar.ui.format.Formatters
import com.masar.ui.theme.GuidanceColors

/** Jaune de vigilance, le même que la zone sur la carte ; texte presque noir (contraste 11:1). */
private val VigilanceColor = Color(0xFFFFC107)
private val VigilanceInk = Color(0xFF212121)

/**
 * Zone de vigilance (FEATURES G1), présentée comme une alerte radar : à l'approche (« dans 600 m »), puis
 * dans la zone (« encore 1,2 km », barre de progression), avec la limitation. Jamais la position d'un radar,
 * ni le mot « radar ». En rouge si je dépasse la limitation.
 */
@Composable
fun VigilanceBanner(vigilance: Vigilance, overSpeed: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val detail = if (vigilance.inside) {
        stringResource(R.string.navigation_vigilance_left, Formatters.distance(context, vigilance.remainingMeters))
    } else {
        stringResource(R.string.navigation_vigilance_ahead, Formatters.distance(context, vigilance.aheadMeters))
    }
    val alert = overSpeed && vigilance.inside
    val content = if (alert) Color.White else VigilanceInk
    Surface(
        color = if (alert) GuidanceColors.Alert else VigilanceColor,
        shape = RoundedCornerShape(20.dp),
        shadowElevation = 6.dp,
        modifier = modifier,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(36.dp).background(content.copy(alpha = 0.2f), CircleShape),
            ) {
                Icon(Icons.Rounded.Visibility, contentDescription = null, tint = content)
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    stringResource(R.string.navigation_danger_zone),
                    color = content,
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(detail, color = content, style = MaterialTheme.typography.bodyMedium)
                if (vigilance.inside) {
                    LinearProgressIndicator(
                        progress = { vigilance.done },
                        color = content,
                        trackColor = content.copy(alpha = 0.3f),
                        modifier = Modifier.width(120.dp).padding(top = 4.dp),
                    )
                }
            }
            vigilance.limitKmh?.let { LimitSign(it) }
        }
    }
}

/** Panneau de limitation (cercle rouge), même hors de la zone : la vitesse à respecter. */
@Composable
private fun LimitSign(limitKmh: Int) {
    val description = stringResource(R.string.navigation_vigilance_limit, limitKmh)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(44.dp)
            .background(Color.White, CircleShape)
            .border(4.dp, GuidanceColors.Alert, CircleShape)
            .semantics { contentDescription = description },
    ) {
        Text(
            "$limitKmh",
            color = Color.Black,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.titleMedium,
        )
    }
}
