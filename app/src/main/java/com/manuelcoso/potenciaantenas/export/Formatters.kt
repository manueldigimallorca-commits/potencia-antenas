package com.manuelcoso.potenciaantenas.export

import com.manuelcoso.potenciaantenas.data.analytics.SessionStats
import com.manuelcoso.potenciaantenas.data.local.SampleEntity
import com.manuelcoso.potenciaantenas.data.local.SessionEntity
import com.manuelcoso.potenciaantenas.domain.SignalThresholds
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object Json {
    fun escape(value: String): String {
        val sb = StringBuilder(value.length + 8)
        value.forEach { c ->
            when (c) {
                '\\' -> sb.append("\\\\")
                '"' -> sb.append("\\\"")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> if (c < ' ') sb.append(String.format("\\u%04x", c.code)) else sb.append(c)
            }
        }
        return sb.toString()
    }

    fun stringOrNull(value: String?): String = if (value == null) "null" else "\"${escape(value)}\""

    fun numberOrNull(value: Number?): String = value?.toString() ?: "null"
}

object CsvFormatter {
    const val HEADER =
        "timestamp_iso,epoch_ms,lat,lon,accuracy_m,speed_mps,operator,sim_slot,network_type," +
            "rsrp_dbm,rsrq_db,sinr_db,rssnr_db,level,pci,arfcn,band,serving,simulated"

    fun field(value: String?): String {
        if (value == null) return ""
        val needsQuotes = value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        val escaped = value.replace("\"", "\"\"")
        return if (needsQuotes) "\"$escaped\"" else escaped
    }

    fun build(samples: List<SampleEntity>): String = buildString {
        appendLine(HEADER)
        samples.forEach { s ->
            appendLine(
                listOf(
                    isoTime(s.timestampMs),
                    s.timestampMs.toString(),
                    String.format(Locale.US, "%.6f", s.lat),
                    String.format(Locale.US, "%.6f", s.lon),
                    s.accuracyM?.let { String.format(Locale.US, "%.1f", it) } ?: "",
                    s.speedMps?.let { String.format(Locale.US, "%.2f", it) } ?: "",
                    field(s.operator),
                    s.simSlot?.toString() ?: "",
                    s.networkType,
                    s.rsrpDbm?.toString() ?: "",
                    s.rsrqDb?.toString() ?: "",
                    s.sinrDb?.toString() ?: "",
                    s.rssnrDb?.toString() ?: "",
                    s.level?.toString() ?: "",
                    s.pci?.toString() ?: "",
                    s.arfcn?.toString() ?: "",
                    s.band ?: "",
                    if (s.isServing) "true" else "false",
                    if (s.simulated) "true" else "false",
                ).joinToString(","),
            )
        }
    }

    private fun isoTime(epochMs: Long): String = Instant.ofEpochMilli(epochMs).toString()
}

object GeoJsonFormatter {

    fun build(session: SessionEntity, samples: List<SampleEntity>): String = buildString {
        append("{\"type\":\"FeatureCollection\",\"name\":")
        append(Json.stringOrNull(session.name))
        append(",\"features\":[")
        samples.forEachIndexed { index, s ->
            if (index > 0) append(',')
            append("{\"type\":\"Feature\",\"geometry\":{\"type\":\"Point\",\"coordinates\":[")
            append(String.format(Locale.US, "%.6f", s.lon))
            append(',')
            append(String.format(Locale.US, "%.6f", s.lat))
            append("]},\"properties\":{")
            append("\"timestamp_iso\":").append(Json.stringOrNull(Instant.ofEpochMilli(s.timestampMs).toString()))
            append(",\"epoch_ms\":").append(s.timestampMs)
            append(",\"operator\":").append(Json.stringOrNull(s.operator))
            append(",\"network_type\":").append(Json.stringOrNull(s.networkType))
            append(",\"rsrp_dbm\":").append(Json.numberOrNull(s.rsrpDbm))
            append(",\"rsrq_db\":").append(Json.numberOrNull(s.rsrqDb))
            append(",\"sinr_db\":").append(Json.numberOrNull(s.sinrDb))
            append(",\"band\":").append(Json.stringOrNull(s.band))
            append(",\"pci\":").append(Json.numberOrNull(s.pci))
            append(",\"quality\":").append(Json.stringOrNull(SignalThresholds.qualityOf(s.rsrpDbm).name))
            append("}}")
        }
        append("]}")
    }
}

object HtmlReportFormatter {

    fun build(session: SessionEntity, stats: SessionStats, samples: List<SampleEntity>): String {
        val date = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
            .withLocale(Locale.forLanguageTag("es-ES"))
            .withZone(ZoneId.systemDefault())
            .format(Instant.ofEpochMilli(session.startedAt))

        val distribution = listOf(
            Triple("Excelente", stats.excellent, "#2E7D32"),
            Triple("Buena", stats.good, "#7CB342"),
            Triple("Regular", stats.fair, "#F9A825"),
            Triple("Crítica", stats.critical, "#D32F2F"),
            Triple("Sin datos", stats.unknown, "#9E9E9E"),
        ).joinToString("\n") { (label, count, color) ->
            val pct = if (stats.qualityTotal == 0) 0.0 else count * 100.0 / stats.qualityTotal
            """
            <tr>
              <td><span class="dot" style="background:$color"></span>$label</td>
              <td class="num">$count</td>
              <td class="bar-cell"><div class="bar"><div style="width:${fmt(pct)}%;background:$color"></div></div></td>
              <td class="num">${fmt(pct)}%</td>
            </tr>
            """.trimIndent()
        }

        val worstRows = stats.worst.take(40).joinToString("\n") { s ->
            val quality = SignalThresholds.qualityOf(s.rsrpDbm)
            val color = when (quality.name) {
                "EXCELLENT" -> "#2E7D32"
                "GOOD" -> "#7CB342"
                "FAIR" -> "#F9A825"
                "CRITICAL" -> "#D32F2F"
                else -> "#9E9E9E"
            }
            val time = DateTimeFormatter.ofPattern("HH:mm:ss")
                .withZone(ZoneId.systemDefault())
                .format(Instant.ofEpochMilli(s.timestampMs))
            val link = "https://www.openstreetmap.org/?mlat=${fmt(s.lat, 6)}&amp;mlon=${fmt(s.lon, 6)}#map=18/${fmt(s.lat, 6)}/${fmt(s.lon, 6)}"
            """
            <tr>
              <td>$time</td>
              <td class="num"><span class="pill" style="background:$color">${s.rsrpDbm ?: "—"} dBm</span></td>
              <td>${s.band ?: "—"}</td>
              <td>${s.networkType}</td>
              <td><a href="$link">${fmt(s.lat, 5)}, ${fmt(s.lon, 5)}</a></td>
            </tr>
            """.trimIndent()
        }

        val operatorText = stats.operators.joinToString(", ").ifBlank { "—" }

        return """
<!doctype html>
<html lang="es">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>Cobertura · ${escape(session.name)}</title>
<style>
  :root { color-scheme: light dark; }
  body { font-family: system-ui, -apple-system, Segoe UI, Roboto, sans-serif; margin: 0; padding: 24px; background: #f6f8f6; color: #14211a; }
  .wrap { max-width: 900px; margin: 0 auto; }
  h1 { font-size: 22px; margin: 0 0 4px; }
  .sub { color: #5b6b61; font-size: 14px; margin-bottom: 20px; }
  .cards { display: grid; grid-template-columns: repeat(auto-fit, minmax(150px, 1fr)); gap: 12px; margin-bottom: 24px; }
  .card { background: #fff; border-radius: 12px; padding: 14px 16px; box-shadow: 0 1px 3px rgba(0,0,0,.08); }
  .card .k { font-size: 12px; color: #5b6b61; text-transform: uppercase; letter-spacing: .04em; }
  .card .v { font-size: 20px; font-weight: 650; margin-top: 2px; }
  table { width: 100%; border-collapse: collapse; background: #fff; border-radius: 12px; overflow: hidden; box-shadow: 0 1px 3px rgba(0,0,0,.08); margin-bottom: 24px; }
  th, td { text-align: left; padding: 9px 12px; border-bottom: 1px solid #e7ece8; font-size: 14px; }
  th { background: #eef3ef; font-size: 12px; text-transform: uppercase; letter-spacing: .04em; color: #405046; }
  tr:last-child td { border-bottom: none; }
  .num { text-align: right; font-variant-numeric: tabular-nums; }
  .bar-cell { width: 34%; }
  .bar { height: 8px; background: #e7ece8; border-radius: 999px; overflow: hidden; }
  .bar div { height: 100%; border-radius: 999px; }
  .dot { display: inline-block; width: 10px; height: 10px; border-radius: 50%; margin-right: 8px; }
  .pill { display: inline-block; color: #fff; padding: 2px 8px; border-radius: 999px; font-size: 12px; font-weight: 600; }
  a { color: #1565c0; }
  .note { color: #5b6b61; font-size: 12px; margin-top: -12px; margin-bottom: 24px; }
  @media (prefers-color-scheme: dark) {
    body { background: #101512; color: #e8efe9; }
    .card, table { background: #182019; }
    th { background: #202a22; color: #b9c8be; }
    td, th { border-color: #2a352c; }
    .bar { background: #2a352c; }
    .sub, .note { color: #9db0a3; }
  }
</style>
</head>
<body>
<div class="wrap">
  <h1>Informe de cobertura · ${escape(session.name)}</h1>
  <div class="sub">$date · ${escape(operatorText)}</div>
  <div class="cards">
    <div class="card"><div class="k">Muestras</div><div class="v">${stats.sampleCount}</div></div>
    <div class="card"><div class="k">Distancia</div><div class="v">${fmt(stats.distanceMeters / 1000.0, 1)} km</div></div>
    <div class="card"><div class="k">RSRP medio</div><div class="v">${stats.avgRsrp?.let { "${fmt(it, 0)} dBm" } ?: "—"}</div></div>
    <div class="card"><div class="k">Zonas débiles</div><div class="v">${fmt(stats.weakPercent)}%</div></div>
    <div class="card"><div class="k">RSRP mínimo</div><div class="v">${stats.minRsrp?.let { "$it dBm" } ?: "—"}</div></div>
  </div>

  <h2>Distribución por calidad</h2>
  <table>
    <thead><tr><th>Calidad</th><th class="num">Muestras</th><th class="bar-cell"></th><th class="num">%</th></tr></thead>
    <tbody>$distribution</tbody>
  </table>

  <h2>Peores puntos</h2>
  <div class="note">Ordenados de peor a mejor RSRP. Los enlaces abren OpenStreetMap.</div>
  <table>
    <thead><tr><th>Hora</th><th class="num">RSRP</th><th>Banda</th><th>Red</th><th>Posición</th></tr></thead>
    <tbody>$worstRows</tbody>
  </table>

  <div class="note">Generado por Potencia Antenas · ${samples.size} muestras · datos guardados solo en el móvil.</div>
</div>
</body>
</html>
        """.trimIndent()
    }

    private fun fmt(value: Double, decimals: Int = 1): String =
        String.format(Locale.US, "%.${decimals}f", value)

    private fun escape(value: String): String = value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;")
}
