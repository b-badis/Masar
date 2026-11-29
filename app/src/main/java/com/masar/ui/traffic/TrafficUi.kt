package com.masar.ui.traffic

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CarCrash
import androidx.compose.material.icons.rounded.Construction
import androidx.compose.material.icons.rounded.Thunderstorm
import androidx.compose.material.icons.rounded.Traffic
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.masar.R
import com.masar.data.traffic.IncidentKind
import com.masar.data.traffic.IncidentSource

fun IncidentKind.icon(): ImageVector = when (this) {
    IncidentKind.ACCIDENT, IncidentKind.BROKEN_DOWN_VEHICLE -> Icons.Rounded.CarCrash
    IncidentKind.JAM -> Icons.Rounded.Traffic
    IncidentKind.ROADWORKS -> Icons.Rounded.Construction
    IncidentKind.ROAD_CLOSED, IncidentKind.LANE_CLOSED -> Icons.Rounded.Block
    IncidentKind.WEATHER -> Icons.Rounded.Thunderstorm
    IncidentKind.HAZARD -> Icons.Rounded.Warning
}

/** Rouge pour ce qui bloque ou ralentit fortement, orange pour le reste. */
fun IncidentKind.color(): Color = when (this) {
    IncidentKind.ACCIDENT, IncidentKind.ROAD_CLOSED, IncidentKind.JAM -> SevereRed
    else -> WarningOrange
}

private val SevereRed = Color(0xFFC62828)
private val WarningOrange = Color(0xFFE65100)

@Composable
fun IncidentKind.label(): String = stringResource(
    when (this) {
        IncidentKind.ACCIDENT -> R.string.incident_accident
        IncidentKind.JAM -> R.string.incident_jam
        IncidentKind.ROADWORKS -> R.string.incident_roadworks
        IncidentKind.ROAD_CLOSED -> R.string.incident_road_closed
        IncidentKind.LANE_CLOSED -> R.string.incident_lane_closed
        IncidentKind.HAZARD -> R.string.incident_hazard
        IncidentKind.WEATHER -> R.string.incident_weather
        IncidentKind.BROKEN_DOWN_VEHICLE -> R.string.incident_broken_down
    },
)

@Composable
fun IncidentSource.label(): String = stringResource(
    when (this) {
        IncidentSource.TOMTOM -> R.string.traffic_source_tomtom
        IncidentSource.BISON_FUTE -> R.string.traffic_source_bison_fute
        IncidentSource.PARIS -> R.string.traffic_source_paris
    },
)
