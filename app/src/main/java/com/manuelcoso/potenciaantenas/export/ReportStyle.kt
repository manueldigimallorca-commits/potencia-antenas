package com.manuelcoso.potenciaantenas.export

import com.manuelcoso.potenciaantenas.domain.SignalPalette
import com.manuelcoso.potenciaantenas.domain.SignalThresholds.EXCELLENT_DBM
import com.manuelcoso.potenciaantenas.domain.SignalThresholds.FAIR_DBM
import com.manuelcoso.potenciaantenas.domain.SignalThresholds.GOOD_DBM
import java.util.Locale

internal object ReportStyle {
    val locale: Locale = Locale.forLanguageTag("es-ES")
    const val LEGEND_HEADING = "Calidad · RSRP (dBm)"

    val legend = listOf(
        "Excelente (≥ ${minus(EXCELLENT_DBM)})" to SignalPalette.EXCELLENT,
        "Buena (${minus(EXCELLENT_DBM - 1)} a ${minus(GOOD_DBM)})" to SignalPalette.GOOD,
        "Regular (${minus(GOOD_DBM - 1)} a ${minus(FAIR_DBM)})" to SignalPalette.FAIR,
        "Crítica (< ${minus(FAIR_DBM)})" to SignalPalette.CRITICAL,
        "Sin datos" to SignalPalette.UNKNOWN,
    )

    fun distance(meters: Double): String = when {
        meters < 1000.0 -> String.format(locale, "%.0f m", meters)
        else -> String.format(locale, "%.1f km", meters / 1000.0)
    }

    fun duration(durationMs: Long): String {
        val seconds = durationMs.coerceAtLeast(0) / 1000
        val hours = seconds / 3600
        val minutes = (seconds % 3600) / 60
        val remainder = seconds % 60
        return if (hours > 0) {
            String.format(locale, "%d:%02d:%02d", hours, minutes, remainder)
        } else {
            String.format(locale, "%02d:%02d", minutes, remainder)
        }
    }

    private fun minus(dbm: Int) = dbm.toString().replace('-', '−')
}
