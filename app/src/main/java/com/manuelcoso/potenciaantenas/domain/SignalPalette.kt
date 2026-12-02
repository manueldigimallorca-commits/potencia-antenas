package com.manuelcoso.potenciaantenas.domain

import com.manuelcoso.potenciaantenas.domain.model.SignalQuality

/** Colores únicos compartidos por mapa, estadísticas e informes. */
object SignalPalette {
    const val EXCELLENT = "#2E7D32"
    const val GOOD = "#7CB342"
    const val FAIR = "#F9A825"
    const val CRITICAL = "#D32F2F"
    const val UNKNOWN = "#9E9E9E"

    fun hexFor(quality: SignalQuality): String = when (quality) {
        SignalQuality.EXCELLENT -> EXCELLENT
        SignalQuality.GOOD -> GOOD
        SignalQuality.FAIR -> FAIR
        SignalQuality.CRITICAL -> CRITICAL
        SignalQuality.UNKNOWN -> UNKNOWN
    }

    fun hexForRsrp(rsrpDbm: Int?): String = hexFor(SignalThresholds.qualityOf(rsrpDbm))
}
