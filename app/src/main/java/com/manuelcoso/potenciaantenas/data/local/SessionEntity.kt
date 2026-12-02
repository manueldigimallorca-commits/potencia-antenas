package com.manuelcoso.potenciaantenas.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "sessions")
data class SessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val startedAt: Long,
    val endedAt: Long? = null,
    val sampleCount: Int = 0,
    val distanceMeters: Double = 0.0,
    val operatorName: String? = null,
    val avgRsrp: Double? = null,
    val minRsrp: Int? = null,
    val maxRsrp: Int? = null,
    val weakPercent: Double = 0.0,
    val nrSamples: Int = 0,
    val lteSamples: Int = 0,
) {
    val isOpen: Boolean get() = endedAt == null
    val durationMs: Long get() = (endedAt ?: startedAt) - startedAt
}
