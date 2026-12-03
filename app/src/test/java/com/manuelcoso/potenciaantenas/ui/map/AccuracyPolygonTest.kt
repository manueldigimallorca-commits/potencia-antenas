package com.manuelcoso.potenciaantenas.ui.map

import com.manuelcoso.potenciaantenas.domain.Geo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AccuracyPolygonTest {

    @Test
    fun `el anillo se cierra y rodea el centro`() {
        val lat = 39.57
        val lon = 2.65
        val accuracy = 30f
        val ring = AccuracyPolygon.ring(lat, lon, accuracy, segments = 24)

        assertEquals(25, ring.size)
        assertEquals(ring.first().latitude(), ring.last().latitude(), 1e-9)
        assertEquals(ring.first().longitude(), ring.last().longitude(), 1e-9)

        ring.forEach { point ->
            val distance = Geo.distanceMeters(lat, lon, point.latitude(), point.longitude())
            assertTrue("Radio inesperado: $distance", distance in 25.0..35.0)
        }
    }

    @Test
    fun `limita precisiones absurdas`() {
        val tiny = AccuracyPolygon.ring(40.0, -3.5, 0f, segments = 8)
        val huge = AccuracyPolygon.ring(40.0, -3.5, 10_000f, segments = 8)
        assertTrue(tiny.isNotEmpty())
        assertTrue(huge.isNotEmpty())
        val tinyDistance = Geo.distanceMeters(40.0, -3.5, tiny[0].latitude(), tiny[0].longitude())
        val hugeDistance = Geo.distanceMeters(40.0, -3.5, huge[0].latitude(), huge[0].longitude())
        assertTrue(tinyDistance < 5.0)
        assertTrue(hugeDistance < 600.0)
    }
}
