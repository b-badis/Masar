package com.morched.ui.prayer

import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.morched.R
import com.morched.data.prayer.Prayer
import com.morched.ui.app.PrayerUiState
import com.morched.ui.places.label
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Horaires du jour, direction de la qibla et accès aux mosquées proches (FEATURES O5). */
@Composable
fun PrayerScreen(
    state: PrayerUiState?,
    userLocation: Location?,
    onNearbyMosques: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val formatter = remember { DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT) }
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.back))
            }
            Text(
                stringResource(R.string.prayer_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }
        if (state == null) {
            Text(stringResource(R.string.error_no_location), color = MaterialTheme.colorScheme.onBackground)
            return@Column
        }
        Prayer.entries.forEach { prayer ->
            val time = state.schedule[prayer] ?: return@forEach
            val isNext = state.next?.prayer == prayer && state.next.time.toLocalDate() == state.schedule.date
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(
                    stringResource(prayer.label()),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (isNext) FontWeight.Bold else FontWeight.Normal,
                    color = if (isNext) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    time.toLocalTime().format(formatter),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (isNext) FontWeight.Bold else FontWeight.Normal,
                    color = if (isNext) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
                )
            }
        }
        Text(
            stringResource(R.string.qibla_title),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        QiblaCompass(qiblaBearing = state.qiblaBearing, location = userLocation)
        Button(onClick = onNearbyMosques, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
            Text(stringResource(R.string.prayer_nearby_mosques))
        }
        Text(
            stringResource(R.string.prayer_method_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
        )
    }
}

/**
 * Boussole de la qibla. Le capteur n'est écouté que tant que l'écran est affiché (désabonnement garanti
 * par DisposableEffect) ; l'azimut magnétique est corrigé de la déclinaison locale.
 */
@Composable
private fun QiblaCompass(qiblaBearing: Double, location: Location?) {
    val context = LocalContext.current
    var azimuth by remember { mutableFloatStateOf(0f) }
    var hasSensor by remember { mutableStateOf(true) }
    val declination = remember(location) {
        location?.let {
            GeomagneticField(
                it.latitude.toFloat(),
                it.longitude.toFloat(),
                it.altitude.toFloat(),
                System.currentTimeMillis(),
            )
                .declination
        } ?: 0f
    }

    DisposableEffect(context) {
        val manager = ContextCompat.getSystemService(context, SensorManager::class.java)
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        hasSensor = sensor != null
        val listener = CompassListener { azimuth = it }
        if (manager != null && sensor != null) {
            manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        }
        onDispose { manager?.unregisterListener(listener) }
    }

    val primary = MaterialTheme.colorScheme.primary
    val outline = MaterialTheme.colorScheme.outline
    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth()) {
        Canvas(modifier = Modifier.size(220.dp)) {
            val radius = size.minDimension / 2
            drawCircle(color = outline, radius = radius * 0.95f, style = Stroke(width = 6f))
            val rotation = (qiblaBearing - (azimuth + declination)).toFloat()
            rotate(rotation) {
                val path = Path().apply {
                    moveTo(center.x, center.y - radius * 0.85f)
                    lineTo(center.x - radius * 0.18f, center.y)
                    lineTo(center.x + radius * 0.18f, center.y)
                    close()
                }
                drawPath(path, primary)
                drawCircle(primary, radius = radius * 0.08f, center = Offset(center.x, center.y))
            }
        }
    }
    Text(
        text = if (hasSensor) {
            stringResource(R.string.qibla_hint, qiblaBearing.toInt())
        } else {
            stringResource(R.string.qibla_no_sensor, qiblaBearing.toInt())
        },
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onBackground,
    )
}

private class CompassListener(private val onAzimuth: (Float) -> Unit) : SensorEventListener {
    private val rotation = FloatArray(ROTATION_MATRIX_SIZE)
    private val orientation = FloatArray(ORIENTATION_SIZE)

    override fun onSensorChanged(event: SensorEvent) {
        SensorManager.getRotationMatrixFromVector(rotation, event.values)
        SensorManager.getOrientation(rotation, orientation)
        onAzimuth(Math.toDegrees(orientation[0].toDouble()).toFloat())
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private companion object {
        const val ROTATION_MATRIX_SIZE = 9
        const val ORIENTATION_SIZE = 3
    }
}
