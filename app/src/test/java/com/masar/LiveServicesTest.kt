@file:Suppress("MaxLineLength")

package com.masar

import com.masar.core.common.Outcome
import com.masar.core.geo.GeoPoint
import com.masar.data.fuel.FuelPriceRepository
import com.masar.data.fuel.FuelType
import com.masar.data.fuel.fuelPrice
import com.masar.data.places.PlacesRepository
import com.masar.data.places.PoiCategory
import com.masar.data.routing.RouteOptions
import com.masar.data.routing.ValhallaRoutingRepository
import com.masar.data.search.BanPlaceSource
import com.masar.data.search.BusinessPlaceSource
import com.masar.data.search.PhotonPlaceSource
import com.masar.data.traffic.TrafficRepository
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Essais contre les vrais services gratuits (Valhalla, BAN, Photon, Overpass, Bison Futé, prix-carburants).
 * Lancés à la main : ./gradlew testDebugUnitTest -Pmasar.live=true --tests '*LiveServicesTest*'
 */
class LiveServicesTest {

    private val client = com.masar.core.network.HttpClients.create("Masar/test (Android)").newBuilder()
        .callTimeout(90, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).build()
    private val routing = ValhallaRoutingRepository(client, language = { "fr-FR" })

    private fun log(text: String) = println("LIVE $text")

    private fun checkRoute(name: String, from: GeoPoint, to: GeoPoint) = runBlocking {
        val result = routing.routes(from, to, RouteOptions(), null)
        assertTrue("$name: $result", result is Outcome.Success)
        val routes = (result as Outcome.Success).value
        val route = routes.first()
        log(
            "$name: ${routes.size} itinéraires, ${"%.1f".format(
                route.distanceMeters / 1000,
            )} km, ${(route.durationSeconds / 60).toInt()} min, ${route.maneuvers.size} manœuvres, péages=${route.hasTolls}",
        )
        route.maneuvers.take(6).forEach { log("  · ${it.instruction} | ${it.type} | rue=${it.streetName}") }
        val attributes = routing.roadAttributes(route)
        val limits = attributes.speedLimits.map { it.kmh }.distinct().sorted()
        val laneCounts = attributes.lanes.map { it.lanes }.distinct().sorted()
        log(
            "  limites=${attributes.speedLimits.size} $limits, tunnels=${attributes.tunnels.size}, voies=${attributes.lanes.size} $laneCounts",
        )
        val lanes = routing.laneGuidance(route, RouteOptions(), emptyList())
        log("  voies conseillées sur ${lanes.size} manœuvres")
        lanes.entries.take(4).forEach { (index, list) ->
            log(
                "    manœuvre $index « ${route.maneuvers.getOrNull(index)?.instruction} » : ${list.joinToString(" | ") {
                    "${it.directions}${if (it.valid) "*" else ""}"
                }}",
            )
        }
        assertTrue("$name: limitations", attributes.speedLimits.isNotEmpty())
    }

    @Test
    fun `paris to versailles through the saint-cloud tunnel`() =
        checkRoute("Paris → Versailles", GeoPoint(48.8566, 2.3522), GeoPoint(48.8049, 2.1204))

    @Test
    fun `tunis to sousse`() = checkRoute("Tunis → Sousse", GeoPoint(36.8065, 10.1815), GeoPoint(35.8256, 10.6084))

    @Test
    fun `search sources`() = runBlocking {
        val near = GeoPoint(48.8566, 2.3522)
        BanPlaceSource(client).search("8 rue de rivoli paris", near).let { r ->
            log("BAN: ${r.map { it.name + " / " + it.address }}")
            assertTrue(r.isNotEmpty())
        }
        PhotonPlaceSource(client, { "fr" }).search("tour eiffel", near).let { r ->
            log("Photon: ${r.map { it.name + " / " + it.address }}")
            assertTrue(r.isNotEmpty())
        }
        BusinessPlaceSource(client).search("doctolib", near).let { r ->
            log("Entreprises: ${r.map { it.name + " / " + it.address }}")
        }
        PhotonPlaceSource(client, {
            "fr"
        }).search("mosquée zitouna tunis", GeoPoint(36.8, 10.17)).let { r ->
            log("Photon Tunis: ${r.map { it.name + " / " + it.address }}")
        }
    }

    @Test
    fun `overpass places, fuel prices and traffic`() = runBlocking {
        val places = PlacesRepository(client)
        val center = GeoPoint(48.8420, 2.3550)
        for (category in listOf(PoiCategory.PARKING, PoiCategory.MOSQUE, PoiCategory.FUEL)) {
            val r = places.around(category, center, 1500)
            log("Overpass $category: ${(r as? Outcome.Success)?.value?.size ?: r}")
        }
        val fuel = (
            places.around(
                PoiCategory.FUEL,
                GeoPoint(48.8566, 2.3522),
                3000,
            ) as? Outcome.Success
            )?.value.orEmpty()
        val priced = FuelPriceRepository(client).enrich(fuel)
        log(
            "Carburants : ${priced.count {
                it.fuelPrice(FuelType.GAZOLE) != null
            }}/${priced.size} stations avec prix gazole",
        )
        val line = listOf(GeoPoint(48.70, 2.30), GeoPoint(48.80, 2.33), GeoPoint(48.85, 2.35))
        val geometry = com.masar.core.geo.RouteGeometry(line)
        val report = TrafficRepository(client, tomTomKey = { null }).along(geometry, line)
        log("Trafic (sans clé) : ${report.incidents.size} événements, source=${report.source}")
    }

    /** Noms connus (gymnase, centre médical…) près d'un centre-ville : les lieux proches doivent sortir en tête. */
    @Test
    fun searchFindsKnownPlacesNearby() = runBlocking {
        val search = com.masar.data.search.SearchRepository(
            listOf(
                BanPlaceSource(client),
                com.masar.data.search.IgnPoiSource(client),
                BusinessPlaceSource(client),
                PhotonPlaceSource(client, language = { "fr" }),
            ),
        )
        val evry = GeoPoint(48.6293, 2.4410)
        listOf("gymnase", "centre médical", "piscine", "hôpital", "gymnase jean moulin").forEach { query ->
            val places = (search.search(query, evry) as Outcome.Success).value
            log("« $query » :")
            places.take(5).forEach { p ->
                val km = com.masar.core.geo.GeoMath.distanceMeters(evry, p.location) / 1000
                log("  · ${p.name} | ${p.address} | ${"%.0f".format(km)} km")
            }
            val first = places.first()
            assertTrue(
                "$query : ${first.name}",
                com.masar.core.geo.GeoMath.distanceMeters(evry, first.location) < 30_000,
            )
        }
        val tunis = GeoPoint(36.8065, 10.1815)
        val clinics = (search.search("clinique", tunis) as? Outcome.Success)?.value.orEmpty()
        log("« clinique » à Tunis : ${clinics.take(5).joinToString { it.name }}")
    }
}
