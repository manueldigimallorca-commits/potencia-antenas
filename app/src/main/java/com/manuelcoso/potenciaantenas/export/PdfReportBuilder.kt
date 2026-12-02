package com.manuelcoso.potenciaantenas.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.manuelcoso.potenciaantenas.data.analytics.RouteSegments
import com.manuelcoso.potenciaantenas.data.analytics.SessionStats
import com.manuelcoso.potenciaantenas.data.local.SampleEntity
import com.manuelcoso.potenciaantenas.data.local.SessionEntity
import com.manuelcoso.potenciaantenas.domain.SignalPalette
import com.manuelcoso.potenciaantenas.domain.SignalThresholds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.Style
import org.maplibre.android.snapshotter.MapSnapshot
import org.maplibre.android.snapshotter.MapSnapshotter
import java.io.File
import java.io.FileOutputStream
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.coroutines.resume

/** Genera un PDF A4 con mapa estático, resumen y tabla de peores puntos. */
class PdfReportBuilder(private val context: Context) {

    data class MapImage(val bitmap: Bitmap, val attributions: List<String>)

    suspend fun write(
        session: SessionEntity,
        stats: SessionStats?,
        samples: List<SampleEntity>,
        target: File,
    ): List<String> {
        val mapImage = renderMap(samples)
        val document = PdfDocument()
        try {
            drawSummaryPage(document, session, stats, mapImage)
            if (stats != null && stats.worst.isNotEmpty()) {
                drawWorstPage(document, stats)
            }
            target.parentFile?.mkdirs()
            FileOutputStream(target).use { output -> document.writeTo(output) }
        } finally {
            document.close()
            mapImage?.bitmap?.recycle()
        }
        return mapImage?.attributions.orEmpty()
    }

    private fun drawSummaryPage(
        document: PdfDocument,
        session: SessionEntity,
        stats: SessionStats?,
        mapImage: MapImage?,
    ) {
        val page = document.startPage(
            PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create(),
        )
        val canvas = page.canvas
        canvas.drawColor(Color.WHITE)

        val green = Color.parseColor("#0B6B4F")
        val ink = Color.parseColor("#14211A")
        val gray = Color.parseColor("#5B6B61")
        val light = Color.parseColor("#EEF2EE")

        canvas.drawText("POTENCIA ANTENAS · INFORME DE COBERTURA", MARGIN, 38f, text(9f, green, bold = true))
        drawEllipsized(
            canvas = canvas,
            text = session.name,
            x = MARGIN,
            y = 66f,
            maxWidth = CONTENT_WIDTH,
            paint = text(20f, ink, bold = true),
        )
        val date = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
            .withZone(ZoneId.systemDefault())
            .format(Instant.ofEpochMilli(session.startedAt))
        val operator = stats?.operators?.firstOrNull() ?: session.operatorName ?: "—"
        canvas.drawText("$date · $operator", MARGIN, 86f, text(9.5f, gray))

        val mapTop = 104f
        val mapHeight = 320f
        if (mapImage != null) {
            drawMap(canvas, mapImage.bitmap, MARGIN, mapTop, CONTENT_WIDTH, mapHeight)
            drawEllipsized(
                canvas = canvas,
                text = attribution(mapImage),
                x = MARGIN,
                y = mapTop + mapHeight + 13f,
                maxWidth = CONTENT_WIDTH,
                paint = text(7.2f, gray),
            )
        } else {
            val box = RectF(MARGIN, mapTop, MARGIN + CONTENT_WIDTH, mapTop + mapHeight)
            canvas.drawRoundRect(box, 10f, 10f, fill(light))
            canvas.drawText(
                "Mapa no disponible (sin conexión)",
                MARGIN + 20f,
                mapTop + mapHeight / 2f,
                text(11f, gray),
            )
        }

        val summaryTop = 470f
        canvas.drawText("RESUMEN", MARGIN, summaryTop, text(9f, green, bold = true))
        val columns = listOf(40f, 211f, 382f)
        if (stats == null) {
            canvas.drawText("Esta sesión no tiene muestras.", MARGIN, summaryTop + 25f, text(11f, ink))
        } else {
            stat(canvas, columns[0], summaryTop + 20f, "MUESTRAS", stats.sampleCount.toString(), ink, gray)
            stat(canvas, columns[1], summaryTop + 20f, "DISTANCIA", km(stats.distanceMeters), ink, gray)
            stat(canvas, columns[2], summaryTop + 20f, "DURACIÓN", duration(stats.durationMs), ink, gray)

            stat(
                canvas, columns[0], summaryTop + 58f, "RSRP MEDIO",
                stats.avgRsrp?.let { String.format(Locale.US, "%.0f dBm", it) } ?: "—", ink, gray,
            )
            stat(canvas, columns[1], summaryTop + 58f, "RSRP MÍNIMO", stats.minRsrp?.let { "$it dBm" } ?: "—", ink, gray)
            stat(
                canvas, columns[2], summaryTop + 58f, "ZONAS DÉBILES",
                String.format(Locale.US, "%.0f%%", stats.weakPercent), ink, gray,
            )

            val distributionTop = 570f
            canvas.drawText("DISTRIBUCIÓN POR CALIDAD", MARGIN, distributionTop, text(9f, green, bold = true))
            canvas.drawText("Muestras", 292f, distributionTop, text(7.5f, gray).apply { textAlign = Paint.Align.RIGHT })
            canvas.drawText("%", 555f, distributionTop, text(7.5f, gray).apply { textAlign = Paint.Align.RIGHT })

            val rows = listOf(
                Triple("Excelente", stats.excellent, SignalPalette.EXCELLENT),
                Triple("Buena", stats.good, SignalPalette.GOOD),
                Triple("Regular", stats.fair, SignalPalette.FAIR),
                Triple("Crítica", stats.critical, SignalPalette.CRITICAL),
                Triple("Sin datos", stats.unknown, SignalPalette.UNKNOWN),
            )
            val total = stats.qualityTotal.coerceAtLeast(1)
            rows.forEachIndexed { index, (label, count, hex) ->
                val y = distributionTop + 24f + index * 20f
                canvas.drawCircle(47f, y - 3f, 4f, fill(Color.parseColor(hex)))
                canvas.drawText(label, 58f, y, text(9f, ink))
                canvas.drawText(
                    count.toString(),
                    292f,
                    y,
                    text(9f, ink, bold = true).apply { textAlign = Paint.Align.RIGHT },
                )
                val barLeft = 305f
                val barWidth = 205f
                val percent = count * 100.0 / total
                canvas.drawRoundRect(
                    RectF(barLeft, y - 8f, barLeft + barWidth, y - 2f),
                    3f, 3f, fill(light),
                )
                if (percent > 0.0) {
                    canvas.drawRoundRect(
                        RectF(barLeft, y - 8f, barLeft + (barWidth * percent / 100.0).toFloat(), y - 2f),
                        3f, 3f, fill(Color.parseColor(hex)),
                    )
                }
                canvas.drawText(
                    String.format(Locale.US, "%.0f%%", percent),
                    555f,
                    y,
                    text(8.5f, gray).apply { textAlign = Paint.Align.RIGHT },
                )
            }
        }

        drawFooter(canvas, pageNumber = 1, pageCount = if (stats != null && stats.worst.isNotEmpty()) 2 else 1)
        document.finishPage(page)
    }

    private fun drawWorstPage(document: PdfDocument, stats: SessionStats) {
        val page = document.startPage(
            PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 2).create(),
        )
        val canvas = page.canvas
        canvas.drawColor(Color.WHITE)

        val green = Color.parseColor("#0B6B4F")
        val ink = Color.parseColor("#14211A")
        val gray = Color.parseColor("#5B6B61")

        canvas.drawText("PEORES PUNTOS", MARGIN, 44f, text(16f, ink, bold = true))
        canvas.drawText(
            "Mostrando ${stats.worst.take(30).size} de ${stats.worst.size} · ordenados de peor a mejor RSRP",
            MARGIN,
            62f,
            text(8.5f, gray),
        )

        val headerY = 92f
        canvas.drawRect(MARGIN, headerY, MARGIN + CONTENT_WIDTH, headerY + 18f, fill(Color.parseColor("#EEF2EE")))
        val headers = listOf(
            40f to "HORA",
            105f to "RSRP",
            175f to "BANDA",
            240f to "RED",
            325f to "CALIDAD",
            430f to "POSICIÓN",
        )
        headers.forEach { (x, label) ->
            canvas.drawText(label, x, headerY + 12.5f, text(7.5f, gray, bold = true))
        }

        val bodyPaint = text(8.3f, ink)
        val monoPaint = Typeface.create("monospace", Typeface.NORMAL).let { face ->
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = ink
                textSize = 8.0f
                typeface = face
            }
        }
        stats.worst.take(30).forEachIndexed { index, sample ->
            val top = headerY + 18f + index * 18f
            val baseline = top + 12.5f
            if (index % 2 == 0) {
                canvas.drawRect(MARGIN, top, MARGIN + CONTENT_WIDTH, top + 18f, fill(Color.parseColor("#F8FAF8")))
            }
            canvas.drawText(timeOf(sample.timestampMs), 40f, baseline, monoPaint)
            val rsrpText = sample.rsrpDbm?.let { "$it dBm" } ?: "—"
            canvas.drawText(
                rsrpText,
                105f,
                baseline,
                text(8.3f, Color.parseColor(SignalPalette.hexForRsrp(sample.rsrpDbm)), bold = true),
            )
            canvas.drawText(sample.band ?: "—", 175f, baseline, bodyPaint)
            canvas.drawText(networkLabel(sample.networkType), 240f, baseline, bodyPaint)
            canvas.drawText(
                qualityLabel(SignalThresholds.qualityOf(sample.rsrpDbm)),
                325f,
                baseline,
                text(8.3f, Color.parseColor(SignalPalette.hexForRsrp(sample.rsrpDbm))),
            )
            canvas.drawText(
                String.format(Locale.US, "%.5f, %.5f", sample.lat, sample.lon),
                430f,
                baseline,
                monoPaint,
            )
        }

        drawFooter(canvas, pageNumber = 2, pageCount = 2)
        document.finishPage(page)
    }

    private fun drawFooter(canvas: Canvas, pageNumber: Int, pageCount: Int) {
        val gray = Color.parseColor("#5B6B61")
        val generated = LocalDateTime.now()
            .format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"))
        canvas.drawText(
            "Generado por Potencia Antenas · $generated",
            MARGIN,
            PAGE_HEIGHT - 24f,
            text(7.5f, gray),
        )
        canvas.drawText(
            "Página $pageNumber de $pageCount",
            PAGE_WIDTH - MARGIN,
            PAGE_HEIGHT - 24f,
            text(7.5f, gray).apply { textAlign = Paint.Align.RIGHT },
        )
    }

    private fun stat(canvas: Canvas, x: Float, y: Float, label: String, value: String, ink: Int, gray: Int) {
        canvas.drawText(label, x, y, text(7.2f, gray, bold = true))
        drawEllipsized(canvas, value, x, y + 16f, 160f, text(12.5f, ink, bold = true))
    }

    private fun drawMap(canvas: Canvas, bitmap: Bitmap, left: Float, top: Float, width: Float, height: Float) {
        val dst = RectF(left, top, left + width, top + height)
        val clip = Path().apply { addRoundRect(dst, 10f, 10f, Path.Direction.CW) }
        canvas.save()
        canvas.clipPath(clip)

        val srcAspect = bitmap.width.toFloat() / bitmap.height
        val dstAspect = width / height
        val src = if (srcAspect > dstAspect) {
            val w = (bitmap.height * dstAspect).toInt().coerceAtLeast(1)
            Rect((bitmap.width - w) / 2, 0, (bitmap.width + w) / 2, bitmap.height)
        } else {
            val h = (bitmap.width / dstAspect).toInt().coerceAtLeast(1)
            Rect(0, (bitmap.height - h) / 2, bitmap.width, (bitmap.height + h) / 2)
        }
        canvas.drawBitmap(bitmap, src, dst, Paint(Paint.FILTER_BITMAP_FLAG))
        canvas.restore()
    }

    private suspend fun renderMap(samples: List<SampleEntity>): MapImage? {
        if (samples.isEmpty()) return null
        val bounds = MapBounds.of(samples) ?: return null
        return snapshot(
            samples = samples,
            bounds = bounds,
            builder = Style.Builder().fromUri(VECTOR_STYLE),
            timeoutMs = SNAPSHOT_TIMEOUT_MS,
        ) ?: snapshot(
            samples = samples,
            bounds = bounds,
            builder = Style.Builder().fromJson(FALLBACK_STYLE),
            timeoutMs = FALLBACK_TIMEOUT_MS,
        )
    }

    private suspend fun snapshot(
        samples: List<SampleEntity>,
        bounds: GeoBounds,
        builder: Style.Builder,
        timeoutMs: Long,
    ): MapImage? {
        return try {
            withTimeoutOrNull(timeoutMs) {
                withContext(Dispatchers.Main) {
                    suspendCancellableCoroutine { continuation ->
                        val options = MapSnapshotter.Options(SNAPSHOT_WIDTH, SNAPSHOT_HEIGHT)
                            .withStyleBuilder(builder)
                            .withRegion(
                                LatLngBounds.from(bounds.north, bounds.east, bounds.south, bounds.west),
                            )
                            .withPixelRatio(1f)
                            .withLogo(false)

                        val snapshotter = MapSnapshotter(context, options)
                        continuation.invokeOnCancellation { runCatching { snapshotter.cancel() } }
                        snapshotter.start({ snapshot ->
                            val bitmap = runCatching {
                                snapshot.bitmap.copy(Bitmap.Config.ARGB_8888, true)?.also {
                                    drawOverlay(it, snapshot, samples)
                                }
                            }.getOrNull()
                            if (continuation.isActive) {
                                continuation.resume(
                                    bitmap?.let {
                                        MapImage(it, snapshot.attributions?.toList().orEmpty())
                                    },
                                )
                            }
                        }, {
                            if (continuation.isActive) continuation.resume(null)
                        })
                    }
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun drawOverlay(bitmap: Bitmap, snapshot: MapSnapshot, samples: List<SampleEntity>) {
        val canvas = Canvas(bitmap)
        val segments = RouteSegments.build(samples)
        val paths = LinkedHashMap<String, Path>()

        segments.forEach { segment ->
            val from = runCatching {
                snapshot.pixelForLatLng(LatLng(segment.fromLat, segment.fromLon))
            }.getOrNull() ?: return@forEach
            val to = runCatching {
                snapshot.pixelForLatLng(LatLng(segment.toLat, segment.toLon))
            }.getOrNull() ?: return@forEach
            val path = paths.getOrPut(segment.color) { Path() }
            path.moveTo(from.x, from.y)
            path.lineTo(to.x, to.y)
        }

        if (paths.isNotEmpty()) {
            val halo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 10f
                color = Color.argb(120, 255, 255, 255)
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            paths.values.forEach { canvas.drawPath(it, halo) }

            val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 6.5f
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            paths.forEach { (hex, path) ->
                line.color = Color.parseColor(hex)
                canvas.drawPath(path, line)
            }
        } else if (samples.size == 1) {
            // Un único punto: un marcador discreto, sin borde marcado.
            val point = runCatching {
                snapshot.pixelForLatLng(LatLng(samples[0].lat, samples[0].lon))
            }.getOrNull()
            if (point != null) {
                val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.FILL
                    color = Color.parseColor(SignalPalette.hexForRsrp(samples[0].rsrpDbm))
                }
                canvas.drawCircle(point.x, point.y, 7f, fill)
            }
        }
    }

    private fun attribution(map: MapImage): String {
        val base = "© OpenStreetMap · OpenFreeMap · OpenMapTiles · © Esri, Maxar"
        val extras = map.attributions
            .map { it.replace(Regex("<[^>]+>"), "").trim() }
            .filter { it.isNotBlank() }
            .distinct()
        return if (extras.isEmpty()) base else "$base · ${extras.joinToString(" · ")}"
    }

    private fun km(meters: Double): String = when {
        meters < 1000.0 -> String.format(Locale.US, "%.0f m", meters)
        else -> String.format(Locale.US, "%.1f km", meters / 1000.0)
    }

    private fun duration(durationMs: Long): String {
        val seconds = (durationMs / 1000).coerceAtLeast(0)
        val hours = seconds / 3600
        val minutes = (seconds % 3600) / 60
        val secs = seconds % 60
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, secs)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, secs)
        }
    }

    private fun timeOf(epochMs: Long): String =
        DateTimeFormatter.ofPattern("HH:mm:ss")
            .withZone(ZoneId.systemDefault())
            .format(Instant.ofEpochMilli(epochMs))

    private fun networkLabel(type: String): String = when (type) {
        "LTE" -> "4G LTE"
        "NR_NSA" -> "5G NSA"
        "NR_SA" -> "5G SA"
        else -> "—"
    }

    private fun qualityLabel(quality: com.manuelcoso.potenciaantenas.domain.model.SignalQuality): String =
        when (quality) {
            com.manuelcoso.potenciaantenas.domain.model.SignalQuality.EXCELLENT -> "Excelente"
            com.manuelcoso.potenciaantenas.domain.model.SignalQuality.GOOD -> "Buena"
            com.manuelcoso.potenciaantenas.domain.model.SignalQuality.FAIR -> "Regular"
            com.manuelcoso.potenciaantenas.domain.model.SignalQuality.CRITICAL -> "Crítica"
            com.manuelcoso.potenciaantenas.domain.model.SignalQuality.UNKNOWN -> "Sin datos"
        }

    private fun drawEllipsized(
        canvas: Canvas,
        text: String,
        x: Float,
        y: Float,
        maxWidth: Float,
        paint: Paint,
    ) {
        if (paint.measureText(text) <= maxWidth) {
            canvas.drawText(text, x, y, paint)
            return
        }
        var end = text.length
        while (end > 1 && paint.measureText(text.substring(0, end) + "…") > maxWidth) {
            end--
        }
        canvas.drawText(text.substring(0, end) + "…", x, y, paint)
    }

    private fun text(size: Float, color: Int, bold: Boolean = false): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            textSize = size
            typeface = Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
        }

    private fun fill(color: Int): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        this.color = color
    }

    companion object {
        private const val VECTOR_STYLE = "https://tiles.openfreemap.org/styles/liberty"
        private const val PAGE_WIDTH = 595
        private const val PAGE_HEIGHT = 842
        private const val MARGIN = 40f
        private const val CONTENT_WIDTH = PAGE_WIDTH - 2 * MARGIN
        private const val SNAPSHOT_WIDTH = 1200
        private const val SNAPSHOT_HEIGHT = 760
        private const val SNAPSHOT_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 15_000L

        /** Estilo mínimo de respaldo si OpenFreeMap no responde. */
        private val FALLBACK_STYLE = """
            {
              "version": 8,
              "sources": {
                "sat": {
                  "type": "raster",
                  "tiles": ["https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}"],
                  "tileSize": 256,
                  "maxzoom": 19
                }
              },
              "layers": [
                { "id": "bg", "type": "background", "paint": { "background-color": "#e8ece8" } },
                { "id": "sat", "type": "raster", "source": "sat" }
              ]
            }
        """.trimIndent()
    }
}
