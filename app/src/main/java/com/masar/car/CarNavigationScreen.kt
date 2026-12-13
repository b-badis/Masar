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
import androidx.car.app.navigation.model.LaneDirection as CarLane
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
import com.masar.navigation.remainingSeconds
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

    /** Dernière zone de vigilance signalée à l'écran de la voiture (une seule fois par zone). */
    private var vigilanceShown = false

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
                (state as? NavigationState.Active)?.let(::noticeVigilance)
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
        // « Temps restant » : dit à voix haute, comme « OK Masar, il reste combien ? » sur le téléphone.
        val remaining = Action.Builder()
            .setTitle(carContext.getString(R.string.car_remaining))
            .setOnClickListener { speakRemaining() }
            .build()
        val strip = ActionStrip.Builder().apply {
            if (state is NavigationState.Active) addAction(remaining)
            addAction(stop)
        }.build()
        val builder = NavigationTemplate.Builder().setActionStrip(strip)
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
            // Panneau de sortie (« Sortie 12 · A 6 · Lyon ») et voies conseillées, comme sur le téléphone.
            .apply { maneuver?.let { signCue(it) }?.let { setCue(it) } }
            .apply { addLanes(this, state, progress.nextManeuverIndex, progress.distanceToNextManeuverMeters) }
            .build()
        builder.setNavigationInfo(
            RoutingInfo.Builder().setCurrentStep(step, distance(progress.distanceToNextManeuverMeters)).build(),
        )
        val remaining = state.remainingSeconds()
        val arrival = ZonedDateTime.now().plusSeconds(remaining.toLong())
        builder.setDestinationTravelEstimate(
            TravelEstimate.Builder(
                distance(progress.remainingDistanceMeters),
                DateTimeWithZone.create(arrival.toInstant().toEpochMilli(), TimeZone.getDefault()),
            ).setRemainingTimeSeconds(remaining.toLong()).build(),
        )
    }

    private fun speakRemaining() {
        val active = container.navigation.state.value as? NavigationState.Active ?: return
        val progress = active.progress ?: return
        val seconds = active.remainingSeconds()
        val arrival = java.time.LocalTime.now().plusSeconds(seconds.toLong())
        val phrases = com.masar.navigation.InstructionLanguage.phrases()
        container.navigation.say(phrases.remaining(seconds, progress.remainingDistanceMeters, arrival))
    }

    /** Entrée dans une zone de vigilance (ou approche) : bref message sur l'écran de la voiture. */
    private fun noticeVigilance(active: NavigationState.Active) {
        val zone = active.vigilance
        if (zone != null && !vigilanceShown) {
            val text = listOfNotNull(
                carContext.getString(R.string.navigation_danger_zone),
                zone.limitKmh?.let { "$it km/h" },
            ).joinToString(" · ")
            androidx.car.app.CarToast.makeText(carContext, text, androidx.car.app.CarToast.LENGTH_LONG).show()
        }
        vigilanceShown = zone != null
    }

    private fun signCue(maneuver: com.masar.data.routing.Maneuver): String? {
        if (!maneuver.hasSign) return null
        val number = maneuver.exitNumber?.let { carContext.getString(R.string.navigation_exit_number, it) }
        return (listOfNotNull(number) + maneuver.exitToward).joinToString(" · ")
    }

    private fun addLanes(step: Step.Builder, state: NavigationState.Active, index: Int, distanceMeters: Double) {
        val lanes = state.route.laneGuidance[index] ?: return
        if (lanes.size < 2 || lanes.all { it.valid } || distanceMeters > LANES_METERS) return
        lanes.forEach { lane ->
            val builder = androidx.car.app.navigation.model.Lane.Builder()
            lane.directions.ifEmpty { setOf(com.masar.data.routing.LaneDirection.STRAIGHT) }.forEach { direction ->
                builder.addDirection(
                    CarLane.create(carShape(direction), lane.valid),
                )
            }
            step.addLane(builder.build())
        }
        val px = (LANE_DP * carContext.resources.displayMetrics.density).toInt()
        val image = com.masar.navigation.ManeuverDrawables.lanes(carContext, lanes, px) { lane ->
            com.masar.ui.navigation.laneArrow(lane, state.route.maneuvers.getOrNull(index)?.type)
        }
        step.setLanesImage(CarIcon.Builder(IconCompat.createWithBitmap(image)).build())
    }

    private fun carShape(direction: com.masar.data.routing.LaneDirection): Int = when (direction) {
        com.masar.data.routing.LaneDirection.SHARP_LEFT -> CarLane.SHAPE_SHARP_LEFT
        com.masar.data.routing.LaneDirection.LEFT -> CarLane.SHAPE_NORMAL_LEFT
        com.masar.data.routing.LaneDirection.SLIGHT_LEFT -> CarLane.SHAPE_SLIGHT_LEFT
        com.masar.data.routing.LaneDirection.STRAIGHT -> CarLane.SHAPE_STRAIGHT
        com.masar.data.routing.LaneDirection.SLIGHT_RIGHT -> CarLane.SHAPE_SLIGHT_RIGHT
        com.masar.data.routing.LaneDirection.RIGHT -> CarLane.SHAPE_NORMAL_RIGHT
        com.masar.data.routing.LaneDirection.SHARP_RIGHT -> CarLane.SHAPE_SHARP_RIGHT
        com.masar.data.routing.LaneDirection.UTURN -> CarLane.SHAPE_U_TURN_LEFT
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

    private fun icon(type: ManeuverType?): Int = com.masar.navigation.ManeuverDrawables.of(type)

    private companion object {
        const val KM = 1_000.0
        const val ROUND_M = 10
        const val LANES_METERS = 1_000.0
        const val LANE_DP = 32
    }
}
