package com.masar.data.external

import com.masar.core.geo.GeoPoint
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

/** Destination reçue d'une autre application (FEATURES M2, M3, M6). */
sealed interface ExternalDestination {
    /** Coordonnées précises (lien geo:, lien de carte avec position). */
    data class Coordinates(val point: GeoPoint, val label: String?) : ExternalDestination

    /** Texte à chercher (adresse dans un message, fiche Doctolib, lien avec « q=… »). */
    data class Query(val text: String) : ExternalDestination

    /** Lien court (maps.app.goo.gl…) à suivre pour obtenir l'adresse finale. */
    data class ShortLink(val url: String) : ExternalDestination
}

/**
 * Lecture des liens et textes partagés (logique pure, testée unitairement).
 * Ne lève jamais d'exception : une entrée illisible donne null.
 */
@Suppress("TooManyFunctions")
object ExternalDestinationParser {

    private val GEO_COORDS = Regex("""^geo:(-?\d+(?:\.\d+)?),(-?\d+(?:\.\d+)?)""")
    private val AT_COORDS = Regex("""@(-?\d{1,2}\.\d+),(-?\d{1,3}\.\d+)""")
    private val PAIR_COORDS = Regex("""^\s*(-?\d{1,2}\.\d+)\s*,\s*(-?\d{1,3}\.\d+)\s*$""")
    private val URL = Regex("""https?://\S+""")

    /**
     * Lien court Google Maps reconnu au nom d'hôte exact (pas « contient ») : une adresse piégée qui citerait
     * maps.app.goo.gl ailleurs ne fait pas appeler un autre site par le téléphone.
     */
    internal fun isShortLink(url: String): Boolean {
        val uri = runCatching { java.net.URI(url.trim()) }.getOrNull() ?: return false
        if (uri.scheme?.lowercase() != "https" && uri.scheme?.lowercase() != "http") return false
        val host = uri.host?.lowercase() ?: return false
        return host == "maps.app.goo.gl" || (host == "goo.gl" && uri.path.orEmpty().startsWith("/maps"))
    }

    /** Ligne qui ressemble à une adresse : un code postal à 4 (Tunisie) ou 5 (France) chiffres suivi d'une ville. */
    private val POSTAL_LINE = Regex("""\b\d{4,5}\s+\p{L}[\p{L}\s'\-]+""")
    private val STREET_WORDS = Regex(
        """\b(rue|avenue|av\.|bd|boulevard|chemin|place|allée|impasse|route|quai|cours|nahj|شارع|نهج)\b""",
        RegexOption.IGNORE_CASE,
    )
    private const val MAX_TEXT_LENGTH = 500
    private const val MAX_ADDRESS_LINES = 3
    private val SINGLE_LINE_LENGTH = 3..120

    fun fromUri(uri: String): ExternalDestination? {
        val trimmed = uri.trim()
        return when {
            trimmed.startsWith("geo:", ignoreCase = true) -> parseGeo(trimmed)
            trimmed.startsWith("google.navigation:", ignoreCase = true) ->
                queryParam(trimmed.substringAfter(":"), "q")?.let { coordinatesOrQuery(it, null) }
            trimmed.startsWith("http", ignoreCase = true) -> parseMapUrl(trimmed)
            else -> null
        }
    }

    /** Texte partagé : lien de carte, coordonnées, ou adresse extraite du texte. */
    fun fromSharedText(text: String): ExternalDestination? {
        val content = text.take(MAX_TEXT_LENGTH).trim().ifEmpty { return null }
        URL.find(content)?.value?.let { url -> parseMapUrl(url)?.let { return it } }
        PAIR_COORDS.matchEntire(content)?.let { return coordinatesOrQuery(content, null) }
        return extractAddress(content)?.let { ExternalDestination.Query(it) }
    }

    /** Pour le presse-papiers : seulement si le texte ressemble vraiment à une adresse. */
    fun looksLikeAddress(text: String): Boolean {
        val content = text.trim()
        if (content.isEmpty() || content.length > MAX_TEXT_LENGTH) return false
        return POSTAL_LINE.containsMatchIn(content) ||
            (STREET_WORDS.containsMatchIn(content) && content.any { it.isDigit() })
    }

    internal fun extractAddress(text: String): String? {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val postalIndex = lines.indexOfFirst { POSTAL_LINE.containsMatchIn(it) }
        if (postalIndex >= 0) {
            // L'adresse tient souvent sur 2 lignes : « 12 rue X » puis « 75001 Paris ».
            val start = (postalIndex - 1).coerceAtLeast(0)
            val candidate = lines.subList(start, postalIndex + 1)
                .filter { STREET_WORDS.containsMatchIn(it) || POSTAL_LINE.containsMatchIn(it) || it.any(Char::isDigit) }
            return candidate.take(MAX_ADDRESS_LINES).joinToString(", ").ifEmpty { null }
        }
        return lines.firstOrNull { STREET_WORDS.containsMatchIn(it) }
            ?: lines.singleOrNull()?.takeIf { it.length in SINGLE_LINE_LENGTH }
    }

    private fun parseGeo(uri: String): ExternalDestination? {
        val query = queryParam(uri.substringAfter("?", ""), "q")
        val match = GEO_COORDS.find(uri)
        val point = match?.let { point(it.groupValues[1], it.groupValues[2]) }
        // geo:0,0?q=adresse : pas de coordonnées, seulement une adresse.
        if (point != null && !(point.latitude == 0.0 && point.longitude == 0.0)) {
            val label = query?.substringAfter("(", "")?.substringBefore(")")?.ifEmpty { null }
            return ExternalDestination.Coordinates(point, label)
        }
        return query?.let {
            coordinatesOrQuery(it.substringBefore("("), it.substringAfter("(", "").substringBefore(")"))
        }
    }

    @Suppress("ReturnCount", "CyclomaticComplexMethod") // Une branche par format de lien.
    private fun parseMapUrl(url: String): ExternalDestination? {
        val lower = url.lowercase()
        if (isShortLink(url)) return ExternalDestination.ShortLink(url)
        val isMap = lower.contains("google.") &&
            lower.contains("map") ||
            lower.contains("openstreetmap.org") ||
            lower.contains("waze.com") ||
            lower.contains("maps.apple.com")
        if (!isMap) return null
        val query = url.substringAfter("?", "")
        queryParam(query, "daddr")?.let { return coordinatesOrQuery(it, null) }
        queryParam(query, "destination")?.let { return coordinatesOrQuery(it, null) }
        queryParam(query, "ll")?.let { coordinatesOrQuery(it, null)?.let { d -> return d } }
        queryParam(query, "q")?.let { return coordinatesOrQuery(it, null) }
        AT_COORDS.find(url)?.let { m ->
            point(m.groupValues[1], m.groupValues[2])?.let {
                return ExternalDestination.Coordinates(it, placeName(url))
            }
        }
        placeName(url)?.let { return ExternalDestination.Query(it) }
        return null
    }

    /** Nom du lieu dans les liens « /maps/place/Nom+du+lieu/@… ». */
    private fun placeName(url: String): String? =
        url.substringAfter("/place/", "").substringBefore("/").ifEmpty { null }?.let { decode(it) }

    private fun coordinatesOrQuery(value: String, label: String?): ExternalDestination? {
        val decoded = decode(value).trim().ifEmpty { return null }
        PAIR_COORDS.matchEntire(decoded)?.let { m ->
            point(m.groupValues[1], m.groupValues[2])?.let {
                return ExternalDestination.Coordinates(it, label?.ifEmpty { null })
            }
        }
        return ExternalDestination.Query(decoded)
    }

    private fun queryParam(query: String, name: String): String? = query.split("&")
        .firstOrNull { it.substringBefore("=").equals(name, ignoreCase = true) }
        ?.substringAfter("=", "")
        ?.ifEmpty { null }

    private fun decode(value: String): String =
        runCatching { URLDecoder.decode(value, StandardCharsets.UTF_8.name()) }.getOrDefault(value)

    private fun point(lat: String, lon: String): GeoPoint? {
        val latitude = lat.toDoubleOrNull() ?: return null
        val longitude = lon.toDoubleOrNull() ?: return null
        return runCatching { GeoPoint(latitude, longitude) }.getOrNull()
    }
}
