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

    private const val MAX_GAP_METERS = 250.0
    private const val MAX_GAP_MS = 120_000L
    private const val SMOOTHING_RADIUS = 2

    fun build(samples: List<SampleEntity>, weakOnly: Boolean = false): List<RouteSegment> {
        if (samples.size < 2) return emptyList()

        val smoothed = smoothedRsrp(samples)
        val result = ArrayList<RouteSegment>(samples.size - 1)
        for (index in 1 until samples.size) {
            val from = samples[index - 1]
            val to = samples[index]

            if (Geo.distanceMeters(from.lat, from.lon, to.lat, to.lon) > MAX_GAP_METERS) continue
            if (to.timestampMs - from.timestampMs > MAX_GAP_MS) continue

            val values = listOfNotNull(smoothed[index - 1], smoothed[index])
            if (values.isEmpty()) continue
            val average = values.average()
            val quality = SignalThresholds.qualityOf(average.roundToInt())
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

    private fun smoothedRsrp(samples: List<SampleEntity>): List<Double?> =
        samples.indices.map { index ->
            val values = (index - SMOOTHING_RADIUS..index + SMOOTHING_RADIUS)
                .mapNotNull { position -> samples.getOrNull(position)?.rsrpDbm?.toDouble() }
            if (values.isEmpty()) null else values.average()
        }
}
