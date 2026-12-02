package com.manuelcoso.potenciaantenas.export

import com.manuelcoso.potenciaantenas.data.analytics.SessionStats
import com.manuelcoso.potenciaantenas.data.local.SampleEntity
import com.manuelcoso.potenciaantenas.data.local.SessionEntity
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HtmlReportFormatterTest {

    private val session = SessionEntity(
        id = 1,
        name = "<script>alert(1)</script>",
        startedAt = 1_700_000_000_000L,
        endedAt = 1_700_000_600_000L,
    )

    private val samples = listOf(
        SampleEntity(
            sessionId = 1,
            timestampMs = 1_700_000_000_000L,
            lat = 38.9067,
            lon = 1.4206,
            operator = "Digi & Co",
            networkType = "LTE",
            rsrpDbm = -105,
            band = "B20",
        ),
    )

    @Test
    fun `escapa html y muestra resumen`() {
        val stats = SessionStats.from(samples, session.startedAt, session.endedAt!!)
        val html = HtmlReportFormatter.build(session, stats, samples)

        assertFalse(html.contains("<script>alert(1)</script>"))
        assertTrue(html.contains("&lt;script&gt;alert(1)&lt;/script&gt;"))
        assertTrue(html.contains("Digi &amp; Co"))
        assertTrue(html.contains("Informe de cobertura"))
        assertTrue(html.contains("-105 dBm"))
        assertTrue(html.contains("openstreetmap.org"))
    }
}
