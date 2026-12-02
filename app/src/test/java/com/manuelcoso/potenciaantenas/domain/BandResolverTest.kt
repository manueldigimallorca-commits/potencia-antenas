package com.manuelcoso.potenciaantenas.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BandResolverTest {

    @Test
    fun `mapea EARFCN de LTE a banda`() {
        assertEquals("B1", BandResolver.lteBand(100))
        assertEquals("B3", BandResolver.lteBand(1300))
        assertEquals("B7", BandResolver.lteBand(3000))
        assertEquals("B8", BandResolver.lteBand(3600))
        assertEquals("B20", BandResolver.lteBand(6300))
        assertEquals("B28", BandResolver.lteBand(9410))
        assertEquals("B40", BandResolver.lteBand(38950))
        assertNull(BandResolver.lteBand(0))
        assertNull(BandResolver.lteBand(null))
        assertNull(BandResolver.lteBand(99999))
    }

    @Test
    fun `mapea NR-ARFCN de 5G a banda`() {
        assertEquals("n1", BandResolver.nrBand(428000))
        assertEquals("n3", BandResolver.nrBand(368000))
        assertEquals("n78", BandResolver.nrBand(632628))
        assertEquals("n20", BandResolver.nrBand(158500))
        // 160500 cae fuera de n20 pero dentro de n28.
        assertEquals("n28", BandResolver.nrBand(160500))
        assertEquals("n41", BandResolver.nrBand(500000))
        assertNull(BandResolver.nrBand(-1))
    }

    @Test
    fun `banda generica segun tecnologia`() {
        assertEquals("B3", BandResolver.bandFor("LTE", 1300))
        assertEquals("n78", BandResolver.bandFor("NR_NSA", 632628))
        assertNull(BandResolver.bandFor("UNKNOWN", 1300))
    }
}
