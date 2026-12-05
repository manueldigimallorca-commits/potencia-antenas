package com.manuelcoso.potenciaantenas.export

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Base64
import androidx.core.content.FileProvider
import com.manuelcoso.potenciaantenas.BuildConfig
import com.manuelcoso.potenciaantenas.data.analytics.SessionStats
import com.manuelcoso.potenciaantenas.data.repository.SessionRepository
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

enum class ExportFormat(val extension: String, val mimeType: String) {
    CSV("csv", "text/csv"),
    GEOJSON("geojson", "application/geo+json"),
    HTML("html", "text/html"),
    PDF("pdf", "application/pdf"),
    PNG("png", "image/png"),
}

class ExportManager(
    private val context: Context,
    private val repository: SessionRepository,
) {

    private val maplibreJs: String by lazy { readAsset("maplibre/maplibre-gl.js") }
    private val maplibreCss: String by lazy { readAsset("maplibre/maplibre-gl.css") }
    private val mapRenderer = StaticMapRenderer(context)

    suspend fun export(sessionId: Long, format: ExportFormat): File {
        val session = repository.getSession(sessionId)
            ?: throw IllegalArgumentException("Sesión $sessionId no encontrada")
        val samples = repository.getSamples(sessionId)
        val startedAt = session.startedAt
        val endedAt = session.endedAt ?: samples.lastOrNull()?.timestampMs ?: startedAt
        val stats = SessionStats.from(samples, startedAt, endedAt)
        val simulated = samples.any { it.simulated }

        val directory = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(directory, fileName(session.name, startedAt, format))

        val mapImage = when (format) {
            ExportFormat.PDF -> mapRenderer.render(samples, width = 1440, height = 1034)
            ExportFormat.HTML, ExportFormat.PNG -> mapRenderer.render(samples)
            ExportFormat.CSV, ExportFormat.GEOJSON -> null
        }

        try {
            when (format) {
                ExportFormat.CSV -> file.writeText(CsvFormatter.build(samples), Charsets.UTF_8)
                ExportFormat.GEOJSON -> file.writeText(
                    GeoJsonFormatter.build(session, samples),
                    Charsets.UTF_8,
                )

                ExportFormat.HTML -> file.writeText(
                    InteractiveHtmlFormatter.build(
                        session = session,
                        stats = stats,
                        samples = samples,
                        maplibreJs = maplibreJs,
                        maplibreCss = maplibreCss,
                        staticMapPngBase64 = mapImage?.bitmap?.toBase64Png(),
                        staticMapCredit = mapImage?.credit,
                        appVersion = BuildConfig.VERSION_NAME,
                    ),
                    Charsets.UTF_8,
                )

                ExportFormat.PDF -> PdfReportBuilder().write(
                    session = session,
                    stats = stats,
                    mapImage = mapImage,
                    simulated = simulated,
                    target = file,
                )

                ExportFormat.PNG -> PngReportBuilder().write(
                    session = session,
                    stats = stats,
                    mapImage = mapImage,
                    simulated = simulated,
                    target = file,
                )
            }
        } finally {
            mapImage?.bitmap?.recycle()
        }
        return file
    }

    fun uriFor(file: File): Uri = FileProvider.getUriForFile(
        context,
        context.packageName + ".fileprovider",
        file,
    )

    private fun Bitmap.toBase64Png(): String {
        val output = ByteArrayOutputStream()
        compress(Bitmap.CompressFormat.PNG, 100, output)
        return Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
    }

    private fun readAsset(path: String): String =
        context.assets.open(path).bufferedReader().use { it.readText() }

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
