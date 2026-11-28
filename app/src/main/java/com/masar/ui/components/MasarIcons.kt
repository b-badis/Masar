package com.masar.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.CarCrash
import androidx.compose.material.icons.rounded.Construction
import androidx.compose.material.icons.rounded.EvStation
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocalAtm
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material.icons.rounded.LocalParking
import androidx.compose.material.icons.rounded.LocalPharmacy
import androidx.compose.material.icons.rounded.LocalPolice
import androidx.compose.material.icons.rounded.LocationCity
import androidx.compose.material.icons.rounded.Mosque
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.Signpost
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.Traffic
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Wc
import androidx.compose.material.icons.rounded.Weekend
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.masar.data.notes.RoadNoteType
import com.masar.data.places.PoiCategory
import com.masar.data.search.PlaceKind

fun PoiCategory.icon(): ImageVector = when (this) {
    PoiCategory.FUEL -> Icons.Rounded.LocalGasStation
    PoiCategory.PARKING -> Icons.Rounded.LocalParking
    PoiCategory.SUPERMARKET -> Icons.Rounded.ShoppingCart
    PoiCategory.BAKERY -> Icons.Rounded.Storefront
    PoiCategory.PHARMACY -> Icons.Rounded.LocalPharmacy
    PoiCategory.HOSPITAL -> Icons.Rounded.LocalHospital
    PoiCategory.MOSQUE -> Icons.Rounded.Mosque
    PoiCategory.REST_AREA -> Icons.Rounded.Weekend
    PoiCategory.FOOD -> Icons.Rounded.LocalCafe
    PoiCategory.ATM -> Icons.Rounded.LocalAtm
    PoiCategory.CHARGING -> Icons.Rounded.EvStation
    PoiCategory.TOILETS -> Icons.Rounded.Wc
}

fun RoadNoteType.icon(): ImageVector = when (this) {
    RoadNoteType.ACCIDENT -> Icons.Rounded.CarCrash
    RoadNoteType.WORKS -> Icons.Rounded.Construction
    RoadNoteType.DANGER -> Icons.Rounded.Warning
    RoadNoteType.POLICE -> Icons.Rounded.LocalPolice
    RoadNoteType.TRAFFIC_JAM -> Icons.Rounded.Traffic
    RoadNoteType.ROAD_CLOSED -> Icons.Rounded.Block
}

/** Couleur propre à chaque type de note (toujours accompagnée de l'icône et du texte). */
fun RoadNoteType.color(): Color = when (this) {
    RoadNoteType.ACCIDENT -> NoteRed
    RoadNoteType.WORKS -> NoteOrange
    RoadNoteType.DANGER -> NoteYellow
    RoadNoteType.POLICE -> NoteBlue
    RoadNoteType.TRAFFIC_JAM -> NotePink
    RoadNoteType.ROAD_CLOSED -> NoteGrey
}

private val NoteRed = Color(0xFFD32F2F)
private val NoteOrange = Color(0xFFF57C00)
private val NoteYellow = Color(0xFFF9A825)
private val NoteBlue = Color(0xFF1565C0)
private val NotePink = Color(0xFFC2185B)
private val NoteGrey = Color(0xFF455A64)

fun PlaceKind.icon(): ImageVector = when (this) {
    PlaceKind.ADDRESS -> Icons.Rounded.Home
    PlaceKind.STREET -> Icons.Rounded.Signpost
    PlaceKind.CITY -> Icons.Rounded.LocationCity
    PlaceKind.BUSINESS -> Icons.Rounded.Business
    PlaceKind.POI -> Icons.Rounded.Place
    PlaceKind.FAVORITE -> Icons.Rounded.Favorite
    PlaceKind.HISTORY -> Icons.Rounded.History
}

val ClockIcon: ImageVector get() = Icons.Rounded.AccessTime

/** Pastille ronde teintée avec une icône : le repère visuel des listes. */
@Composable
fun IconBadge(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    container: Color = MaterialTheme.colorScheme.secondaryContainer,
    content: Color = MaterialTheme.colorScheme.onSecondaryContainer,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .background(container, CircleShape),
    ) {
        Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(size * ICON_RATIO))
    }
}

private const val ICON_RATIO = 0.55f
