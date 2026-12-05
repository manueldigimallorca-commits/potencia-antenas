package com.manuelcoso.potenciaantenas.domain

import com.manuelcoso.potenciaantenas.domain.model.CellSnapshot
import com.manuelcoso.potenciaantenas.domain.model.NetworkType
import com.manuelcoso.potenciaantenas.domain.model.SimInfo

data class SignalTestSource(val sim: SimInfo?, val network: NetworkType)

data class SignalTestSummary(
    val source: SignalTestSource,
    val count: Int,
    val medianDbm: Double,
    val weakestDbm: Int,
)

/** Agrupa las lecturas nuevas del módem en una ventana de 30 segundos. */
class SignalTestWindow(private val startedAtMs: Long) {
    val endsAtMs: Long = startedAtMs + DURATION_SECONDS * 1000L
    private val seen = mutableSetOf<Pair<Int?, Long>>()
    private val values = linkedMapOf<SignalTestSource, MutableList<Int>>()
    val count: Int get() = seen.size

    fun record(sim: SimInfo?, cell: CellSnapshot, receivedAtMs: Long) {
        val measuredAtMs = cell.measuredAtElapsedMs ?: return
        val rsrp = cell.rsrpDbm ?: return
        if (measuredAtMs < startedAtMs || measuredAtMs >= endsAtMs || measuredAtMs > receivedAtMs ||
            receivedAtMs >= endsAtMs || !seen.add(sim?.subscriptionId to measuredAtMs)
        ) return
        values.getOrPut(SignalTestSource(sim, cell.networkType)) { mutableListOf() }.add(rsrp)
    }

    fun summarize(): List<SignalTestSummary> = values.map { (source, readings) ->
        val sorted = readings.sorted()
        val median = (sorted[(sorted.size - 1) / 2] + sorted[sorted.size / 2]) / 2.0
        SignalTestSummary(source, sorted.size, median, sorted.first())
    }

    companion object {
        const val DURATION_SECONDS = 30
    }
}
