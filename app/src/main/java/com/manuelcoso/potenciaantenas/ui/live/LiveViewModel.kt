package com.manuelcoso.potenciaantenas.ui.live

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.manuelcoso.potenciaantenas.data.local.SampleEntity
import com.manuelcoso.potenciaantenas.data.repository.SessionRepository
import com.manuelcoso.potenciaantenas.data.settings.SettingsRepository
import com.manuelcoso.potenciaantenas.domain.model.AppSettings
import com.manuelcoso.potenciaantenas.service.TrackingController
import com.manuelcoso.potenciaantenas.service.TrackingStatus
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class LiveUiState(
    val status: TrackingStatus = TrackingStatus(),
    val settings: AppSettings = AppSettings(),
    val points: List<SampleEntity> = emptyList(),
)

@OptIn(ExperimentalCoroutinesApi::class)
class LiveViewModel(
    repository: SessionRepository,
    settingsRepository: SettingsRepository,
) : ViewModel() {

    private val settings = settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    private val samples = TrackingController.status
        .map { it.sessionId }
        .distinctUntilChanged()
        .flatMapLatest { sessionId ->
            if (sessionId == null) flowOf(emptyList()) else repository.observeSamples(sessionId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val state = combine(TrackingController.status, settings, samples) { status, config, points ->
        LiveUiState(status = status, settings = config, points = points)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        LiveUiState(),
    )
}

/** Reduce los puntos para que el mapa siga fluido en rutas largas. */
fun downsample(samples: List<SampleEntity>, maxPoints: Int = 2_000): List<SampleEntity> {
    if (samples.size <= maxPoints) return samples
    val step = kotlin.math.ceil(samples.size.toDouble() / maxPoints).toInt().coerceAtLeast(1)
    val result = ArrayList<SampleEntity>(maxPoints + 1)
    var index = 0
    while (index < samples.size) {
        result.add(samples[index])
        index += step
    }
    if (result.isNotEmpty() && result.last() !== samples.last()) {
        result.add(samples.last())
    }
    return result
}
