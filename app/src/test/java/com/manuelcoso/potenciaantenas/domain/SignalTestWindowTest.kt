package com.manuelcoso.potenciaantenas.domain

import com.manuelcoso.potenciaantenas.domain.model.CellSnapshot
import com.manuelcoso.potenciaantenas.domain.model.NetworkType
import com.manuelcoso.potenciaantenas.domain.model.SimInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SignalTestWindowTest {
    private val digi = SimInfo(10, 0, "DIGI ES", null)
    private val other = SimInfo(20, 1, "Otra red", null)

    @Test
    fun `cuenta una sola vez una lectura nueva del modem`() {
        val test = SignalTestWindow(startedAtMs = 1_000)
        val reading = cell(rsrp = -91, measuredAt = 1_010)
        test.record(digi, reading, receivedAtMs = 1_100)
        test.record(digi, reading.copy(rsrpDbm = -105), receivedAtMs = 1_200)
        test.record(digi, cell(rsrp = -106, measuredAt = 2_000), receivedAtMs = 2_100)

        assertEquals(2, test.count)
        assertEquals(-98.5, test.summarize().single().medianDbm, 0.0)
        assertEquals(-106, test.summarize().single().weakestDbm)
    }

    @Test
    fun `descarta cache antigua datos incompletos y lecturas fuera de plazo`() {
        val test = SignalTestWindow(startedAtMs = 1_000)
        test.record(digi, cell(-90, 999), receivedAtMs = 1_300)
        test.record(digi, cell(-90, 2_000), receivedAtMs = 1_300)
        test.record(digi, cell(-90, null), receivedAtMs = 2_000)
        test.record(digi, cell(null, 2_000), receivedAtMs = 2_000)
        test.record(digi, cell(-90, 30_950), receivedAtMs = 31_000)
        test.record(digi, cell(-90, 31_000), receivedAtMs = 31_000)

        assertEquals(0, test.count)
        assertTrue(test.summarize().isEmpty())
    }

    @Test
    fun `mantiene separadas las sim y las tecnologias`() {
        val test = SignalTestWindow(startedAtMs = 1_000)
        test.record(digi, cell(-90, 2_000), receivedAtMs = 2_000)
        test.record(other, cell(-110, 2_000), receivedAtMs = 2_000)
        test.record(digi, cell(-70, 3_000).copy(networkType = NetworkType.NR_SA), 3_000)

        assertEquals(listOf(digi, other, digi), test.summarize().map { it.source.sim })
        assertEquals(listOf(NetworkType.LTE, NetworkType.LTE, NetworkType.NR_SA), test.summarize().map { it.source.network })
        assertEquals(listOf(-90.0, -110.0, -70.0), test.summarize().map { it.medianDbm })
    }

    private fun cell(rsrp: Int?, measuredAt: Long?) = CellSnapshot(
        networkType = NetworkType.LTE,
        rsrpDbm = rsrp,
        rsrqDb = null,
        sinrDb = null,
        rssnrDb = null,
        level = null,
        pci = null,
        arfcn = null,
        band = null,
        isServing = true,
        measuredAtElapsedMs = measuredAt,
    )
}
