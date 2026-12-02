package com.manuelcoso.potenciaantenas.simulation

import com.manuelcoso.potenciaantenas.domain.BandResolver
import com.manuelcoso.potenciaantenas.domain.Geo
import com.manuelcoso.potenciaantenas.domain.model.CellSnapshot
import com.manuelcoso.potenciaantenas.domain.model.NetworkType
import kotlin.math.log10
import kotlin.random.Random

/**
 * Generador de una ruta ficticia por Ibiza con cobertura realista. Permite
 * probar la app (y las exportaciones) sin coche ni antenas.
 */
class SimulationEngine {

    data class Fix(
        val lat: Double,
        val lon: Double,
        val speedMps: Float,
        val cell: CellSnapshot,
    )

    private data class Tower(val lat: Double, val lon: Double, val pci: Int, val band: String)

    private val waypoints = listOf(
        38.9088 to 1.4325, // Eivissa, puerto
        38.9067 to 1.4206, // Eivissa centro
        38.9120 to 1.4030, // Platja d'en Bossa
        38.9250 to 1.3810, // aeropuerto
        38.9400 to 1.3500, // Sant Jordi
        38.9600 to 1.3200, // Sant Agustí
        38.9807 to 1.3045, // Sant Antoni
        38.9700 to 1.3300, // vuelta por la costa
        38.9450 to 1.3700,
        38.9250 to 1.4050,
        38.9150 to 1.4250,
        38.9088 to 1.4325, // cierra el circuito en el puerto
    )

    private val towers = listOf(
        Tower(38.9067, 1.4206, 101, "B3"),
        Tower(38.9807, 1.3045, 202, "B20"),
        Tower(38.9846, 1.5340, 303, "B3"),
        Tower(38.9220, 1.2940, 404, "B28"),
        Tower(38.8890, 1.4030, 505, "n78"),
    )

    private val path: List<Pair<Double, Double>> = buildPath()
    private var index = 0
    private val random = Random(7)

    private fun buildPath(): List<Pair<Double, Double>> {
        val points = ArrayList<Pair<Double, Double>>()
        val stepMeters = 8.0
        for (i in 0 until waypoints.size - 1) {
            val (lat1, lon1) = waypoints[i]
            val (lat2, lon2) = waypoints[i + 1]
            val segment = Geo.distanceMeters(lat1, lon1, lat2, lon2)
            val steps = (segment / stepMeters).toInt().coerceAtLeast(1)
            for (s in 0 until steps) {
                val t = s.toDouble() / steps
                points.add(lat1 + (lat2 - lat1) * t to lon1 + (lon2 - lon1) * t)
            }
        }
        return points
    }

    fun next(): Fix {
        index = (index + 2) % path.size
        val (lat, lon) = path[index]

        val nearest = towers.minByOrNull { tower ->
            Geo.distanceMeters(lat, lon, tower.lat, tower.lon)
        } ?: towers.first()
        val distanceKm = Geo.distanceMeters(lat, lon, nearest.lat, nearest.lon) / 1000.0

        val noise = random.nextInt(-5, 6)
        val fade = if (index % 97 in 0..12) -18 else 0
        val rsrp = (-68 - 26 * log10(distanceKm + 0.15) + noise + fade)
            .toInt()
            .coerceIn(-125, -55)
        val sinr = (20 - distanceKm * 2.2 + noise / 2.0).toInt().coerceIn(-5, 28)
        val rsrq = (-9 - distanceKm * 1.2 + noise / 3.0).toInt().coerceIn(-19, -5)

        val isNr = nearest.band.startsWith("n") && index % 7 != 0
        val networkType = when {
            isNr && index % 5 != 0 -> NetworkType.NR_NSA
            isNr -> NetworkType.NR_SA
            else -> NetworkType.LTE
        }

        val cell = CellSnapshot(
            networkType = networkType,
            rsrpDbm = rsrp,
            rsrqDb = rsrq,
            sinrDb = if (networkType == NetworkType.LTE) null else sinr,
            rssnrDb = if (networkType == NetworkType.LTE) sinr else null,
            level = levelFor(rsrp),
            pci = nearest.pci,
            arfcn = if (isNr) 627264 else 1300,
            band = if (isNr) "n78" else BandResolver.lteBand(1300),
            isServing = true,
        )

        return Fix(lat = lat, lon = lon, speedMps = 8.3f, cell = cell)
    }

    private fun levelFor(rsrp: Int): Int = when {
        rsrp >= -80 -> 4
        rsrp >= -95 -> 3
        rsrp >= -110 -> 2
        else -> 1
    }
}
