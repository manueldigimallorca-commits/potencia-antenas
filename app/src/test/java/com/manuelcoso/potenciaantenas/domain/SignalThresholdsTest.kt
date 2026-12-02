package com.manuelcoso.potenciaantenas.domain

import com.manuelcoso.potenciaantenas.domain.model.SignalQuality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SignalThresholdsTest {

    @Test
    fun `limites exactos de la escala RSRP`() {
        assertEquals(SignalQuality.EXCELLENT, SignalThresholds.qualityOf(-80))
        assertEquals(SignalQuality.GOOD, SignalThresholds.qualityOf(-81))
        assertEquals(SignalQuality.GOOD, SignalThresholds.qualityOf(-95))
        assertEquals(SignalQuality.FAIR, SignalThresholds.qualityOf(-96))
        assertEquals(SignalQuality.FAIR, SignalThresholds.qualityOf(-110))
        assertEquals(SignalQuality.CRITICAL, SignalThresholds.qualityOf(-111))
        assertEquals(SignalQuality.UNKNOWN, SignalThresholds.qualityOf(null))
    }

    @Test
    fun `zonas debiles incluyen regular y critica`() {
        assertFalse(SignalThresholds.isWeak(-80))
        assertFalse(SignalThresholds.isWeak(-95))
        assertTrue(SignalThresholds.isWeak(-96))
        assertTrue(SignalThresholds.isWeak(-120))
        assertFalse(SignalThresholds.isWeak(null))
    }
}
