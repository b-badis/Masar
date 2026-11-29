package com.masar.data.traffic

import com.masar.core.geo.GeoPoint
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Ville de Paris, jeu « chantiers-perturbants » (Open Data, Licence ODbL) : chantiers gênant la circulation. */
object ParisWorksParser {

    private val json = Json { ignoreUnknownKeys = true }
    private val paris = ZoneId.of("Europe/Paris")

    fun parse(text: String): List<TrafficIncident> = json.parseToJsonElement(text).jsonArray.mapNotNull(::works)

    private fun point(element: JsonElement?): GeoPoint? {
        val point = (element as? kotlinx.serialization.json.JsonObject) ?: return null
        val lat = point["lat"]?.jsonPrimitive?.doubleOrNull
        val lon = point["lon"]?.jsonPrimitive?.doubleOrNull
        return if (lat == null || lon == null) null else runCatching { GeoPoint(lat, lon) }.getOrNull()
    }

    private fun works(element: JsonElement): TrafficIncident? {
        val row = element.jsonObject
        fun field(name: String) = row[name]?.jsonPrimitive?.contentOrNull?.takeIf { it != "None" && it.isNotBlank() }
        val location = point(row["geo_point_2d"]) ?: return null
        val impact = field("impact_circulation")
        return TrafficIncident(
            id = "paris:" + (field("identifiant") ?: location.toString()),
            kind = if (impact == "BARRAGE_TOTAL") IncidentKind.ROAD_CLOSED else IncidentKind.ROADWORKS,
            points = listOf(location),
            description = listOfNotNull(field("description"), field("impact_circulation_detail"))
                .joinToString(" · ").ifBlank { null },
            road = field("voie")?.removeSuffix("_")?.trim(),
            delaySeconds = null,
            start = field("date_debut")?.let {
                runCatching { LocalDate.parse(it).atStartOfDay(paris).toInstant() }.getOrNull()
            },
            // Fin incluse : le chantier court jusqu'au soir du dernier jour.
            end = field("date_fin")?.let {
                runCatching { LocalDate.parse(it).plusDays(1).atStartOfDay(paris).toInstant() }.getOrNull()
            },
            source = IncidentSource.PARIS,
        )
    }
}
