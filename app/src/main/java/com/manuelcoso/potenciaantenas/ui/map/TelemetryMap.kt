package com.manuelcoso.potenciaantenas.ui.map

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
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
import com.manuelcoso.potenciaantenas.domain.SignalPalette
import com.manuelcoso.potenciaantenas.domain.SignalThresholds
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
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

/**
 * Mapa vectorial de OpenFreeMap (estilo Liberty). Es gratuito y no necesita
 * API key. La capa de satélite (Esri World Imagery) es opcional y se inserta
 * por debajo de las etiquetas del estilo para que los nombres sigan visibles.
 */
private const val VECTOR_STYLE_URL = "https://tiles.openfreemap.org/styles/liberty"
private const val SATELLITE_TILES =
    "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}"

private const val EMPTY_COLLECTION = """{"type":"FeatureCollection","features":[]}"""

@Composable
fun TelemetryMap(
    points: List<SampleEntity>,
    current: SampleEntity?,
    follow: Boolean,
    weakOnly: Boolean,
    modifier: Modifier = Modifier,
    showPoints: Boolean = false,
) {
    val context = LocalContext.current
    val mapView = remember {
        MapView(context).apply { onCreate(null) }
    }
    var style by remember { mutableStateOf<Style?>(null) }
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var ready by remember { mutableStateOf(false) }
    var lastCameraAt by remember { mutableLongStateOf(0L) }
    var satellite by rememberSaveable { mutableStateOf(false) }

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
                        mapLibreMap.setStyle(Style.Builder().fromUri(VECTOR_STYLE_URL)) { loadedStyle ->
                            addLayers(loadedStyle)
                            style = loadedStyle
                            ready = true
                        }
                    }
                }
            },
        )

        Surface(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(8.dp),
            color = Color.Black.copy(alpha = 0.45f),
            shape = RoundedCornerShape(6.dp),
        ) {
            Text(
                text = if (satellite) {
                    stringResource(R.string.map_attribution_satellite)
                } else {
                    stringResource(R.string.map_attribution_vector)
                },
                color = Color.White,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
            )
        }

        Surface(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(8.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
            shape = RoundedCornerShape(999.dp),
            shadowElevation = 2.dp,
        ) {
            TextButton(onClick = { satellite = !satellite }) {
                Text(
                    text = stringResource(
                        if (satellite) R.string.map_basemap_street else R.string.map_basemap_satellite,
                    ),
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
    }

    LaunchedEffect(points, current, weakOnly, ready, follow) {
        if (!ready) return@LaunchedEffect
        val loadedStyle = style ?: return@LaunchedEffect
        updateSources(loadedStyle, points, current, weakOnly)

        if (follow && current != null) {
            val now = System.currentTimeMillis()
            if (now - lastCameraAt > 1500) {
                lastCameraAt = now
                map?.animateCamera(
                    CameraUpdateFactory.newLatLngZoom(LatLng(current.lat, current.lon), 15.5),
                )
            }
        }
    }

    LaunchedEffect(ready, satellite) {
        if (!ready) return@LaunchedEffect
        style?.getLayer("satellite-layer")?.setProperties(
            PropertyFactory.visibility(if (satellite) Property.VISIBLE else Property.NONE),
        )
    }

    LaunchedEffect(ready, showPoints) {
        if (!ready) return@LaunchedEffect
        style?.getLayer("samples-layer")?.setProperties(
            PropertyFactory.visibility(if (showPoints) Property.VISIBLE else Property.NONE),
        )
    }

    // Vista inicial: Ibiza si no hay puntos; en detalle, el primer punto de la ruta.
    LaunchedEffect(ready, follow, points.firstOrNull()?.id) {
        if (!ready) return@LaunchedEffect
        val target = if (!follow) current ?: points.firstOrNull() else null
        when {
            target != null -> map?.moveCamera(
                CameraUpdateFactory.newLatLngZoom(LatLng(target.lat, target.lon), 13.5),
            )

            points.isEmpty() -> map?.moveCamera(
                CameraUpdateFactory.newLatLngZoom(LatLng(38.95, 1.43), 10.0),
            )
        }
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

private fun addLayers(style: Style) {
    style.addSource(GeoJsonSource("samples", FeatureCollection.fromJson(EMPTY_COLLECTION)))
    style.addSource(GeoJsonSource("route-segments", FeatureCollection.fromJson(EMPTY_COLLECTION)))
    style.addSource(GeoJsonSource("current", FeatureCollection.fromJson(EMPTY_COLLECTION)))

    addSatelliteLayer(style)

    style.addLayer(
        LineLayer("route-segments-layer", "route-segments").withProperties(
            PropertyFactory.lineColor(Expression.get("color")),
            PropertyFactory.lineWidth(5f),
            PropertyFactory.lineOpacity(0.92f),
            PropertyFactory.lineCap("round"),
            PropertyFactory.lineJoin("round"),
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
            PropertyFactory.circleRadius(7f),
            PropertyFactory.circleStrokeWidth(2.5f),
            PropertyFactory.circleStrokeColor("#FFFFFF"),
        ),
    )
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

private fun updateSources(
    style: Style,
    points: List<SampleEntity>,
    current: SampleEntity?,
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

    val segmentFeatures = RouteSegments.build(points, weakOnly).map { segment ->
        Feature.fromGeometry(
            LineString.fromLngLats(
                listOf(
                    Point.fromLngLat(segment.fromLon, segment.fromLat),
                    Point.fromLngLat(segment.toLon, segment.toLat),
                ),
            ),
        ).apply {
            addStringProperty("color", segment.color)
            addBooleanProperty("weak", segment.weak)
        }
    }
    style.getSourceAs<GeoJsonSource>("route-segments")
        ?.setGeoJson(FeatureCollection.fromFeatures(segmentFeatures))

    val currentFeature = current?.let { Feature.fromGeometry(Point.fromLngLat(it.lon, it.lat)) }
    style.getSourceAs<GeoJsonSource>("current")
        ?.setGeoJson(FeatureCollection.fromFeatures(listOfNotNull(currentFeature)))
}
