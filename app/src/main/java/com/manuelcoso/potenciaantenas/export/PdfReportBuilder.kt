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

/** Informe PDF de una página: mapa estático + leyenda + resumen mínimo. */
class PdfReportBuilder {

    fun write(
        session: SessionEntity,
        stats: SessionStats?,
        mapImage: StaticMapRenderer.MapImage?,
        simulated: Boolean,
        target: File,
    ) {
        val document = PdfDocument()
        try {
            val page = document.startPage(
                PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create(),
            )
            val canvas = page.canvas
            canvas.drawColor(Color.WHITE)

            val green = Color.parseColor(BrandPalette.ACCENT)
            val ink = Color.parseColor(BrandPalette.INK)
            val gray = Color.parseColor(BrandPalette.MUTED)

            canvas.drawText(
                "Potencia Antenas · Cobertura móvil",
                MARGIN,
                38f,
                text(11f, green, bold = true),
            )
            drawEllipsized(
                canvas = canvas,
                text = session.name,
                x = MARGIN,
                y = 66f,
                maxWidth = CONTENT_WIDTH,
                paint = text(20f, ink, bold = true),
            )
            val date = DateTimeFormatter.ofPattern("dd MMM yyyy · HH:mm", ReportStyle.locale)
                .withZone(ZoneId.systemDefault())
                .format(Instant.ofEpochMilli(session.startedAt))
            val operators = stats?.operatorLabel(session.operatorName) ?: session.operatorName ?: "—"
            drawEllipsized(
                canvas = canvas,
                text = "$date${if (simulated) " · Simulación" else ""} · $operators",
                x = MARGIN,
                y = 86f,
                maxWidth = CONTENT_WIDTH,
                paint = text(9.5f, gray),
            )

            val mapTop = 104f
            val mapHeight = 370f
            if (mapImage != null) {
                drawMap(canvas, mapImage.bitmap, MARGIN, mapTop, CONTENT_WIDTH, mapHeight)
                drawEllipsized(
                    canvas = canvas,
                    text = mapImage.credit,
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
                    fill(Color.parseColor(BrandPalette.TINT)),
                )
                canvas.drawText(
                    "Mapa no disponible",
                    MARGIN + 20f,
                    mapTop + mapHeight / 2f,
                    text(11f, gray),
                )
            }

            canvas.drawText(ReportStyle.LEGEND_HEADING, MARGIN, 514f, text(12f, green, bold = true))
            ReportStyle.legend.forEachIndexed { index, (label, hex) ->
                val x = MARGIN + (index % 2) * (CONTENT_WIDTH / 2)
                val y = 537f + (index / 2) * 20f
                canvas.drawCircle(x + 5f, y - 3f, 4.5f, fill(Color.parseColor(hex)))
                canvas.drawText(label, x + 17f, y, text(10f, ink))
            }

            if (stats != null) {
                canvas.drawText("Resumen", MARGIN, 620f, text(12f, green, bold = true))
                val columns = listOf(40f, 215f, 390f)
                stat(canvas, columns[0], 632f, "Muestras", stats.sampleCount.toString(), ink, gray)
                stat(canvas, columns[1], 632f, "Distancia", ReportStyle.distance(stats.distanceMeters), ink, gray)
                stat(canvas, columns[2], 632f, "Duración", ReportStyle.duration(stats.durationMs), ink, gray)
            } else {
                canvas.drawText("Esta sesión no tiene muestras.", MARGIN, 630f, text(11f, ink))
            }

            val generated = LocalDateTime.now()
                .format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"))
            canvas.drawText(
                "Potencia Antenas ${BuildConfig.VERSION_NAME} · $generated",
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
        canvas.drawRoundRect(x, y, x + 165f, y + 57f, 8f, 8f, fill(Color.parseColor(BrandPalette.TINT)))
        canvas.drawText(label, x + 12f, y + 19f, text(9.5f, gray))
        drawEllipsized(canvas, value, x + 12f, y + 42f, 141f, text(17f, ink, bold = true))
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
