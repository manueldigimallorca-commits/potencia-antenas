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
                rsrpDbm = strength?.rsrp?.valid()?.takeIf { it < 0 },
                rsrqDb = (strength?.rsrq)?.valid(),
                sinrDb = null,
                rssnrDb = (strength?.rssnr)?.valid(),
                level = strength?.level,
                pci = identity.pci.takeIf { it != UNAVAILABLE },
                arfcn = earfcn.takeIf { it in 0 until UNAVAILABLE },
                band = BandResolver.lteBand(earfcn),
                isServing = info.isRegistered,
                measuredAtElapsedMs = info.timestampMillis,
            )
        }

        is CellInfoNr -> {
            val strength = info.cellSignalStrength as? CellSignalStrengthNr
            val identity = info.cellIdentity as? CellIdentityNr ?: return null
            val nrarfcn = identity.nrarfcn
            CellSnapshot(
                networkType = NetworkType.NR_SA,
                rsrpDbm = strength?.ssRsrp?.valid()?.takeIf { it < 0 },
                rsrqDb = (strength?.ssRsrq)?.valid(),
                sinrDb = (strength?.ssSinr)?.valid(),
                rssnrDb = null,
                level = strength?.level,
                pci = identity.pci.takeIf { it != UNAVAILABLE },
                arfcn = nrarfcn.takeIf { it in 0 until UNAVAILABLE },
                band = BandResolver.nrBand(nrarfcn),
                isServing = info.isRegistered,
                measuredAtElapsedMs = info.timestampMillis,
            )
        }

        else -> null
    }

    private fun Int.valid(): Int? = takeIf { it in -200..200 }
}

/** Lectura de una SIM concreta: celdas visibles y datos del operador. */
data class SimReading(
    val sim: SimInfo?,
    val cells: List<CellSnapshot>,
)

/** Selecciona la celda servidora más relevante entre todas las SIM. */
object CellSelector {
    private const val MAX_CELL_AGE_MS = 30_000L

    fun select(
        readings: List<SimReading>,
        preferredOperator: String,
        nowElapsedMs: Long,
        allowOtherOperators: Boolean = true,
    ): SelectedCell? {
        val currentReadings = readings.map { reading ->
            reading.copy(cells = reading.cells.filter { cell ->
                cell.measuredAtElapsedMs?.let { nowElapsedMs - it in 0L..MAX_CELL_AGE_MS } ?: true
            })
        }
        val candidates = currentReadings.flatMap { reading ->
            reading.cells.filter { it.rsrpDbm != null }.map { reading.sim to it }
        }
        if (candidates.isEmpty()) return null

        val pref = preferredOperator.trim()
        val preferred = if (pref.isEmpty()) {
            candidates
        } else {
            candidates.filter { (sim, _) ->
                sim?.carrierName?.contains(pref, ignoreCase = true) == true
            }.ifEmpty { if (allowOtherOperators) candidates else return null }
        }

        val (sim, cell) = preferred.maxByOrNull { (_, cell) ->
            (if (cell.isServing) 100 else 0) +
                (if (cell.networkType != NetworkType.LTE) 20 else 0) +
                (cell.rsrpDbm ?: -200)
        } ?: return null

        val sameSim = currentReadings.firstOrNull { it.sim?.subscriptionId == sim?.subscriptionId }
        val networkType = when {
            cell.networkType == NetworkType.LTE -> NetworkType.LTE
            sameSim?.cells?.any { it.isServing && it.networkType == NetworkType.LTE } == true ->
                NetworkType.NR_NSA
            else -> NetworkType.NR_SA
        }

        // La etiqueta y las métricas describen la misma celda medida.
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
    private val latestReadings = linkedMapOf<Int?, SimReading>()
    private var listener: ((List<SimReading>) -> Unit)? = null

    private data class RegisteredCallback(
        val manager: TelephonyManager,
        val callback: TelephonyCallback,
        val sim: SimInfo?,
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
            register(manager = telephonyManager, sim = null)
        } else {
            sims.forEach { sim ->
                register(
                    manager = telephonyManager.createForSubscriptionId(sim.subscriptionId),
                    sim = sim,
                )
            }
        }
        requestRefresh()
    }

    @SuppressLint("MissingPermission")
    private fun register(manager: TelephonyManager, sim: SimInfo?) {
        val callback = object : TelephonyCallback(), TelephonyCallback.CellInfoListener {
            override fun onCellInfoChanged(cellInfo: MutableList<CellInfo>) {
                if (callbacks.any { it.callback === this }) publish(cellInfo, sim)
            }
        }

        try {
            manager.registerTelephonyCallback(executor, callback)
            callbacks.add(RegisteredCallback(manager, callback, sim))
        } catch (_: Exception) {
            // Dispositivo sin telefonía o restricción del fabricante.
            return
        }
    }

    @SuppressLint("MissingPermission")
    fun requestRefresh() {
        if (!hasLocationPermission()) return
        callbacks.forEach { registered ->
            runCatching {
                registered.manager.requestCellInfoUpdate(executor, object : TelephonyManager.CellInfoCallback() {
                    override fun onCellInfo(cellInfo: MutableList<CellInfo>) {
                        if (registered in callbacks) publish(cellInfo, registered.sim, fromRefresh = true)
                    }
                })
            }
        }
    }

    private fun publish(cells: List<CellInfo>, sim: SimInfo?, fromRefresh: Boolean = false) {
        val key = sim?.subscriptionId
        val snapshots = CellInfoMapper.parse(cells)
        if (fromRefresh) {
            val requestedAt = snapshots.mapNotNull { it.measuredAtElapsedMs }.maxOrNull() ?: return
            val cachedAt = latestReadings[key]?.cells?.mapNotNull { it.measuredAtElapsedMs }?.maxOrNull()
            if (cachedAt != null && requestedAt <= cachedAt) return
        }
        latestReadings[key] = SimReading(sim, snapshots)
        listener?.invoke(latestReadings.values.toList())
    }

    fun stop() {
        callbacks.forEach { registered ->
            runCatching {
                registered.manager.unregisterTelephonyCallback(registered.callback)
            }
        }
        callbacks.clear()
        latestReadings.clear()
        listener = null
    }

    private fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    private fun hasPhonePermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) ==
            PackageManager.PERMISSION_GRANTED
}
