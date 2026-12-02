package com.manuelcoso.potenciaantenas.telephony

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.telephony.CellInfo
import android.telephony.CellInfoLte
import android.telephony.CellInfoNr
import android.telephony.CellIdentityLte
import android.telephony.CellIdentityNr
import android.telephony.CellSignalStrengthLte
import android.telephony.CellSignalStrengthNr
import android.telephony.SubscriptionManager
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.manuelcoso.potenciaantenas.domain.BandResolver
import com.manuelcoso.potenciaantenas.domain.model.CellSnapshot
import com.manuelcoso.potenciaantenas.domain.model.NetworkType
import com.manuelcoso.potenciaantenas.domain.model.SimInfo

/** Normaliza las celdas que expone Android a un modelo propio. */
object CellInfoMapper {

    private const val UNAVAILABLE = Int.MAX_VALUE

    fun parse(cells: List<CellInfo>): List<CellSnapshot> = cells.mapNotNull { mapCell(it) }

    private fun mapCell(info: CellInfo): CellSnapshot? = when (info) {
        is CellInfoLte -> {
            val strength = info.cellSignalStrength as? CellSignalStrengthLte
            val identity = info.cellIdentity as? CellIdentityLte ?: return null
            val earfcn = identity.earfcn
            CellSnapshot(
                networkType = NetworkType.LTE,
                rsrpDbm = (strength?.rsrp)?.valid(),
                rsrqDb = (strength?.rsrq)?.valid(),
                sinrDb = null,
                rssnrDb = (strength?.rssnr)?.valid(),
                level = strength?.level,
                pci = identity.pci.takeIf { it != UNAVAILABLE },
                arfcn = earfcn.takeIf { it > 0 },
                band = BandResolver.lteBand(earfcn),
                isServing = info.isRegistered,
            )
        }

        is CellInfoNr -> {
            val strength = info.cellSignalStrength as? CellSignalStrengthNr
            val identity = info.cellIdentity as? CellIdentityNr ?: return null
            val nrarfcn = identity.nrarfcn
            CellSnapshot(
                networkType = NetworkType.NR_SA,
                rsrpDbm = (strength?.ssRsrp)?.valid(),
                rsrqDb = (strength?.ssRsrq)?.valid(),
                sinrDb = (strength?.ssSinr)?.valid(),
                rssnrDb = null,
                level = strength?.level,
                pci = identity.pci.takeIf { it != UNAVAILABLE },
                arfcn = nrarfcn.takeIf { it > 0 },
                band = BandResolver.nrBand(nrarfcn),
                isServing = info.isRegistered,
            )
        }

        else -> null
    }

    private fun Int.valid(): Int? = takeIf { it != UNAVAILABLE && it != 0 && it in -200..200 }
}

/** Lectura de una SIM concreta: celdas visibles y datos del operador. */
data class SimReading(
    val sim: SimInfo?,
    val cells: List<CellSnapshot>,
)

/** Selecciona la celda servidora más relevante entre todas las SIM. */
object CellSelector {

    fun select(readings: List<SimReading>, preferredOperator: String): SelectedCell? {
        if (readings.isEmpty()) return null

        val candidates = readings.flatMap { reading ->
            reading.cells.filter { it.rsrpDbm != null }.map { reading.sim to it }
        }
        if (candidates.isEmpty()) return null

        val pref = preferredOperator.trim()
        val preferred = if (pref.isEmpty()) {
            candidates
        } else {
            candidates.filter { (sim, _) ->
                sim?.carrierName?.contains(pref, ignoreCase = true) == true
            }.ifEmpty { candidates }
        }

        val (sim, cell) = preferred.maxByOrNull { (_, cell) ->
            (if (cell.isServing) 100 else 0) +
                (if (cell.networkType != NetworkType.LTE) 20 else 0) +
                (cell.rsrpDbm ?: -200)
        } ?: return null

        val networkType = when {
            preferred.any { (_, c) -> c.networkType != NetworkType.LTE } &&
                preferred.any { (_, c) -> c.networkType == NetworkType.LTE } -> NetworkType.NR_NSA
            cell.networkType != NetworkType.LTE -> NetworkType.NR_SA
            else -> NetworkType.LTE
        }

        // La etiqueta de red describe la conexión completa (p. ej. NSA usa ancla LTE),
        // no solo la celda elegida.
        val normalized = cell.copy(networkType = networkType)

        return SelectedCell(sim = sim, cell = normalized, networkType = networkType)
    }
}

data class SelectedCell(
    val sim: SimInfo?,
    val cell: CellSnapshot,
    val networkType: NetworkType,
)

/**
 * Registra listeners de telefonía por cada SIM activa. Usa TelephonyCallback
 * (API 31+), por lo que minSdk 31 es requisito del proyecto.
 */
class TelephonyCollector(private val context: Context) {

    private val telephonyManager = context.getSystemService(TelephonyManager::class.java)
    private val subscriptionManager = context.getSystemService(SubscriptionManager::class.java)
    private val executor = ContextCompat.getMainExecutor(context)
    private val callbacks = mutableListOf<RegisteredCallback>()
    private var listener: ((List<SimReading>) -> Unit)? = null

    private data class RegisteredCallback(
        val manager: TelephonyManager,
        val callback: TelephonyCallback,
    )

    fun activeSims(): List<SimInfo> {
        if (!hasPhonePermission()) return emptyList()
        return try {
            subscriptionManager.activeSubscriptionInfoList.orEmpty().map { info ->
                SimInfo(
                    subscriptionId = info.subscriptionId,
                    slotIndex = info.simSlotIndex,
                    carrierName = info.carrierName?.toString(),
                    mccMnc = info.mccString?.let { mcc -> info.mncString?.let { mnc -> mcc + mnc } },
                )
            }
        } catch (_: SecurityException) {
            emptyList()
        }
    }

    fun start(onReadings: (List<SimReading>) -> Unit) {
        stop()
        listener = onReadings
        if (!hasLocationPermission()) return

        val sims = activeSims()
        if (sims.isEmpty()) {
            register(subscriptionId = 0, manager = telephonyManager, sim = null)
        } else {
            sims.forEach { sim ->
                register(
                    subscriptionId = sim.subscriptionId,
                    manager = telephonyManager.createForSubscriptionId(sim.subscriptionId),
                    sim = sim,
                )
            }
        }
        // Lectura inmediata para no esperar al primer callback.
        val cells = CellInfoMapper.parse(readCells(telephonyManager))
        if (cells.isNotEmpty()) listener?.invoke(listOf(SimReading(sims.firstOrNull(), cells)))
    }

    private fun register(subscriptionId: Int, manager: TelephonyManager, sim: SimInfo?) {
        val callback = object : TelephonyCallback(),
            TelephonyCallback.CellInfoListener,
            TelephonyCallback.SignalStrengthsListener {

            override fun onCellInfoChanged(cellInfo: MutableList<CellInfo>) {
                emit(cellInfo, sim)
            }
            override fun onSignalStrengthsChanged(signalStrength: android.telephony.SignalStrength) {
                // Algunos fabricantes solo refrescan CellInfo con este callback.
                val cells = readCells(manager)
                emit(cells, sim)
            }

            private fun emit(cells: List<CellInfo>, readingSim: SimInfo?) {
                val snapshots = CellInfoMapper.parse(cells)
                if (snapshots.isNotEmpty()) {
                    listener?.invoke(listOf(SimReading(readingSim, snapshots)))
                }
            }
        }

        try {
            manager.registerTelephonyCallback(executor, callback)
            callbacks.add(RegisteredCallback(manager, callback))
        } catch (_: Exception) {
            // Dispositivo sin telefonía o restricción del fabricante.
        }
    }

    fun stop() {
        callbacks.forEach { registered ->
            runCatching {
                registered.manager.unregisterTelephonyCallback(registered.callback)
            }
        }
        callbacks.clear()
        listener = null
    }

    private fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    private fun readCells(manager: TelephonyManager): List<CellInfo> {
        if (!hasLocationPermission()) return emptyList()
        return runCatching { manager.allCellInfo.orEmpty() }.getOrDefault(emptyList())
    }

    private fun hasPhonePermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) ==
            PackageManager.PERMISSION_GRANTED
}
