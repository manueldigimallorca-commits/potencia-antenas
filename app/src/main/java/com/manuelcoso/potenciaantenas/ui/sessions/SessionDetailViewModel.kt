package com.manuelcoso.potenciaantenas.ui.sessions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.manuelcoso.potenciaantenas.data.analytics.SessionStats
import com.manuelcoso.potenciaantenas.data.local.SampleEntity
import com.manuelcoso.potenciaantenas.data.local.SessionEntity
import com.manuelcoso.potenciaantenas.data.repository.SessionRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SessionDetailUiState(
    val session: SessionEntity? = null,
    val samples: List<SampleEntity> = emptyList(),
    val stats: SessionStats? = null,
    val loading: Boolean = true,
)

class SessionDetailViewModel(
    private val repository: SessionRepository,
    private val sessionId: Long,
) : ViewModel() {

    val state = combine(
        repository.observeSession(sessionId),
        repository.observeSamples(sessionId),
    ) { session, samples ->
        SessionDetailUiState(
            session = session,
            samples = samples,
            stats = if (samples.isEmpty()) {
                null
            } else {
                SessionStats.from(
                    samples = samples,
                    startedAt = session?.startedAt ?: samples.first().timestampMs,
                    endedAt = session?.endedAt ?: samples.last().timestampMs,
                )
            },
            loading = false,
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SessionDetailUiState())

    fun delete(onDeleted: () -> Unit) {
        viewModelScope.launch {
            repository.deleteSession(sessionId)
            onDeleted()
        }
    }
}
