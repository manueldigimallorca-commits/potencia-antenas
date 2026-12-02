package com.manuelcoso.potenciaantenas.domain

/**
 * Traducción de ARFCN a banda 3GPP. Es una tabla heurística de las bandas
 * desplegadas habitualmente en España; no pretende cubrir el mundo entero.
 * Los rangos NR se evalúan en orden porque algunos se solapan.
 */
object BandResolver {

    private data class BandRange(val band: String, val start: Int, val end: Int)

    // Rangos de enlace descendente (EARFCN).
    private val lteRanges = listOf(
        BandRange("B1", 0, 599),
        BandRange("B2", 600, 1199),
        BandRange("B3", 1200, 1949),
        BandRange("B4", 1950, 2399),
        BandRange("B5", 2400, 2649),
        BandRange("B7", 2750, 3449),
        BandRange("B8", 3450, 3799),
        BandRange("B12", 5010, 5179),
        BandRange("B13", 5180, 5279),
        BandRange("B14", 5280, 5379),
        BandRange("B17", 5730, 5849),
        BandRange("B18", 5850, 5999),
        BandRange("B19", 6000, 6149),
        BandRange("B20", 6150, 6449),
        BandRange("B21", 6450, 6599),
        BandRange("B25", 8040, 8689),
        BandRange("B26", 8690, 9039),
        BandRange("B28", 9210, 9659),
        BandRange("B29", 9660, 9769),
        BandRange("B30", 9770, 9869),
        BandRange("B32", 9920, 10359),
        BandRange("B38", 37750, 38249),
        BandRange("B39", 38250, 38649),
        BandRange("B40", 38650, 39649),
        BandRange("B41", 39650, 41589),
        BandRange("B42", 41590, 43589),
        BandRange("B43", 43590, 45589),
        BandRange("B48", 55240, 56739),
        BandRange("B66", 66436, 67335),
        BandRange("B71", 68586, 68935),
    )

    private val nrRanges = listOf(
        BandRange("n1", 422000, 434000),
        BandRange("n2", 386000, 398000),
        BandRange("n3", 361000, 376000),
        BandRange("n5", 173800, 178800),
        BandRange("n7", 524000, 538000),
        BandRange("n8", 185000, 192000),
        BandRange("n12", 145800, 149200),
        BandRange("n20", 158200, 160200),
        BandRange("n28", 151600, 160600),
        BandRange("n38", 514000, 524000),
        BandRange("n40", 460000, 480000),
        BandRange("n41", 499200, 537999),
        BandRange("n78", 620000, 653333),
        BandRange("n77", 620000, 680000),
        BandRange("n79", 693334, 733333),
    )

    fun lteBand(earfcn: Int?): String? {
        if (earfcn == null || earfcn <= 0) return null
        return lteRanges.firstOrNull { earfcn in it.start..it.end }?.band
    }

    fun nrBand(nrarfcn: Int?): String? {
        if (nrarfcn == null || nrarfcn <= 0) return null
        return nrRanges.firstOrNull { nrarfcn in it.start..it.end }?.band
    }

    fun bandFor(networkType: String, arfcn: Int?): String? = when (networkType) {
        "LTE" -> lteBand(arfcn)
        "NR_SA", "NR_NSA" -> nrBand(arfcn)
        else -> null
    }
}
