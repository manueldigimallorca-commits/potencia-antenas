package com.manuelcoso.potenciaantenas.data.analytics

import com.manuelcoso.potenciaantenas.data.local.SampleEntity
import com.manuelcoso.potenciaantenas.domain.Geo
import com.manuelcoso.potenciaantenas.domain.SignalThresholds
import com.manuelcoso.potenciaantenas.domain.model.SignalQuality

/** Estadísticas derivadas de una lista de muestras. Puro Kotlin, testeable. */
data class SessionStats(
    val sampleCount: Int,
    val rfSampleCount: Int,
    val distanceMeters: Double,
    val durationMs: Long,
    val avgRsrp: Double?,
    val minRsrp: Int?,
    val maxRsrp: Int?,
    val excellent: Int,
    val good: Int,
    val fair: Int,
    val critical: Int,
    val unknown: Int,
    val nrSamples: Int,
    val lteSamples: Int,
    val operators: List<String>,
    val worst: List<SampleEntity>,
) {
    val weakPercent: Double
        get() = if (rfSampleCount == 0) 0.0 else (fair + critical) * 100.0 / rfSampleCount

    val qualityTotal: Int
        get() = excellent + good + fair + critical + unknown

    fun operatorLabel(fallback: String?): String =
        operators.joinToString(" / ").ifEmpty { fallback ?: "—" }

    companion object {
        fun from(
            samples: List<SampleEntity>,
            startedAt: Long = samples.firstOrNull()?.timestampMs ?: 0L,
            endedAt: Long = samples.lastOrNull()?.timestampMs ?: startedAt,
        ): SessionStats {
            var distance = 0.0
            var previous: SampleEntity? = null
            var excellent = 0
            var good = 0
            var fair = 0
            var critical = 0
            var unknown = 0
            val rsrpValues = ArrayList<Int>(samples.size)
            var nr = 0
            var lte = 0

            samples.forEach { sample ->
                val prev = previous
                if (prev != null) {
                    distance += Geo.distanceMeters(prev.lat, prev.lon, sample.lat, sample.lon)
                }
                previous = sample

                when (SignalThresholds.qualityOf(sample.rsrpDbm)) {
                    SignalQuality.EXCELLENT -> excellent++
                    SignalQuality.GOOD -> good++
                    SignalQuality.FAIR -> fair++
                    SignalQuality.CRITICAL -> critical++
                    SignalQuality.UNKNOWN -> unknown++
                }
                sample.rsrpDbm?.let { rsrpValues.add(it) }
                if (sample.networkType.startsWith("NR")) nr++ else if (sample.networkType == "LTE") lte++
            }

            val operators = samples.mapNotNull { it.operator?.trim()?.takeIf(String::isNotEmpty) }
                .groupingBy { it }
                .eachCount()
                .entries
                .sortedByDescending { it.value }
                .map { it.key }

            val worst = samples.filter { it.rsrpDbm != null }
                .sortedBy { it.rsrpDbm }
                .take(50)

            return SessionStats(
                sampleCount = samples.size,
                rfSampleCount = rsrpValues.size,
                distanceMeters = distance,
                durationMs = (endedAt - startedAt).coerceAtLeast(0L),
                avgRsrp = rsrpValues.takeIf { it.isNotEmpty() }?.average(),
                minRsrp = rsrpValues.minOrNull(),
                maxRsrp = rsrpValues.maxOrNull(),
                excellent = excellent,
                good = good,
                fair = fair,
                critical = critical,
                unknown = unknown,
                nrSamples = nr,
                lteSamples = lte,
                operators = operators,
                worst = worst,
            )
        }
    }
}
