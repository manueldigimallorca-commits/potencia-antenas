package com.manuelcoso.potenciaantenas.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import com.manuelcoso.potenciaantenas.data.analytics.RouteSegments
import com.manuelcoso.potenciaantenas.data.local.SampleEntity
import com.manuelcoso.potenciaantenas.domain.Geo
import com.manuelcoso.potenciaantenas.domain.SignalPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.Style
import org.maplibre.android.snapshotter.MapSnapshot
import org.maplibre.android.snapshotter.MapSnapshotter
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * Renderiza una imagen estática de la ruta con MapLibre (estilo Liberty y
 * respaldo satelital). Si no hay red, dibuja un mapa esquemático para que el
 * informe nunca quede en blanco. Es la base del PNG, del PDF y del HTML.
 */
class StaticMapRenderer(private val context: Context) {

    data class MapImage(
        val bitmap: Bitmap,
        val attributions: List<String>,
    ) {
        val credit: String
            get() = attributions.map { it.replace(Regex("<[^>]+>"), "").trim() }
                .filter { it.isNotBlank() }
                .distinctBy { it.removePrefix("©").trim() }
                .joinToString(" · ")
    }

    suspend fun render(
        samples: List<SampleEntity>,
        width: Int = DEFAULT_WIDTH,
        height: Int = DEFAULT_HEIGHT,
    ): MapImage? {
        if (samples.isEmpty()) return null
        val bounds = MapBounds.of(samples) ?: return null

        val snapshot = snapshot(
            samples = samples,
            bounds = bounds,
            builder = Style.Builder().fromJson(STREET_STYLE),
            width = width,
            height = height,
            timeoutMs = SNAPSHOT_TIMEOUT_MS,
            attribution = "© Esri, HERE, Garmin",
        ) ?: snapshot(
            samples = samples,
            bounds = bounds,
            builder = Style.Builder().fromJson(FALLBACK_STYLE),
            width = width,
            height = height,
            timeoutMs = FALLBACK_TIMEOUT_MS,
            attribution = "© Esri, Maxar",
        )

        return snapshot ?: schematic(samples, width, height)
    }

    private suspend fun snapshot(
        samples: List<SampleEntity>,
        bounds: GeoBounds,
        builder: Style.Builder,
        width: Int,
        height: Int,
        timeoutMs: Long,
        attribution: String,
    ): MapImage? {
        return try {
            withTimeoutOrNull(timeoutMs) {
                withContext(Dispatchers.Main) {
                    suspendCancellableCoroutine { continuation ->
                        val options = MapSnapshotter.Options(width, height)
                            .withStyleBuilder(builder)
                            .withRegion(
                                LatLngBounds.from(
                                    bounds.north,
                                    bounds.east,
                                    bounds.south,
                                    bounds.west,
                                ),
                            )
                            .withPixelRatio(1f)
                            .withLogo(false)

                        val snapshotter = MapSnapshotter(context, options)
                        continuation.invokeOnCancellation {
                            runCatching { snapshotter.cancel() }
                        }
                        snapshotter.start({ snapshot ->
                            val bitmap = runCatching {
                                snapshot.bitmap.copy(Bitmap.Config.ARGB_8888, true)?.also {
                                    drawOverlay(it, snapshot, samples)
                                }
                            }.getOrNull()
                            if (continuation.isActive) {
                                continuation.resume(
                                    bitmap?.let {
                                        MapImage(it, listOf(attribution) + snapshot.attributions?.toList().orEmpty())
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

    private fun drawOverlay(
        bitmap: Bitmap,
        snapshot: MapSnapshot,
        samples: List<SampleEntity>,
    ) {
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
                strokeWidth = 11f
                color = Color.argb(150, 255, 255, 255)
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            paths.values.forEach { canvas.drawPath(it, halo) }

            val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 7f
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            paths.forEach { (hex, path) ->
                line.color = Color.parseColor(hex)
                canvas.drawPath(path, line)
            }
        } else if (samples.size == 1) {
            val point = runCatching {
                snapshot.pixelForLatLng(LatLng(samples[0].lat, samples[0].lon))
            }.getOrNull()
            if (point != null) {
                val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.FILL
                    color = Color.parseColor(SignalPalette.hexForRsrp(samples[0].rsrpDbm))
                }
                val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 2.5f
                    color = Color.WHITE
                }
                canvas.drawCircle(point.x, point.y, 7f, fill)
                canvas.drawCircle(point.x, point.y, 7f, stroke)
            }
        }
    }

    private fun schematic(
        samples: List<SampleEntity>,
        width: Int,
        height: Int,
    ): MapImage? {
        val bounds = MapBounds.of(samples) ?: return null
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.parseColor("#F4F7F4"))

        val grid = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E3EBE5")
            strokeWidth = 1f
        }
        var x = 0f
        while (x < width) {
            canvas.drawLine(x, 0f, x, height.toFloat(), grid)
            x += width / 12f
        }
        var y = 0f
        while (y < height) {
            canvas.drawLine(0f, y, width.toFloat(), y, grid)
            y += height / 8f
        }

        val padding = width * 0.08f
        val drawWidth = width - 2 * padding
        val drawHeight = height - 2 * padding
        val latSpan = (bounds.north - bounds.south).coerceAtLeast(1e-6)
        val lonSpan = (bounds.east - bounds.west).coerceAtLeast(1e-6)

        fun toX(lon: Double): Float =
            padding + ((lon - bounds.west) / lonSpan * drawWidth).toFloat()

        fun toY(lat: Double): Float =
            height - padding - ((lat - bounds.south) / latSpan * drawHeight).toFloat()

        val paths = LinkedHashMap<String, Path>()
        RouteSegments.build(samples).forEach { segment ->
            val path = paths.getOrPut(segment.color) { Path() }
            path.moveTo(toX(segment.fromLon), toY(segment.fromLat))
            path.lineTo(toX(segment.toLon), toY(segment.toLat))
        }

        if (paths.isEmpty() && samples.isNotEmpty()) {
            val sample = samples.first()
            val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = Color.parseColor(SignalPalette.hexForRsrp(sample.rsrpDbm))
            }
            canvas.drawCircle(toX(sample.lon), toY(sample.lat), 9f, fill)
        } else {
            val halo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 13f
                color = Color.argb(160, 255, 255, 255)
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            paths.values.forEach { canvas.drawPath(it, halo) }
            val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 8f
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            paths.forEach { (hex, path) ->
                line.color = Color.parseColor(hex)
                canvas.drawPath(path, line)
            }
        }

        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#5B6B61")
            textSize = 15f
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        }
        canvas.drawText("Mapa esquemático (sin conexión)", padding, padding + 8f, text)
        canvas.drawText(
            String.format(Locale.US, "%.1f km de ruta", routeKm(samples)),
            padding,
            height - padding / 2f,
            text,
        )

        return MapImage(bitmap, emptyList())
    }

    private fun routeKm(samples: List<SampleEntity>): Double {
        var meters = 0.0
        for (index in 1 until samples.size) {
            val a = samples[index - 1]
            val b = samples[index]
            meters += Geo.distanceMeters(a.lat, a.lon, b.lat, b.lon)
        }
        return meters / 1000.0
    }

    companion object {
        private const val DEFAULT_WIDTH = 1600
        private const val DEFAULT_HEIGHT = 1000
        private const val SNAPSHOT_TIMEOUT_MS = 18_000L
        private const val FALLBACK_TIMEOUT_MS = 10_000L

        /** Calles detalladas de Esri: máximo zoom 19. */
        private val STREET_STYLE = """
            {
              "version": 8,
              "sources": {
                "streets": {
                  "type": "raster",
                  "tiles": ["https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/{z}/{y}/{x}"],
                  "tileSize": 256,
                  "maxzoom": 19,
                  "attribution": "Esri, HERE, Garmin"
                }
              },
              "layers": [
                { "id": "bg", "type": "background", "paint": { "background-color": "#f7f7f4" } },
                { "id": "streets", "type": "raster", "source": "streets" }
              ]
            }
        """.trimIndent()

        /** Respaldo satelital si Esri Street no responde. */
        private val FALLBACK_STYLE = """
            {
              "version": 8,
              "sources": {
                "sat": {
                  "type": "raster",
                  "tiles": ["https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}"],
                  "tileSize": 256,
                  "maxzoom": 19,
                  "attribution": "Esri, Maxar"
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
