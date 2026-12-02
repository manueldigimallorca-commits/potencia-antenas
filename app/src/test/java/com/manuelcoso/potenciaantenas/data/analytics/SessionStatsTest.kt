package com.manuelcoso.potenciaantenas.data.analytics

import com.manuelcoso.potenciaantenas.data.local.SampleEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionStatsTest {

    private fun sample(
        timestamp: Long,
        rsrp: Int?,
        lat: Double = 38.9067,
        lon: Double = 1.4206,
        operator: String? = "Digi",
        network: String = "LTE",
    ) = SampleEntity(
        sessionId = 1L,
        timestampMs = timestamp,
        lat = lat,
        lon = lon,
        operator = operator,
        networkType = network,
        rsrpDbm = rsrp,
    )

    @Test
    fun `calcula distribucion media y peores puntos`() {
        val samples = listOf(
            sample(1_000, -70, lat = 38.9067, lon = 1.4206),
            sample(2_000, -90, lat = 38.9077, lon = 1.4206, network = "NR_NSA"),
            sample(3_000, -100, lat = 38.9087, lon = 1.4206),
            sample(4_000, -120, lat = 38.9097, lon = 1.4206),
            sample(5_000, null, lat = 38.9107, lon = 1.4206),
        )

        val stats = SessionStats.from(samples, startedAt = 1_000, endedAt = 5_000)

        assertEquals(5, stats.sampleCount)
        assertEquals(4, stats.rfSampleCount)
        assertEquals(1, stats.excellent)
        assertEquals(1, stats.good)
        assertEquals(1, stats.fair)
        assertEquals(1, stats.critical)
        assertEquals(1, stats.unknown)
        assertEquals(-95.0, stats.avgRsrp!!, 0.001)
        assertEquals(-120, stats.minRsrp)
        assertEquals(-70, stats.maxRsrp)
        assertEquals(50.0, stats.weakPercent, 0.001)
        assertEquals(1, stats.nrSamples)
        assertEquals(4, stats.lteSamples)
        assertEquals(4_000L, stats.durationMs)
        assertTrue(stats.distanceMeters > 0.0)
        assertEquals(-120, stats.worst.first().rsrpDbm)
    }

    @Test
    fun `sin muestras de radio no divide por cero`() {
        val stats = SessionStats.from(listOf(sample(1_000, null)), startedAt = 1_000, endedAt = 2_000)
        assertEquals(0.0, stats.weakPercent, 0.0001)
        assertEquals(null, stats.avgRsrp)
        assertTrue(stats.worst.isEmpty())
    }

    @Test
    fun `ordena operadores por frecuencia`() {
        val samples = listOf(
            sample(1_000, -80, operator = "Digi"),
            sample(2_000, -80, operator = "Movistar"),
            sample(3_000, -80, operator = "Digi"),
        )
        val stats = SessionStats.from(samples)
        assertEquals(listOf("Digi", "Movistar"), stats.operators)
    }
}
