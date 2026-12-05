package com.manuelcoso.potenciaantenas.data.analytics

import com.manuelcoso.potenciaantenas.data.local.SampleEntity
import com.manuelcoso.potenciaantenas.domain.Geo
import com.manuelcoso.potenciaantenas.domain.SignalPalette
import com.manuelcoso.potenciaantenas.domain.SignalThresholds
import com.manuelcoso.potenciaantenas.domain.model.SignalQuality
import kotlin.math.roundToInt

/** Tramo de ruta entre dos muestras, coloreado por la calidad media. */
data class RouteSegment(
    val fromLat: Double,
    val fromLon: Double,
    val toLat: Double,
    val toLon: Double,
    val color: String,
    val weak: Boolean,
)

/**
 * Convierte las muestras en una línea continua coloreada por RSRP. Suaviza la
 * señal con una ventana móvil y corta la línea en huecos de GPS para no dibujar
 * saltos falsos. Es la base del mapa en vivo, del HTML y del PDF.
 */
object RouteSegments {

    private const val MIN_JUMP_THRESHOLD_METERS = 250.0
    private const val MAX_PLAUSIBLE_SPEED_MPS = 55.0
    private const val MAX_ROAD_SAMPLE_INTERVAL_MS = 15_000L
    private const val MAX_GAP_MS = 120_000L
    private const val SMOOTHING_RADIUS = 2

    fun build(samples: List<SampleEntity>, weakOnly: Boolean = false): List<RouteSegment> {
        if (samples.size < 2) return emptyList()

        val breaksBefore = BooleanArray(samples.size)
        for (index in 1 until samples.size) {
            breaksBefore[index] = hasBreak(samples[index - 1], samples[index])
        }
        val smoothed = smoothedRsrp(samples, breaksBefore)
        val result = ArrayList<RouteSegment>(samples.size - 1)
        for (index in 1 until samples.size) {
            val from = samples[index - 1]
            val to = samples[index]

            if (breaksBefore[index]) continue

            val values = if (from.rsrpDbm == null && to.rsrpDbm == null) {
                emptyList()
            } else {
                listOfNotNull(smoothed[index - 1], smoothed[index])
            }
            val average = values.takeIf { it.isNotEmpty() }?.average()
            val quality = SignalThresholds.qualityOf(average?.roundToInt())
            val weak = quality == SignalQuality.FAIR || quality == SignalQuality.CRITICAL
            if (weakOnly && !weak) continue

            result.add(
                RouteSegment(
                    fromLat = from.lat,
                    fromLon = from.lon,
                    toLat = to.lat,
                    toLon = to.lon,
                    color = SignalPalette.hexFor(quality),
                    weak = weak,
                ),
            )
        }
        return result
    }

    private fun hasBreak(from: SampleEntity, to: SampleEntity): Boolean {
        val fromOperator = from.operator?.trim()?.takeIf(String::isNotEmpty)
        val toOperator = to.operator?.trim()?.takeIf(String::isNotEmpty)
        if (fromOperator != null && toOperator != null && !fromOperator.equals(toOperator, ignoreCase = true)) {
            return true
        }
        val elapsedMs = to.timestampMs - from.timestampMs
        if (elapsedMs > MAX_GAP_MS) return true
        val jumpThreshold = if (elapsedMs in 0L..MAX_ROAD_SAMPLE_INTERVAL_MS) {
            maxOf(MIN_JUMP_THRESHOLD_METERS, elapsedMs / 1000.0 * MAX_PLAUSIBLE_SPEED_MPS)
        } else {
            MIN_JUMP_THRESHOLD_METERS
        }
        return Geo.distanceMeters(from.lat, from.lon, to.lat, to.lon) > jumpThreshold
    }

    private fun smoothedRsrp(samples: List<SampleEntity>, breaksBefore: BooleanArray): List<Double?> =
        samples.indices.map { index ->
            var start = index
            var end = index
            while (start > 0 && index - start < SMOOTHING_RADIUS && !breaksBefore[start]) start--
            while (end < samples.lastIndex && end - index < SMOOTHING_RADIUS && !breaksBefore[end + 1]) end++
            val operator = samples[index].operator?.trim()
            val values = (start..end).mapNotNull { position ->
                val sample = samples[position]
                sample.rsrpDbm?.toDouble()?.takeIf { sample.operator?.trim().equals(operator, ignoreCase = true) }
            }
            if (values.isEmpty()) null else values.average()
        }
}
