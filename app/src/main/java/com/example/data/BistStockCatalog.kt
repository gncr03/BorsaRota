package com.example.data

import com.example.model.BistSector
import com.example.model.BistStockInfo
import java.util.Locale

object BistStockCatalog {

    val defaultWatchlist: Set<String> = linkedSetOf(
        "THYAO", "ASELS", "GARAN", "TUPRS", "BIMAS", "KCHOL", "EREGL", "SISE"
    )

    val initialScanBatch: List<String> = listOf(
        "THYAO", "ASELS", "GARAN", "AKBNK", "TUPRS", "KCHOL",
        "BIMAS", "EREGL", "SISE", "SAHOL", "YKBNK", "ISCTR",
        "FROTO", "TCELL", "PGSUS", "ASTOR", "MGROS", "ENKAI",
        "TTKOM", "TOASO", "SASA", "HEKTS", "TAVHL", "ARCLK",
        "PETKM", "AEFES", "KOZAL", "ALARK", "EKGYO", "HALKB"
    )

    val allStocks: List<BistStockInfo> = listOf(
        BistStockInfo("THYAO", "Türk Hava Yolları", BistSector.ULASIM),
        BistStockInfo("ASELS", "Aselsan Elektronik", BistSector.TEKNOLOJI),
        BistStockInfo("GARAN", "Garanti BBVA", BistSector.BANKA),
        BistStockInfo("AKBNK", "Akbank", BistSector.BANKA),
        BistStockInfo("TUPRS", "Tüpraş Petrol Rafinerileri", BistSector.ENERJI),
        BistStockInfo("KCHOL", "Koç Holding", BistSector.HOLDING),
        BistStockInfo("BIMAS", "BİM Birleşik Mağazalar", BistSector.PERAKENDE),
        BistStockInfo("EREGL", "Ereğli Demir ve Çelik", BistSector.SANAYI),
        BistStockInfo("SISE", "Şişecam", BistSector.SANAYI),
        BistStockInfo("SAHOL", "Sabancı Holding", BistSector.HOLDING),
        BistStockInfo("YKBNK", "Yapı ve Kredi Bankası", BistSector.BANKA),
        BistStockInfo("ISCTR", "Türkiye İş Bankası (C)", BistSector.BANKA),
        BistStockInfo("FROTO", "Ford Otosan", BistSector.SANAYI),
        BistStockInfo("TCELL", "Turkcell İletişim", BistSector.TEKNOLOJI),
        BistStockInfo("PGSUS", "Pegasus Hava Taşımacılığı", BistSector.ULASIM),
        BistStockInfo("ASTOR", "Astor Enerji", BistSector.ENERJI),
        BistStockInfo("MGROS", "Migros Ticaret", BistSector.PERAKENDE),
        BistStockInfo("ENKAI", "Enka İnşaat", BistSector.HOLDING),
        BistStockInfo("TTKOM", "Türk Telekom", BistSector.TEKNOLOJI),
        BistStockInfo("TOASO", "Tofaş Türk Otomobil", BistSector.SANAYI),
        BistStockInfo("SASA", "Sasa Polyester", BistSector.SANAYI),
        BistStockInfo("HEKTS", "Hektaş Ticaret", BistSector.SANAYI),
        BistStockInfo("TAVHL", "TAV Havalimanları", BistSector.ULASIM),
        BistStockInfo("ARCLK", "Arçelik", BistSector.SANAYI),
        BistStockInfo("PETKM", "Petkim Petrokimya", BistSector.ENERJI),
        BistStockInfo("AEFES", "Anadolu Efes", BistSector.PERAKENDE),
        BistStockInfo("ULKER", "Ülker Bisküvi", BistSector.PERAKENDE),
        BistStockInfo("KOZAL", "Koza Altın", BistSector.SANAYI),
        BistStockInfo("ALARK", "Alarko Holding", BistSector.HOLDING),
        BistStockInfo("EKGYO", "Emlak Konut GYO", BistSector.DIGER),
        BistStockInfo("DOAS", "Doğuş Otomotiv", BistSector.PERAKENDE),
        BistStockInfo("VESTL", "Vestel Elektronik", BistSector.TEKNOLOJI),
        BistStockInfo("KONTR", "Kontrolmatik Teknoloji", BistSector.TEKNOLOJI),
        BistStockInfo("MIATK", "MIA Teknoloji", BistSector.TEKNOLOJI),
        BistStockInfo("SMRTG", "Smart Güneş Enerjisi", BistSector.ENERJI),
        BistStockInfo("ODAS", "Odaş Elektrik", BistSector.ENERJI),
        BistStockInfo("OYAKC", "Oyak Çimento", BistSector.SANAYI),
        BistStockInfo("TTRAK", "Türk Traktör", BistSector.SANAYI),
        BistStockInfo("BRSAN", "Borusan Boru", BistSector.SANAYI),
        BistStockInfo("CCOLA", "Coca-Cola İçecek", BistSector.PERAKENDE),
        BistStockInfo("MAVI", "Mavi Giyim", BistSector.PERAKENDE),
        BistStockInfo("HALKB", "Halkbank", BistSector.BANKA),
        BistStockInfo("VAKBN", "VakıfBank", BistSector.BANKA),
        BistStockInfo("GUBRF", "Gübre Fabrikaları", BistSector.SANAYI)
    )

    private val bySymbol: Map<String, BistStockInfo> = allStocks.associateBy { it.symbol }

    fun normalizeSymbol(raw: String): String {
        return raw.trim()
            .uppercase(Locale.US)
            .removeSuffix(".IS")
            .replace(Regex("[^A-Z0-9]"), "")
    }

    fun toYahooTicker(symbol: String): String {
        val clean = normalizeSymbol(symbol)
        return if (clean.startsWith("XU")) "$clean.IS" else "$clean.IS"
    }

    fun findOrCreate(symbol: String, apiLongName: String? = null): BistStockInfo {
        val clean = normalizeSymbol(symbol)
        bySymbol[clean]?.let { return it }
        return BistStockInfo(
            symbol = clean,
            name = apiLongName?.takeIf { it.isNotBlank() } ?: "$clean (BIST)",
            sector = BistSector.DIGER
        )
    }
}
