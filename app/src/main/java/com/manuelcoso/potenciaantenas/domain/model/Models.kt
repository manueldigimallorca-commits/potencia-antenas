package com.manuelcoso.potenciaantenas.domain.model

/** Tecnología de la celda servidora en el momento de la muestra. */
enum class NetworkType {
    NR_SA,
    NR_NSA,
    LTE,
    UNKNOWN,
}

/** Calificación de la señal según la escala RSRP acordada. */
enum class SignalQuality {
    EXCELLENT,
    GOOD,
    FAIR,
    CRITICAL,
    UNKNOWN,
}

/** Configuración de usuario persistida con DataStore. */
data class AppSettings(
    val intervalSeconds: Int = 2,
    val minDistanceMeters: Int = 10,
    val simulationMode: Boolean = false,
    val preferredOperator: String = "Digi",
    val allowOtherOperators: Boolean = true,
)

/** Información de una SIM activa. */
data class SimInfo(
    val subscriptionId: Int,
    val slotIndex: Int,
    val carrierName: String?,
    val mccMnc: String?,
)

/**
 * Lectura normalizada de una celda, independiente de si es LTE o NR.
 * Los valores nulos significan que el fabricante no expone la métrica.
 */
data class CellSnapshot(
    val networkType: NetworkType,
    val rsrpDbm: Int?,
    val rsrqDb: Int?,
    val sinrDb: Int?,
    val rssnrDb: Int?,
    val level: Int?,
    val pci: Int?,
    val arfcn: Int?,
    val band: String?,
    val isServing: Boolean,
    val measuredAtElapsedMs: Long? = null,
) {
    val cellKey: String = "${networkType.name}:${pci ?: -1}:${arfcn ?: -1}"
}
