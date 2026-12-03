package com.manuelcoso.potenciaantenas.ui.map

import org.maplibre.geojson.Point
import kotlin.math.cos
import kotlin.math.sin

/**
 * Genera el anillo GeoJSON que representa la precisión del GPS en metros.
 * El primer y el último punto coinciden para cerrar el polígono.
 */
object AccuracyPolygon {

    private const val METERS_PER_DEGREE_LAT = 111_320.0

    fun ring(lat: Double, lon: Double, accuracyM: Float, segments: Int = 32): List<Point> {
        val radius = accuracyM.coerceIn(2f, 500f).toDouble()
        val dLat = radius / METERS_PER_DEGREE_LAT
        val dLon = radius / (METERS_PER_DEGREE_LAT * cos(Math.toRadians(lat)))

        return (0..segments).map { step ->
            val angle = 2.0 * Math.PI * step / segments
            Point.fromLngLat(
                lon + dLon * sin(angle),
                lat + dLat * cos(angle),
            )
        }
    }
}
