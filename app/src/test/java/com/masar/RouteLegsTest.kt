package com.masar

import com.masar.core.geo.GeoPoint
import com.masar.core.geo.RouteGeometry
import com.masar.core.geo.RouteLegs
import org.junit.Assert.assertEquals
import org.junit.Test

class RouteLegsTest {

    private val line = RouteGeometry((0..20).map { GeoPoint(48.85, 2.30 + it * 0.01) })

    @Test
    fun `route is cut at each stop, in order`() {
        val legs = RouteLegs.split(line, listOf(GeoPoint(48.85, 2.355), GeoPoint(48.85, 2.425)))
        assertEquals(3, legs.size)
        assertEquals(2.30, legs[0].first().longitude, 1e-9)
        assertEquals(2.355, legs[0].last().longitude, 1e-4)
        assertEquals(2.355, legs[1].first().longitude, 1e-4)
        assertEquals(2.425, legs[1].last().longitude, 1e-4)
        assertEquals(2.50, legs[2].last().longitude, 1e-9)
    }

    @Test
    fun `no stop gives the whole route, far stops are ignored`() {
        assertEquals(1, RouteLegs.split(line, emptyList()).size)
        assertEquals(1, RouteLegs.split(line, listOf(GeoPoint(47.0, 2.4))).size)
    }

    @Test
    fun `letters follow the alphabet`() {
        assertEquals("A", RouteLegs.letter(0))
        assertEquals("C", RouteLegs.letter(2))
        assertEquals("AA", RouteLegs.letter(26))
    }
}
