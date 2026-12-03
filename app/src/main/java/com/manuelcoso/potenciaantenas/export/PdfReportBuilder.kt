package com.manuelcoso.potenciaantenas.export

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.manuelcoso.potenciaantenas.data.analytics.SessionStats
import com.manuelcoso.potenciaantenas.data.local.SessionEntity
import com.manuelcoso.potenciaantenas.domain.SignalPalette
import java.io.File
import java.io.FileOutputStream
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Informe PDF de una página: mapa estático + leyenda + resumen mínimo. */
class PdfReportBuilder {

    fun write(
        session: SessionEntity,
        stats: SessionStats?,
        mapImage: StaticMapRenderer.MapImage?,
        target: File,
    ) {
        val document = PdfDocument()
        try {
            val page = document.startPage(
                PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create(),
            )
            val canvas = page.canvas
            canvas.drawColor(Color.WHITE)

            val green = Color.parseColor("#0B6B4F")
            val ink = Color.parseColor("#14211A")
            val gray = Color.parseColor("#5B6B61")

            canvas.drawText(
                "POTENCIA ANTENAS · INFORME DE COBERTURA",
                MARGIN,
                38f,
                text(9f, green, bold = true),
            )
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
            canvas.drawText(
                "$date · ${session.operatorName ?: "—"}",
                MARGIN,
                86f,
                text(9.5f, gray),
            )

            val mapTop = 104f
            val mapHeight = 330f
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
                canvas.drawRoundRect(
                    RectF(MARGIN, mapTop, MARGIN + CONTENT_WIDTH, mapTop + mapHeight),
                    10f,
                    10f,
                    fill(Color.parseColor("#EEF2EE")),
                )
                canvas.drawText(
                    "Mapa no disponible",
                    MARGIN + 20f,
                    mapTop + mapHeight / 2f,
                    text(11f, gray),
                )
            }

            canvas.drawText("CALIDAD", MARGIN, 478f, text(9f, green, bold = true))
            val legend = listOf(
                "Excelente (≥ −80)" to SignalPalette.EXCELLENT,
                "Buena (−81 a −95)" to SignalPalette.GOOD,
                "Regular (−96 a −110)" to SignalPalette.FAIR,
                "Crítica (< −110)" to SignalPalette.CRITICAL,
            )
            legend.forEachIndexed { index, (label, hex) ->
                val y = 500f + index * 21f
                canvas.drawCircle(47f, y - 3f, 4.5f, fill(Color.parseColor(hex)))
                canvas.drawText(label, 58f, y, text(9f, ink))
            }
            canvas.drawCircle(47f, 584f, 4.5f, fill(Color.parseColor(SignalPalette.UNKNOWN)))
            canvas.drawText("Sin datos", 58f, 587f, text(9f, gray))

            if (stats != null) {
                canvas.drawText("RESUMEN", MARGIN, 620f, text(9f, green, bold = true))
                val columns = listOf(40f, 211f, 382f)
                stat(canvas, columns[0], 640f, "MUESTRAS", stats.sampleCount.toString(), ink, gray)
                stat(canvas, columns[1], 640f, "DISTANCIA", distance(stats.distanceMeters), ink, gray)
                stat(canvas, columns[2], 640f, "DURACIÓN", duration(stats.durationMs), ink, gray)
            } else {
                canvas.drawText("Esta sesión no tiene muestras.", MARGIN, 630f, text(11f, ink))
            }

            val generated = LocalDateTime.now()
                .format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"))
            canvas.drawText(
                "Generado por Potencia Antenas · $generated",
                MARGIN,
                PAGE_HEIGHT - 24f,
                text(7.5f, gray),
            )

            document.finishPage(page)
            target.parentFile?.mkdirs()
            FileOutputStream(target).use { output -> document.writeTo(output) }
        } finally {
            document.close()
        }
    }

    private fun stat(canvas: Canvas, x: Float, y: Float, label: String, value: String, ink: Int, gray: Int) {
        canvas.drawText(label, x, y, text(7.2f, gray, bold = true))
        drawEllipsized(canvas, value, x, y + 17f, 165f, text(12.5f, ink, bold = true))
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

    private fun attribution(map: StaticMapRenderer.MapImage): String {
        val base = "© OpenStreetMap · OpenFreeMap · OpenMapTiles · © Esri, Maxar"
        val extras = map.attributions
            .map { it.replace(Regex("<[^>]+>"), "").trim() }
            .filter { it.isNotBlank() }
            .distinct()
        return if (extras.isEmpty()) base else "$base · ${extras.joinToString(" · ")}"
    }

    private fun distance(meters: Double): String = when {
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
        private const val PAGE_WIDTH = 595
        private const val PAGE_HEIGHT = 842
        private const val MARGIN = 40f
        private const val CONTENT_WIDTH = PAGE_WIDTH - 2 * MARGIN
    }
}
