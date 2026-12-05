package com.manuelcoso.potenciaantenas.ui.map

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.manuelcoso.potenciaantenas.R
import com.manuelcoso.potenciaantenas.data.analytics.RouteSegments
import com.manuelcoso.potenciaantenas.data.local.SampleEntity
import com.manuelcoso.potenciaantenas.domain.Geo
import com.manuelcoso.potenciaantenas.domain.SignalPalette
import com.manuelcoso.potenciaantenas.domain.SignalThresholds
import com.manuelcoso.potenciaantenas.domain.model.SignalQuality
import com.manuelcoso.potenciaantenas.export.MapBounds
import com.manuelcoso.potenciaantenas.ui.components.qualityLabel
import com.manuelcoso.potenciaantenas.ui.theme.qualityColor
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.RasterLayer
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.android.style.sources.RasterSource
import org.maplibre.android.style.sources.TileSet
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import org.maplibre.geojson.Polygon

/**
 * Mapa vectorial de OpenFreeMap (estilo Liberty). Es gratuito y no necesita
 * API key. La capa de satélite (Esri World Imagery) es opcional y se inserta
 * por debajo de las etiquetas del estilo para que los nombres sigan visibles.
 */
private const val VECTOR_STYLE_URL = "https://tiles.openfreemap.org/styles/liberty"
private const val SATELLITE_TILES =
    "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}"
private const val STREET_TILES =
    "https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/{z}/{y}/{x}"

private const val EMPTY_COLLECTION = """{"type":"FeatureCollection","features":[]}"""

private enum class BaseMap {
    STREET,
    VECTOR,
    SATELLITE,
}

/** Posición actual del GPS, independiente de que se haya guardado una muestra. */
data class MapPosition(
    val lat: Double,
    val lon: Double,
    val accuracyM: Float? = null,
)

@Composable
fun TelemetryMap(
    points: List<SampleEntity>,
    routeSamples: List<SampleEntity> = points,
    current: MapPosition?,
    follow: Boolean,
    weakOnly: Boolean,
    modifier: Modifier = Modifier,
    showPoints: Boolean = false,
    showLegend: Boolean = false,
    fitToRoute: Boolean = false,
    recenterKey: Int = 0,
    onUserGesture: () -> Unit = {},
) {
    val context = LocalContext.current
    val mapView = remember {
        MapView(context).apply { onCreate(null) }
    }
    var style by remember { mutableStateOf<Style?>(null) }
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var ready by remember { mutableStateOf(false) }
    var vectorFailed by remember { mutableStateOf(false) }
    var styleRetry by remember { mutableLongStateOf(0L) }
    var lastFitRequest by remember { mutableStateOf<Triple<Int, Int, Long?>?>(null) }
    var initialCameraApplied by remember { mutableStateOf(false) }
    var lastCameraAt by remember { mutableLongStateOf(0L) }
    var baseMapName by rememberSaveable { mutableStateOf(BaseMap.STREET.name) }
    var baseMenuOpen by remember { mutableStateOf(false) }
    val baseMap = BaseMap.valueOf(baseMapName)
    val gestureCallback by rememberUpdatedState(onUserGesture)

    Box(modifier = modifier.fillMaxSize()) {
        AndroidView(
            factory = { mapView },
            modifier = Modifier.fillMaxSize(),
            update = { view ->
                if (map == null) {
                    view.getMapAsync { mapLibreMap ->
                        map = mapLibreMap
                        mapLibreMap.uiSettings.isAttributionEnabled = false
                        mapLibreMap.uiSettings.isLogoEnabled = false
                        mapLibreMap.uiSettings.isCompassEnabled = true
                        mapLibreMap.addOnCameraMoveStartedListener { reason ->
                            if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) {
                                gestureCallback()
                            }
                        }
                    }
                }
            },
        )

        if (showLegend) {
            QualityLegend(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(12.dp),
            )
        }

        Surface(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(8.dp),
            color = Color.Black.copy(alpha = 0.45f),
            shape = RoundedCornerShape(6.dp),
        ) {
            Text(
                text = when (if (vectorFailed) BaseMap.STREET else baseMap) {
                    BaseMap.STREET -> stringResource(R.string.map_attribution_street)
                    BaseMap.VECTOR -> stringResource(R.string.map_attribution_vector)
                    BaseMap.SATELLITE -> stringResource(R.string.map_attribution_satellite)
                },
                color = Color.White,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
            )
        }

        if (vectorFailed) {
            Surface(
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 72.dp),
                shape = RoundedCornerShape(8.dp),
            ) {
                Text(stringResource(R.string.map_fallback), modifier = Modifier.padding(8.dp))
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(8.dp),
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(999.dp),
                shadowElevation = 2.dp,
            ) {
                TextButton(onClick = { baseMenuOpen = true }) {
                    Text(
                        text = stringResource(
                            when (if (vectorFailed) BaseMap.STREET else baseMap) {
                                BaseMap.STREET -> R.string.map_basemap_calles
                                BaseMap.VECTOR -> R.string.map_basemap_vector
                                BaseMap.SATELLITE -> R.string.map_basemap_satellite
                            },
                        ),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
            DropdownMenu(
                expanded = baseMenuOpen,
                onDismissRequest = { baseMenuOpen = false },
            ) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.map_basemap_calles)) },
                    onClick = {
                        baseMapName = BaseMap.STREET.name
                        baseMenuOpen = false
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.map_basemap_vector)) },
                    onClick = {
                        if (baseMap == BaseMap.VECTOR && vectorFailed) styleRetry++
                        baseMapName = BaseMap.VECTOR.name
                        baseMenuOpen = false
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.map_basemap_satellite)) },
                    onClick = {
                        if (baseMap == BaseMap.SATELLITE && vectorFailed) styleRetry++
                        baseMapName = BaseMap.SATELLITE.name
                        baseMenuOpen = false
                    },
                )
            }
        }
    }

    val mapInstance = map
    DisposableEffect(mapInstance, baseMap, styleRetry) {
        vectorFailed = false
        ready = false
        style = null
        fun loadStyle(builder: Style.Builder) {
            mapInstance?.setStyle(builder) { loadedStyle ->
                addLayers(loadedStyle)
                style = loadedStyle
                ready = true
            }
        }
        val fallback = MapView.OnDidFailLoadingMapListener {
            if (!ready && !vectorFailed && baseMap != BaseMap.STREET) {
                vectorFailed = true
                loadStyle(Style.Builder().fromJson(LOCAL_STYLE))
            }
        }
        mapView.addOnDidFailLoadingMapListener(fallback)
        if (baseMap == BaseMap.STREET) {
            loadStyle(Style.Builder().fromJson(LOCAL_STYLE))
        } else {
            loadStyle(Style.Builder().fromUri(VECTOR_STYLE_URL))
        }
        onDispose { mapView.removeOnDidFailLoadingMapListener(fallback) }
    }

    LaunchedEffect(points, routeSamples, weakOnly, style) {
        if (!ready) return@LaunchedEffect
        val loadedStyle = style ?: return@LaunchedEffect
        updateRouteSources(loadedStyle, points, routeSamples, weakOnly)
    }

    LaunchedEffect(points.lastOrNull(), current, style) {
        val loadedStyle = style ?: return@LaunchedEffect
        updatePositionSources(loadedStyle, points.lastOrNull(), current)
    }

    LaunchedEffect(points, current, ready, follow) {
        if (!ready || !follow || current == null) return@LaunchedEffect
        val now = System.currentTimeMillis()
        if (now - lastCameraAt > 1500) {
            lastCameraAt = now
            map?.animateCamera(
                CameraUpdateFactory.newLatLngZoom(LatLng(current.lat, current.lon), 15.5),
            )
        }
    }

    // En el detalle: encuadrar toda la ruta. En vivo: España si aún no hay fix.
    val fitRequest = Triple(recenterKey, routeSamples.size, routeSamples.firstOrNull()?.id)
    LaunchedEffect(ready, fitToRoute, fitRequest) {
        if (!ready) return@LaunchedEffect
        val mapLibreMap = map ?: return@LaunchedEffect
        if (fitToRoute && routeSamples.isNotEmpty() && fitRequest != lastFitRequest) {
            val bounds = MapBounds.of(routeSamples)
            if (bounds != null) {
                lastFitRequest = fitRequest
                if (routeSamples.size == 1) {
                    mapLibreMap.moveCamera(
                        CameraUpdateFactory.newLatLngZoom(
                            LatLng(routeSamples.first().lat, routeSamples.first().lon),
                            15.0,
                        ),
                    )
                } else {
                    mapLibreMap.moveCamera(
                        CameraUpdateFactory.newLatLngBounds(
                            LatLngBounds.from(
                                bounds.north,
                                bounds.east,
                                bounds.south,
                                bounds.west,
                            ),
                            80,
                        ),
                    )
                }
            }
        } else if (!fitToRoute && !initialCameraApplied && points.isEmpty() && current == null) {
            mapLibreMap.moveCamera(
                CameraUpdateFactory.newLatLngZoom(LatLng(40.0, -3.5), 5.5),
            )
        }
        initialCameraApplied = true
    }

    LaunchedEffect(style, baseMapName, vectorFailed) {
        if (!ready) return@LaunchedEffect
        val loadedStyle = style ?: return@LaunchedEffect
        loadedStyle.getLayer("streets-layer")?.setProperties(
            PropertyFactory.visibility(
                if (baseMap == BaseMap.STREET || vectorFailed) Property.VISIBLE else Property.NONE,
            ),
        )
        loadedStyle.getLayer("satellite-layer")?.setProperties(
            PropertyFactory.visibility(
                if (baseMap == BaseMap.SATELLITE && !vectorFailed) Property.VISIBLE else Property.NONE,
            ),
        )
    }

    LaunchedEffect(style, showPoints, points.size) {
        if (!ready) return@LaunchedEffect
        style?.getLayer("samples-layer")?.setProperties(
            PropertyFactory.visibility(if (showPoints || points.size == 1) Property.VISIBLE else Property.NONE),
        )
    }

    DisposableEffect(Unit) {
        mapView.onStart()
        mapView.onResume()
        onDispose {
            mapView.onPause()
            mapView.onStop()
            mapView.onDestroy()
        }
    }
}

@Composable
private fun QualityLegend(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shadowElevation = 2.dp,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = stringResource(R.string.map_legend_title),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            listOf(
                SignalQuality.EXCELLENT,
                SignalQuality.GOOD,
                SignalQuality.FAIR,
                SignalQuality.CRITICAL,
                SignalQuality.UNKNOWN,
            ).forEach { quality ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .background(qualityColor(quality), CircleShape),
                    )
                    Text(
                        text = qualityLabel(quality),
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }
    }
}

private fun addLayers(style: Style) {
    style.addSource(GeoJsonSource("samples", FeatureCollection.fromJson(EMPTY_COLLECTION)))
    style.addSource(GeoJsonSource("route-segments", FeatureCollection.fromJson(EMPTY_COLLECTION)))
    style.addSource(GeoJsonSource("current", FeatureCollection.fromJson(EMPTY_COLLECTION)))
    style.addSource(GeoJsonSource("accuracy", FeatureCollection.fromJson(EMPTY_COLLECTION)))
    style.addSource(GeoJsonSource("live-segment", FeatureCollection.fromJson(EMPTY_COLLECTION)))

    addSatelliteLayer(style)
    addStreetLayer(style)

    style.addLayer(
        FillLayer("accuracy-fill", "accuracy").withProperties(
            PropertyFactory.fillColor("#1565C0"),
            PropertyFactory.fillOpacity(0.12f),
        ),
    )
    style.addLayer(
        LineLayer("accuracy-outline", "accuracy").withProperties(
            PropertyFactory.lineColor("#1565C0"),
            PropertyFactory.lineOpacity(0.35f),
            PropertyFactory.lineWidth(1.5f),
        ),
    )
    style.addLayer(
        LineLayer("route-casing-layer", "route-segments").withProperties(
            PropertyFactory.lineColor("#FFFFFF"),
            PropertyFactory.lineWidth(9f),
            PropertyFactory.lineOpacity(0.88f),
            PropertyFactory.lineCap("round"),
            PropertyFactory.lineJoin("round"),
        ),
    )
    style.addLayer(
        LineLayer("route-segments-layer", "route-segments").withProperties(
            PropertyFactory.lineColor(Expression.get("color")),
            PropertyFactory.lineWidth(5f),
            PropertyFactory.lineOpacity(0.95f),
            PropertyFactory.lineCap("round"),
            PropertyFactory.lineJoin("round"),
        ),
    )
    style.addLayer(
        LineLayer("live-segment-layer", "live-segment").withProperties(
            PropertyFactory.lineColor("#1565C0"),
            PropertyFactory.lineWidth(3f),
            PropertyFactory.lineOpacity(0.45f),
            PropertyFactory.lineCap("round"),
        ),
    )
    style.addLayer(
        CircleLayer("samples-layer", "samples").withProperties(
            PropertyFactory.circleColor(Expression.get("color")),
            PropertyFactory.circleRadius(4f),
            PropertyFactory.circleStrokeWidth(0f),
            PropertyFactory.circleOpacity(0.8f),
            PropertyFactory.visibility(Property.NONE),
        ),
    )
    style.addLayer(
        CircleLayer("current-layer", "current").withProperties(
            PropertyFactory.circleColor("#0D47A1"),
            PropertyFactory.circleRadius(8f),
            PropertyFactory.circleStrokeWidth(3f),
            PropertyFactory.circleStrokeColor("#FFFFFF"),
        ),
    )
}

private fun addStreetLayer(style: Style) {
    val source = RasterSource(
        "streets",
        TileSet("street-tiles", STREET_TILES),
        256,
    )
    if (style.getSource("streets") == null) {
        style.addSource(source)
    }
    if (style.getLayer("streets-layer") != null) return

    val layer = RasterLayer("streets-layer", "streets").withProperties(
        PropertyFactory.rasterOpacity(1f),
        PropertyFactory.visibility(Property.VISIBLE),
    )
    style.addLayer(layer)
}

private fun addSatelliteLayer(style: Style) {
    val source = RasterSource(
        "satellite",
        TileSet("satellite-tiles", SATELLITE_TILES),
        256,
    )
    if (style.getSource("satellite") == null) {
        style.addSource(source)
    }
    if (style.getLayer("satellite-layer") != null) return

    val layer = RasterLayer("satellite-layer", "satellite").withProperties(
        PropertyFactory.rasterOpacity(0.92f),
        PropertyFactory.visibility(Property.NONE),
    )
    val firstSymbol = style.layers.firstOrNull { it is SymbolLayer }
    if (firstSymbol != null) {
        style.addLayerBelow(layer, firstSymbol.id)
    } else {
        style.addLayer(layer)
    }
}

private fun updateRouteSources(
    style: Style,
    points: List<SampleEntity>,
    routeSamples: List<SampleEntity>,
    weakOnly: Boolean,
) {
    val visiblePoints = if (weakOnly) {
        points.filter { SignalThresholds.isWeak(it.rsrpDbm) }
    } else {
        points
    }

    val features = visiblePoints.map { sample ->
        Feature.fromGeometry(Point.fromLngLat(sample.lon, sample.lat)).apply {
            addStringProperty("color", SignalPalette.hexForRsrp(sample.rsrpDbm))
            addNumberProperty("rsrp", sample.rsrpDbm ?: -200)
            addStringProperty("network", sample.networkType)
        }
    }
    style.getSourceAs<GeoJsonSource>("samples")
        ?.setGeoJson(FeatureCollection.fromFeatures(features))

    val segmentFeatures = mutableListOf<Feature>()
    val line = mutableListOf<Point>()
    var lineColor = ""
    fun finishLine() {
        if (line.isEmpty()) return
        segmentFeatures.add(
            Feature.fromGeometry(LineString.fromLngLats(line.toList())).apply {
                addStringProperty("color", lineColor)
            },
        )
        line.clear()
    }
    for (segment in RouteSegments.build(routeSamples, weakOnly)) {
        val start = Point.fromLngLat(segment.fromLon, segment.fromLat)
        if (segment.color != lineColor || line.lastOrNull() != start) {
            finishLine()
            lineColor = segment.color
            line.add(start)
        }
        line.add(Point.fromLngLat(segment.toLon, segment.toLat))
    }
    finishLine()
    style.getSourceAs<GeoJsonSource>("route-segments")
        ?.setGeoJson(FeatureCollection.fromFeatures(segmentFeatures))
}

private fun updatePositionSources(style: Style, lastPoint: SampleEntity?, current: MapPosition?) {
    val liveSegment = if (lastPoint != null && current != null) {
        val distance = Geo.distanceMeters(lastPoint.lat, lastPoint.lon, current.lat, current.lon)
        if (distance <= 300.0) {
            Feature.fromGeometry(
                LineString.fromLngLats(
                    listOf(
                        Point.fromLngLat(lastPoint.lon, lastPoint.lat),
                        Point.fromLngLat(current.lon, current.lat),
                    ),
                ),
            )
        } else {
            null
        }
    } else {
        null
    }
    style.getSourceAs<GeoJsonSource>("live-segment")
        ?.setGeoJson(FeatureCollection.fromFeatures(listOfNotNull(liveSegment)))

    val accuracyFeature = current?.let { position ->
        val accuracy = position.accuracyM
        if (accuracy != null && accuracy.isFinite() && accuracy in 1f..500f) {
            Feature.fromGeometry(
                Polygon.fromLngLats(
                    listOf(AccuracyPolygon.ring(position.lat, position.lon, accuracy)),
                ),
            )
        } else {
            null
        }
    }
    style.getSourceAs<GeoJsonSource>("accuracy")
        ?.setGeoJson(FeatureCollection.fromFeatures(listOfNotNull(accuracyFeature)))

    val currentFeature = current?.let {
        Feature.fromGeometry(Point.fromLngLat(it.lon, it.lat))
    }
    style.getSourceAs<GeoJsonSource>("current")
        ?.setGeoJson(FeatureCollection.fromFeatures(listOfNotNull(currentFeature)))
}

private const val LOCAL_STYLE =
    """{"version":8,"sources":{},"layers":[{"id":"background","type":"background","paint":{"background-color":"#E8EEE9"}}]}"""
