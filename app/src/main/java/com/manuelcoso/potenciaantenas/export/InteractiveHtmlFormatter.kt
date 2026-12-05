package com.manuelcoso.potenciaantenas.export

import com.manuelcoso.potenciaantenas.data.analytics.RouteSegments
import com.manuelcoso.potenciaantenas.data.analytics.SessionStats
import com.manuelcoso.potenciaantenas.data.local.SampleEntity
import com.manuelcoso.potenciaantenas.data.local.SessionEntity
import com.manuelcoso.potenciaantenas.domain.SignalPalette
import com.manuelcoso.potenciaantenas.design.BrandPalette
import com.manuelcoso.potenciaantenas.domain.SignalThresholds
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Informe HTML: mapa estático embebido (visible siempre) y mapa interactivo
 * opcional con MapLibre GL JS. Pensado para que WhatsApp muestre el mapa aunque
 * su visor no soporte WebGL, y para abrirse en Chrome/PC cuando se quiera
 * explorar.
 */
object InteractiveHtmlFormatter {

    private const val VECTOR_STYLE = "https://tiles.openfreemap.org/styles/liberty"
    private const val SATELLITE_TILES =
        "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}"
    private const val STREET_TILES =
        "https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/{z}/{y}/{x}"

    fun build(
        session: SessionEntity,
        stats: SessionStats,
        samples: List<SampleEntity>,
        maplibreJs: String,
        maplibreCss: String,
        staticMapPngBase64: String? = null,
        staticMapCredit: String? = null,
        appVersion: String? = null,
    ): String {
        val bounds = MapBounds.of(samples)
        val boundsLiteral = bounds?.let {
            "[" + num(it.west) + "," + num(it.south) + "," + num(it.east) + "," + num(it.north) + "]"
        } ?: "null"

        val date = DateTimeFormatter
            .ofPattern("dd MMM yyyy · HH:mm", Locale.forLanguageTag("es-ES"))
            .withZone(ZoneId.systemDefault())
            .format(Instant.ofEpochMilli(session.startedAt))

        val operator = stats.operatorLabel(session.operatorName)
        val reportOperator = if (samples.any { it.simulated }) "$operator · Simulación" else operator
        val safeName = escape(session.name)
        val distance = ReportStyle.distance(stats.distanceMeters)
        val duration = ReportStyle.duration(stats.durationMs)
        val legend = ReportStyle.legend.joinToString("\n") { (label, color) ->
            """<div class="legend-row"><span class="dot" style="background:$color"></span>${escape(label)}</div>"""
        }
        val data = dataJson(samples)
        val segmentsLiteral = segmentsJson(samples)
        val jsSafe = maplibreJs.replace("</script", "<\\/script")
        val hasStatic = staticMapPngBase64 != null
        val staticImageTag = if (staticMapPngBase64 != null) {
            """<img id="static-map" alt="Mapa de la ruta" src="data:image/png;base64,$staticMapPngBase64">"""
        } else {
            ""
        }

        return """
<!doctype html>
<html lang="es">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>Cobertura · $safeName</title>
<style>
$maplibreCss
:root {
  --paper: ${BrandPalette.PAPER}; --surface: ${BrandPalette.SURFACE}; --ink: ${BrandPalette.INK};
  --muted: ${BrandPalette.MUTED}; --accent: ${BrandPalette.ACCENT}; --tint: ${BrandPalette.TINT};
  --border: ${BrandPalette.BORDER};
}
html, body { margin: 0; height: 100%; background: var(--paper); }
body { font-family: system-ui, -apple-system, "Segoe UI", Roboto, sans-serif; color: var(--ink); }
#map { position: absolute; inset: 0; z-index: 1; }
#static-map {
  position: absolute; inset: 0; z-index: 5;
  width: 100%; height: 100%; object-fit: contain;
  background: var(--paper);
}
.panel {
  position: absolute; z-index: 20; top: 12px; left: 12px; width: 330px;
  max-height: calc(100vh - 24px); overflow: auto;
  background: var(--surface); border-radius: 20px; border: 1px solid var(--border);
  box-shadow: 0 6px 24px rgba(0,0,0,.12); padding: 16px;
}
.panel-head { display: flex; align-items: center; justify-content: space-between; gap: 8px; }
.kicker { font-size: 12px; color: var(--accent); font-weight: 700; }
#panelToggle {
  border: 1px solid var(--border); background: var(--surface); border-radius: 999px;
  min-height: 36px; padding: 3px 10px; font-size: 12px; font-weight: 600; cursor: pointer; color: var(--ink);
}
.panel.collapsed #panel-body { display: none; }
h1 { font-size: 22px; line-height: 1.2; margin: 8px 0 2px; overflow-wrap: anywhere; }
.meta { font-size: 13px; color: var(--muted); margin-bottom: 12px; }
.stats { display: grid; grid-template-columns: repeat(3, 1fr); gap: 8px; margin-bottom: 12px; }
.stat { background: var(--tint); border-radius: 12px; padding: 9px; }
.stat .k { font-size: 11px; color: var(--muted); }
.stat .v { font-size: 17px; font-weight: 700; font-variant-numeric: tabular-nums; margin-top: 2px; }
.filters { border-top: 1px solid var(--border); padding-top: 8px; }
.flabel { font-size: 13px; font-weight: 650; color: var(--accent); margin: 6px 0 4px; }
label.chk { display: flex; align-items: center; gap: 7px; font-size: 13px; min-height: 40px; cursor: pointer; }
.legend-row { display: flex; align-items: center; gap: 7px; font-size: 13px; padding: 2px 0; }
.dot { width: 9px; height: 9px; border-radius: 50%; display: inline-block; }
.actions { display: flex; flex-wrap: wrap; gap: 8px; margin-top: 10px; }
button {
  flex: 1 1 90px; min-height: 44px; border: 1px solid var(--border); background: var(--surface); color: var(--ink);
  border-radius: 999px; padding: 7px 10px; font-size: 12px; font-weight: 600; cursor: pointer;
}
select {
  flex: 1 1 90px; min-height: 44px; border: 1px solid var(--border); background: var(--surface); color: var(--ink);
  border-radius: 999px; padding: 7px 10px; font-size: 12px; font-weight: 600; cursor: pointer;
}
button:hover { background: var(--tint); }
.note { font-size: 11px; color: var(--muted); margin-top: 8px; line-height: 1.4; }
#attr {
  position: absolute; z-index: 20; right: 10px; bottom: 10px;
  background: rgba(255,255,255,.92); border-radius: 6px; padding: 4px 7px;
  font-size: 10px; color: #405046;
}
@media (max-width: 720px) {
  .panel {
    top: auto; left: 12px; right: 12px; bottom: 40px;
    width: auto; max-height: 38vh;
  }
  .panel.collapsed { max-height: none; }
  .stats { grid-template-columns: repeat(3, 1fr); }
}
</style>
</head>
<body>
<div id="map"></div>
$staticImageTag

<div class="panel">
  <div class="panel-head">
    <span class="kicker">Potencia Antenas · cobertura móvil</span>
    <button id="panelToggle" type="button">Resumen</button>
  </div>
  <div id="panel-body">
    <h1>$safeName</h1>
    <div class="meta">$date · ${escape(reportOperator)}</div>

    <div class="actions">
      <button type="button" id="modeBtn">Mapa interactivo</button>
      <select id="baseSelect" aria-label="Mapa base">
        <option value="street">Calles</option>
        <option value="vector">Mapa</option>
        <option value="satellite">Satélite</option>
      </select>
      <button type="button" id="fitBtn">Centrar ruta</button>
    </div>

    <div class="filters">
      <div class="flabel">${ReportStyle.LEGEND_HEADING}</div>
      $legend
      <div id="layer-controls">
        <div class="flabel">Capas</div>
        <label class="chk"><input type="checkbox" id="points">Mostrar puntos</label>
        <label class="chk"><input type="checkbox" id="weak">Solo zonas débiles</label>
      </div>
    </div>

    <div class="flabel">Resumen</div>
    <div class="stats">
      <div class="stat"><div class="k">Muestras</div><div class="v">${stats.sampleCount}</div></div>
      <div class="stat"><div class="k">Distancia</div><div class="v">$distance</div></div>
      <div class="stat"><div class="k">Duración</div><div class="v">$duration</div></div>
    </div>

    <div id="map-status" role="status" hidden>Mapa interactivo no disponible.</div>
    <div class="note">${if (hasStatic) "La imagen del mapa va incluida en el archivo. " else ""}El mapa interactivo necesita internet para las teselas.${appVersion?.let { " Potencia Antenas ${escape(it)}." }.orEmpty()}</div>
  </div>
</div>

<div id="attr" data-static-credit="${escape(staticMapCredit.orEmpty())}">${escape(staticMapCredit.orEmpty())}</div>

<script>
$jsSafe
</script>
<script>
var DATA = $data;
var SEGMENTS = $segmentsLiteral;
var BOUNDS = $boundsLiteral;
var STYLE_URL = '$VECTOR_STYLE';
var SAT_TILES = '$SATELLITE_TILES';
var STREET_TILES = '$STREET_TILES';
var HAS_STATIC = $hasStatic;

var QCOLOR = {
  EXCELLENT: '${SignalPalette.EXCELLENT}',
  GOOD: '${SignalPalette.GOOD}',
  FAIR: '${SignalPalette.FAIR}',
  CRITICAL: '${SignalPalette.CRITICAL}',
  UNKNOWN: '${SignalPalette.UNKNOWN}'
};
var QLABEL = {
  EXCELLENT: 'Excelente',
  GOOD: 'Buena',
  FAIR: 'Regular',
  CRITICAL: 'Crítica',
  UNKNOWN: 'Sin datos'
};

var weakOnly = false;
var map = null, samplesSource = null, routeSource = null;
var staticMap = document.getElementById('static-map');
var interactive = !HAS_STATIC;

function esc(value) {
  return String(value == null ? '' : value).replace(/[&<>"']/g, function (c) {
    return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c];
  });
}
function passes(d) {
  if (weakOnly && d.q !== 'FAIR' && d.q !== 'CRITICAL') return false;
  return true;
}
function collection() {
  var features = [];
  for (var i = 0; i < DATA.length; i++) {
    var d = DATA[i];
    if (passes(d)) {
      features.push({
        type: 'Feature',
        geometry: { type: 'Point', coordinates: [d.lon, d.lat] },
        properties: d
      });
    }
  }
  return { type: 'FeatureCollection', features: features };
}
function routeCollection() {
  var features = [];
  for (var i = 0; i < SEGMENTS.length; i++) {
    var s = SEGMENTS[i];
    if (weakOnly && !s.w) continue;
    features.push({
      type: 'Feature',
      geometry: { type: 'LineString', coordinates: [[s.a[0], s.a[1]], [s.b[0], s.b[1]]] },
      properties: { color: s.c, weak: s.w }
    });
  }
  return { type: 'FeatureCollection', features: features };
}
function render() {
  if (routeSource) routeSource.setData(routeCollection());
  if (samplesSource) samplesSource.setData(collection());
}
function fitRoute() {
  if (!map || !BOUNDS) return;
  if (DATA.length < 2) {
    map.jumpTo({ center: [DATA[0].lon, DATA[0].lat], zoom: 15 });
    return;
  }
  map.fitBounds([[BOUNDS[0], BOUNDS[1]], [BOUNDS[2], BOUNDS[3]]], {
    padding: 40,
    animate: false
  });
}
function updateModeUi() {
  if (staticMap) {
    var ready = map && map.isStyleLoaded();
    staticMap.style.display = (interactive && ready) ? 'none' : 'block';
  }
  var modeBtn = document.getElementById('modeBtn');
  modeBtn.style.display = HAS_STATIC ? '' : 'none';
  modeBtn.textContent = interactive ? 'Mapa estático' : 'Mapa interactivo';
  document.getElementById('fitBtn').style.display = interactive ? '' : 'none';
  document.getElementById('baseSelect').style.display = interactive ? '' : 'none';
  document.getElementById('layer-controls').style.display = interactive ? '' : 'none';
  updateBase();
  if (interactive) {
    if (!map) {
      try { initMap(); } catch (_) { fallbackToStatic(); }
    }
    else if (map.isStyleLoaded()) {
      map.resize();
      fitRoute();
    }
  }
}

function fallbackToStatic() {
  if (map) map.remove();
  map = null;
  samplesSource = null;
  routeSource = null;
  interactive = false;
  document.getElementById('map-status').hidden = false;
  updateModeUi();
}

function initMap() {
  if (map) return;
  document.getElementById('map-status').hidden = true;
  map = new maplibregl.Map({
    container: 'map',
    style: STYLE_URL,
    center: BOUNDS ? [(BOUNDS[0] + BOUNDS[2]) / 2, (BOUNDS[1] + BOUNDS[3]) / 2] : [1.42, 38.95],
    zoom: 11,
    attributionControl: false
  });
  map.addControl(new maplibregl.NavigationControl({ showCompass: false }), 'top-right');
  map.on('error', function () {
    if (!routeSource) fallbackToStatic();
  });

  map.on('load', function () {
  map.addSource('calles', { type: 'raster', tiles: [STREET_TILES], tileSize: 256 });
  map.addLayer({
    id: 'calles', type: 'raster', source: 'calles',
    paint: { 'raster-opacity': 1 }
  });

  map.addSource('sat', { type: 'raster', tiles: [SAT_TILES], tileSize: 256 });
  var layers = map.getStyle().layers || [];
  var firstSymbol = null;
  for (var i = 0; i < layers.length; i++) {
    if (layers[i].type === 'symbol') { firstSymbol = layers[i]; break; }
  }
  var satLayer = {
    id: 'sat', type: 'raster', source: 'sat',
    paint: { 'raster-opacity': 0.95 },
    layout: { visibility: 'none' }
  };
  if (firstSymbol) map.addLayer(satLayer, firstSymbol.id); else map.addLayer(satLayer);

  map.addSource('route', { type: 'geojson', data: routeCollection() });
  routeSource = map.getSource('route');
  map.addLayer({
    id: 'route-casing', type: 'line', source: 'route',
    layout: { 'line-cap': 'round', 'line-join': 'round' },
    paint: {
      'line-color': '#ffffff',
      'line-width': 9,
      'line-opacity': 0.88
    }
  });
  map.addLayer({
    id: 'route-line', type: 'line', source: 'route',
    layout: { 'line-cap': 'round', 'line-join': 'round' },
    paint: {
      'line-color': ['get', 'color'],
      'line-width': 5,
      'line-opacity': 0.95
    }
  });

  map.addSource('samples', { type: 'geojson', data: collection() });
  samplesSource = map.getSource('samples');
  map.addLayer({
    id: 'samples-circles', type: 'circle', source: 'samples',
    layout: { visibility: 'none' },
    paint: {
      'circle-color': ['get', 'color'],
      'circle-radius': 4,
      'circle-opacity': 0.8,
      'circle-stroke-width': 0
    }
  });
  map.on('click', 'samples-circles', function (e) {
    var p = e.features[0].properties;
    var html = '<b>' + (p.rsrp == null ? '—' : esc(p.rsrp) + ' dBm') + '</b><br>' +
      esc(QLABEL[p.q] || p.q) + ' · ' + esc(p.band || '—') + '<br>' +
      'Red: ' + esc(p.net) + '<br>PCI: ' + esc(p.pci == null ? '—' : p.pci) + '<br>' +
      esc(p.op || '—') + '<br>' + esc(p.time);
    new maplibregl.Popup().setLngLat(e.lngLat).setHTML(html).addTo(map);
  });
  map.on('mouseenter', 'samples-circles', function () { map.getCanvas().style.cursor = 'pointer'; });
  map.on('mouseleave', 'samples-circles', function () { map.getCanvas().style.cursor = ''; });

  if (interactive) {
    if (staticMap) staticMap.style.display = 'none';
    map.resize();
    fitRoute();
  }
  updateBase();
  });
}

document.getElementById('weak').addEventListener('change', function () {
  weakOnly = this.checked;
  render();
});
document.getElementById('points').addEventListener('change', function () {
  if (map && map.getLayer('samples-circles')) {
    map.setLayoutProperty('samples-circles', 'visibility', this.checked ? 'visible' : 'none');
  }
});
document.getElementById('fitBtn').addEventListener('click', fitRoute);
function updateBase() {
  var value = document.getElementById('baseSelect').value;
  if (map) {
    if (map.getLayer('calles')) {
      map.setLayoutProperty('calles', 'visibility', value === 'street' ? 'visible' : 'none');
    }
    if (map.getLayer('sat')) {
      map.setLayoutProperty('sat', 'visibility', value === 'satellite' ? 'visible' : 'none');
    }
  }
  var attr = document.getElementById('attr');
  if (!interactive || !routeSource) {
    attr.textContent = attr.dataset.staticCredit;
  } else {
    attr.textContent = value === 'street'
      ? '© Esri, HERE, Garmin'
      : value === 'satellite'
        ? '© Esri, Maxar · © OpenStreetMap · OpenFreeMap · OpenMapTiles'
        : '© OpenStreetMap · OpenFreeMap · OpenMapTiles';
  }
  attr.hidden = !attr.textContent;
}
document.getElementById('baseSelect').addEventListener('change', updateBase);
document.getElementById('modeBtn').addEventListener('click', function () {
  interactive = !interactive;
  updateModeUi();
});

var panel = document.querySelector('.panel');
var panelToggle = document.getElementById('panelToggle');
if (window.matchMedia('(max-width: 720px)').matches) {
  panel.classList.add('collapsed');
}
function updatePanelToggle() {
  panelToggle.textContent = panel.classList.contains('collapsed') ? 'Resumen' : 'Ocultar';
}
panelToggle.addEventListener('click', function () {
  panel.classList.toggle('collapsed');
  updatePanelToggle();
});
updatePanelToggle();
updateModeUi();
</script>
</body>
</html>
        """.trimIndent()
    }

    private fun dataJson(samples: List<SampleEntity>): String = buildString {
        append('[')
        samples.forEachIndexed { index, sample ->
            if (index > 0) append(',')
            append('{')
            append("\"t\":").append(sample.timestampMs)
            append(",\"time\":\"").append(timeOf(sample.timestampMs)).append('"')
            append(",\"lat\":").append(num(sample.lat, 6))
            append(",\"lon\":").append(num(sample.lon, 6))
            append(",\"rsrp\":").append(sample.rsrpDbm ?: "null")
            append(",\"rsrq\":").append(sample.rsrqDb ?: "null")
            append(",\"sinr\":").append((sample.sinrDb ?: sample.rssnrDb) ?: "null")
            append(",\"band\":").append(Json.stringOrNull(sample.band))
            append(",\"net\":").append(Json.stringOrNull(sample.networkType))
            append(",\"pci\":").append(sample.pci ?: "null")
            append(",\"op\":").append(Json.stringOrNull(sample.operator))
            append(",\"q\":\"").append(SignalThresholds.qualityOf(sample.rsrpDbm).name).append('"')
            append(",\"color\":\"").append(SignalPalette.hexForRsrp(sample.rsrpDbm)).append('"')
            append('}')
        }
        append(']')
    }

    private fun segmentsJson(samples: List<SampleEntity>): String = buildString {
        append('[')
        RouteSegments.build(samples).forEachIndexed { index, segment ->
            if (index > 0) append(',')
            append("{\"a\":[")
            append(num(segment.fromLon)).append(',').append(num(segment.fromLat))
            append("],\"b\":[")
            append(num(segment.toLon)).append(',').append(num(segment.toLat))
            append("],\"c\":\"").append(segment.color).append("\",\"w\":").append(segment.weak)
            append('}')
        }
        append(']')
    }

    private fun timeOf(epochMs: Long): String = DateTimeFormatter
        .ofPattern("HH:mm:ss")
        .withZone(ZoneId.systemDefault())
        .format(Instant.ofEpochMilli(epochMs))

    private fun num(value: Double, decimals: Int = 6): String =
        String.format(Locale.US, "%.${decimals}f", value)

    private fun escape(value: String): String = value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;")
}
