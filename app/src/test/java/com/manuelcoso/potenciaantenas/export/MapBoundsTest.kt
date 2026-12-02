package com.manuelcoso.potenciaantenas.export

import com.manuelcoso.potenciaantenas.data.local.SampleEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MapBoundsTest {

    private fun sample(lat: Double, lon: Double) = SampleEntity(
        sessionId = 1,
        timestampMs = 0,
        lat = lat,
        lon = lon,
    )

    @Test
    fun `sin muestras no hay limites`() {
        assertNull(MapBounds.of(emptyList()))
    }

    @Test
    fun `un solo punto genera un recuadro minimo`() {
        val bounds = MapBounds.of(listOf(sample(38.9067, 1.4206)))!!
        assertTrue(bounds.latSpan >= 0.002)
        assertTrue(bounds.lonSpan >= 0.002)
        assertTrue(bounds.north > 38.9067)
        assertTrue(bounds.south < 38.9067)
        assertTrue(bounds.east > 1.4206)
        assertTrue(bounds.west < 1.4206)
    }

    @Test
    fun `el recuadro contiene todos los puntos`() {
        val points = listOf(
            sample(38.90, 1.40),
            sample(38.98, 1.30),
            sample(38.92, 1.43),
        )
        val bounds = MapBounds.of(points)!!
        points.forEach {
            assertTrue(it.lat in bounds.south..bounds.north)
            assertTrue(it.lon in bounds.west..bounds.east)
        }
    }

    @Test
    fun `ignora coordenadas invalidas`() {
        val bounds = MapBounds.of(listOf(sample(200.0, 300.0)))
        assertNull(bounds)
    }

    @Test
    fun `centro del recuadro`() {
        val bounds = MapBounds.of(listOf(sample(38.0, 1.0), sample(39.0, 2.0)))!!
        assertNotNull(bounds)
        assertEquals(38.5, bounds.centerLat, 0.001)
        assertEquals(1.5, bounds.centerLon, 0.001)
    }
}
