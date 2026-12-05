package com.manuelcoso.potenciaantenas

import android.app.Application
import android.content.Context
import com.manuelcoso.potenciaantenas.data.local.AppDatabase
import com.manuelcoso.potenciaantenas.data.repository.SessionRepository
import com.manuelcoso.potenciaantenas.data.settings.SettingsRepository
import com.manuelcoso.potenciaantenas.export.ExportManager
import com.manuelcoso.potenciaantenas.telephony.TelephonyCollector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.maplibre.android.MapLibre

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val database = AppDatabase.get(appContext)

    val sessionRepository = SessionRepository(database.sessionDao(), database.sampleDao())
    val settingsRepository = SettingsRepository(appContext)
    val exportManager = ExportManager(appContext, sessionRepository)
    fun createTelephonyCollector() = TelephonyCollector(appContext)
    private val recoveryMutex = Mutex()
    private var sessionsRecovered = false

    suspend fun recoverSessions() = recoveryMutex.withLock {
        if (!sessionsRecovered) {
            sessionRepository.recoverDanglingSessions()
            sessionsRecovered = true
        }
    }
}

class PotenciaAntenasApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)

        // MapLibre debe inicializarse antes de crear cualquier MapView.
        runCatching { MapLibre.getInstance(this) }

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            runCatching { container.recoverSessions() }
        }
    }
}
