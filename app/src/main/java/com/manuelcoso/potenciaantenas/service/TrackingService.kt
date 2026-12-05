package com.manuelcoso.potenciaantenas.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.location.Location
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.manuelcoso.potenciaantenas.MainActivity
import com.manuelcoso.potenciaantenas.AppContainer
import com.manuelcoso.potenciaantenas.PotenciaAntenasApp
import com.manuelcoso.potenciaantenas.R
import com.manuelcoso.potenciaantenas.data.local.SampleEntity
import com.manuelcoso.potenciaantenas.data.settings.SettingsRepository
import com.manuelcoso.potenciaantenas.domain.Geo
import com.manuelcoso.potenciaantenas.domain.model.AppSettings
import com.manuelcoso.potenciaantenas.domain.model.CellSnapshot
import com.manuelcoso.potenciaantenas.domain.model.NetworkType
import com.manuelcoso.potenciaantenas.location.LocationTracker
import com.manuelcoso.potenciaantenas.simulation.SimulationEngine
import com.manuelcoso.potenciaantenas.telephony.CellSelector
import com.manuelcoso.potenciaantenas.telephony.SimReading
import com.manuelcoso.potenciaantenas.telephony.TelephonyCollector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

class TrackingService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var settingsRepository: SettingsRepository
    private lateinit var container: AppContainer
    private lateinit var repository: com.manuelcoso.potenciaantenas.data.repository.SessionRepository
    private lateinit var locationTracker: LocationTracker
    private val telephony = mutableMapOf<String, TelephonyCollector>()

    private var readings: List<SimReading> = emptyList()
    private var sessionId: Long? = null
    private var running = false
    private var settings = AppSettings()
    private var sampleCount = 0
    private var distanceMeters = 0.0
    private var startedAt = 0L
    private var lastSample: SampleEntity? = null
    private var lastQueuedSample: SampleEntity? = null
    private val pendingSamples = Channel<SampleEntity>(Channel.UNLIMITED)
    private var startJob: Job? = null
    private var writerJob: Job? = null
    private var simulationJob: Job? = null
    private var lastNotificationAt = 0L
    private var stopping = false

    override fun onCreate() {
        super.onCreate()
        val app = application as PotenciaAntenasApp
        container = app.container
        settingsRepository = container.settingsRepository
        repository = container.sessionRepository
        locationTracker = LocationTracker(this)
        createNotificationChannel()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> if (!running && !stopping) startTracking()
            ACTION_STOP -> stopTracking()
        }
        return START_NOT_STICKY
    }

    private fun startTracking() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            failStart()
            return
        }

        running = true
        stopping = false
        if (!startForegroundCompat(buildNotification(getString(R.string.notif_waiting)))) {
            failStart()
            return
        }

        TrackingController.update { TrackingStatus(starting = true) }
        startJob = scope.launch {
            try {
                container.recoverSessions()
                if (!running) return@launch
                settings = settingsRepository.settings.first()
                startedAt = System.currentTimeMillis()
                sessionId = repository.createSession(defaultSessionName(startedAt), startedAt)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                failStart()
                return@launch
            }
            if (!running) return@launch

            writerJob = scope.launch {
                for (sample in pendingSamples) persistSample(sample)
            }
            TrackingController.update {
                TrackingStatus(
                    running = true,
                    sessionId = sessionId,
                    startedAt = startedAt,
                    simulation = settings.simulationMode,
                    waitingForFix = true,
                )
            }

            if (settings.simulationMode) {
                startSimulation()
            } else {
                startRealSensors()
            }
        }
    }

    private fun failStart() {
        running = false
        TrackingController.update { TrackingStatus(errorMessage = R.string.live_start_error) }
        stopSelf()
    }

    private fun startRealSensors() {
        val started = locationTracker.start(
            minTimeMs = settings.intervalSeconds * 1000L,
            minDistanceMeters = settings.minDistanceMeters.toFloat(),
        ) { location -> onLocation(location) }

        if (!started) {
            updateNotification(getString(R.string.live_searching_gps))
        }

        val collector = TelephonyCollector(this)
        collector.start { updated ->
            readings = updated
        }
        telephony["main"] = collector
    }

    private fun startSimulation() {
        val lastKnown = runCatching { locationTracker.lastKnown() }.getOrNull()
        val engine = SimulationEngine(
            centerLat = lastKnown?.latitude ?: SimulationEngine.DEFAULT_CENTER_LAT,
            centerLon = lastKnown?.longitude ?: SimulationEngine.DEFAULT_CENTER_LON,
        )
        simulationJob = scope.launch {
            while (isActive && running) {
                val fix = engine.next()
                val now = System.currentTimeMillis()
                TrackingController.update {
                    it.copy(
                        lastFix = LiveFix(
                            lat = fix.lat,
                            lon = fix.lon,
                            accuracyM = 5f,
                            bearingDeg = null,
                            speedMps = fix.speedMps,
                            timestampMs = now,
                        ),
                        waitingForFix = false,
                    )
                }
                acceptSample(
                    lat = fix.lat,
                    lon = fix.lon,
                    accuracy = 5f,
                    speed = fix.speedMps,
                    cell = fix.cell,
                    timestamp = now,
                    simulated = true,
                    operator = "Digi (sim)",
                    simSlot = 0,
                )
                delay(settings.intervalSeconds * 1000L)
            }
        }
    }

    private fun onLocation(location: Location) {
        if (!running || !isUsable(location)) return
        val now = System.currentTimeMillis()
        TrackingController.update {
            it.copy(
                lastFix = LiveFix(
                    lat = location.latitude,
                    lon = location.longitude,
                    accuracyM = if (location.hasAccuracy()) location.accuracy else null,
                    bearingDeg = if (location.hasBearing()) location.bearing else null,
                    speedMps = if (location.hasSpeed()) location.speed else null,
                    timestampMs = now,
                ),
                waitingForFix = false,
            )
        }
        val selected = CellSelector.select(
            readings = readings,
            preferredOperator = settings.preferredOperator,
            nowElapsedMs = SystemClock.elapsedRealtime(),
            allowOtherOperators = settings.allowOtherOperators,
        )
        acceptSample(
            lat = location.latitude,
            lon = location.longitude,
            accuracy = location.accuracy,
            speed = if (location.hasSpeed()) location.speed else null,
            cell = selected?.cell,
            timestamp = now,
            simulated = false,
            operator = selected?.sim?.carrierName,
            simSlot = selected?.sim?.slotIndex,
        )
    }

    private fun isUsable(location: Location): Boolean =
        Geo.isValid(location.latitude, location.longitude) &&
            (!location.hasAccuracy() || location.accuracy <= MAX_ACCURACY_METERS)

    @Synchronized
    private fun acceptSample(
        lat: Double,
        lon: Double,
        accuracy: Float?,
        speed: Float?,
        cell: CellSnapshot?,
        timestamp: Long,
        simulated: Boolean,
        operator: String? = null,
        simSlot: Int? = null,
    ) {
        val id = sessionId ?: return
        if (!Geo.isValid(lat, lon)) return

        val previous = lastQueuedSample
        val segment = previous?.let { Geo.distanceMeters(it.lat, it.lon, lat, lon) } ?: 0.0
        val elapsed = previous?.let { timestamp - it.timestampMs } ?: Long.MAX_VALUE
        val minDistance = settings.minDistanceMeters.toDouble()
        val minTimeMs = settings.intervalSeconds * 1000L

        if (previous != null && segment < minDistance && elapsed < minTimeMs) return

        val entity = SampleEntity(
            sessionId = id,
            timestampMs = timestamp,
            lat = lat,
            lon = lon,
            accuracyM = accuracy,
            speedMps = speed,
            operator = operator,
            simSlot = simSlot,
            networkType = (cell?.networkType ?: NetworkType.UNKNOWN).name,
            rsrpDbm = cell?.rsrpDbm,
            rsrqDb = cell?.rsrqDb,
            sinrDb = cell?.sinrDb,
            rssnrDb = cell?.rssnrDb,
            level = cell?.level,
            pci = cell?.pci,
            arfcn = cell?.arfcn,
            band = cell?.band,
            isServing = cell?.isServing ?: false,
            simulated = simulated,
        )

        if (pendingSamples.trySend(entity).isSuccess) lastQueuedSample = entity
    }

    private suspend fun persistSample(entity: SampleEntity) {
        try {
            repository.addSample(entity)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            TrackingController.update { it.copy(errorMessage = R.string.live_save_error) }
            return
        }
        lastSample?.let { previous ->
            distanceMeters += Geo.distanceMeters(previous.lat, previous.lon, entity.lat, entity.lon)
        }
        sampleCount += 1
        lastSample = entity

        TrackingController.update {
            it.copy(
                sampleCount = sampleCount,
                distanceMeters = distanceMeters,
                lastSample = entity,
                waitingForFix = false,
                operatorName = entity.operator,
            )
        }

        if (sampleCount % 5 == 0) {
            try {
                repository.updateCounters(entity.sessionId, sampleCount, distanceMeters)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // El cierre vuelve a calcular los contadores desde las muestras.
            }
        }

        maybeNotify(entity)
    }

    @Synchronized
    private fun maybeNotify(sample: SampleEntity) {
        val now = System.currentTimeMillis()
        if (now - lastNotificationAt < NOTIFICATION_INTERVAL_MS) return
        lastNotificationAt = now
        val label = networkLabel(sample.networkType)
        val rsrp = sample.rsrpDbm?.let { "$it dBm" } ?: getString(R.string.live_no_radio)
        val text = getString(R.string.notif_text, "$label · $rsrp", sampleCount)
        updateNotification(text)
    }

    private fun startForegroundCompat(notification: Notification): Boolean {
        return try {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION,
            )
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun updateNotification(text: String) {
        val manager = getSystemService(NotificationManager::class.java)
        runCatching { manager.notify(NOTIFICATION_ID, buildNotification(text)) }
    }

    private fun buildNotification(text: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, TrackingService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stopAction = Notification.Action.Builder(
            Icon.createWithResource(this, R.drawable.ic_stat_antenna),
            getString(R.string.notif_stop),
            stopIntent,
        ).build()

        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_antenna)
            .setContentTitle(getString(R.string.notif_title))
            .setContentText(text)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setShowWhen(false)
            .addAction(stopAction)
            .build()
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notif_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.notif_channel_desc)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun stopTracking() {
        if (stopping) return
        if (!running) {
            stopSelf()
            return
        }
        stopping = true
        running = false
        TrackingController.update { it.copy(starting = false, saving = true) }
        simulationJob?.cancel()
        simulationJob = null
        locationTracker.stop()
        telephony.values.forEach { it.stop() }
        telephony.clear()

        pendingSamples.close()
        val finishedAt = System.currentTimeMillis()

        scope.launch {
            try {
                startJob?.join()
                writerJob?.join()
                sessionId?.let { repository.finishSession(it, finishedAt.coerceAtLeast(startedAt)) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                TrackingController.update { it.copy(errorMessage = R.string.live_finish_error) }
            } finally {
                TrackingController.update { TrackingStatus(errorMessage = it.errorMessage) }
                ServiceCompat.stopForeground(this@TrackingService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
    }

    override fun onDestroy() {
        running = false
        simulationJob?.cancel()
        locationTracker.stop()
        telephony.values.forEach { it.stop() }
        telephony.clear()
        scope.cancel()
        super.onDestroy()
    }

    private fun networkLabel(type: String): String = when (type) {
        NetworkType.NR_SA.name -> getString(R.string.net_nr_sa)
        NetworkType.NR_NSA.name -> getString(R.string.net_nr_nsa)
        NetworkType.LTE.name -> getString(R.string.net_lte)
        else -> getString(R.string.net_unknown)
    }

    private fun defaultSessionName(timestamp: Long): String {
        val stamp = DateTimeFormatter.ofPattern("dd/MM HH:mm", Locale.getDefault())
            .withZone(ZoneId.systemDefault())
            .format(Instant.ofEpochMilli(timestamp))
        return getString(R.string.session_name_format, stamp)
    }

    companion object {
        private const val CHANNEL_ID = "tracking"
        private const val NOTIFICATION_ID = 42
        private const val NOTIFICATION_INTERVAL_MS = 10_000L
        private const val MAX_ACCURACY_METERS = 100f
        private const val ACTION_START = "com.manuelcoso.potenciaantenas.action.START_TRACKING"
        private const val ACTION_STOP = "com.manuelcoso.potenciaantenas.action.STOP_TRACKING"

        fun start(context: Context) {
            ContextCompat.startForegroundService(
                context,
                Intent(context, TrackingService::class.java).setAction(ACTION_START),
            )
        }

        fun stop(context: Context) {
            context.startService(
                Intent(context, TrackingService::class.java).setAction(ACTION_STOP),
            )
        }
    }
}
