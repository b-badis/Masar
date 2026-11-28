package com.morched.core.geo

import org.junit.Assert.assertEquals
import org.junit.Test

class PolylineTest {

    @Test
    fun `decodes the reference example at precision 5`() {
        val points = Polyline.decode("_p~iF~ps|U_ulLnnqC_mqNvxq`@", precision = 5)
        assertEquals(3, points.size)
        assertEquals(38.5, points[0].latitude, 1e-6)
        assertEquals(-120.2, points[0].longitude, 1e-6)
        assertEquals(43.252, points[2].latitude, 1e-6)
        assertEquals(-126.453, points[2].longitude, 1e-6)
    }

    @Test
    fun `encode then decode at precision 6 is lossless`() {
        val original = listOf(GeoPoint(48.856614, 2.352222), GeoPoint(36.806496, 10.181532), GeoPoint(-33.8, 151.2))
        val decoded = Polyline.decode(Polyline.encode(original))
        original.zip(decoded).forEach { (a, b) ->
            assertEquals(a.latitude, b.latitude, 1e-6)
            assertEquals(a.longitude, b.longitude, 1e-6)
        }
    }

    @Test
    fun `empty string decodes to no point`() {
        assertEquals(0, Polyline.decode("").size)
    }
}
