package com.morched.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.morched.data.search.PlaceKind

/** Pastille indiquant le type de résultat (jamais la couleur seule : un symbole aussi). */
@Composable
fun PlaceIcon(kind: PlaceKind, modifier: Modifier = Modifier) {
    val symbol = when (kind) {
        PlaceKind.ADDRESS -> "⌂"
        PlaceKind.STREET -> "≡"
        PlaceKind.CITY -> "◉"
        PlaceKind.BUSINESS -> "€"
        PlaceKind.POI -> "★"
        PlaceKind.FAVORITE -> "♥"
        PlaceKind.HISTORY -> "↺"
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(40.dp)
            .background(MaterialTheme.colorScheme.secondary, CircleShape),
    ) {
        Text(symbol, color = MaterialTheme.colorScheme.onSecondary, style = MaterialTheme.typography.titleMedium)
    }
}
