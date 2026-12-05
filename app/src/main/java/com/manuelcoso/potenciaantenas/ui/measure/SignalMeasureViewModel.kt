package com.manuelcoso.potenciaantenas.ui.measure

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.manuelcoso.potenciaantenas.data.settings.SettingsRepository
import com.manuelcoso.potenciaantenas.domain.SignalTestSummary
import com.manuelcoso.potenciaantenas.domain.SignalTestWindow
import com.manuelcoso.potenciaantenas.domain.model.AppSettings
import com.manuelcoso.potenciaantenas.service.TrackingController
import com.manuelcoso.potenciaantenas.telephony.CellSelector
import com.manuelcoso.potenciaantenas.telephony.SelectedCell
import com.manuelcoso.potenciaantenas.telephony.SimReading
import com.manuelcoso.potenciaantenas.telephony.TelephonyCollector
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class SignalMeasureState(
    val available: Boolean = false,
    val blockedByRecording: Boolean = false,
    val reading: SelectedCell? = null,
    val ageSeconds: Int? = null,
    val secondsLeft: Int? = null,
    val count: Int = 0,
    val results: List<SignalTestSummary>? = null,
)

class SignalMeasureViewModel(
    private val collector: TelephonyCollector,
    private val settingsRepository: SettingsRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(SignalMeasureState())
    val state = _state.asStateFlow()
    private var monitor: Job? = null
    private var test: SignalTestWindow? = null
    private var nextRefreshMs = Long.MAX_VALUE
    private var settings = AppSettings()
    private var readings: List<SimReading> = emptyList()

    fun resume() {
        if (monitor?.isActive == true) return
        monitor = viewModelScope.launch {
            val tracking = TrackingController.status.value
            if (tracking.running || tracking.starting || tracking.saving) {
                _state.update { it.copy(blockedByRecording = true) }
                return@launch
            }
            settings = settingsRepository.settings.first()
            _state.update { it.copy(available = true, blockedByRecording = false) }
            collector.start { updated ->
                readings = updated
                update(SystemClock.elapsedRealtime(), freshCallback = true)
            }
            while (isActive) {
                delay(1_000)
                val now = SystemClock.elapsedRealtime()
                update(now)
                if (test != null && now >= nextRefreshMs) {
                    nextRefreshMs = now + REFRESH_INTERVAL_MS
                    collector.requestRefresh()
                }
            }
        }
    }

    fun pause() {
        monitor?.cancel()
        monitor = null
        collector.stop()
        readings = emptyList()
        val interrupted = test != null
        test = null
        _state.update {
            it.copy(available = false, reading = null, ageSeconds = null, secondsLeft = null,
                count = if (interrupted) 0 else it.count)
        }
    }

    fun startTest() {
        if (test != null || !_state.value.available) return
        val now = SystemClock.elapsedRealtime()
        test = SignalTestWindow(now)
        nextRefreshMs = now + REFRESH_INTERVAL_MS
        _state.update { it.copy(secondsLeft = SignalTestWindow.DURATION_SECONDS, count = 0, results = null) }
        collector.requestRefresh()
    }

    fun cancelTest() {
        test = null
        _state.update { it.copy(secondsLeft = null, count = 0) }
    }

    private fun update(now: Long, freshCallback: Boolean = false) {
        val reading = CellSelector.select(readings, settings.preferredOperator, now, settings.allowOtherOperators)
        val age = reading?.cell?.measuredAtElapsedMs?.let { ((now - it) / 1000).toInt() }
        val activeTest = test
        if (activeTest != null && now >= activeTest.endsAtMs) {
            test = null
            _state.update {
                it.copy(reading = reading, ageSeconds = age, secondsLeft = null, count = activeTest.count,
                    results = activeTest.summarize())
            }
        } else {
            if (freshCallback && reading != null) activeTest?.record(reading.sim, reading.cell, now)
            _state.update {
                it.copy(reading = reading, ageSeconds = age,
                    secondsLeft = activeTest?.let { window -> ((window.endsAtMs - now + 999) / 1000).toInt() },
                    count = activeTest?.count ?: it.count)
            }
        }
    }

    override fun onCleared() = pause()

    private companion object {
        const val REFRESH_INTERVAL_MS = 6_000L
    }
}
