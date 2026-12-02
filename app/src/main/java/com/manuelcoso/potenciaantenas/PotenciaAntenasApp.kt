package com.manuelcoso.potenciaantenas

import android.app.Application
import android.content.Context
import com.manuelcoso.potenciaantenas.data.local.AppDatabase
import com.manuelcoso.potenciaantenas.data.repository.SessionRepository
import com.manuelcoso.potenciaantenas.data.settings.SettingsRepository
import com.manuelcoso.potenciaantenas.export.ExportManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.maplibre.android.MapLibre

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val database = AppDatabase.get(appContext)

    val sessionRepository = SessionRepository(database.sessionDao(), database.sampleDao())
    val settingsRepository = SettingsRepository(appContext)
    val exportManager = ExportManager(appContext, sessionRepository)
}

class PotenciaAntenasApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)

        // MapLibre debe inicializarse antes de crear cualquier MapView.
        runCatching { MapLibre.getInstance(this) }

        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope.launch {
            // Cierra sesiones abiertas si el proceso murió a mitad de grabación.
            runCatching { container.sessionRepository.recoverDanglingSessions() }
        }
    }
}
