package com.manuelcoso.potenciaantenas.simulation

import com.manuelcoso.potenciaantenas.domain.Geo
import org.junit.Assert.assertTrue
import org.junit.Test

class SimulationEngineTest {

    @Test
    fun `la ruta se mantiene cerca del centro elegido`() {
        val centerLat = 39.57
        val centerLon = 2.65
        val engine = SimulationEngine(centerLat, centerLon)
        repeat(250) {
            val fix = engine.next()
            val distance = Geo.distanceMeters(centerLat, centerLon, fix.lat, fix.lon)
            assertTrue("Distancia inesperada: $distance", distance in 50.0..1_500.0)
        }
    }

    @Test
    fun `el centro por defecto esta dentro de Espana`() {
        val engine = SimulationEngine()
        val fix = engine.next()
        assertTrue(fix.lat in 35.0..44.5)
        assertTrue(fix.lon in -9.5..4.5)
    }

    @Test
    fun `genera metricas de radio validas`() {
        val engine = SimulationEngine(40.0, -3.5)
        repeat(50) {
            val cell = engine.next().cell
            assertTrue(cell.rsrpDbm != null && cell.rsrpDbm!! in -130..-50)
            assertTrue(cell.pci != null)
            assertTrue(cell.band != null)
        }
    }
}
