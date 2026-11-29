package com.masar.ui.places

import androidx.annotation.StringRes
import com.masar.R
import com.masar.data.notes.RoadNoteType
import com.masar.data.places.PoiCategory
import com.masar.data.prayer.Prayer

@StringRes
fun PoiCategory.label(): Int = when (this) {
    PoiCategory.FUEL -> R.string.category_fuel
    PoiCategory.PARKING -> R.string.category_parking
    PoiCategory.SUPERMARKET -> R.string.category_supermarket
    PoiCategory.BAKERY -> R.string.category_bakery
    PoiCategory.PHARMACY -> R.string.category_pharmacy
    PoiCategory.HOSPITAL -> R.string.category_hospital
    PoiCategory.MOSQUE -> R.string.category_mosque
    PoiCategory.REST_AREA -> R.string.category_rest_area
    PoiCategory.FOOD -> R.string.category_food
    PoiCategory.ATM -> R.string.category_atm
    PoiCategory.CHARGING -> R.string.category_charging
    PoiCategory.TOILETS -> R.string.category_toilets
}

/** Symbole affiché avec la catégorie (jamais la couleur seule). */
fun PoiCategory.symbol(): String = when (this) {
    PoiCategory.FUEL -> "⛽"
    PoiCategory.PARKING -> "P"
    PoiCategory.SUPERMARKET -> "🛒"
    PoiCategory.BAKERY -> "🥖"
    PoiCategory.PHARMACY -> "✚"
    PoiCategory.HOSPITAL -> "H"
    PoiCategory.MOSQUE -> "🕌"
    PoiCategory.REST_AREA -> "🅿"
    PoiCategory.FOOD -> "☕"
    PoiCategory.ATM -> "€"
    PoiCategory.CHARGING -> "⚡"
    PoiCategory.TOILETS -> "WC"
}

@StringRes
fun RoadNoteType.label(): Int = when (this) {
    RoadNoteType.ACCIDENT -> R.string.note_accident
    RoadNoteType.WORKS -> R.string.note_works
    RoadNoteType.DANGER -> R.string.note_danger
    RoadNoteType.POLICE -> R.string.note_police
    RoadNoteType.TRAFFIC_JAM -> R.string.note_traffic_jam
    RoadNoteType.ROAD_CLOSED -> R.string.note_road_closed
}

fun RoadNoteType.symbol(): String = when (this) {
    RoadNoteType.ACCIDENT -> "💥"
    RoadNoteType.WORKS -> "🚧"
    RoadNoteType.DANGER -> "⚠"
    RoadNoteType.POLICE -> "👮"
    RoadNoteType.TRAFFIC_JAM -> "🚗"
    RoadNoteType.ROAD_CLOSED -> "⛔"
}

@StringRes
fun Prayer.label(): Int = when (this) {
    Prayer.FAJR -> R.string.prayer_fajr
    Prayer.SUNRISE -> R.string.prayer_sunrise
    Prayer.DHUHR -> R.string.prayer_dhuhr
    Prayer.ASR -> R.string.prayer_asr
    Prayer.MAGHRIB -> R.string.prayer_maghrib
    Prayer.ISHA -> R.string.prayer_isha
}

/** Catégories proposées depuis la recherche et pendant le guidage, dans l'ordre d'usage. */
val ALONG_ROUTE_CATEGORIES = listOf(
    PoiCategory.FUEL,
    PoiCategory.MOSQUE,
    PoiCategory.SUPERMARKET,
    PoiCategory.BAKERY,
    PoiCategory.PHARMACY,
    PoiCategory.HOSPITAL,
    PoiCategory.REST_AREA,
    PoiCategory.FOOD,
    PoiCategory.ATM,
    PoiCategory.CHARGING,
    PoiCategory.TOILETS,
)

val AROUND_CATEGORIES = listOf(PoiCategory.PARKING) + ALONG_ROUTE_CATEGORIES

fun com.masar.data.fuel.FuelType.label(): Int = when (this) {
    com.masar.data.fuel.FuelType.GAZOLE -> R.string.fuel_gazole
    com.masar.data.fuel.FuelType.E10 -> R.string.fuel_e10
    com.masar.data.fuel.FuelType.SP95 -> R.string.fuel_sp95
    com.masar.data.fuel.FuelType.SP98 -> R.string.fuel_sp98
    com.masar.data.fuel.FuelType.E85 -> R.string.fuel_e85
    com.masar.data.fuel.FuelType.GPLC -> R.string.fuel_gplc
}
