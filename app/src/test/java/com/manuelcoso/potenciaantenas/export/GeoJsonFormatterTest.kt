package com.manuelcoso.potenciaantenas.export

import com.manuelcoso.potenciaantenas.data.local.SampleEntity
import com.manuelcoso.potenciaantenas.data.local.SessionEntity
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GeoJsonFormatterTest {

    private val session = SessionEntity(
        id = 1,
        name = "Ruta \"de prueba\"",
        startedAt = 1_700_000_000_000L,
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
            timestampMs = 1_700_000_001_000L,
            lat = 38.9077,
            lon = 1.4207,
            operator = "Digi",
            networkType = "NR_NSA",
            rsrpDbm = -70,
            band = "n78",
        ),
    )

    @Test
    fun `genera geojson valido con propiedades`() {
        val json = JSONObject(GeoJsonFormatter.build(session, samples))
        assertEquals("FeatureCollection", json.getString("type"))
        val features = json.getJSONArray("features")
        assertEquals(2, features.length())

        val first = features.getJSONObject(0)
        val geometry = first.getJSONObject("geometry")
        assertEquals("Point", geometry.getString("type"))
        val coords = geometry.getJSONArray("coordinates")
        assertEquals(1.4206, coords.getDouble(0), 0.000001)
        assertEquals(38.9067, coords.getDouble(1), 0.000001)

        val props = first.getJSONObject("properties")
        assertEquals(-90, props.getInt("rsrp_dbm"))
        assertEquals("GOOD", props.getString("quality"))
        assertEquals("Digi", props.getString("operator"))

        val secondProps = features.getJSONObject(1).getJSONObject("properties")
        assertEquals("EXCELLENT", secondProps.getString("quality"))
    }

    @Test
    fun `escapa nombres con comillas`() {
        val output = GeoJsonFormatter.build(session, samples)
        assertTrue(output.contains("Ruta \\\"de prueba\\\""))
    }
}
