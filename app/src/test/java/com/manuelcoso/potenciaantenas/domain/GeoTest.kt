package com.manuelcoso.potenciaantenas.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GeoTest {

    @Test
    fun `distancia Eivissa - Sant Antoni en rango razonable`() {
        val meters = Geo.distanceMeters(38.9067, 1.4206, 38.9807, 1.3045)
        assertTrue("Distancia inesperada: $meters", meters in 11_000.0..15_000.0)
    }

    @Test
    fun `distancia al mismo punto es cero`() {
        val meters = Geo.distanceMeters(38.9, 1.42, 38.9, 1.42)
        assertTrue(meters < 0.001)
    }

    @Test
    fun `valida coordenadas`() {
        assertTrue(Geo.isValid(38.9, 1.42))
        assertFalse(Geo.isValid(91.0, 1.42))
        assertFalse(Geo.isValid(0.0, 0.0))
        assertFalse(Geo.isValid(Double.NaN, 1.0))
    }
}
