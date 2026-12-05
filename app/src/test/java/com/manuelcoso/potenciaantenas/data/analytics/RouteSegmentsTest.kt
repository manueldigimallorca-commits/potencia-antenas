package com.manuelcoso.potenciaantenas.data.analytics

import com.manuelcoso.potenciaantenas.data.local.SampleEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteSegmentsTest {

    private fun sample(
        time: Long,
        lat: Double,
        lon: Double,
        rsrp: Int?,
    ) = SampleEntity(
        sessionId = 1,
        timestampMs = time,
        lat = lat,
        lon = lon,
        rsrpDbm = rsrp,
        networkType = "LTE",
    )

    @Test
    fun `no promedia cobertura de operadores distintos`() {
        val samples = listOf(
            sample(1_000, 39.0, 2.0, -75).copy(operator = "DIGI ES"),
            sample(3_000, 39.0001, 2.0, -75).copy(operator = "DIGI ES"),
            sample(5_000, 39.0002, 2.0, -115).copy(operator = "Otra red"),
            sample(7_000, 39.0003, 2.0, -115).copy(operator = "Otra red"),
        )
        val segments = RouteSegments.build(samples)
        assertEquals(listOf("#2E7D32", "#D32F2F"), segments.map { it.color })
    }

    @Test
    fun `la tolerancia de autovia no cubre un hueco largo de gps`() {
        val samples = listOf(
            sample(1_000, 39.0, 2.0, -90),
            sample(61_000, 39.0063, 2.0, -90),
        )
        assertTrue(RouteSegments.build(samples).isEmpty())
    }

    @Test
    fun `conserva tramos de autovia con un intervalo de diez segundos`() {
        val samples = listOf(
            sample(1_000, 39.0, 2.0, -90),
            sample(11_000, 39.0025, 2.0, -90),
        )
        assertEquals(1, RouteSegments.build(samples).size)
    }

    @Test
    fun `las lecturas cercanas no colorean un tramo sin radio en ambos extremos`() {
        val samples = listOf(
            sample(1_000, 39.0, 2.0, -75),
            sample(3_000, 39.0001, 2.0, null),
            sample(5_000, 39.0002, 2.0, null),
        )
        assertEquals("#9E9E9E", RouteSegments.build(samples).last().color)
    }

    @Test
    fun `une muestras cercanas y colorea por calidad`() {
        val samples = listOf(
            sample(1_000, 38.9067, 1.4206, -70),
            sample(3_000, 38.9068, 1.4207, -75),
            sample(5_000, 38.9069, 1.4208, -120),
        )
        val segments = RouteSegments.build(samples)
        assertEquals(2, segments.size)
        assertFalse(segments[0].weak)
        assertFalse(segments[1].weak) // el suavizado de la ventana lo mantiene fuera de crítica
    }

    @Test
    fun `filtra solo zonas debiles`() {
        val samples = listOf(
            sample(1_000, 38.9067, 1.4206, -70),
            sample(3_000, 38.9068, 1.4207, -70),
            sample(5_000, 38.9069, 1.4208, -115),
            sample(7_000, 38.9070, 1.4209, -118),
        )
        val all = RouteSegments.build(samples)
        val weak = RouteSegments.build(samples, weakOnly = true)
        assertTrue(all.size > weak.size)
        assertTrue(weak.isNotEmpty())
        weak.forEach { assertTrue(it.weak) }
    }

    @Test
    fun `corta la linea en huecos de gps`() {
        val samples = listOf(
            sample(1_000, 38.9067, 1.4206, -80),
            sample(3_000, 39.1000, 1.6000, -80), // salto enorme
            sample(5_000, 39.1001, 1.6001, -80),
        )
        val segments = RouteSegments.build(samples)
        assertEquals(1, segments.size)
    }

    @Test
    fun `sin rsrp dibuja un tramo gris para no perder la huella`() {
        val samples = listOf(
            sample(1_000, 38.9067, 1.4206, null),
            sample(3_000, 38.9068, 1.4207, null),
        )
        val segments = RouteSegments.build(samples)
        assertEquals(1, segments.size)
        assertEquals("#9E9E9E", segments.first().color)
        assertFalse(segments.first().weak)
    }
}
