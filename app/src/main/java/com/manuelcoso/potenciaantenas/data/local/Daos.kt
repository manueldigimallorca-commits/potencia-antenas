package com.manuelcoso.potenciaantenas.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SessionDao {
    @Insert
    suspend fun insert(session: SessionEntity): Long

    @Update
    suspend fun update(session: SessionEntity)

    @Query("SELECT * FROM sessions ORDER BY startedAt DESC")
    fun observeAll(): Flow<List<SessionEntity>>

    @Query("SELECT * FROM sessions WHERE id = :id")
    fun observe(id: Long): Flow<SessionEntity?>

    @Query("SELECT * FROM sessions WHERE id = :id")
    suspend fun get(id: Long): SessionEntity?

    @Query("SELECT * FROM sessions WHERE endedAt IS NULL ORDER BY startedAt ASC")
    suspend fun getOpenSessions(): List<SessionEntity>

    @Query("UPDATE sessions SET sampleCount = :count, distanceMeters = :distance WHERE id = :id")
    suspend fun updateCounters(id: Long, count: Int, distance: Double)

    @Query(
        """UPDATE sessions SET endedAt = :endedAt, sampleCount = :count,
           distanceMeters = :distance, operatorName = :operatorName, avgRsrp = :avgRsrp,
           minRsrp = :minRsrp, maxRsrp = :maxRsrp, weakPercent = :weakPercent,
           nrSamples = :nrSamples, lteSamples = :lteSamples WHERE id = :id""",
    )
    suspend fun finalizeSession(
        id: Long,
        endedAt: Long,
        count: Int,
        distance: Double,
        operatorName: String?,
        avgRsrp: Double?,
        minRsrp: Int?,
        maxRsrp: Int?,
        weakPercent: Double,
        nrSamples: Int,
        lteSamples: Int,
    )

    @Query("DELETE FROM sessions WHERE id = :id AND endedAt IS NOT NULL")
    suspend fun delete(id: Long)

    @Query("DELETE FROM sessions WHERE endedAt IS NOT NULL")
    suspend fun deleteClosedSessions()
}

@Dao
interface SampleDao {
    @Query(
        """SELECT sessionId, MAX(simulated) = 1 AS simulated,
           COUNT(DISTINCT NULLIF(TRIM(operator), '')) > 1 AS multipleOperators
           FROM samples GROUP BY sessionId
           HAVING MAX(simulated) = 1 OR COUNT(DISTINCT NULLIF(TRIM(operator), '')) > 1""",
    )
    fun observeSessionSampleFlags(): Flow<List<SessionSampleFlags>>

    @Insert
    suspend fun insert(sample: SampleEntity): Long

    @Query("SELECT * FROM samples WHERE sessionId = :sessionId ORDER BY timestampMs ASC")
    fun observeBySession(sessionId: Long): Flow<List<SampleEntity>>

    @Query("SELECT * FROM samples WHERE sessionId = :sessionId ORDER BY timestampMs ASC")
    suspend fun getBySession(sessionId: Long): List<SampleEntity>

    @Query("SELECT COUNT(*) FROM samples WHERE sessionId = :sessionId")
    suspend fun count(sessionId: Long): Int
}

data class SessionSampleFlags(
    val sessionId: Long,
    val simulated: Boolean,
    val multipleOperators: Boolean,
)
