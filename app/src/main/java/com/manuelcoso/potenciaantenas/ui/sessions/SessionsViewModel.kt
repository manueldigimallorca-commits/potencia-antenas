package com.manuelcoso.potenciaantenas.ui.sessions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.manuelcoso.potenciaantenas.data.local.SessionEntity
import com.manuelcoso.potenciaantenas.data.repository.SessionRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SessionsViewModel(
    private val repository: SessionRepository,
) : ViewModel() {

    val sessions: StateFlow<List<SessionEntity>?> = repository.observeSessions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun delete(sessionId: Long) {
        viewModelScope.launch { repository.deleteSession(sessionId) }
    }
}
