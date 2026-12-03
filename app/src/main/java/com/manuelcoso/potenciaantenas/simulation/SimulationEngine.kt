package com.manuelcoso.potenciaantenas.simulation

import com.manuelcoso.potenciaantenas.domain.BandResolver
import com.manuelcoso.potenciaantenas.domain.Geo
import com.manuelcoso.potenciaantenas.domain.model.CellSnapshot
import com.manuelcoso.potenciaantenas.domain.model.NetworkType
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.sin
import kotlin.random.Random

/**
 * Generador de una ruta ficticia circular alrededor de una ubicación. Permite
 * probar la app (y las exportaciones) sin coche ni antenas en cualquier lugar
 * de España: si hay una posición conocida se usa como centro.
 */
class SimulationEngine(
    private val centerLat: Double = DEFAULT_CENTER_LAT,
    private val centerLon: Double = DEFAULT_CENTER_LON,
) {

    data class Fix(
        val lat: Double,
        val lon: Double,
        val speedMps: Float,
        val cell: CellSnapshot,
    )

    private data class Tower(val lat: Double, val lon: Double, val pci: Int, val band: String)

    private val towers: List<Tower> = listOf(
        towerAt(0.0, 0.0, 101, "B3"),
        towerAt(700.0, 450.0, 202, "B20"),
        towerAt(-850.0, 350.0, 303, "B3"),
        towerAt(250.0, -1050.0, 404, "B28"),
        towerAt(950.0, -450.0, 505, "n78"),
    )

    private val path: List<Pair<Double, Double>> = buildLoop()
    private var index = 0
    private val random = Random(7)

    private fun buildLoop(): List<Pair<Double, Double>> {
        val points = 720
        return (0 until points).map { step ->
            val angle = 2.0 * Math.PI * step / points
            val radius = 820.0 + 260.0 * sin(3.0 * angle)
            val lat = centerLat + radius * cos(angle) / METERS_PER_DEGREE_LAT
            val lon = centerLon + radius * sin(angle) /
                (METERS_PER_DEGREE_LAT * cos(Math.toRadians(centerLat)))
            lat to lon
        }
    }

    private fun towerAt(
        eastMeters: Double,
        northMeters: Double,
        pci: Int,
        band: String,
    ): Tower {
        val lat = centerLat + northMeters / METERS_PER_DEGREE_LAT
        val lon = centerLon + eastMeters /
            (METERS_PER_DEGREE_LAT * cos(Math.toRadians(centerLat)))
        return Tower(lat, lon, pci, band)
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

    companion object {
        private const val METERS_PER_DEGREE_LAT = 111_320.0

        /** Centro neutro (España) si no hay una ubicación previa disponible. */
        const val DEFAULT_CENTER_LAT = 40.0
        const val DEFAULT_CENTER_LON = -3.5
    }
}
