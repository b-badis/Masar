package com.masar.ui.places

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.masar.R
import com.masar.data.fuel.FuelType
import com.masar.data.fuel.fuelPrice
import com.masar.data.fuel.fuelUpdated
import com.masar.data.places.Poi
import com.masar.data.places.PoiCategory
import com.masar.data.prayer.AsrMadhab
import com.masar.data.prayer.PrayerMethod
import com.masar.data.prayer.PrayerTimesCalculator
import java.text.NumberFormat
import java.time.Duration
import java.time.Instant
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Réglages utiles à l'affichage des lieux : mon carburant, méthode de calcul des prières. */
data class PlaceDetailsContext(
    val fuelType: FuelType = FuelType.GAZOLE,
    val prayerMethod: PrayerMethod = PrayerMethod.AUTO,
    val asrMadhab: AsrMadhab = AsrMadhab.STANDARD,
)

/**
 * Ligne mise en avant sous le nom du lieu :
 * - station : « Gazole 1,729 € · E10 1,799 € · il y a 3 h » (mon carburant en premier) ;
 * - parking : « 1 h 4,70 € · 24 h 42,30 € » (tarifs officiels) ou le tarif horaire OSM ;
 * - mosquée : prochaine prière calculée au lieu de la mosquée, « Asr 14:32 (calculé) ».
 */
@Composable
fun placeExtras(poi: Poi, details: PlaceDetailsContext): String = when (poi.category) {
    PoiCategory.FUEL -> fuelLine(poi, details.fuelType)
    PoiCategory.PARKING -> parkingLine(poi)
    PoiCategory.MOSQUE -> mosqueLine(poi, details)
    else -> ""
}

@Composable
private fun fuelLine(poi: Poi, mine: FuelType): String {
    val context = LocalContext.current
    val format = NumberFormat.getNumberInstance().apply {
        minimumFractionDigits = 3
        maximumFractionDigits = 3
    }
    val order = listOf(mine) + FuelType.entries.filter { it != mine }
    val shown = order.mapNotNull { type -> poi.fuelPrice(type)?.let { type to it } }.take(MAX_FUELS)
    if (shown.isEmpty()) return ""
    val prices = shown.map { (type, price) ->
        stringResource(R.string.fuel_price, stringResource(type.label()), format.format(price))
    }
    val age = poi.fuelUpdated(shown.first().first)?.let { updated ->
        val elapsed = Duration.between(updated, Instant.now()).coerceAtLeast(Duration.ZERO)
        stringResource(
            R.string.fuel_updated,
            com.masar.ui.format.Formatters.duration(context, elapsed.seconds.toDouble()),
        )
    }
    return (prices + listOfNotNull(age)).joinToString(" · ")
}

@Composable
private fun parkingLine(poi: Poi): String {
    val format = NumberFormat.getNumberInstance().apply {
        minimumFractionDigits = 2
        maximumFractionDigits = 2
    }
    return listOfNotNull(
        poi.hourlyPrice?.let { stringResource(R.string.parking_price_1h, format.format(it)) },
        poi.tags["price:2h"]?.toDoubleOrNull()?.let { stringResource(R.string.parking_price_2h, format.format(it)) },
        poi.dailyPrice?.let { stringResource(R.string.parking_price_24h, format.format(it)) },
    ).joinToString(" · ")
}

@Composable
private fun mosqueLine(poi: Poi, details: PlaceDetailsContext): String {
    val now = ZonedDateTime.now()
    val method = details.prayerMethod.resolve(poi.location)
    val next = PrayerTimesCalculator.next(now, poi.location, method, details.asrMadhab) ?: return ""
    val time = next.time.toLocalTime().format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))
    return stringResource(R.string.mosque_next_prayer, stringResource(next.prayer.label()), time)
}

private const val MAX_FUELS = 3
