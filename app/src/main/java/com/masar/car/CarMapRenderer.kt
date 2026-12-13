package com.masar.car

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.view.Surface
import androidx.car.app.SurfaceCallback
import androidx.car.app.SurfaceContainer
import com.masar.core.geo.GeoPoint
import com.masar.navigation.NavigationState
import kotlin.math.cos
import kotlin.math.sin

/**
 * Carte de l'écran de la voiture : le tracé restant, orienté dans le sens de la marche, et ma position.
 * Dessin vectoriel léger (pas de tuiles) : lisible, sans réseau, sans consommer la batterie de la voiture.
 */
class CarMapRenderer : SurfaceCallback {

    private var surface: Surface? = null
    private var width = 0
    private var height = 0
    private var visible = Rect()
    private var state: NavigationState.Active? = null

    private val road = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ROUTE_COLOR
        style = Paint.Style.STROKE
        strokeWidth = ROUTE_WIDTH
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val casing = Paint(road).apply {
        color = CASING_COLOR
        strokeWidth = ROUTE_WIDTH + CASING_EXTRA
    }
    private val arrow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }

    /** Zone de vigilance : halo jaune sous la route, comme sur le téléphone. */
    private val vigilance = Paint(road).apply {
        color = VIGILANCE_COLOR
        strokeWidth = ROUTE_WIDTH + VIGILANCE_EXTRA
    }

    override fun onSurfaceAvailable(container: SurfaceContainer) {
        surface = container.surface
        width = container.width
        height = container.height
        draw()
    }

    override fun onVisibleAreaChanged(visibleArea: Rect) {
        visible = visibleArea
        draw()
    }

    override fun onSurfaceDestroyed(container: SurfaceContainer) {
        surface = null
    }

    fun update(active: NavigationState.Active?) {
        state = active
        draw()
    }

    private fun draw() {
        val target = surface?.takeIf { it.isValid } ?: return
        // La surface peut disparaître à tout moment (voiture débranchée) : on ignore cette image.
        val canvas = runCatching { target.lockCanvas(null) }.getOrNull() ?: return
        try {
            render(canvas)
        } finally {
            runCatching { target.unlockCanvasAndPost(canvas) }
        }
    }

    private fun render(canvas: Canvas) {
        canvas.drawColor(BACKGROUND)
        val active = state ?: return
        val progress = active.progress ?: return
        val area = if (visible.isEmpty) Rect(0, 0, width, height) else visible
        val centerX = area.exactCenterX()
        val centerY = area.top + area.height() * POSITION_RATIO
        val heading = Math.toRadians((progress.bearingDegrees ?: 0f).toDouble())
        val scale = area.height() / VIEW_METERS
        val origin = progress.position
        val geometry = active.route.geometry
        val ahead = geometry.sample(progress.distanceAlongMeters, progress.distanceAlongMeters + AHEAD_M, STEP_M)
        val path = Path()
        val zones = Path()
        var inZone = false
        ahead.forEachIndexed { i, point ->
            val (x, y) = project(origin, point, heading, scale)
            if (i == 0) path.moveTo(centerX + x, centerY + y) else path.lineTo(centerX + x, centerY + y)
            val along = progress.distanceAlongMeters + i * STEP_M
            val zone = active.vigilanceZones.any { along in it }
            if (zone &&
                !inZone
            ) {
                zones.moveTo(centerX + x, centerY + y)
            } else if (zone) {
                zones.lineTo(centerX + x, centerY + y)
            }
            inZone = zone
        }
        canvas.drawPath(zones, vigilance)
        canvas.drawPath(path, casing)
        canvas.drawPath(path, road)
        // Ma position : flèche vers le haut (carte orientée dans le sens de la marche).
        val size = area.height() * ARROW_RATIO
        val me = Path().apply {
            moveTo(centerX, centerY - size)
            lineTo(centerX + size * ARROW_HALF_WIDTH, centerY + size * ARROW_BASE)
            lineTo(centerX, centerY + size * ARROW_NOTCH)
            lineTo(centerX - size * ARROW_HALF_WIDTH, centerY + size * ARROW_BASE)
            close()
        }
        canvas.drawPath(me, arrow)
    }

    /** Projection locale (mètres), tournée pour que le sens de la marche pointe vers le haut. */
    private fun project(origin: GeoPoint, point: GeoPoint, heading: Double, scale: Float): Pair<Float, Float> {
        val dx = (point.longitude - origin.longitude) * METERS_PER_DEGREE * cos(Math.toRadians(origin.latitude))
        val dy = (point.latitude - origin.latitude) * METERS_PER_DEGREE
        val rx = dx * cos(heading) - dy * sin(heading)
        val ry = dx * sin(heading) + dy * cos(heading)
        return (rx * scale).toFloat() to (-ry * scale).toFloat()
    }

    private companion object {
        val BACKGROUND = Color.rgb(0x14, 0x1C, 0x2B)
        val ROUTE_COLOR = Color.rgb(0x2F, 0x80, 0xED)
        val CASING_COLOR = Color.rgb(0x1B, 0x4F, 0x9C)
        val VIGILANCE_COLOR = Color.rgb(0xFF, 0xD6, 0x00)
        const val VIGILANCE_EXTRA = 22f
        const val ROUTE_WIDTH = 18f
        const val CASING_EXTRA = 8f
        const val VIEW_METERS = 700f
        const val AHEAD_M = 1_500.0
        const val STEP_M = 10.0
        const val POSITION_RATIO = 0.72f
        const val ARROW_RATIO = 0.05f
        const val ARROW_HALF_WIDTH = 0.7f
        const val ARROW_BASE = 0.8f
        const val ARROW_NOTCH = 0.45f
        const val METERS_PER_DEGREE = 111_320.0
    }
}
