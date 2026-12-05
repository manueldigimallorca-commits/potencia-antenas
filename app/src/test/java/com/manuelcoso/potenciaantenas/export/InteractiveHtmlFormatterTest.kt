package com.manuelcoso.potenciaantenas.export

import com.manuelcoso.potenciaantenas.data.analytics.SessionStats
import com.manuelcoso.potenciaantenas.data.local.SampleEntity
import com.manuelcoso.potenciaantenas.data.local.SessionEntity
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InteractiveHtmlFormatterTest {

    private val session = SessionEntity(
        id = 1,
        name = "Ruta <script>alert(1)</script>",
        startedAt = 1_700_000_000_000L,
        endedAt = 1_700_000_600_000L,
        operatorName = "Digi",
    )

    private val samples = listOf(
        SampleEntity(
            sessionId = 1,
            timestampMs = 1_700_000_000_000L,
            lat = 38.9067,
            lon = 1.4206,
            operator = "Digi",
            networkType = "LTE",
            rsrpDbm = -90,
            band = "B3",
        ),
        SampleEntity(
            sessionId = 1,
            timestampMs = 1_700_000_002_000L,
            lat = 38.9807,
            lon = 1.3045,
            operator = "Digi",
            networkType = "NR_NSA",
            rsrpDbm = -118,
            band = "n78",
        ),
    )

    private fun html(): String {
        val stats = SessionStats.from(samples, session.startedAt, session.endedAt!!)
        return InteractiveHtmlFormatter.build(
            session = session,
            stats = stats,
            samples = samples,
            maplibreJs = "/* maplibre-js */",
            maplibreCss = "/* maplibre-css */",
        )
    }

    @Test
    fun `presenta el resumen y la leyenda comun de los informes`() {
        val html = InteractiveHtmlFormatter.build(
            session = session,
            stats = SessionStats.from(samples).copy(distanceMeters = 1_250.0, durationMs = 65_000),
            samples = samples,
            maplibreJs = "",
            maplibreCss = "",
        )
        assertTrue(html.contains("1,3 km"))
        assertTrue(html.contains("01:05"))
        assertTrue(html.contains("Calidad · RSRP (dBm)"))
        assertTrue(html.contains("Crítica (&lt; −110)"))
    }

    @Test
    fun `muestra todos los operadores medidos aunque la sesion tenga un operador principal`() {
        val mixed = listOf(samples[0], samples[1].copy(operator = "Otra red"))
        val html = InteractiveHtmlFormatter.build(
            session = session,
            stats = SessionStats.from(mixed),
            samples = mixed,
            maplibreJs = "",
            maplibreCss = "",
        )
        assertTrue(html.contains("Digi / Otra red"))
    }

    @Test
    fun `identifica una simulacion y la version que genero el informe`() {
        val simulated = samples.map { it.copy(simulated = true) }
        val html = InteractiveHtmlFormatter.build(
            session = session,
            stats = SessionStats.from(simulated),
            samples = simulated,
            maplibreJs = "",
            maplibreCss = "",
            appVersion = "1.0.10",
        )
        assertTrue(html.contains("Digi · Simulación"))
        assertTrue(html.contains("Potencia Antenas 1.0.10"))
    }

    @Test
    fun `incluye mapa interactivo y datos`() {
        val html = html()
        assertTrue(html.contains("/* maplibre-js */"))
        assertTrue(html.contains("new maplibregl.Map"))
        assertTrue(html.contains("var DATA = ["))
        assertTrue(html.contains("var SEGMENTS = ["))
        assertTrue(html.contains("\"rsrp\":-90"))
        assertTrue(html.contains("\"rsrp\":-118"))
        assertTrue(html.contains("OpenFreeMap"))
        assertTrue(html.contains("Solo zonas débiles"))
        assertTrue(html.contains("Mostrar puntos"))
        assertTrue(html.contains("Satélite"))
    }

    @Test
    fun `escapa el nombre y los campos de texto`() {
        val html = html()
        assertFalse(html.contains("<script>alert(1)</script>"))
        assertTrue(html.contains("&lt;script&gt;alert(1)&lt;/script&gt;"))
        assertTrue(html.contains("\"op\":\"Digi\""))
    }

    @Test
    fun `incluye mapa estatico embebido cuando se proporciona`() {
        val stats = SessionStats.from(samples, session.startedAt, session.endedAt!!)
        val html = InteractiveHtmlFormatter.build(
            session = session,
            stats = stats,
            samples = samples,
            maplibreJs = "/* maplibre-js */",
            maplibreCss = "/* maplibre-css */",
            staticMapPngBase64 = "AAAA",
        )
        assertTrue(html.contains("id=\"static-map\""))
        assertTrue(html.contains("data:image/png;base64,AAAA"))
    }

    @Test
    fun `calcula los limites de la ruta`() {
        val html = html()
        assertTrue(html.contains("var BOUNDS = ["))
    }
}
