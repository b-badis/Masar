package com.morched.data.search

import com.morched.core.geo.GeoPoint
import kotlinx.serialization.Serializable

@Serializable
enum class PlaceKind { ADDRESS, STREET, CITY, BUSINESS, POI, FAVORITE, HISTORY }

@Serializable
data class SerializablePoint(val lat: Double, val lon: Double) {
    fun toGeoPoint() = GeoPoint(latitude = lat, longitude = lon)
}

@Serializable
data class Place(val name: String, val address: String, val point: SerializablePoint, val kind: PlaceKind) {
    val location: GeoPoint get() = point.toGeoPoint()

    companion object {
        fun of(name: String, address: String, location: GeoPoint, kind: PlaceKind) = Place(
            name = name,
            address = address,
            point = SerializablePoint(location.latitude, location.longitude),
            kind = kind,
        )
    }
}

/** Une source de recherche (BAN, Photon, annuaire des entreprises…). Peut lever IOException. */
interface PlaceSource {
    suspend fun search(query: String, near: GeoPoint?): List<Place>
}
