package com.masar.ui.navigation

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.masar.R
import com.masar.navigation.JunctionPlan

/**
 * Vue de l'échangeur avant une sortie de voie rapide : la route en perspective, la bretelle à prendre en bleu
 * et les voies conseillées éclairées. Un schéma (pas une photo) dessiné depuis l'itinéraire, lisible d'un coup
 * d'œil. La bretelle est toujours du vrai côté, même en arabe (pas d'effet miroir).
 */
@Composable
fun JunctionView(plan: JunctionPlan, night: Boolean, modifier: Modifier = Modifier) {
    val description = stringResource(
        if (plan.exitOnRight) R.string.junction_exit_right else R.string.junction_exit_left,
    ) + plan.recommendedLanes.takeIf { it.isNotEmpty() }?.let { lanes ->
        " · " + stringResource(R.string.junction_lanes, lanes.sorted().joinToString(", ") { "${it + 1}" })
    }.orEmpty()
    Surface(
        shape = RoundedCornerShape(20.dp),
        shadowElevation = 4.dp,
        modifier = modifier.fillMaxWidth().height(HEIGHT).semantics { contentDescription = description },
    ) {
        Canvas(modifier = Modifier.fillMaxWidth().height(HEIGHT)) { drawJunction(plan, night) }
    }
}

private fun DrawScope.drawJunction(plan: JunctionPlan, night: Boolean) {
    val horizon = size.height * HORIZON
    drawRect(
        Brush.verticalGradient(if (night) SKY_NIGHT else SKY_DAY, endY = horizon),
        size = size.copy(height = horizon),
    )
    drawRect(
        if (night) GROUND_NIGHT else GROUND_DAY,
        topLeft = Offset(0f, horizon),
        size = size.copy(
            height =
            size.height - horizon,
        ),
    )

    // Chaussée principale : un trapèze qui se resserre vers l'horizon.
    val road = Road(size.width, size.height, horizon)
    val asphalt = if (night) ASPHALT_NIGHT else ASPHALT_DAY
    drawPath(road.trapezoid(0f, 1f), asphalt)

    // Voies conseillées : éclairées jusqu'à la bretelle.
    plan.recommendedLanes.forEach { lane ->
        val from = lane.toFloat() / plan.mainLanes
        val to = (lane + 1f) / plan.mainLanes
        drawPath(road.trapezoid(from, to, top = SPLIT), HIGHLIGHT.copy(alpha = LANE_ALPHA))
    }
    val axis = BranchAxis(plan, road, size.width, horizon + size.height * BRANCH_FAR_Y)
    drawBranch(axis, asphalt)
    drawMarkings(road, plan.mainLanes)
    drawArrow(axis)
}

/** Axe de la bretelle : part du bord de la chaussée, longe ce bord, puis s'écarte selon l'angle réel. */
private class BranchAxis(plan: JunctionPlan, road: Road, w: Float, farY: Float) {
    val baseWidth = w * (BRANCH_WIDTH + LANE_EXTRA * (plan.branchLanes - 1))
    val farWidth = baseWidth * FAR_RATIO
    private val c0: Offset
    private val c1: Offset
    private val c2: Offset

    init {
        val side = if (plan.exitOnRight) 1f else -1f
        val spread = (plan.branchDegrees / MAX_ANGLE).toFloat().coerceIn(MIN_SPREAD, 1f)
        val edge = if (plan.exitOnRight) 1f else 0f
        c0 = road.at(edge, 0f).let { Offset(it.x + side * baseWidth / 2, it.y) }
        c1 = road.at(edge, BEND).let { Offset(it.x + side * baseWidth / 2, it.y) }
        c2 = Offset(w / 2 + side * w * (BRANCH_FAR_MIN + BRANCH_FAR_SPREAD * spread), farY)
    }

    fun center(t: Float) = Offset(
        (1 - t) * (1 - t) * c0.x + 2 * (1 - t) * t * c1.x + t * t * c2.x,
        (1 - t) * (1 - t) * c0.y + 2 * (1 - t) * t * c1.y + t * t * c2.y,
    )

    /** Direction unitaire de l'axe en [t]. */
    fun tangent(t: Float): Offset {
        val a = center((t - TANGENT_DT).coerceAtLeast(0f))
        val b = center((t + TANGENT_DT).coerceAtMost(1f))
        val len = kotlin.math.sqrt((b.x - a.x) * (b.x - a.x) + (b.y - a.y) * (b.y - a.y)).coerceAtLeast(1f)
        return Offset((b.x - a.x) / len, (b.y - a.y) / len)
    }
}

private fun DrawScope.drawBranch(axis: BranchAxis, asphalt: Color) {
    // Bords : l'axe décalé de chaque côté, d'une demi-largeur qui diminue avec la distance (perspective).
    val edges = (0..CURVE_STEPS).map { i ->
        val t = i.toFloat() / CURVE_STEPS
        val p = axis.center(t)
        val u = axis.tangent(t)
        val half = (axis.baseWidth + (axis.farWidth - axis.baseWidth) * t) / 2
        Offset(p.x - u.y * half, p.y + u.x * half) to Offset(p.x + u.y * half, p.y - u.x * half)
    }
    val branch = Path().apply {
        moveTo(edges.first().first.x, edges.first().first.y)
        edges.forEach { lineTo(it.first.x, it.first.y) }
        edges.reversed().forEach { lineTo(it.second.x, it.second.y) }
        close()
    }
    drawPath(branch, asphalt)
    drawPath(branch, HIGHLIGHT.copy(alpha = BRANCH_ALPHA))
    drawPath(branch, MARKING, style = Stroke(width = 3f))
}

/** Marquage : bords pleins, séparations de voies en pointillés. */
private fun DrawScope.drawMarkings(road: Road, lanes: Int) {
    drawLine(MARKING, road.at(0f, 0f), road.at(0f, 1f), strokeWidth = 4f)
    drawLine(MARKING, road.at(1f, 0f), road.at(1f, 1f), strokeWidth = 4f)
    val dashes = PathEffect.dashPathEffect(floatArrayOf(DASH, DASH))
    for (i in 1 until lanes) {
        val f = i.toFloat() / lanes
        drawLine(MARKING, road.at(f, 0f), road.at(f, 1f), strokeWidth = 3f, pathEffect = dashes)
    }
}

/** Flèche le long de l'axe de la bretelle (courbe), pointe orientée selon la tangente. */
private fun DrawScope.drawArrow(axis: BranchAxis) {
    val w = size.width
    val shaft = Path().apply {
        val start = axis.center(ARROW_FROM)
        moveTo(start.x, start.y)
        var t = ARROW_FROM
        while (t < ARROW_TO) {
            t += ARROW_STEP
            val p = axis.center(t)
            lineTo(p.x, p.y)
        }
    }
    drawPath(shaft, Color.White, style = Stroke(width = w * SHAFT_WIDTH, cap = StrokeCap.Round))
    val tip = axis.center(ARROW_TIP_T)
    val u = axis.tangent(ARROW_TO)
    val s = w * HEAD_SIZE
    val head = Path().apply {
        moveTo(tip.x, tip.y)
        lineTo(tip.x - u.x * s - u.y * s * HEAD_SPREAD, tip.y - u.y * s + u.x * s * HEAD_SPREAD)
        lineTo(tip.x - u.x * s + u.y * s * HEAD_SPREAD, tip.y - u.y * s - u.x * s * HEAD_SPREAD)
        close()
    }
    drawPath(head, Color.White)
}

/** Chaussée en perspective : [at] donne un point à la fraction [across] de la largeur, [up] vers l'horizon. */
private class Road(private val w: Float, private val h: Float, private val horizon: Float) {
    fun at(across: Float, up: Float): Offset {
        val y = h - (h - horizon - h * TOP_GAP) * up
        val half = w * (BOTTOM_HALF + (TOP_HALF - BOTTOM_HALF) * up)
        return Offset(w / 2 - half + 2 * half * across, y)
    }

    fun trapezoid(from: Float, to: Float, top: Float = 1f) = Path().apply {
        val a = at(from, 0f)
        val b = at(to, 0f)
        val c = at(to, top)
        val d = at(from, top)
        moveTo(a.x, a.y)
        lineTo(b.x, b.y)
        lineTo(c.x, c.y)
        lineTo(d.x, d.y)
        close()
    }
}

private val HEIGHT = 150.dp
private val HIGHLIGHT = Color(0xFF2F7BEA)
private val MARKING = Color.White.copy(alpha = 0.9f)
private val SKY_DAY = listOf(Color(0xFF7FB2E5), Color(0xFFCFE3F5))
private val SKY_NIGHT = listOf(Color(0xFF0B1A33), Color(0xFF1C2B45))
private val GROUND_DAY = Color(0xFF8DB580)
private val GROUND_NIGHT = Color(0xFF1E2A1E)
private val ASPHALT_DAY = Color(0xFF55595E)
private val ASPHALT_NIGHT = Color(0xFF34383D)
private const val LANE_ALPHA = 0.45f
private const val BRANCH_ALPHA = 0.9f
private const val TANGENT_DT = 0.02f
private const val HORIZON = 0.28f
private const val TOP_GAP = 0.02f
private const val BOTTOM_HALF = 0.36f
private const val TOP_HALF = 0.07f
private const val SPLIT = 0.45f
private const val BEND = 0.55f
private const val CURVE_STEPS = 24
private const val MAX_ANGLE = 60.0
private const val MIN_SPREAD = 0.3f
private const val BRANCH_FAR_MIN = 0.3f
private const val BRANCH_FAR_SPREAD = 0.15f
private const val BRANCH_FAR_Y = 0.06f
private const val BRANCH_WIDTH = 0.13f
private const val LANE_EXTRA = 0.06f
private const val FAR_RATIO = 0.35f
private const val DASH = 18f
private const val ARROW_FROM = 0.25f
private const val ARROW_TO = 0.8f
private const val ARROW_STEP = 0.05f
private const val ARROW_TIP_T = 0.9f
private const val SHAFT_WIDTH = 0.018f
private const val HEAD_SIZE = 0.05f
private const val HEAD_SPREAD = 0.6f
