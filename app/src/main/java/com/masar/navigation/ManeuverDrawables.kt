package com.masar.navigation

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import com.masar.R
import com.masar.data.routing.Lane
import com.masar.data.routing.LaneDirection
import com.masar.data.routing.ManeuverType

/** Flèches de manœuvre en images (notification, Android Auto), là où les icônes Compose ne s'affichent pas. */
object ManeuverDrawables {
    fun of(type: ManeuverType?): Int = when (type) {
        ManeuverType.RIGHT, ManeuverType.SHARP_RIGHT, ManeuverType.EXIT_RIGHT -> R.drawable.car_right
        ManeuverType.LEFT, ManeuverType.SHARP_LEFT, ManeuverType.EXIT_LEFT -> R.drawable.car_left
        ManeuverType.SLIGHT_RIGHT -> R.drawable.car_slight_right
        ManeuverType.SLIGHT_LEFT -> R.drawable.car_slight_left
        ManeuverType.UTURN -> R.drawable.car_uturn
        ManeuverType.ROUNDABOUT -> R.drawable.car_roundabout
        ManeuverType.DESTINATION -> R.drawable.car_destination
        else -> R.drawable.car_straight
    }

    fun of(direction: LaneDirection): Int = when (direction) {
        LaneDirection.SHARP_LEFT, LaneDirection.LEFT -> R.drawable.car_left
        LaneDirection.SLIGHT_LEFT -> R.drawable.car_slight_left
        LaneDirection.STRAIGHT -> R.drawable.car_straight
        LaneDirection.SLIGHT_RIGHT -> R.drawable.car_slight_right
        LaneDirection.SHARP_RIGHT, LaneDirection.RIGHT -> R.drawable.car_right
        LaneDirection.UTURN -> R.drawable.car_uturn
    }

    /** Image d'une flèche, teinte [color], de [sizePx] de côté. */
    fun bitmap(context: Context, res: Int, sizePx: Int, color: Int): Bitmap? {
        val drawable = ContextCompat.getDrawable(context, res)?.mutate() ?: return null
        drawable.setTint(color)
        return createBitmap(sizePx, sizePx).also { bitmap ->
            drawable.setBounds(0, 0, sizePx, sizePx)
            drawable.draw(Canvas(bitmap))
        }
    }

    /** Voies côte à côte : blanches pour les voies conseillées, grises sinon (écran de la voiture). */
    fun lanes(context: Context, lanes: List<Lane>, lanePx: Int, preferred: (Lane) -> LaneDirection): Bitmap {
        val bitmap = createBitmap(lanePx * lanes.size.coerceAtLeast(1), lanePx)
        val canvas = Canvas(bitmap)
        lanes.forEachIndexed { i, lane ->
            val drawable = ContextCompat.getDrawable(context, of(preferred(lane)))?.mutate() ?: return@forEachIndexed
            drawable.setTint(if (lane.valid) android.graphics.Color.WHITE else DIMMED)
            drawable.setBounds(i * lanePx, 0, (i + 1) * lanePx, lanePx)
            drawable.draw(canvas)
        }
        return bitmap
    }

    private const val DIMMED = 0xFF7A8499.toInt()
}
