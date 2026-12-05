package com.manuelcoso.potenciaantenas.service

import com.manuelcoso.potenciaantenas.data.local.SampleEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class LiveFix(
    val lat: Double,
    val lon: Double,
    val accuracyM: Float?,
    val bearingDeg: Float?,
    val speedMps: Float?,
    val timestampMs: Long,
)

data class TrackingStatus(
    val running: Boolean = false,
    val starting: Boolean = false,
    val saving: Boolean = false,
    val errorMessage: Int? = null,
    val sessionId: Long? = null,
    val startedAt: Long? = null,
    val sampleCount: Int = 0,
    val distanceMeters: Double = 0.0,
    val lastSample: SampleEntity? = null,
    val lastFix: LiveFix? = null,
    val operatorName: String? = null,
    val simulation: Boolean = false,
    val waitingForFix: Boolean = true,
)

/**
 * Estado compartido entre el servicio de grabación y la UI. Al vivir en el
 * proceso, sobrevive a la rotación y a la navegación entre pantallas.
 */
object TrackingController {
    private val _status = MutableStateFlow(TrackingStatus())
    val status: StateFlow<TrackingStatus> = _status.asStateFlow()

    fun update(transform: (TrackingStatus) -> TrackingStatus) {
        _status.update(transform)
    }

    fun dismissError(message: Int) {
        update { if (it.errorMessage == message) it.copy(errorMessage = null) else it }
    }
}
