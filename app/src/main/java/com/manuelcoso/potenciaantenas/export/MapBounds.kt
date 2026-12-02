package com.manuelcoso.potenciaantenas.export

import com.manuelcoso.potenciaantenas.data.local.SampleEntity

/** Rectángulo geográfico (WGS-84) que contiene una ruta. */
data class GeoBounds(
    val north: Double,
    val east: Double,
    val south: Double,
    val west: Double,
) {
    val lonSpan: Double get() = east - west
    val latSpan: Double get() = north - south
    val centerLat: Double get() = (north + south) / 2.0
    val centerLon: Double get() = (east + west) / 2.0
}

object MapBounds {

    private const val MIN_SPAN_DEGREES = 0.002
    private const val PADDING_RATIO = 0.12

    fun of(samples: List<SampleEntity>, paddingRatio: Double = PADDING_RATIO): GeoBounds? {
        val valid = samples.filter { it.lat in -85.0..85.0 && it.lon in -180.0..180.0 }
        if (valid.isEmpty()) return null

        val northRaw = valid.maxOf { it.lat }
        val southRaw = valid.minOf { it.lat }
        val eastRaw = valid.maxOf { it.lon }
        val westRaw = valid.minOf { it.lon }

        val latSpan = (northRaw - southRaw).coerceAtLeast(MIN_SPAN_DEGREES)
        val lonSpan = (eastRaw - westRaw).coerceAtLeast(MIN_SPAN_DEGREES)
        val padLat = latSpan * paddingRatio
        val padLon = lonSpan * paddingRatio
        val centerLat = (northRaw + southRaw) / 2.0
        val centerLon = (eastRaw + westRaw) / 2.0

        return GeoBounds(
            north = (centerLat + latSpan / 2.0 + padLat).coerceAtMost(85.0),
            east = (centerLon + lonSpan / 2.0 + padLon).coerceAtMost(180.0),
            south = (centerLat - latSpan / 2.0 - padLat).coerceAtLeast(-85.0),
            west = (centerLon - lonSpan / 2.0 - padLon).coerceAtLeast(-180.0),
        )
    }
}
