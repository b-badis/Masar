package com.masar.car

import androidx.car.app.AppManager
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.CarIcon
import androidx.car.app.model.DateTimeWithZone
import androidx.car.app.model.Distance
import androidx.car.app.model.Template
import androidx.car.app.navigation.NavigationManager
import androidx.car.app.navigation.NavigationManagerCallback
import androidx.car.app.navigation.model.Maneuver
import androidx.car.app.navigation.model.MessageInfo
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.car.app.navigation.model.RoutingInfo
import androidx.car.app.navigation.model.Step
import androidx.car.app.navigation.model.TravelEstimate
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.lifecycleScope
import com.masar.AppContainer
import com.masar.R
import com.masar.data.routing.ManeuverType
import com.masar.navigation.NavigationState
import java.time.ZonedDateTime
import java.util.TimeZone
import kotlinx.coroutines.launch

/**
 * Guidage dans la voiture : prochaine manœuvre, distance, heure d'arrivée, et la carte dessinée sur l'écran
 * de la voiture. Le moteur de guidage est celui du téléphone (voix, recalculs, alertes) : rien n'est dupliqué.
 */
class CarNavigationScreen(carContext: CarContext, private val container: AppContainer) : Screen(carContext) {

    private val renderer = CarMapRenderer()
    private val navigationManager = carContext.getCarService(NavigationManager::class.java)

    init {
        carContext.getCarService(AppManager::class.java).setSurfaceCallback(renderer)
        navigationManager.setNavigationManagerCallback(
            object : NavigationManagerCallback {
                override fun onStopNavigation() = stop()
            },
        )
        navigationManager.navigationStarted()
        lifecycleScope.launch {
            container.navigation.state.collect { state ->
                renderer.update(state as? NavigationState.Active)
                if (state !is NavigationState.Active && state !is NavigationState.Idle) {
                    navigationManager.navigationEnded()
                }
                invalidate()
            }
        }
    }

    override fun onGetTemplate(): Template {
        val state = container.navigation.state.value
        val stop = Action.Builder()
            .setTitle(carContext.getString(R.string.car_stop))
            .setOnClickListener { stop() }
            .build()
        val builder = NavigationTemplate.Builder().setActionStrip(ActionStrip.Builder().addAction(stop).build())
        when (state) {
            is NavigationState.Active -> active(builder, state)
            is NavigationState.Arrived -> builder.setNavigationInfo(
                MessageInfo.Builder(carContext.getString(R.string.car_arrived)).setText(state.destination.name).build(),
            )
            NavigationState.Idle -> builder.setNavigationInfo(
                MessageInfo.Builder(carContext.getString(R.string.car_stopped)).build(),
            )
        }
        return builder.build()
    }

    private fun active(builder: NavigationTemplate.Builder, state: NavigationState.Active) {
        val progress = state.progress
        if (progress == null) {
            builder.setNavigationInfo(RoutingInfo.Builder().setLoading(true).build())
            return
        }
        val maneuver = state.route.maneuvers.getOrNull(progress.nextManeuverIndex)
        val step = Step.Builder(maneuver?.instruction.orEmpty())
            .setManeuver(
                Maneuver.Builder(carType(maneuver?.type, maneuver?.roundaboutExit))
                    .setIcon(CarIcon.Builder(IconCompat.createWithResource(carContext, icon(maneuver?.type))).build())
                    .apply {
                        val exit = maneuver?.roundaboutExit
                        if (maneuver?.type == ManeuverType.ROUNDABOUT && exit != null) setRoundaboutExitNumber(exit)
                    }
                    .build(),
            )
            .apply { maneuver?.streetName?.let { setRoad(it) } }
            .build()
        builder.setNavigationInfo(
            RoutingInfo.Builder().setCurrentStep(step, distance(progress.distanceToNextManeuverMeters)).build(),
        )
        val remaining = progress.remainingSeconds + state.trafficDelaySeconds
        val arrival = ZonedDateTime.now().plusSeconds(remaining.toLong())
        builder.setDestinationTravelEstimate(
            TravelEstimate.Builder(
                distance(progress.remainingDistanceMeters),
                DateTimeWithZone.create(arrival.toInstant().toEpochMilli(), TimeZone.getDefault()),
            ).setRemainingTimeSeconds(remaining.toLong()).build(),
        )
    }

    private fun stop() {
        container.navigation.stop()
        navigationManager.navigationEnded()
        screenManager.popToRoot()
    }

    private fun distance(meters: Double): Distance = if (meters >= KM) {
        Distance.create(meters / KM, Distance.UNIT_KILOMETERS)
    } else {
        Distance.create(((meters / ROUND_M).toInt() * ROUND_M).toDouble(), Distance.UNIT_METERS)
    }

    @Suppress("CyclomaticComplexMethod")
    private fun carType(type: ManeuverType?, exit: Int?): Int = when (type) {
        ManeuverType.DEPART -> Maneuver.TYPE_DEPART
        ManeuverType.STRAIGHT, null -> Maneuver.TYPE_STRAIGHT
        ManeuverType.SLIGHT_RIGHT -> Maneuver.TYPE_TURN_SLIGHT_RIGHT
        ManeuverType.RIGHT -> Maneuver.TYPE_TURN_NORMAL_RIGHT
        ManeuverType.SHARP_RIGHT -> Maneuver.TYPE_TURN_SHARP_RIGHT
        ManeuverType.UTURN -> Maneuver.TYPE_U_TURN_LEFT
        ManeuverType.SHARP_LEFT -> Maneuver.TYPE_TURN_SHARP_LEFT
        ManeuverType.LEFT -> Maneuver.TYPE_TURN_NORMAL_LEFT
        ManeuverType.SLIGHT_LEFT -> Maneuver.TYPE_TURN_SLIGHT_LEFT
        ManeuverType.EXIT_RIGHT -> Maneuver.TYPE_OFF_RAMP_NORMAL_RIGHT
        ManeuverType.EXIT_LEFT -> Maneuver.TYPE_OFF_RAMP_NORMAL_LEFT
        ManeuverType.MERGE -> Maneuver.TYPE_MERGE_SIDE_UNSPECIFIED
        ManeuverType.ROUNDABOUT -> if (exit != null) {
            Maneuver.TYPE_ROUNDABOUT_ENTER_AND_EXIT_CCW
        } else {
            Maneuver.TYPE_ROUNDABOUT_ENTER_CCW
        }
        ManeuverType.FERRY -> Maneuver.TYPE_FERRY_BOAT
        ManeuverType.DESTINATION -> Maneuver.TYPE_DESTINATION
    }

    private fun icon(type: ManeuverType?): Int = when (type) {
        ManeuverType.RIGHT, ManeuverType.SHARP_RIGHT, ManeuverType.EXIT_RIGHT -> R.drawable.car_right
        ManeuverType.LEFT, ManeuverType.SHARP_LEFT, ManeuverType.EXIT_LEFT -> R.drawable.car_left
        ManeuverType.SLIGHT_RIGHT -> R.drawable.car_slight_right
        ManeuverType.SLIGHT_LEFT -> R.drawable.car_slight_left
        ManeuverType.UTURN -> R.drawable.car_uturn
        ManeuverType.ROUNDABOUT -> R.drawable.car_roundabout
        ManeuverType.DESTINATION -> R.drawable.car_destination
        else -> R.drawable.car_straight
    }

    private companion object {
        const val KM = 1_000.0
        const val ROUND_M = 10
    }
}
