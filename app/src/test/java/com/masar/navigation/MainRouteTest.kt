package com.masar.navigation

import com.masar.core.geo.GeoPoint
import com.masar.core.geo.RouteGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Trajet inventé : 3 km plein est, sur l'équateur. */
class MainRouteTest {
    private val m = 1 / 111_320.0
    private val main = RouteGeometry((0..30).map { GeoPoint(0.0, it * 100 * m) })

    private fun at(east: Double, north: Double) = GeoPoint(north * m, east * m)

    @Test
    fun `sur le trace principal`() {
        assertEquals(MainRoute.Plan.OnRoute, MainRoute.plan(main, at(1000.0, 10.0)))
    }

    @Test
    fun `a cote du trace, on le rejoint plus loin`() {
        val plan = MainRoute.plan(main, at(1000.0, 300.0)) as MainRoute.Plan.Rejoin
        val along = main.project(checkNotNull(plan.point)).distanceAlongMeters
        assertTrue("rejoint à $along m", along in 1350.0..1450.0)
    }

    @Test
    fun `pres de la fin, directement a la destination`() {
        val plan = MainRoute.plan(main, at(2700.0, 300.0)) as MainRoute.Plan.Rejoin
        assertNull(plan.point)
    }
}
