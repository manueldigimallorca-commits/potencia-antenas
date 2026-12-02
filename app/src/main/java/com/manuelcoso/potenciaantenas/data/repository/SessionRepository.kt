package com.manuelcoso.potenciaantenas.data.repository

import com.manuelcoso.potenciaantenas.data.analytics.SessionStats
import com.manuelcoso.potenciaantenas.data.local.SampleDao
import com.manuelcoso.potenciaantenas.data.local.SampleEntity
import com.manuelcoso.potenciaantenas.data.local.SessionDao
import com.manuelcoso.potenciaantenas.data.local.SessionEntity
import kotlinx.coroutines.flow.Flow

class SessionRepository(
    private val sessionDao: SessionDao,
    private val sampleDao: SampleDao,
) {
    fun observeSessions(): Flow<List<SessionEntity>> = sessionDao.observeAll()

    fun observeSession(id: Long): Flow<SessionEntity?> = sessionDao.observe(id)

    fun observeSamples(sessionId: Long): Flow<List<SampleEntity>> = sampleDao.observeBySession(sessionId)

    suspend fun createSession(name: String, startedAt: Long): Long =
        sessionDao.insert(SessionEntity(name = name, startedAt = startedAt))

    suspend fun addSample(sample: SampleEntity) {
        sampleDao.insert(sample)
    }

    suspend fun updateCounters(id: Long, count: Int, distanceMeters: Double) {
        sessionDao.updateCounters(id, count, distanceMeters)
    }

    suspend fun finishSession(id: Long, endedAt: Long) {
        val session = sessionDao.get(id) ?: return
        val samples = sampleDao.getBySession(id)
        val stats = SessionStats.from(samples, session.startedAt, endedAt)
        sessionDao.finalizeSession(
            id = id,
            endedAt = endedAt,
            count = samples.size,
            distance = stats.distanceMeters,
            operatorName = session.operatorName ?: stats.operators.firstOrNull(),
            avgRsrp = stats.avgRsrp,
            minRsrp = stats.minRsrp,
            maxRsrp = stats.maxRsrp,
            weakPercent = stats.weakPercent,
            nrSamples = stats.nrSamples,
            lteSamples = stats.lteSamples,
        )
    }

    /** Cierra sesiones que quedaron abiertas tras un cierre inesperado de la app. */
    suspend fun recoverDanglingSessions() {
        sessionDao.getOpenSessions().forEach { session ->
            val samples = sampleDao.getBySession(session.id)
            val lastTimestamp = samples.lastOrNull()?.timestampMs ?: session.startedAt
            finishSession(session.id, lastTimestamp)
        }
    }

    suspend fun getSession(id: Long): SessionEntity? = sessionDao.get(id)

    suspend fun getSamples(id: Long): List<SampleEntity> = sampleDao.getBySession(id)

    suspend fun deleteSession(id: Long) {
        sampleDao.deleteBySession(id)
        sessionDao.delete(id)
    }

    suspend fun deleteAll() {
        sessionDao.deleteAll()
        // Las muestras se borran en cascada, pero lo hacemos explícito por seguridad.
        // (deleteAll de sesiones ya elimina las filas hijas)
    }
}
