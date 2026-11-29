package com.masar.data.places

import com.masar.core.geo.GeoPoint

/** Catégories de lieux (docs/FEATURES.md, O1 à O5). Le filtre est exprimé en requête Overpass. */
enum class PoiCategory(val overpassFilters: List<String>) {
    FUEL(listOf("[amenity=fuel]")),
    PARKING(listOf("[amenity=parking]")),
    SUPERMARKET(listOf("[shop=supermarket]")),
    BAKERY(listOf("[shop=bakery]")),
    PHARMACY(listOf("[amenity=pharmacy]")),
    HOSPITAL(listOf("[amenity=hospital]")),
    MOSQUE(listOf("[amenity=place_of_worship][religion=muslim]")),
    REST_AREA(listOf("[highway=rest_area]", "[highway=services]")),
    FOOD(listOf("[amenity~\"^(cafe|restaurant|fast_food)$\"]")),
    ATM(listOf("[amenity=atm]")),
    CHARGING(listOf("[amenity=charging_station]")),
    TOILETS(listOf("[amenity=toilets]")),
}

data class Poi(
    val id: Long,
    val category: PoiCategory,
    val name: String?,
    val location: GeoPoint,
    val tags: Map<String, String>,
) {
    val brand: String? get() = tags["brand"] ?: tags["operator"]
    val openingHours: String? get() = tags["opening_hours"]

    /** Hôpital avec service d'urgences (O4). */
    val hasEmergency: Boolean get() = tags["emergency"] == "yes"

    val isFree: Boolean? get() = when (tags["fee"]) {
        "no" -> true
        "yes" -> false
        else -> null
    }

    /** Tarif horaire en euros quand OpenStreetMap le donne (« charge=2.40 EUR/hour », « 3 €/h »…). */
    val hourlyPrice: Double? get() = tags["price:1h"]?.toDoubleOrNull() ?: PriceParser.eurosPerHour(tags["charge"])

    /** Tarif 24 h (bases officielles de stationnement, via les packs hors ligne). */
    val dailyPrice: Double? get() = tags["price:24h"]?.toDoubleOrNull()

    val website: String? get() = (tags["website"] ?: tags["contact:website"])?.takeIf { it.startsWith("http") }

    val capacity: Int? get() = tags["capacity"]?.toIntOrNull()
    val maxHeight: String? get() = tags["maxheight"]

    /** Hauteur maximale en mètres (« 1.90 », « 1,9 m », « 2 ») ; null si inconnue. */
    val maxHeightMeters: Double? get() = maxHeight?.let { Regex("""(\d+(?:[.,]\d+)?)""").find(it)?.groupValues?.get(1) }
        ?.replace(',', '.')?.toDoubleOrNull()

    /** Accessible à un véhicule de [heightM] mètres (hauteur inconnue : on ne l'exclut pas). */
    fun fitsHeight(heightM: Double?): Boolean = heightM == null || (maxHeightMeters ?: Double.MAX_VALUE) >= heightM
    val parkingType: String? get() = tags["parking"]
    val hasWheelchairAccess: Boolean get() = tags["wheelchair"] == "yes" ||
        tags["capacity:disabled"]?.let { it != "0" && it != "no" } == true
}

/** Lecture des tarifs OSM les plus courants ; null si le format n'est pas reconnu (tarifs par paliers…). */
object PriceParser {
    private val pattern = Regex(
        """(?:(?:EUR|€)\s*)?(\d+(?:[.,]\d{1,2})?)\s*(?:EUR|€|TND|DT)?\s*/\s*(?:h|hr|hour|heure)\b""",
        RegexOption.IGNORE_CASE,
    )

    fun eurosPerHour(charge: String?): Double? {
        val text = charge ?: return null
        return pattern.find(text)?.groupValues?.get(1)?.replace(',', '.')?.toDoubleOrNull()
    }
}
