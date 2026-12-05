package com.manuelcoso.potenciaantenas.telephony

import com.manuelcoso.potenciaantenas.domain.model.CellSnapshot
import com.manuelcoso.potenciaantenas.domain.model.NetworkType
import com.manuelcoso.potenciaantenas.domain.model.SimInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CellSelectorTest {
    private val digi = SimInfo(1, 0, "DIGI ES", null)
    private val other = SimInfo(2, 1, "Otro operador", null)

    @Test
    fun `un movil con otra sim admite la alternativa salvo si se exige digi`() {
        val readings = listOf(SimReading(other, listOf(cell(NetworkType.LTE, -95))))
        assertEquals(other, CellSelector.select(readings, "Digi", 50_000)?.sim)
        assertNull(CellSelector.select(readings, "Digi", 50_000, allowOtherOperators = false))
        assertEquals(other, CellSelector.select(readings, "", 50_000, allowOtherOperators = false)?.sim)
    }

    @Test
    fun `prioriza digi aunque la otra sim tenga mejor señal`() {
        val readings = listOf(
            SimReading(digi, listOf(cell(NetworkType.LTE, -105))),
            SimReading(other, listOf(cell(NetworkType.LTE, -80))),
        )
        assertEquals(digi, CellSelector.select(readings, "Digi", 50_000)?.sim)
    }

    @Test
    fun `la clasificacion de nr solo usa el ancla lte de su propia sim`() {
        val nr = cell(NetworkType.NR_SA, -100)
        val lte = cell(NetworkType.LTE, -90)
        val separateSims = listOf(SimReading(digi, listOf(nr)), SimReading(other, listOf(lte)))
        assertEquals(NetworkType.NR_SA, CellSelector.select(separateSims, "", 50_000)?.networkType)

        val sameSim = listOf(SimReading(digi, listOf(lte, nr)))
        assertEquals(NetworkType.NR_NSA, CellSelector.select(sameSim, "Digi", 50_000)?.networkType)

        val strongLte = listOf(SimReading(digi, listOf(lte.copy(rsrpDbm = -75), nr)))
        assertEquals(NetworkType.LTE, CellSelector.select(strongLte, "Digi", 50_000)?.networkType)
    }

    @Test
    fun `descarta una medida antigua de la sim preferida`() {
        val readings = listOf(
            SimReading(digi, listOf(cell(NetworkType.LTE, -80).copy(measuredAtElapsedMs = 10_000))),
            SimReading(other, listOf(cell(NetworkType.LTE, -95))),
        )
        assertEquals(other, CellSelector.select(readings, "Digi", 50_000)?.sim)
    }

    private fun cell(type: NetworkType, rsrp: Int) = CellSnapshot(
        networkType = type,
        rsrpDbm = rsrp,
        rsrqDb = null,
        sinrDb = null,
        rssnrDb = null,
        level = null,
        pci = null,
        arfcn = null,
        band = null,
        isServing = true,
        measuredAtElapsedMs = 45_000,
    )
}
