package com.masar.data.external

import com.masar.core.geo.GeoPoint
import java.util.Locale

/**
 * Texte pour partager un point de la carte (WhatsApp, SMS…) : nom, adresse, et un lien de carte que tout
 * téléphone sait ouvrir, Masar compris. Le partage ne se fait qu'à la demande de l'utilisateur.
 */
object PointShare {
    /** Lien de carte : coordonnées à 6 décimales (~10 cm), séparateur décimal toujours « . ». */
    fun link(point: GeoPoint): String =
        String.format(Locale.ROOT, "https://maps.google.com/?q=%.6f,%.6f", point.latitude, point.longitude)

    fun text(name: String?, address: String?, point: GeoPoint): String = listOfNotNull(
        name?.trim()?.ifEmpty { null },
        address?.trim()?.ifEmpty { null }?.takeIf { it != name?.trim() },
        link(point),
    ).joinToString("\n")
}
