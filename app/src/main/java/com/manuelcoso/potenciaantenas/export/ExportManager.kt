package com.manuelcoso.potenciaantenas.export

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.manuelcoso.potenciaantenas.data.analytics.SessionStats
import com.manuelcoso.potenciaantenas.data.repository.SessionRepository
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

enum class ExportFormat(val extension: String, val mimeType: String) {
    CSV("csv", "text/csv"),
    GEOJSON("geojson", "application/geo+json"),
    HTML("html", "text/html"),
}

class ExportManager(
    private val context: Context,
    private val repository: SessionRepository,
) {

    suspend fun export(sessionId: Long, format: ExportFormat): File {
        val session = repository.getSession(sessionId)
            ?: throw IllegalArgumentException("Sesión $sessionId no encontrada")
        val samples = repository.getSamples(sessionId)
        val startedAt = session.startedAt
        val endedAt = session.endedAt ?: samples.lastOrNull()?.timestampMs ?: startedAt
        val stats = SessionStats.from(samples, startedAt, endedAt)

        val content = when (format) {
            ExportFormat.CSV -> CsvFormatter.build(samples)
            ExportFormat.GEOJSON -> GeoJsonFormatter.build(session, samples)
            ExportFormat.HTML -> HtmlReportFormatter.build(session, stats, samples)
        }

        val directory = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(directory, fileName(session.name, startedAt, format))
        file.writeText(content, Charsets.UTF_8)
        return file
    }

    fun uriFor(file: File): Uri = FileProvider.getUriForFile(
        context,
        context.packageName + ".fileprovider",
        file,
    )

    private fun fileName(sessionName: String, startedAt: Long, format: ExportFormat): String {
        val stamp = DateTimeFormatter.ofPattern("yyyyMMdd_HHmm")
            .withZone(ZoneId.systemDefault())
            .format(Instant.ofEpochMilli(startedAt))
        val safeName = sessionName
            .lowercase()
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .ifBlank { "sesion" }
            .take(40)
        return "${safeName}_$stamp.${format.extension}"
    }
}
