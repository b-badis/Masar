package com.masar.ui.map

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import androidx.core.graphics.createBitmap
import androidx.core.graphics.toColorInt
import com.masar.core.geo.GeoMath
import com.masar.core.geo.GeoPoint
import com.masar.data.places.Poi
import com.masar.data.places.PoiCategory
import com.masar.data.traffic.IncidentKind
import com.masar.data.traffic.TrafficIncident
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import org.maplibre.geojson.Polygon

/*
 * Calques ajoutés au fond de carte :
 * - flèche de la prochaine manœuvre, dessinée sur la route comme dans Waze ;
 * - circulation : tronçons ralentis en rouge / orange et icônes d'événements ;
 * - lieux en icônes (P, pompe, mosquée…) avec leur prix (parking à l'heure, mon carburant).
 */

private const val MANEUVER_SOURCE = "masar-maneuver"
private const val VIGILANCE_SOURCE = "masar-vigilance"
private const val ZFE_SOURCE = "masar-zfe"
private const val ZFE_COLOR = "#D32F2F"
private const val MIN_RING = 3
private const val VIGILANCE_START_SOURCE = "masar-vigilance-start"
private const val VIGILANCE_IMAGE = "masar-vigilance-eye"
private const val VIGILANCE_BAND_LAYER = "masar-vigilance-band"

/**
 * Jaune de vigilance (comme la « vigilance jaune ») : à l'opposé du bleu de l'itinéraire, il ressort de jour
 * comme de nuit ; ambre le jour (fond clair), jaune vif la nuit.
 */
internal const val VIGILANCE = "#FFC107"
internal const val VIGILANCE_NIGHT = "#FFD600"
private const val VIGILANCE_INK = "#212121"
private const val ROUTE_CASING_LAYER = "masar-routes-casing"
private const val MANEUVER_HEAD_SOURCE = "masar-maneuver-head"
private const val TRAFFIC_SOURCE = "masar-traffic"
private const val TRAFFIC_POINT_SOURCE = "masar-traffic-points"
private const val POI_ICON_SOURCE = "masar-poi-icons"
private const val PROP_ROTATION = "rotation"
private const val PROP_COLOR = "color"
private const val PROP_ICON = "icon"
private const val PROP_LABEL = "label"
private const val HEAD_IMAGE = "masar-maneuver-head"
private const val INCIDENT_SEVERE = "masar-incident-severe"
private const val INCIDENT_WARNING = "masar-incident-warning"
private const val SEVERE = "#D32F2F"

/** Police présente sur la carte en ligne (OpenFreeMap) comme hors ligne (polices Protomaps du téléphone). */
internal val MAP_FONT = arrayOf("Noto Sans Regular")
private const val WARNING = "#F57C00"

/** Couleur, symbole et image de chaque catégorie de lieu. */
private enum class PoiIcon(val category: PoiCategory, val color: String, val glyph: String) {
    PARKING(PoiCategory.PARKING, "#1565C0", "P"),
    FUEL(PoiCategory.FUEL, "#E65100", "⛽"),
    SUPERMARKET(PoiCategory.SUPERMARKET, "#2E7D32", "🛒"),
    BAKERY(PoiCategory.BAKERY, "#8D6E63", "🥖"),
    PHARMACY(PoiCategory.PHARMACY, "#00897B", "✚"),
    HOSPITAL(PoiCategory.HOSPITAL, "#C62828", "H"),
    MOSQUE(PoiCategory.MOSQUE, "#057277", "🕌"),
    CHARGING(PoiCategory.CHARGING, "#43A047", "⚡"),
    FOOD(PoiCategory.FOOD, "#8E24AA", "🍴"),
    ;

    val image get() = "masar-poi-$name"
}

@Suppress("MagicNumber", "LongMethod")
fun addOverlayLayers(style: Style, density: Float) {
    style.addImage(HEAD_IMAGE, triangle(density))
    style.addImage(INCIDENT_SEVERE, incidentIcon(density, SEVERE))
    style.addImage(INCIDENT_WARNING, incidentIcon(density, WARNING))
    PoiIcon.entries.forEach { style.addImage(it.image, poiIcon(density, it)) }

    // ZFE interdite à ma vignette : surface rouge très légère et contour en tirets, sous tout le reste.
    style.addSource(GeoJsonSource(ZFE_SOURCE))
    style.addLayer(
        FillLayer("masar-zfe-fill", ZFE_SOURCE).withProperties(
            PropertyFactory.fillColor(ZFE_COLOR),
            PropertyFactory.fillOpacity(0.10f),
        ),
    )
    style.addLayer(
        LineLayer("masar-zfe-line", ZFE_SOURCE).withProperties(
            PropertyFactory.lineColor(ZFE_COLOR),
            PropertyFactory.lineWidth(2.5f),
            PropertyFactory.lineDasharray(arrayOf(2f, 1.5f)),
        ),
    )

    // Circulation, sous le tracé de l'itinéraire mais au-dessus du fond de carte.
    style.addSource(GeoJsonSource(TRAFFIC_SOURCE))
    // Daltonisme : bouchon ou fermeture en trait plein, gêne (travaux, voie fermée) en pointillés —
    // la différence se lit sans les couleurs.
    val severe = Expression.eq(Expression.get(PROP_COLOR), Expression.literal(SEVERE))
    style.addLayer(
        LineLayer("masar-traffic-line", TRAFFIC_SOURCE).withFilter(severe).withProperties(
            PropertyFactory.lineColor(Expression.toColor(Expression.get(PROP_COLOR))),
            PropertyFactory.lineWidth(9f),
            PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
            PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
        ),
    )
    style.addLayer(
        LineLayer("masar-traffic-line-dashed", TRAFFIC_SOURCE).withFilter(Expression.not(severe)).withProperties(
            PropertyFactory.lineColor(Expression.toColor(Expression.get(PROP_COLOR))),
            PropertyFactory.lineWidth(8f),
            PropertyFactory.lineDasharray(arrayOf(1.2f, 0.9f)),
            PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
        ),
    )

    // Zones de vigilance : halo jaune SOUS la route (elle reste bleue, ses bouchons restent visibles) et un œil
    // au début de la zone. Rien à voir avec le trafic, trait coloré SUR la route (rouge ou orange).
    style.addImage(VIGILANCE_IMAGE, vigilanceIcon(density))
    style.addSource(GeoJsonSource(VIGILANCE_SOURCE))
    style.addSource(GeoJsonSource(VIGILANCE_START_SOURCE))
    val band = LineLayer(VIGILANCE_BAND_LAYER, VIGILANCE_SOURCE).withProperties(
        PropertyFactory.lineColor(VIGILANCE),
        PropertyFactory.lineOpacity(0.85f),
        PropertyFactory.lineWidth(22f),
        PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
        PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
    )
    if (style.getLayer(ROUTE_CASING_LAYER) !=
        null
    ) {
        style.addLayerBelow(band, ROUTE_CASING_LAYER)
    } else {
        style.addLayer(band)
    }
    style.addLayer(
        SymbolLayer("masar-vigilance-eye", VIGILANCE_START_SOURCE).withProperties(
            PropertyFactory.iconImage(VIGILANCE_IMAGE),
            PropertyFactory.iconAllowOverlap(true),
            PropertyFactory.iconIgnorePlacement(true),
        ),
    )

    // Flèche de manœuvre : bord bleu foncé, corps blanc, pointe orientée.
    style.addSource(GeoJsonSource(MANEUVER_SOURCE))
    style.addSource(GeoJsonSource(MANEUVER_HEAD_SOURCE))
    style.addLayer(
        LineLayer("masar-maneuver-casing", MANEUVER_SOURCE).withProperties(
            PropertyFactory.lineColor("#0D3B78"),
            PropertyFactory.lineWidth(15f),
            PropertyFactory.lineCap(Property.LINE_CAP_BUTT),
            PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
        ),
    )
    style.addLayer(
        LineLayer("masar-maneuver", MANEUVER_SOURCE).withProperties(
            PropertyFactory.lineColor("#FFFFFF"),
            PropertyFactory.lineWidth(10f),
            PropertyFactory.lineCap(Property.LINE_CAP_BUTT),
            PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
        ),
    )
    style.addLayer(
        SymbolLayer("masar-maneuver-head", MANEUVER_HEAD_SOURCE).withProperties(
            PropertyFactory.iconImage(HEAD_IMAGE),
            PropertyFactory.iconRotate(Expression.get(PROP_ROTATION)),
            PropertyFactory.iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_MAP),
            PropertyFactory.iconPitchAlignment(Property.ICON_PITCH_ALIGNMENT_MAP),
            PropertyFactory.iconAllowOverlap(true),
            PropertyFactory.iconIgnorePlacement(true),
        ),
    )

    // Icônes des événements de circulation.
    style.addSource(GeoJsonSource(TRAFFIC_POINT_SOURCE))
    style.addLayer(
        SymbolLayer("masar-traffic-icons", TRAFFIC_POINT_SOURCE).withProperties(
            PropertyFactory.iconImage(Expression.get(PROP_ICON)),
            PropertyFactory.iconAllowOverlap(true),
            PropertyFactory.iconSize(0.9f),
        ),
    )

    // Lieux en icônes, avec prix sous l'icône.
    style.addSource(GeoJsonSource(POI_ICON_SOURCE))
    val icons = SymbolLayer("masar-poi-icons", POI_ICON_SOURCE).withProperties(
        PropertyFactory.iconImage(Expression.get(PROP_ICON)),
        PropertyFactory.iconSize(
            Expression.interpolate(
                Expression.linear(),
                Expression.zoom(),
                Expression.stop(11, 0.55f),
                Expression.stop(16, 1f),
            ),
        ),
        PropertyFactory.iconAllowOverlap(false),
        PropertyFactory.textField(Expression.get(PROP_LABEL)),
        PropertyFactory.textFont(MAP_FONT),
        PropertyFactory.textSize(12f),
        PropertyFactory.textOffset(arrayOf(0f, 1.6f)),
        PropertyFactory.textColor("#122140"),
        PropertyFactory.textHaloColor("#FFFFFF"),
        PropertyFactory.textHaloWidth(1.5f),
        PropertyFactory.textOptional(true),
    )
    icons.minZoom = 11f
    style.addLayer(icons)
}

/** Portion du tracé autour de la manœuvre ; vide : rien à dessiner. */
fun updateManeuverArrow(style: Style, points: List<GeoPoint>) {
    val line = points.takeIf { it.size >= 2 }
    style.getSourceAs<GeoJsonSource>(MANEUVER_SOURCE)?.setGeoJson(
        FeatureCollection.fromFeatures(listOfNotNull(line?.let { Feature.fromGeometry(lineString(it)) })),
    )
    val head = line?.let {
        val end = it.last()
        val before = it[it.size - 2]
        Feature.fromGeometry(Point.fromLngLat(end.longitude, end.latitude)).apply {
            addNumberProperty(PROP_ROTATION, GeoMath.bearingDegrees(before, end))
        }
    }
    style.getSourceAs<GeoJsonSource>(
        MANEUVER_HEAD_SOURCE,
    )?.setGeoJson(FeatureCollection.fromFeatures(listOfNotNull(head)))
}

/** Nuit (soir, tunnel) : jaune plus vif sur le fond sombre. */
fun updateVigilanceNight(style: Style, night: Boolean) {
    style.getLayer(VIGILANCE_BAND_LAYER)?.setProperties(
        PropertyFactory.lineColor(if (night) VIGILANCE_NIGHT else VIGILANCE),
    )
}

/** Contour de la ZFE interdite (anneaux : contour et trous), ou rien. */
fun updateLowEmissionZone(style: Style, rings: List<List<GeoPoint>>) {
    val shown = rings.filter { it.size >= MIN_RING }.map { ring ->
        ring.map { Point.fromLngLat(it.longitude, it.latitude) }.let { pts ->
            if (pts.first() == pts.last()) pts else pts + pts.first()
        }
    }
    // Un polygone par anneau : une ZFE peut compter plusieurs morceaux (agglomération et communes voisines).
    val features = shown.map { Feature.fromGeometry(Polygon.fromLngLats(listOf(it))) }
    style.getSourceAs<GeoJsonSource>(ZFE_SOURCE)?.setGeoJson(FeatureCollection.fromFeatures(features))
}

/** Tronçons des zones de vigilance (jamais la position d'un radar). */
fun updateVigilance(style: Style, zones: List<List<GeoPoint>>) {
    val shown = zones.filter { it.size >= 2 }
    val lines = shown.map { Feature.fromGeometry(lineString(it)) }
    style.getSourceAs<GeoJsonSource>(VIGILANCE_SOURCE)?.setGeoJson(FeatureCollection.fromFeatures(lines))
    val starts = shown.map { Feature.fromGeometry(Point.fromLngLat(it.first().longitude, it.first().latitude)) }
    style.getSourceAs<GeoJsonSource>(VIGILANCE_START_SOURCE)?.setGeoJson(FeatureCollection.fromFeatures(starts))
}

fun updateTraffic(style: Style, incidents: List<TrafficIncident>) {
    val lines = incidents.filter { it.points.size >= 2 && it.kind in SLOW_KINDS }.map { incident ->
        Feature.fromGeometry(lineString(incident.points)).apply { addStringProperty(PROP_COLOR, color(incident.kind)) }
    }
    style.getSourceAs<GeoJsonSource>(TRAFFIC_SOURCE)?.setGeoJson(FeatureCollection.fromFeatures(lines))
    val points = incidents.map { incident ->
        val at = incident.points.first()
        Feature.fromGeometry(Point.fromLngLat(at.longitude, at.latitude)).apply {
            addStringProperty(PROP_ICON, if (color(incident.kind) == SEVERE) INCIDENT_SEVERE else INCIDENT_WARNING)
        }
    }
    style.getSourceAs<GeoJsonSource>(TRAFFIC_POINT_SOURCE)?.setGeoJson(FeatureCollection.fromFeatures(points))
}

fun updatePoiIcons(style: Style, pois: List<Poi>, label: (Poi) -> String?) {
    val byCategory = PoiIcon.entries.associateBy { it.category }
    val features = pois.mapNotNull { poi ->
        val icon = byCategory[poi.category] ?: return@mapNotNull null
        Feature.fromGeometry(Point.fromLngLat(poi.location.longitude, poi.location.latitude)).apply {
            addStringProperty(PROP_ICON, icon.image)
            addStringProperty(PROP_LABEL, label(poi).orEmpty())
        }
    }
    style.getSourceAs<GeoJsonSource>(POI_ICON_SOURCE)?.setGeoJson(FeatureCollection.fromFeatures(features))
}

private val SLOW_KINDS =
    setOf(
        IncidentKind.JAM,
        IncidentKind.ACCIDENT,
        IncidentKind.ROAD_CLOSED,
        IncidentKind.LANE_CLOSED,
        IncidentKind.ROADWORKS,
    )

private fun color(kind: IncidentKind) = when (kind) {
    IncidentKind.JAM, IncidentKind.ACCIDENT, IncidentKind.ROAD_CLOSED -> SEVERE
    else -> WARNING
}

private fun lineString(points: List<GeoPoint>) = LineString.fromLngLats(
    points.map {
        Point.fromLngLat(it.longitude, it.latitude)
    },
)

@Suppress("MagicNumber")
private fun triangle(density: Float): Bitmap {
    val size = (26 * density).toInt()
    val bitmap = createBitmap(size, size)
    val path = Path().apply {
        moveTo(size * 0.5f, size * 0.05f)
        lineTo(size * 0.95f, size * 0.85f)
        lineTo(size * 0.05f, size * 0.85f)
        close()
    }
    Canvas(bitmap).apply {
        drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = "#FFFFFF".toColorInt() })
        drawPath(
            path,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = "#0D3B78".toColorInt()
                style = Paint.Style.STROKE
                strokeWidth = size * 0.09f
                strokeJoin = Paint.Join.ROUND
            },
        )
    }
    return bitmap
}

/** Pastille ronde colorée avec un « ! » blanc. */
@Suppress("MagicNumber")
private fun incidentIcon(density: Float, color: String): Bitmap {
    val size = (28 * density).toInt()
    val bitmap = createBitmap(size, size)
    Canvas(bitmap).apply {
        drawCircle(
            size / 2f,
            size / 2f,
            size * 0.46f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color =
                    "#FFFFFF".toColorInt()
            },
        )
        drawCircle(
            size / 2f,
            size / 2f,
            size * 0.38f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color =
                    color.toColorInt()
            },
        )
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = "#FFFFFF".toColorInt()
            textSize = size * 0.5f
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
        }
        drawText("!", size / 2f, size / 2f - (text.descent() + text.ascent()) / 2, text)
    }
    return bitmap
}

/** Pastille jaune cerclée de blanc avec un œil sombre : début d'une zone de vigilance (pas un radar). */
@Suppress("MagicNumber")
private fun vigilanceIcon(density: Float): Bitmap {
    val size = (30 * density).toInt()
    val c = size / 2f
    val bitmap = createBitmap(size, size)
    val white = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = "#FFFFFF".toColorInt() }
    val yellow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = VIGILANCE.toColorInt() }
    val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = VIGILANCE_INK.toColorInt() }
    Canvas(bitmap).apply {
        drawCircle(c, c, size * 0.48f, white)
        drawCircle(c, c, size * 0.40f, yellow)
        val w = size * 0.26f
        val h = size * 0.17f
        val eye = Path().apply {
            moveTo(c - w, c)
            quadTo(c, c - 2 * h, c + w, c)
            quadTo(c, c + 2 * h, c - w, c)
            close()
        }
        drawPath(eye, ink)
        drawCircle(c, c, h * 0.75f, white)
        drawCircle(c, c, h * 0.4f, ink)
    }
    return bitmap
}

/** Pastille blanche cerclée de la couleur de la catégorie, symbole au centre. */
@Suppress("MagicNumber")
private fun poiIcon(density: Float, icon: PoiIcon): Bitmap {
    val size = (30 * density).toInt()
    val bitmap = createBitmap(size, size)
    Canvas(bitmap).apply {
        drawCircle(
            size / 2f,
            size / 2f,
            size * 0.47f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color =
                    icon.color.toColorInt()
            },
        )
        drawCircle(
            size / 2f,
            size / 2f,
            size * 0.38f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color =
                    "#FFFFFF".toColorInt()
            },
        )
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = icon.color.toColorInt()
            textSize = size * 0.46f
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
        }
        drawText(icon.glyph, size / 2f, size / 2f - (text.descent() + text.ascent()) / 2, text)
    }
    return bitmap
}
