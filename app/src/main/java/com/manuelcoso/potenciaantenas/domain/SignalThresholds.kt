package com.manuelcoso.potenciaantenas.domain

import com.manuelcoso.potenciaantenas.domain.model.SignalQuality

/**
 * Escala estándar RSRP usada en toda la app y en las exportaciones:
 *  - Excelente: >= -80 dBm
 *  - Buena:     -81 a -95 dBm
 *  - Regular:   -96 a -110 dBm
 *  - Crítica:   < -110 dBm
 */
object SignalThresholds {
    const val EXCELLENT_DBM = -80
    const val GOOD_DBM = -95
    const val FAIR_DBM = -110

    fun qualityOf(rsrpDbm: Int?): SignalQuality = when {
        rsrpDbm == null -> SignalQuality.UNKNOWN
        rsrpDbm >= EXCELLENT_DBM -> SignalQuality.EXCELLENT
        rsrpDbm >= GOOD_DBM -> SignalQuality.GOOD
        rsrpDbm >= FAIR_DBM -> SignalQuality.FAIR
        else -> SignalQuality.CRITICAL
    }

    /** Zona débil = regular o crítica (<= -96 dBm). */
    fun isWeak(rsrpDbm: Int?): Boolean = when (qualityOf(rsrpDbm)) {
        SignalQuality.FAIR, SignalQuality.CRITICAL -> true
        else -> false
    }
}
