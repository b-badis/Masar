package com.masar.data.traffic

import com.masar.core.geo.GeoPoint

/**
 * Bison Futé (tipi.bison-fute.gouv.fr, Licence Ouverte) : événements du réseau routier national au format
 * DATEX II v2 (SOAP). Lecture légère par expressions régulières (fichier de ~1,7 Mo, ~300 événements) :
 * type d'enregistrement, coordonnées, description, route, début et fin de validité.
 */
object BisonFuteParser {

    private val record = Regex(
        """<(?:\w+:)?situationRecord\b[^>]*?xsi:type="(?:\w+:)?(\w+)"[^>]*?id="([^"]+)"[^>]*>""" +
            """(.*?)</(?:\w+:)?situationRecord>""",
        RegexOption.DOT_MATCHES_ALL,
    )
    private val coordinates = Regex(
        """<(?:\w+:)?latitude>([-\d.]+)</(?:\w+:)?latitude>\s*<(?:\w+:)?longitude>([-\d.]+)</(?:\w+:)?longitude>""",
    )
    private val comment = Regex(
        """<(?:\w+:)?generalPublicComment>(.*?)</(?:\w+:)?generalPublicComment>""",
        RegexOption.DOT_MATCHES_ALL,
    )
    private val value = Regex("""<(?:\w+:)?value(?:\s[^>]*)?>(.*?)</(?:\w+:)?value>""", RegexOption.DOT_MATCHES_ALL)
    private val linkName = Regex(
        """<(?:\w+:)?value(?:\s[^>]*)?>([^<]+)</(?:\w+:)?value></(?:\w+:)?values></(?:\w+:)?descriptor>\s*""" +
            """<(?:\w+:)?tpegOtherPointDescriptorType>linkName<""",
    )
    private val start = Regex("""<(?:\w+:)?overallStartTime>([^<]+)<""")
    private val end = Regex("""<(?:\w+:)?overallEndTime>([^<]+)<""")
    private val laneManagement = Regex("""<(?:\w+:)?roadOrCarriagewayOrLaneManagementType>(\w+)<""")

    /** Numéros de route lisibles (A13, N165, D8, RN 7) ; les codes internes (« 75000C02 ») sont écartés. */
    private val roadNumber = Regex("""^(A|N|D|M|E|RN|RD)\s?\d{1,4}[A-Z]?$""")
    private const val MAX_DESCRIPTION = 200

    /** Mentions administratives sans intérêt pour le conducteur. */
    private val ignoredDescriptions = Regex("""^(Sur \d+ m|Arrêté\s.*)$""", RegexOption.IGNORE_CASE)

    fun parse(xml: String): List<TrafficIncident> = record.findAll(xml).mapNotNull { match ->
        val (type, id, body) = match.destructured
        val kind = kindOf(type, laneManagement.find(body)?.groupValues?.get(1)) ?: return@mapNotNull null
        val points = coordinates.findAll(body).mapNotNull { c ->
            runCatching { GeoPoint(c.groupValues[1].toDouble(), c.groupValues[2].toDouble()) }.getOrNull()
        }.distinct().toList()
        if (points.isEmpty()) return@mapNotNull null
        TrafficIncident(
            id = "bf:$id",
            kind = kind,
            points = points,
            description = description(body),
            road = linkName.find(body)?.groupValues?.get(1)?.trim()?.takeIf { roadNumber.matches(it) },
            delaySeconds = null,
            start = instant(start.find(body)?.groupValues?.get(1)),
            end = instant(end.find(body)?.groupValues?.get(1)),
            source = IncidentSource.BISON_FUTE,
        )
    }.toList()

    /** Commentaire de type « description », débarrassé des mentions administratives. */
    private fun description(body: String): String? = comment.findAll(body)
        .map { it.groupValues[1] }
        .firstOrNull { it.contains("commentType>description<") }
        ?.let { value.find(it)?.groupValues?.get(1) }
        ?.lines()?.map { it.trim() }
        ?.filter { it.isNotEmpty() && !ignoredDescriptions.matches(it) }
        ?.joinToString(" · ")
        ?.ifBlank { null }
        ?.let(::unescape)
        ?.let { if (it.length > MAX_DESCRIPTION) it.take(MAX_DESCRIPTION).substringBeforeLast(' ') + "…" else it }

    /** Types DATEX II retenus ; les messages généraux, déviations et limitations de vitesse sont ignorés. */
    private fun kindOf(type: String, management: String?): IncidentKind? = when (type) {
        "Accident" -> IncidentKind.ACCIDENT
        "VehicleObstruction" -> IncidentKind.BROKEN_DOWN_VEHICLE
        "GeneralObstruction", "EnvironmentalObstruction", "InfrastructureDamageObstruction" -> IncidentKind.HAZARD
        "MaintenanceWorks", "ConstructionWorks" -> IncidentKind.ROADWORKS
        "WeatherRelatedRoadConditions", "PoorEnvironmentConditions" -> IncidentKind.WEATHER
        "AbnormalTraffic" -> IncidentKind.JAM
        "RoadOrCarriagewayOrLaneManagement" -> when (management) {
            "roadClosed", "carriagewayClosures" -> IncidentKind.ROAD_CLOSED
            "laneClosures", "narrowLanes", "singleAlternateLineTraffic", "contraflow" -> IncidentKind.LANE_CLOSED
            else -> null
        }
        else -> null
    }

    private fun unescape(text: String) = text.replace("&apos;", "'").replace("&quot;", "\"")
        .replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")
}
