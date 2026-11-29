package com.masar.data.weather

import com.masar.core.geo.GeoPoint
import com.masar.core.network.execute
import java.io.IOException
import java.util.Locale
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

/** Temps qu'il fera, du plus calme au plus gênant pour conduire. */
enum class Sky { CLEAR, CLOUDY, DRIZZLE, RAIN, FOG, SNOW, ICE, STORM }

/** Prévision en un point du trajet, à l'heure où j'y passerai. */
data class WeatherAt(val point: GeoPoint, val epochSeconds: Long, val sky: Sky, val temperatureC: Double?)

/** Prévisions le long du trajet (quelques points) ; [worst] : la condition à signaler. */
data class RouteWeather(val points: List<WeatherAt>) {
    val arrival: WeatherAt? get() = points.lastOrNull()
    val worst: WeatherAt? get() = points.maxByOrNull { it.sky.ordinal }?.takeIf { it.sky >= Sky.RAIN }
}

/**
 * Open-Meteo (gratuit pour un usage non commercial, sans clé, données CC BY 4.0) : une seule requête
 * pour tous les points du trajet.
 */
class WeatherRepository(private val client: OkHttpClient, private val baseUrl: String = BASE_URL) {

    /** [stops] : points du trajet et heure de passage (secondes Unix). Null en cas d'échec (bonus discret). */
    suspend fun along(stops: List<Pair<GeoPoint, Long>>): RouteWeather? {
        if (stops.isEmpty()) return null
        val url = baseUrl.toHttpUrl().newBuilder()
            .addQueryParameter("latitude", stops.joinToString(",") { it.first.latitude.fmt() })
            .addQueryParameter("longitude", stops.joinToString(",") { it.first.longitude.fmt() })
            .addQueryParameter("hourly", "temperature_2m,weather_code")
            .addQueryParameter("forecast_days", "3")
            .addQueryParameter("timeformat", "unixtime")
            .build()
        return try {
            val response = client.execute(Request.Builder().url(url).build())
            if (!response.isSuccessful) null else parse(response.body, stops)
        } catch (ignored: IOException) {
            null
        } catch (ignored: SerializationException) {
            null
        } catch (ignored: IllegalArgumentException) {
            null
        }
    }

    internal fun parse(body: String, stops: List<Pair<GeoPoint, Long>>): RouteWeather {
        val root = json.parseToJsonElement(body)
        // Un seul point : un objet ; plusieurs : un tableau, dans l'ordre demandé.
        val forecasts: List<JsonElement> = if (root is JsonArray) root else listOf(root)
        val points = forecasts.zip(stops).mapNotNull { (forecast, stop) -> forecastAt(forecast.jsonObject, stop) }
        return RouteWeather(points)
    }

    private fun forecastAt(forecast: JsonObject, stop: Pair<GeoPoint, Long>): WeatherAt? {
        val hourly = forecast["hourly"]?.jsonObject ?: return null
        val times = hourly["time"]?.jsonArray?.mapNotNull { it.jsonPrimitive.longOrNull } ?: return null
        val index = times.indices.minByOrNull { kotlin.math.abs(times[it] - stop.second) } ?: return null
        if (kotlin.math.abs(times[index] - stop.second) > MAX_GAP_S) return null
        val code = hourly["weather_code"]?.jsonArray?.getOrNull(index)?.jsonPrimitive?.doubleOrNull?.toInt()
            ?: return null
        val temperature = hourly["temperature_2m"]?.jsonArray?.getOrNull(index)?.jsonPrimitive?.doubleOrNull
        return WeatherAt(stop.first, times[index], skyOf(code), temperature)
    }

    companion object {
        const val BASE_URL = "https://api.open-meteo.com/v1/forecast"
        private const val MAX_GAP_S = 2 * 3_600L
        private val json = Json { ignoreUnknownKeys = true }

        /** Codes météo de l'OMM (WMO 4677), utilisés par Open-Meteo. */
        @Suppress("MagicNumber")
        fun skyOf(code: Int): Sky = when (code) {
            0, 1 -> Sky.CLEAR
            2, 3 -> Sky.CLOUDY
            45, 48 -> Sky.FOG
            51, 53, 55 -> Sky.DRIZZLE
            56, 57, 66, 67 -> Sky.ICE
            61, 63, 65, 80, 81, 82 -> Sky.RAIN
            71, 73, 75, 77, 85, 86 -> Sky.SNOW
            95, 96, 99 -> Sky.STORM
            else -> Sky.CLOUDY
        }

        private fun Double.fmt(): String = String.format(Locale.ROOT, "%.3f", this)
    }
}
