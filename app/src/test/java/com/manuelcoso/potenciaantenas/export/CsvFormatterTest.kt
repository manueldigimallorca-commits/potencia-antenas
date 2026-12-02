package com.manuelcoso.potenciaantenas.export

import com.manuelcoso.potenciaantenas.data.local.SampleEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CsvFormatterTest {

    private val sample = SampleEntity(
        sessionId = 3L,
        timestampMs = 1_700_000_000_000L,
        lat = 38.9067,
        lon = 1.4206,
        accuracyM = 4.5f,
        speedMps = 8.2f,
        operator = "Digi, S.A.",
        simSlot = 0,
        networkType = "NR_NSA",
        rsrpDbm = -87,
        rsrqDb = -11,
        sinrDb = 14,
        level = 3,
        pci = 101,
        arfcn = 632628,
        band = "n78",
    )

    @Test
    fun `escapa campos con comas y comillas`() {
        assertEquals("\"a,b\"", CsvFormatter.field("a,b"))
        assertEquals("\"dice \"\"hola\"\"\"", CsvFormatter.field("dice \"hola\""))
        assertEquals("simple", CsvFormatter.field("simple"))
        assertEquals("", CsvFormatter.field(null))
    }

    @Test
    fun `genera cabecera y una fila por muestra`() {
        val csv = CsvFormatter.build(listOf(sample))
        val lines = csv.trim().lines()
        assertEquals(2, lines.size)
        assertEquals(CsvFormatter.HEADER, lines[0])
        assertTrue(lines[1].contains("\"Digi, S.A.\""))
        assertTrue(lines[1].contains("NR_NSA"))
        assertTrue(lines[1].contains("n78"))
        assertTrue(lines[1].contains("-87"))
        assertTrue(lines[1].contains("true"))
    }
}
