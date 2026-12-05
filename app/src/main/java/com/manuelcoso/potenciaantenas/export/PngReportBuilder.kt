package com.manuelcoso.potenciaantenas.export

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import com.manuelcoso.potenciaantenas.BuildConfig
import com.manuelcoso.potenciaantenas.data.analytics.SessionStats
import com.manuelcoso.potenciaantenas.data.local.SessionEntity
import com.manuelcoso.potenciaantenas.design.BrandPalette
import java.io.File
import java.io.FileOutputStream
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Imagen PNG lista para WhatsApp: mapa estático, leyenda y resumen mínimo.
 * No incluye porcentajes ni tablas; el detalle vive en CSV/GeoJSON.
 */
class PngReportBuilder {

    fun write(
        session: SessionEntity,
        stats: SessionStats?,
        mapImage: StaticMapRenderer.MapImage?,
        simulated: Boolean,
        target: File,
    ) {
        val width = 1200
        val height = 1280
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.parseColor(BrandPalette.PAPER))

        val green = Color.parseColor(BrandPalette.ACCENT)
        val ink = Color.parseColor(BrandPalette.INK)
        val gray = Color.parseColor(BrandPalette.MUTED)

        canvas.drawText(
            "Potencia Antenas · Cobertura móvil",
            40f,
            46f,
            text(24f, green, bold = true),
        )
        drawEllipsized(
            canvas = canvas,
            text = session.name,
            x = 40f,
            y = 92f,
            maxWidth = 1120f,
            paint = text(40f, ink, bold = true),
        )
        val date = DateTimeFormatter.ofPattern("dd MMM yyyy · HH:mm", ReportStyle.locale)
            .withZone(ZoneId.systemDefault())
            .format(Instant.ofEpochMilli(session.startedAt))
        val operators = stats?.operatorLabel(session.operatorName) ?: session.operatorName ?: "—"
        drawEllipsized(
            canvas = canvas,
            text = "$date${if (simulated) " · Simulación" else ""} · $operators",
            x = 40f,
            y = 128f,
            maxWidth = 1120f,
            paint = text(22f, gray),
        )

        val mapRect = RectF(40f, 160f, 1160f, 860f)
        if (mapImage != null) {
            drawMap(canvas, mapImage.bitmap, mapRect)
            drawEllipsized(
                canvas = canvas,
                text = mapImage.credit,
                x = 40f,
                y = 886f,
                maxWidth = 1120f,
                paint = text(15f, gray),
            )
        } else {
            canvas.drawRoundRect(mapRect, 20f, 20f, fill(Color.parseColor(BrandPalette.TINT)))
            canvas.drawText(
                "Mapa no disponible",
                70f,
                520f,
                text(24f, gray),
            )
        }

        canvas.drawText(ReportStyle.LEGEND_HEADING, 40f, 922f, text(24f, green, bold = true))
        ReportStyle.legend.forEachIndexed { index, (label, hex) ->
            val column = index % 2
            val row = index / 2
            val x = 40f + column * 570f
            val y = 962f + row * 34f
            canvas.drawCircle(x + 8f, y - 7f, 8f, fill(Color.parseColor(hex)))
            canvas.drawText(label, x + 28f, y, text(24f, ink))
        }

        if (stats != null) {
            canvas.drawText("Resumen", 40f, 1072f, text(24f, green, bold = true))
            summary(canvas, 40f, 1090f, "Muestras", stats.sampleCount.toString(), ink, gray)
            summary(canvas, 420f, 1090f, "Distancia", ReportStyle.distance(stats.distanceMeters), ink, gray)
            summary(canvas, 800f, 1090f, "Duración", ReportStyle.duration(stats.durationMs), ink, gray)
        }

        val generated = LocalDateTime.now()
            .format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"))
        canvas.drawText(
            "Potencia Antenas ${BuildConfig.VERSION_NAME} · $generated",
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
        canvas.drawRoundRect(x, y, x + 360f, y + 100f, 16f, 16f, fill(Color.parseColor(BrandPalette.TINT)))
        canvas.drawText(label, x + 16f, y + 30f, text(21f, gray))
        drawEllipsized(canvas, value, x + 16f, y + 72f, 328f, text(38f, ink, bold = true))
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
