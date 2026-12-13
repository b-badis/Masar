package com.masar.data.routing

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
internal data class ValhallaRouteRequest(
    val locations: List<ValhallaLocation>,
    val costing: String = "auto",
    @SerialName("costing_options") val costingOptions: Map<String, ValhallaAutoOptions> = emptyMap(),
    val alternates: Int,
    val language: String,
    val units: String = "kilometers",
    /** Zones à éviter (anneaux [lon, lat]) ; absent quand il n'y en a pas. */
    @SerialName("exclude_polygons") val excludePolygons: List<List<List<Double>>>? = null,
)

@Serializable
internal data class ValhallaOsrmRequest(
    val locations: List<ValhallaLocation>,
    val costing: String = "auto",
    @SerialName("costing_options") val costingOptions: Map<String, ValhallaAutoOptions> = emptyMap(),
    /** Format compatible OSRM : c'est lui qui contient les voies (intersections[].lanes). */
    val format: String = "osrm",
    val language: String,
    val units: String = "kilometers",
)

@Serializable
internal data class OsrmResponse(val routes: List<OsrmRoute> = emptyList())

@Serializable
internal data class OsrmRoute(val legs: List<OsrmLeg> = emptyList())

@Serializable
internal data class OsrmLeg(val steps: List<OsrmStep> = emptyList())

@Serializable
internal data class OsrmStep(
    val maneuver: OsrmManeuver = OsrmManeuver(),
    val intersections: List<OsrmIntersection> = emptyList(),
)

@Serializable
internal data class OsrmManeuver(val location: List<Double> = emptyList())

@Serializable
internal data class OsrmIntersection(val location: List<Double> = emptyList(), val lanes: List<OsrmLane> = emptyList())

@Serializable
internal data class OsrmLane(val indications: List<String> = emptyList(), val valid: Boolean = false)

@Serializable
internal data class ValhallaLocation(
    val lat: Double,
    val lon: Double,
    val heading: Int? = null,
    @SerialName("heading_tolerance") val headingTolerance: Int? = null,
    /** « break » : arrêt avec annonce d'arrivée ; « via » : passage sans arrêt. */
    val type: String? = null,
)

@Serializable
internal data class ValhallaAutoOptions(
    @SerialName("use_tolls") val useTolls: Double,
    @SerialName("use_highways") val useHighways: Double,
    @SerialName("use_ferry") val useFerry: Double,
)

@Serializable
internal data class ValhallaRouteResponse(
    val trip: ValhallaTrip? = null,
    val alternates: List<ValhallaAlternate> = emptyList(),
    @SerialName("error_code") val errorCode: Int? = null,
    val error: String? = null,
)

@Serializable
internal data class ValhallaAlternate(val trip: ValhallaTrip? = null)

@Serializable
internal data class ValhallaTrip(
    val legs: List<ValhallaLeg> = emptyList(),
    val summary: ValhallaSummary = ValhallaSummary(),
)

@Serializable
internal data class ValhallaLeg(val maneuvers: List<ValhallaManeuver> = emptyList(), val shape: String = "")

@Serializable
internal data class ValhallaSummary(
    val time: Double = 0.0,
    val length: Double = 0.0,
    @SerialName("has_toll") val hasToll: Boolean = false,
    @SerialName("has_highway") val hasHighway: Boolean = false,
    @SerialName("has_ferry") val hasFerry: Boolean = false,
)

@Serializable
internal data class ValhallaManeuver(
    val type: Int = 0,
    val instruction: String = "",
    @SerialName("verbal_transition_alert_instruction") val verbalAlert: String? = null,
    @SerialName("verbal_pre_transition_instruction") val verbalPre: String? = null,
    @SerialName("street_names") val streetNames: List<String> = emptyList(),
    val time: Double = 0.0,
    val length: Double = 0.0,
    @SerialName("begin_shape_index") val beginShapeIndex: Int = 0,
    @SerialName("roundabout_exit_count") val roundaboutExitCount: Int? = null,
    /** Panneau de sortie (autoroute) : numéro, directions. */
    val sign: ValhallaSign? = null,
)

@Serializable
internal data class ValhallaSign(
    @SerialName("exit_number_elements") val exitNumbers: List<ValhallaSignElement> = emptyList(),
    @SerialName("exit_toward_elements") val toward: List<ValhallaSignElement> = emptyList(),
    @SerialName("exit_branch_elements") val branch: List<ValhallaSignElement> = emptyList(),
)

@Serializable
internal data class ValhallaSignElement(val text: String = "")

@Serializable
internal data class ValhallaTraceRequest(
    @SerialName("encoded_polyline") val encodedPolyline: String,
    @SerialName("shape_match") val shapeMatch: String = "edge_walk",
    val costing: String = "auto",
    val filters: ValhallaTraceFilters = ValhallaTraceFilters(),
)

@Serializable
internal data class ValhallaTraceFilters(
    val attributes: List<String> = listOf(
        "edge.speed_limit",
        "edge.tunnel",
        "edge.lane_count",
        "edge.road_class",
        "edge.density",
        "edge.names",
        "edge.toll",
        "edge.length",
        "edge.begin_shape_index",
        "edge.end_shape_index",
        "edge.traffic_signal",
        "node.traffic_signal",
    ),
    val action: String = "include",
)

@Serializable
internal data class ValhallaTraceResponse(val edges: List<ValhallaEdge> = emptyList())

@Serializable
internal data class ValhallaEdge(
    /** Nombre (km/h), ou texte comme « unlimited » : d'où le type générique. */
    @SerialName("speed_limit") val speedLimit: JsonElement? = null,
    val tunnel: Boolean? = null,
    @SerialName("lane_count") val laneCount: Int? = null,
    /** motorway, trunk, primary… residential : sert à estimer la limitation quand OSM ne la donne pas. */
    @SerialName("road_class") val roadClass: String? = null,
    /** Densité de routes alentour (0 à 15) : au-delà de 5, on est en agglomération. */
    val density: Int? = null,
    val names: List<String> = emptyList(),
    val toll: Boolean? = null,
    /** Kilomètres. */
    val length: Double? = null,
    @SerialName("begin_shape_index") val beginShapeIndex: Int? = null,
    @SerialName("end_shape_index") val endShapeIndex: Int? = null,
    /** Feu tricolore au bout du tronçon, dans ce sens de circulation. */
    @SerialName("traffic_signal") val trafficSignal: Boolean? = null,
    @SerialName("end_node") val endNode: ValhallaNode? = null,
) {
    /** Le tronçon se termine à un feu (sur le carrefour ou juste avant, selon la saisie OpenStreetMap). */
    val endsAtSignal: Boolean get() = trafficSignal == true || endNode?.trafficSignal == true
}

@Serializable
internal data class ValhallaNode(@SerialName("traffic_signal") val trafficSignal: Boolean? = null)
