package com.manuelcoso.potenciaantenas.export

import com.manuelcoso.potenciaantenas.data.analytics.RouteSegments
import com.manuelcoso.potenciaantenas.data.analytics.SessionStats
import com.manuelcoso.potenciaantenas.data.local.SampleEntity
import com.manuelcoso.potenciaantenas.data.local.SessionEntity
import com.manuelcoso.potenciaantenas.domain.SignalPalette
import com.manuelcoso.potenciaantenas.domain.SignalThresholds
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Informe HTML autocontenido: el mapa vectorial (MapLibre GL JS + OpenFreeMap
 * Liberty) y los datos van dentro del archivo. Solo las teselas y el estilo se
 * descargan al abrirlo. La capa de satélite es opcional.
 */
object InteractiveHtmlFormatter {

    private const val VECTOR_STYLE = "https://tiles.openfreemap.org/styles/liberty"
    private const val SATELLITE_TILES =
        "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}"

    fun build(
        session: SessionEntity,
        stats: SessionStats,
        samples: List<SampleEntity>,
        maplibreJs: String,
        maplibreCss: String,
    ): String {
        val bounds = MapBounds.of(samples)
        val boundsLiteral = bounds?.let {
            "[" + num(it.west) + "," + num(it.south) + "," + num(it.east) + "," + num(it.north) + "]"
        } ?: "null"

        val date = DateTimeFormatter
            .ofPattern("dd MMM yyyy · HH:mm", Locale.forLanguageTag("es-ES"))
            .withZone(ZoneId.systemDefault())
            .format(Instant.ofEpochMilli(session.startedAt))

        val operator = session.operatorName
            ?: stats.operators.firstOrNull()
            ?: "—"
        val safeName = escape(session.name)
        val avg = stats.avgRsrp?.let { fmt(it, 0) + " dBm" } ?: "—"
        val min = stats.minRsrp?.let { "$it dBm" } ?: "—"
        val weak = fmt(stats.weakPercent, 0) + "%"
        val distance = fmt(stats.distanceMeters / 1000.0, 1) + " km"
        val duration = formatDuration(stats.durationMs)
        val data = dataJson(samples)
        val segmentsLiteral = segmentsJson(samples)
        val jsSafe = maplibreJs.replace("</script", "<\\/script")

        return """
<!doctype html>
<html lang="es">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>Cobertura · $safeName</title>
<style>
$maplibreCss
html, body { margin: 0; height: 100%; background: #eef2ee; }
body { font-family: system-ui, -apple-system, "Segoe UI", Roboto, sans-serif; color: #14211a; }
#map { position: absolute; inset: 0; }
.panel {
  position: absolute; z-index: 20; top: 12px; left: 12px; width: 330px;
  max-height: calc(100vh - 24px); overflow: auto;
  background: rgba(255,255,255,.96); border-radius: 14px;
  box-shadow: 0 6px 24px rgba(0,0,0,.18); padding: 14px 16px;
}
.kicker { font-size: 10px; letter-spacing: .08em; text-transform: uppercase; color: #0B6B4F; font-weight: 700; }
h1 { font-size: 18px; line-height: 1.2; margin: 4px 0 2px; word-break: break-word; }
.meta { font-size: 12px; color: #5b6b61; margin-bottom: 10px; }
.stats { display: grid; grid-template-columns: repeat(3, 1fr); gap: 8px; margin-bottom: 12px; }
.stat { background: #f3f7f4; border-radius: 9px; padding: 7px 8px; }
.stat .k { font-size: 9px; text-transform: uppercase; letter-spacing: .04em; color: #5b6b61; }
.stat .v { font-size: 13px; font-weight: 700; margin-top: 1px; }
.filters { border-top: 1px solid #e3ebe5; padding-top: 10px; }
.flabel { font-size: 10px; text-transform: uppercase; letter-spacing: .05em; color: #5b6b61; margin: 6px 0 4px; }
label.chk { display: flex; align-items: center; gap: 7px; font-size: 12px; padding: 2px 0; cursor: pointer; }
.legend-row { display: flex; align-items: center; gap: 7px; font-size: 12px; padding: 1px 0; }
.dot { width: 9px; height: 9px; border-radius: 50%; display: inline-block; }
.actions { display: flex; gap: 8px; margin-top: 10px; }
button {
  flex: 1; border: 1px solid #c9d6cd; background: #fff; color: #14211a;
  border-radius: 999px; padding: 7px 10px; font-size: 12px; font-weight: 600; cursor: pointer;
}
button:hover { background: #eef4ef; }
details { margin-top: 10px; border-top: 1px solid #e3ebe5; padding-top: 8px; }
summary { font-size: 12px; font-weight: 700; cursor: pointer; color: #0B6B4F; }
.tablewrap { max-height: 190px; overflow: auto; margin-top: 6px; }
table { width: 100%; border-collapse: collapse; font-size: 11px; }
th, td { text-align: left; padding: 3px 4px; border-bottom: 1px solid #eef2ee; white-space: nowrap; }
th { color: #5b6b61; font-weight: 600; }
.pill { color: #fff; border-radius: 999px; padding: 1px 6px; font-size: 10px; font-weight: 700; }
#attr {
  position: absolute; z-index: 20; right: 10px; bottom: 10px;
  background: rgba(255,255,255,.9); border-radius: 6px; padding: 4px 7px;
  font-size: 10px; color: #405046;
}
#err {
  display: none; position: absolute; z-index: 30; left: 50%; top: 14px; transform: translateX(-50%);
  background: #B3261E; color: #fff; border-radius: 999px; padding: 7px 14px; font-size: 12px;
}
.note { font-size: 10px; color: #5b6b61; margin-top: 8px; line-height: 1.4; }
@media (max-width: 720px) {
  .panel { width: calc(100vw - 24px); max-height: 44vh; }
  .stats { grid-template-columns: repeat(3, 1fr); }
}
</style>
</head>
<body>
<div id="map"></div>

<div class="panel">
  <div class="kicker">Potencia Antenas · cobertura móvil</div>
  <h1>$safeName</h1>
  <div class="meta">$date · ${escape(operator)}</div>

  <div class="stats">
    <div class="stat"><div class="k">Muestras</div><div class="v">${stats.sampleCount}</div></div>
    <div class="stat"><div class="k">Distancia</div><div class="v">$distance</div></div>
    <div class="stat"><div class="k">Duración</div><div class="v">$duration</div></div>
    <div class="stat"><div class="k">RSRP medio</div><div class="v">$avg</div></div>
    <div class="stat"><div class="k">RSRP mínimo</div><div class="v">$min</div></div>
    <div class="stat"><div class="k">Zonas débiles</div><div class="v">$weak</div></div>
  </div>

  <div class="filters">
    <div class="flabel">Calidad de la ruta</div>
    <div class="legend-row"><span class="dot" style="background:${SignalPalette.EXCELLENT}"></span>Excelente (≥ −80)</div>
    <div class="legend-row"><span class="dot" style="background:${SignalPalette.GOOD}"></span>Buena (−81 a −95)</div>
    <div class="legend-row"><span class="dot" style="background:${SignalPalette.FAIR}"></span>Regular (−96 a −110)</div>
    <div class="legend-row"><span class="dot" style="background:${SignalPalette.CRITICAL}"></span>Crítica (&lt; −110)</div>
    <div class="legend-row"><span class="dot" style="background:${SignalPalette.UNKNOWN}"></span>Sin datos</div>

    <div class="flabel">Capas</div>
    <label class="chk"><input type="checkbox" id="points">Mostrar puntos</label>
    <label class="chk"><input type="checkbox" id="weak">Solo zonas débiles</label>
  </div>

  <div class="actions">
    <button type="button" id="satBtn">Satélite</button>
    <button type="button" id="fitBtn">Centrar ruta</button>
  </div>

  <details>
    <summary>Peores puntos</summary>
    <div class="tablewrap">
      <table>
        <thead><tr><th>Hora</th><th>RSRP</th><th>Banda</th><th>Red</th><th>Calidad</th></tr></thead>
        <tbody id="worst"></tbody>
      </table>
    </div>
  </details>

  <div class="note">El mapa necesita internet para las teselas; las muestras y el informe van dentro de este archivo. Datos: © OpenStreetMap contributors · estilo OpenFreeMap Liberty (OpenMapTiles) · satélite © Esri, Maxar.</div>
</div>

<div id="attr">© OpenStreetMap · OpenFreeMap · OpenMapTiles</div>

<script>
$jsSafe
</script>
<script>
var DATA = $data;
var SEGMENTS = $segmentsLiteral;
var BOUNDS = $boundsLiteral;
var STYLE_URL = '$VECTOR_STYLE';
var SAT_TILES = '$SATELLITE_TILES';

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

var weakOnly = false, satOn = false;
var map = null, samplesSource = null, routeSource = null;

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
  if (!BOUNDS) return;
  if (DATA.length < 2) {
    map.jumpTo({ center: [DATA[0].lon, DATA[0].lat], zoom: 15 });
    return;
  }
  map.fitBounds([[BOUNDS[0], BOUNDS[1]], [BOUNDS[2], BOUNDS[3]]], {
    padding: 40,
    animate: false
  });
}
function fillWorst() {
  var rows = DATA.filter(function (d) { return d.rsrp !== null; })
    .sort(function (a, b) { return a.rsrp - b.rsrp; })
    .slice(0, 30);
  var body = document.getElementById('worst');
  if (!rows.length) {
    body.innerHTML = '<tr><td colspan="5">Sin datos de radio.</td></tr>';
    return;
  }
  body.innerHTML = rows.map(function (d) {
    return '<tr><td>' + esc(d.time) + '</td><td>' + esc(d.rsrp) + ' dBm</td><td>' +
      esc(d.band || '—') + '</td><td>' + esc(d.net) + '</td><td>' +
      '<span class="pill" style="background:' + QCOLOR[d.q] + '">' + QLABEL[d.q] + '</span></td></tr>';
  }).join('');
}

map = new maplibregl.Map({
  container: 'map',
  style: STYLE_URL,
  center: BOUNDS ? [(BOUNDS[0] + BOUNDS[2]) / 2, (BOUNDS[1] + BOUNDS[3]) / 2] : [1.42, 38.95],
  zoom: 11,
  attributionControl: false
});
map.addControl(new maplibregl.NavigationControl({ showCompass: false }), 'top-right');

map.on('load', function () {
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
    id: 'route-line', type: 'line', source: 'route',
    layout: { 'line-cap': 'round', 'line-join': 'round' },
    paint: {
      'line-color': ['get', 'color'],
      'line-width': 5,
      'line-opacity': 0.92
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
  if (document.getElementById('points').checked) {
    map.setLayoutProperty('samples-circles', 'visibility', 'visible');
  }
  map.on('click', 'samples-circles', function (e) {
    var p = e.features[0].properties;
    var html = '<b>' + (p.rsrp == null ? '—' : esc(p.rsrp) + ' dBm') + '</b><br>' +
      esc(QLABEL[p.q] || p.q) + ' · ' + esc(p.band || '—') + '<br>' +
      'Red: ' + esc(p.net) + '<br>PCI: ' + esc(p.pci || '—') + '<br>' +
      esc(p.op || '—') + '<br>' + esc(p.time);
    new maplibregl.Popup().setLngLat(e.lngLat).setHTML(html).addTo(map);
  });
  map.on('mouseenter', 'samples-circles', function () { map.getCanvas().style.cursor = 'pointer'; });
  map.on('mouseleave', 'samples-circles', function () { map.getCanvas().style.cursor = ''; });

  fitRoute();
  fillWorst();
});

document.getElementById('weak').addEventListener('change', function () { weakOnly = this.checked; render(); });
document.getElementById('points').addEventListener('change', function () {
  if (map.getLayer('samples-circles')) {
    map.setLayoutProperty('samples-circles', 'visibility', this.checked ? 'visible' : 'none');
  }
});
document.getElementById('fitBtn').addEventListener('click', fitRoute);
document.getElementById('satBtn').addEventListener('click', function () {
  if (!map.getLayer('sat')) return;
  satOn = !satOn;
  map.setLayoutProperty('sat', 'visibility', satOn ? 'visible' : 'none');
  this.textContent = satOn ? 'Mapa' : 'Satélite';
  document.getElementById('attr').textContent = satOn
    ? '© Esri, Maxar · © OpenStreetMap · OpenFreeMap · OpenMapTiles'
    : '© OpenStreetMap · OpenFreeMap · OpenMapTiles';
});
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

    private fun timeOf(epochMs: Long): String = DateTimeFormatter
        .ofPattern("HH:mm:ss")
        .withZone(ZoneId.systemDefault())
        .format(Instant.ofEpochMilli(epochMs))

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

    private fun formatDuration(durationMs: Long): String {
        val totalSeconds = (durationMs / 1000).coerceAtLeast(0)
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    private fun num(value: Double, decimals: Int = 6): String =
        String.format(Locale.US, "%.${decimals}f", value)

    private fun fmt(value: Double, decimals: Int = 1): String =
        String.format(Locale.US, "%.${decimals}f", value)

    private fun escape(value: String): String = value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;")
}
