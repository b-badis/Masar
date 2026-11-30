package com.masar.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.masar.R

private val SignRed = Color(0xFFD32F2F)

/**
 * Panneau de limitation (masqué si la limitation est inconnue : jamais de valeur inventée, FEATURES D1)
 * et vitesse actuelle, en rouge en cas de dépassement (D2).
 */
@Composable
fun SpeedPanel(
    speedKmh: Int?,
    limitKmh: Int?,
    isOverSpeed: Boolean,
    modifier: Modifier = Modifier,
    /** Limitation probable (type de route), affichée en gris « ≈ 80 » quand la vraie est inconnue. */
    probableLimitKmh: Int? = null,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 6.dp,
        modifier = modifier,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(8.dp),
        ) {
            if (limitKmh != null) {
                val description = stringResource(R.string.speed_limit_description, limitKmh)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(56.dp)
                        .background(Color.White, CircleShape)
                        .border(6.dp, SignRed, CircleShape)
                        .semantics { contentDescription = description },
                ) {
                    Text(
                        text = limitKmh.toString(),
                        color = Color.Black,
                        fontWeight = FontWeight.Bold,
                        fontSize = 22.sp,
                    )
                }
            }
            if (limitKmh == null && probableLimitKmh != null) {
                val description = stringResource(R.string.speed_limit_probable_description, probableLimitKmh)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(56.dp)
                        .background(Color.White, CircleShape)
                        .border(4.dp, ProbableGrey, CircleShape)
                        .semantics { contentDescription = description },
                ) {
                    Text(
                        text = "≈" + probableLimitKmh,
                        color = ProbableText,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                    )
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(end = 6.dp)) {
                Text(
                    text = speedKmh?.toString() ?: "–",
                    color = if (isOverSpeed) SignRed else MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                    fontSize = 26.sp,
                )
                Text(
                    text = stringResource(R.string.speed_unit),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

/** Panneau « probable » : gris, pour ne pas le confondre avec une vraie limitation (texte à 7:1 sur blanc). */
private val ProbableGrey = Color(0xFF8A93A6)
private val ProbableText = Color(0xFF3F4A66)
