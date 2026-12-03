package com.manuelcoso.potenciaantenas.export

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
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

/**
 * Imagen PNG lista para WhatsApp: mapa estático, leyenda y resumen mínimo.
 * No incluye porcentajes ni tablas; el detalle vive en CSV/GeoJSON.
 */
class PngReportBuilder {

    fun write(
        session: SessionEntity,
        stats: SessionStats?,
        mapImage: StaticMapRenderer.MapImage?,
        target: File,
    ) {
        val width = 1200
        val height = 1280
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.parseColor("#F7FAF7"))

        val green = Color.parseColor("#0B6B4F")
        val ink = Color.parseColor("#14211A")
        val gray = Color.parseColor("#5B6B61")

        canvas.drawText(
            "POTENCIA ANTENAS · COBERTURA MÓVIL",
            40f,
            46f,
            text(18f, green, bold = true),
        )
        drawEllipsized(
            canvas = canvas,
            text = session.name,
            x = 40f,
            y = 92f,
            maxWidth = 1120f,
            paint = text(40f, ink, bold = true),
        )
        val date = DateTimeFormatter.ofPattern("dd MMM yyyy · HH:mm")
            .withZone(ZoneId.systemDefault())
            .format(Instant.ofEpochMilli(session.startedAt))
        canvas.drawText(
            "$date · ${session.operatorName ?: "—"}",
            40f,
            128f,
            text(22f, gray),
        )

        val mapRect = RectF(40f, 160f, 1160f, 860f)
        if (mapImage != null) {
            drawMap(canvas, mapImage.bitmap, mapRect)
            drawEllipsized(
                canvas = canvas,
                text = attribution(mapImage),
                x = 40f,
                y = 886f,
                maxWidth = 1120f,
                paint = text(15f, gray),
            )
        } else {
            canvas.drawRoundRect(mapRect, 20f, 20f, fill(Color.parseColor("#E8EEE9")))
            canvas.drawText(
                "Mapa no disponible",
                70f,
                520f,
                text(24f, gray),
            )
        }

        canvas.drawText("CALIDAD", 40f, 942f, text(20f, green, bold = true))
        val legend = listOf(
            "Excelente (≥ −80)" to SignalPalette.EXCELLENT,
            "Buena (−81 a −95)" to SignalPalette.GOOD,
            "Regular (−96 a −110)" to SignalPalette.FAIR,
            "Crítica (< −110)" to SignalPalette.CRITICAL,
        )
        legend.forEachIndexed { index, (label, hex) ->
            val column = index % 2
            val row = index / 2
            val x = 40f + column * 570f
            val y = 986f + row * 44f
            canvas.drawCircle(x + 8f, y - 7f, 8f, fill(Color.parseColor(hex)))
            canvas.drawText(label, x + 28f, y, text(21f, ink))
        }

        if (stats != null) {
            canvas.drawText("RESUMEN", 40f, 1092f, text(20f, green, bold = true))
            summary(canvas, 40f, 1120f, "MUESTRAS", stats.sampleCount.toString(), ink, gray)
            summary(canvas, 440f, 1120f, "DISTANCIA", distance(stats.distanceMeters), ink, gray)
            summary(canvas, 840f, 1120f, "DURACIÓN", duration(stats.durationMs), ink, gray)
        }

        val generated = LocalDateTime.now()
            .format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"))
        canvas.drawText(
            "Generado por Potencia Antenas · $generated",
            40f,
            1238f,
            text(15f, gray),
        )

        target.parentFile?.mkdirs()
        FileOutputStream(target).use { output ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
        }
        bitmap.recycle()
    }

    private fun summary(canvas: Canvas, x: Float, y: Float, label: String, value: String, ink: Int, gray: Int) {
        canvas.drawText(label, x, y, text(16f, gray, bold = true))
        drawEllipsized(canvas, value, x, y + 38f, 300f, text(30f, ink, bold = true))
    }

    private fun drawMap(canvas: Canvas, source: Bitmap, dst: RectF) {
        val clip = Path().apply { addRoundRect(dst, 20f, 20f, Path.Direction.CW) }
        canvas.save()
        canvas.clipPath(clip)
        val srcAspect = source.width.toFloat() / source.height
        val dstAspect = dst.width() / dst.height()
        val src = if (srcAspect > dstAspect) {
            val w = (source.height * dstAspect).toInt().coerceAtLeast(1)
            Rect((source.width - w) / 2, 0, (source.width + w) / 2, source.height)
        } else {
            val h = (source.width / dstAspect).toInt().coerceAtLeast(1)
            Rect(0, (source.height - h) / 2, source.width, (source.height + h) / 2)
        }
        canvas.drawBitmap(source, src, dst, Paint(Paint.FILTER_BITMAP_FLAG))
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
}
