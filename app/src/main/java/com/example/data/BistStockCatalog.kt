package com.example.data

import com.example.model.BistSector
import com.example.model.BistStockInfo
import java.util.Locale

object BistStockCatalog {

    val defaultWatchlist: Set<String> = linkedSetOf(
        "THYAO", "ASELS", "GARAN", "TUPRS", "BIMAS", "KCHOL", "EREGL", "SISE"
    )

    // Fast startup batch (most liquid BIST 30 leaders)
    val initialScanBatch: List<String> = listOf(
        "THYAO", "ASELS", "GARAN", "AKBNK", "TUPRS", "KCHOL",
        "BIMAS", "EREGL", "SISE", "SAHOL", "YKBNK", "ISCTR",
        "FROTO", "TCELL", "PGSUS", "ASTOR", "MGROS", "ENKAI",
        "TTKOM", "TOASO", "SASA", "HEKTS", "TAVHL", "ARCLK",
        "PETKM", "AEFES", "KOZAL", "ALARK", "EKGYO", "HALKB"
    )

    // Comprehensive BIST 100 + high-volume BIST Yıldız / Katılım universe (125+ real BIST stocks)
    val allStocks: List<BistStockInfo> = listOf(
        // Bankacılık
        BistStockInfo("GARAN", "Garanti BBVA", BistSector.BANKA, isExporter = false, bistTier = "BIST 30"),
        BistStockInfo("AKBNK", "Akbank", BistSector.BANKA, isExporter = false, bistTier = "BIST 30"),
        BistStockInfo("YKBNK", "Yapı ve Kredi Bankası", BistSector.BANKA, isExporter = false, bistTier = "BIST 30"),
        BistStockInfo("ISCTR", "Türkiye İş Bankası (C)", BistSector.BANKA, isExporter = false, bistTier = "BIST 30"),
        BistStockInfo("HALKB", "Halkbank", BistSector.BANKA, isExporter = false, bistTier = "BIST 50"),
        BistStockInfo("VAKBN", "VakıfBank", BistSector.BANKA, isExporter = false, bistTier = "BIST 50"),
        BistStockInfo("TSKB", "Türkiye Sınai Kalkınma Bankası", BistSector.BANKA, isExporter = false, bistTier = "BIST 100"),
        BistStockInfo("SKBNK", "Şekerbank", BistSector.BANKA, isExporter = false, bistTier = "BIST 100"),
        BistStockInfo("ALBRK", "Albaraka Türk Katılım Bankası", BistSector.BANKA, isExporter = false, bistTier = "BIST 100"),
        BistStockInfo("ICBCT", "ICBC Turkey Bank", BistSector.BANKA, isExporter = false, bistTier = "Yıldız Pazar"),

        // Ulaşım & Havacılık
        BistStockInfo("THYAO", "Türk Hava Yolları", BistSector.ULASIM, isExporter = true, bistTier = "BIST 30"),
        BistStockInfo("PGSUS", "Pegasus Hava Taşımacılığı", BistSector.ULASIM, isExporter = true, bistTier = "BIST 30"),
        BistStockInfo("TAVHL", "TAV Havalimanları", BistSector.ULASIM, isExporter = true, bistTier = "BIST 50"),
        BistStockInfo("CLEBI", "Çelebi Hava Servisi", BistSector.ULASIM, isExporter = true, bistTier = "BIST 100"),
        BistStockInfo("RYSAS", "Reysaş Lojistik", BistSector.ULASIM, isExporter = false, bistTier = "BIST 100"),
        BistStockInfo("GSDHO", "GSD Holding Denizcilik", BistSector.ULASIM, isExporter = true, bistTier = "Yıldız Pazar"),
        BistStockInfo("PASEU", "Pasifik Eurasia Lojistik", BistSector.ULASIM, isExporter = true, bistTier = "BIST 100"),

        // Holding & Yatırım
        BistStockInfo("KCHOL", "Koç Holding", BistSector.HOLDING, isExporter = true, bistTier = "BIST 30"),
        BistStockInfo("SAHOL", "Sabancı Holding", BistSector.HOLDING, isExporter = true, bistTier = "BIST 30"),
        BistStockInfo("ENKAI", "Enka İnşaat ve Sanayi", BistSector.HOLDING, isExporter = true, bistTier = "BIST 30"),
        BistStockInfo("ALARK", "Alarko Holding", BistSector.HOLDING, isExporter = true, bistTier = "BIST 30"),
        BistStockInfo("DOHOL", "Doğan Şirketler Grubu Holding", BistSector.HOLDING, isExporter = false, bistTier = "BIST 50"),
        BistStockInfo("AGHOL", "AG Anadolu Grubu Holding", BistSector.HOLDING, isExporter = true, bistTier = "BIST 100"),
        BistStockInfo("TKFEN", "Tekfen Holding", BistSector.HOLDING, isExporter = true, bistTier = "BIST 100"),
        BistStockInfo("BERA", "Bera Holding", BistSector.HOLDING, isExporter = true, bistTier = "BIST 100"),
        BistStockInfo("ECZYT", "Eczacıbaşı Yatırım Holding", BistSector.HOLDING, isExporter = false, bistTier = "BIST 100"),
        BistStockInfo("NTHOL", "Net Holding", BistSector.HOLDING, isExporter = true, bistTier = "BIST 100"),
        BistStockInfo("GLYHO", "Global Yatırım Holding", BistSector.HOLDING, isExporter = true, bistTier = "Yıldız Pazar"),

        // Teknoloji, Savunma & İletişim
        BistStockInfo("ASELS", "Aselsan Elektronik", BistSector.TEKNOLOJI, isExporter = true, bistTier = "BIST 30"),
        BistStockInfo("TCELL", "Turkcell İletişim", BistSector.TEKNOLOJI, isExporter = false, bistTier = "BIST 30"),
        BistStockInfo("TTKOM", "Türk Telekom", BistSector.TEKNOLOJI, isExporter = false, bistTier = "BIST 30"),
        BistStockInfo("VESTL", "Vestel Elektronik", BistSector.TEKNOLOJI, isExporter = true, bistTier = "BIST 50"),
        BistStockInfo("KONTR", "Kontrolmatik Teknoloji", BistSector.TEKNOLOJI, isExporter = true, bistTier = "BIST 30"),
        BistStockInfo("MIATK", "MİA Teknoloji", BistSector.TEKNOLOJI, isExporter = true, bistTier = "BIST 100"),
        BistStockInfo("SDTTR", "SDT Uzay ve Savunma", BistSector.TEKNOLOJI, isExporter = true, bistTier = "BIST 100"),
        BistStockInfo("REEDR", "Reeder Teknoloji", BistSector.TEKNOLOJI, isExporter = false, bistTier = "BIST 100"),
        BistStockInfo("LOGO", "Logo Yazılım", BistSector.TEKNOLOJI, isExporter = true, bistTier = "BIST 100"),
        BistStockInfo("ARDYZ", "ARD Grup Bilişim", BistSector.TEKNOLOJI, isExporter = false, bistTier = "BIST 100"),
        BistStockInfo("VBTYZ", "VBT Yazılım", BistSector.TEKNOLOJI, isExporter = false, bistTier = "Yıldız Pazar"),
        BistStockInfo("INDES", "İndeks Bilgisayar", BistSector.TEKNOLOJI, isExporter = false, bistTier = "Yıldız Pazar"),
        BistStockInfo("PAPIL", "Papilon Savunma", BistSector.TEKNOLOJI, isExporter = true, bistTier = "Yıldız Pazar"),
        BistStockInfo("ALTNY", "Altınay Savunma Teknolojileri", BistSector.TEKNOLOJI, isExporter = true, bistTier = "BIST 100"),
        BistStockInfo("YEOTK", "YEO Teknoloji Enerji", BistSector.TEKNOLOJI, isExporter = true, bistTier = "BIST 100"),

        // Enerji & Petrokimya
        BistStockInfo("TUPRS", "Tüpraş Petrol Rafinerileri", BistSector.ENERJI, isExporter = true, bistTier = "BIST 30"),
        BistStockInfo("ASTOR", "Astor Enerji", BistSector.ENERJI, isExporter = true, bistTier = "BIST 30"),
        BistStockInfo("PETKM", "Petkim Petrokimya", BistSector.ENERJI, isExporter = true, bistTier = "BIST 30"),
        BistStockInfo("ENJSA", "Enerjisa Enerji", BistSector.ENERJI, isExporter = false, bistTier = "BIST 50"),
        BistStockInfo("AKSEN", "Aksa Enerji", BistSector.ENERJI, isExporter = true, bistTier = "BIST 50"),
        BistStockInfo("ODAS", "Odaş Elektrik", BistSector.ENERJI, isExporter = false, bistTier = "BIST 50"),
        BistStockInfo("SMRTG", "Smart Güneş Enerjisi", BistSector.ENERJI, isExporter = true, bistTier = "BIST 100"),
        BistStockInfo("ALFAS", "Alfa Solar Enerji", BistSector.ENERJI, isExporter = false, bistTier = "BIST 100"),
        BistStockInfo("CWENE", "CW Enerji", BistSector.ENERJI, isExporter = true, bistTier = "BIST 100"),
        BistStockInfo("EUPWR", "Europower Enerji", BistSector.ENERJI, isExporter = true, bistTier = "BIST 100"),
        BistStockInfo("GESAN", "Girişim Elektrik Sanayi", BistSector.ENERJI, isExporter = true, bistTier = "BIST 100"),
        BistStockInfo("GWIND", "Galata Wind Enerji", BistSector.ENERJI, isExporter = false, bistTier = "BIST 100"),
        BistStockInfo("ZOREN", "Zorlu Enerji", BistSector.ENERJI, isExporter = false, bistTier = "BIST 100"),
        BistStockInfo("ENERY", "Enerya Enerji", BistSector.ENERJI, isExporter = false, bistTier = "BIST 100"),
        BistStockInfo("CANTE", "Çan2 Termik", BistSector.ENERJI, isExporter = false, bistTier = "BIST 100"),
        BistStockInfo("MAGEN", "Margün Enerji", BistSector.ENERJI, isExporter = false, bistTier = "Yıldız Pazar"),
        BistStockInfo("BIOEN", "Biotrend Çevre ve Enerji", BistSector.ENERJI, isExporter = false, bistTier = "Yıldız Pazar"),
        BistStockInfo("AYDEM", "Aydem Yenilenebilir Enerji", BistSector.ENERJI, isExporter = false, bistTier = "Yıldız Pazar"),
        BistStockInfo("AKFYE", "Akfen Yenilenebilir Enerji", BistSector.ENERJI, isExporter = false, bistTier = "BIST 100"),
        BistStockInfo("IZENR", "İzdemir Enerji", BistSector.ENERJI, isExporter = false, bistTier = "Yıldız Pazar"),
        BistStockInfo("TATEN", "Tatlıpınar Enerji", BistSector.ENERJI, isExporter = false, bistTier = "Yıldız Pazar"),

        // Sanayi, Otomotiv, Demir-Çelik & Çimento
        BistStockInfo("EREGL", "Ereğli Demir ve Çelik", BistSector.SANAYI, isExporter = true, bistTier = "BIST 30"),
        BistStockInfo("SISE", "Şişecam", BistSector.SANAYI, isExporter = true, bistTier = "BIST 30"),
        BistStockInfo("FROTO", "Ford Otosan", BistSector.SANAYI, isExporter = true, bistTier = "BIST 30"),
        BistStockInfo("TOASO", "Tofaş Türk Otomobil", BistSector.SANAYI, isExporter = true, bistTier = "BIST 30"),
        BistStockInfo("ARCLK", "Arçelik", BistSector.SANAYI, isExporter = true, bistTier = "BIST 30"),
        BistStockInfo("SASA", "Sasa Polyester", BistSector.SANAYI, isExporter = true, bistTier = "BIST 30"),
        BistStockInfo("HEKTS", "Hektaş Ticaret", BistSector.SANAYI, isExporter = false, bistTier = "BIST 30"),
        BistStockInfo("GUBRF", "Gübre Fabrikaları", BistSector.SANAYI, isExporter = false, bistTier = "BIST 30"),
        BistStockInfo("OYAKC", "Oyak Çimento", BistSector.SANAYI, isExporter = true, bistTier = "BIST 30"),
        BistStockInfo("BRSAN", "Borusan Birleşik Boru", BistSector.SANAYI, isExporter = true, bistTier = "BIST 30"),
        BistStockInfo("TTRAK", "Türk Traktör", BistSector.SANAYI, isExporter = true, bistTier = "BIST 50"),
        BistStockInfo("KRDMD", "Kardemir (D)", BistSector.SANAYI, isExporter = true, bistTier = "BIST 30"),
        BistStockInfo("ISDMR", "İskenderun Demir ve Çelik", BistSector.SANAYI, isExporter = true, bistTier = "BIST 100"),
        BistStockInfo("OTKAR", "Otokar Otomotiv ve Savunma", BistSector.SANAYI, isExporter = true, bistTier = "BIST 100"),
        BistStockInfo("ASUZU", "Anadolu Isuzu", BistSector.SANAYI, isExporter = true, bistTier = "Yıldız Pazar"),
        BistStockInfo("TMSN", "Tümosan Motor ve Traktör", BistSector.SANAYI, isExporter = false, bistTier = "BIST 100"),
        BistStockInfo("CIMSA", "Çimsa Çimento", BistSector.SANAYI, isExporter = true, bistTier = "BIST 100"),
        BistStockInfo("AKCNS", "Akçansa Çimento", BistSector.SANAYI, isExporter = true, bistTier = "BIST 100"),
        BistStockInfo("BTCIM", "Batıçim Batı Anadolu Çimento", BistSector.SANAYI, isExporter = true, bistTier = "BIST 100"),
        BistStockInfo("BSOKE", "Batısöke Söke Çimento", BistSector.SANAYI, isExporter = true, bistTier = "BIST 100"),
        BistStockInfo("AKSA", "Aksa Akrilik Kimya", BistSector.SANAYI, isExporter = true, bistTier = "BIST 100"),
        BistStockInfo("ALKIM", "Alkim Alkali Kimya", BistSector.SANAYI, isExporter = true, bistTier = "Yıldız Pazar"),
        BistStockInfo("KCAER", "Kocaer Çelik Sanayi", BistSector.SANAYI, isExporter = true, bistTier = "BIST 100"),
        BistStockInfo("BRYAT", "Borusan Yatırım", BistSector.SANAYI, isExporter = false, bistTier = "BIST 100"),
        BistStockInfo("EGEEN", "Ege Endüstri", BistSector.SANAYI, isExporter = true, bistTier = "BIST 100"),
        BistStockInfo("VESBE", "Vestel Beyaz Eşya", BistSector.SANAYI, isExporter = true, bistTier = "BIST 100"),
        BistStockInfo("KORDS", "Kordsa Teknik Tekstil", BistSector.SANAYI, isExporter = true, bistTier = "Yıldız Pazar"),
        BistStockInfo("SARKY", "Sarkuysan Elektrolitik Bakır", BistSector.SANAYI, isExporter = true, bistTier = "Yıldız Pazar"),
        BistStockInfo("BFREN", "Bosch Fren Sistemleri", BistSector.SANAYI, isExporter = true, bistTier = "BIST 100"),
        BistStockInfo("KARSN", "Karsan Otomotiv", BistSector.SANAYI, isExporter = true, bistTier = "BIST 100"),
        BistStockInfo("KONYA", "Konya Çimento", BistSector.SANAYI, isExporter = false, bistTier = "BIST 100"),
        BistStockInfo("QUAGR", "QUA Granite", BistSector.SANAYI, isExporter = true, bistTier = "Yıldız Pazar"),
        BistStockInfo("KLSER", "Kaleseramik", BistSector.SANAYI, isExporter = true, bistTier = "BIST 100"),

        // Perakende & Tüketim
        BistStockInfo("BIMAS", "BİM Birleşik Mağazalar", BistSector.PERAKENDE, isExporter = false, bistTier = "BIST 30"),
        BistStockInfo("MGROS", "Migros Ticaret", BistSector.PERAKENDE, isExporter = false, bistTier = "BIST 30"),
        BistStockInfo("SOKM", "Şok Marketler Ticaret", BistSector.PERAKENDE, isExporter = false, bistTier = "BIST 50"),
        BistStockInfo("MAVI", "Mavi Giyim", BistSector.PERAKENDE, isExporter = true, bistTier = "BIST 100"),
        BistStockInfo("DOAS", "Doğuş Otomotiv", BistSector.PERAKENDE, isExporter = false, bistTier = "BIST 50"),
        BistStockInfo("TKNSA", "Teknosa İç ve Dış Ticaret", BistSector.PERAKENDE, isExporter = false, bistTier = "Yıldız Pazar"),
        BistStockInfo("VAKKO", "Vakko Tekstil", BistSector.PERAKENDE, isExporter = false, bistTier = "Yıldız Pazar"),
        BistStockInfo("BIZIM", "Bizim Toptan Satış", BistSector.PERAKENDE, isExporter = false, bistTier = "Yıldız Pazar"),

        // Gıda & İçecek
        BistStockInfo("AEFES", "Anadolu Efes Biracılık", BistSector.GIDA, isExporter = true, bistTier = "BIST 30"),
        BistStockInfo("CCOLA", "Coca-Cola İçecek", BistSector.GIDA, isExporter = true, bistTier = "BIST 50"),
        BistStockInfo("ULKER", "Ülker Bisküvi", BistSector.GIDA, isExporter = true, bistTier = "BIST 30"),
        BistStockInfo("TABGD", "TAB Gıda Sanayi", BistSector.GIDA, isExporter = false, bistTier = "BIST 100"),
        BistStockInfo("KAYSE", "Kayseri Şeker Fabrikası", BistSector.GIDA, isExporter = false, bistTier = "BIST 100"),
        BistStockInfo("TUKAS", "Tukaş Gıda", BistSector.GIDA, isExporter = true, bistTier = "Yıldız Pazar"),
        BistStockInfo("KERVT", "Kerevitaş Gıda", BistSector.GIDA, isExporter = true, bistTier = "Yıldız Pazar"),
        BistStockInfo("OBAMS", "Oba Makarnacılık", BistSector.GIDA, isExporter = true, bistTier = "BIST 100"),
        BistStockInfo("BANVT", "Banvit Bandırma Vitaminli Yem", BistSector.GIDA, isExporter = false, bistTier = "Yıldız Pazar"),

        // GYO & İnşaat
        BistStockInfo("EKGYO", "Emlak Konut GYO", BistSector.GYO, isExporter = false, bistTier = "BIST 30"),
        BistStockInfo("ISGYO", "İş GYO", BistSector.GYO, isExporter = false, bistTier = "BIST 100"),
        BistStockInfo("TRGYO", "Torunlar GYO", BistSector.GYO, isExporter = false, bistTier = "BIST 100"),
        BistStockInfo("AKFGY", "Akfen GYO", BistSector.GYO, isExporter = true, bistTier = "BIST 100"),
        BistStockInfo("RYGYO", "Reysaş GYO", BistSector.GYO, isExporter = false, bistTier = "BIST 100"),
        BistStockInfo("SNGYO", "Sinpaş GYO", BistSector.GYO, isExporter = false, bistTier = "Yıldız Pazar"),
        BistStockInfo("HLGYO", "Halk GYO", BistSector.GYO, isExporter = false, bistTier = "Yıldız Pazar"),
        BistStockInfo("ZRGYO", "Ziraat GYO", BistSector.GYO, isExporter = false, bistTier = "Yıldız Pazar"),
        BistStockInfo("PEKGY", "Peker GYO", BistSector.GYO, isExporter = false, bistTier = "BIST 100"),

        // Madencilik
        BistStockInfo("KOZAL", "Koza Altın İşletmeleri", BistSector.MADEN, isExporter = true, bistTier = "BIST 30"),
        BistStockInfo("KOZAA", "Koza Anadolu Metal", BistSector.MADEN, isExporter = true, bistTier = "BIST 50"),
        BistStockInfo("IPEKE", "İpek Doğal Enerji", BistSector.MADEN, isExporter = true, bistTier = "BIST 100"),
        BistStockInfo("CVKMD", "CVK Maden İşletmeleri", BistSector.MADEN, isExporter = true, bistTier = "BIST 100"),
        BistStockInfo("PRKME", "Park Elektrik Madencilik", BistSector.MADEN, isExporter = false, bistTier = "Yıldız Pazar"),

        // Sağlık, Sigorta, Aracı Kurum & Diğer
        BistStockInfo("MPARK", "MLP Sağlık Hizmetleri", BistSector.DIGER, isExporter = false, bistTier = "BIST 100"),
        BistStockInfo("TURSG", "Türkiye Sigorta", BistSector.DIGER, isExporter = false, bistTier = "BIST 50"),
        BistStockInfo("ANSGR", "Anadolu Sigorta", BistSector.DIGER, isExporter = false, bistTier = "BIST 100"),
        BistStockInfo("AGESA", "AgeSA Hayat ve Emeklilik", BistSector.DIGER, isExporter = false, bistTier = "Yıldız Pazar"),
        BistStockInfo("ISMEN", "İş Yatırım Menkul Değerler", BistSector.DIGER, isExporter = false, bistTier = "BIST 100"),
        BistStockInfo("ECILC", "EIS Eczacıbaşı İlaç", BistSector.DIGER, isExporter = false, bistTier = "BIST 100"),
        BistStockInfo("SELEC", "Selçuk Ecza Deposu", BistSector.DIGER, isExporter = false, bistTier = "Yıldız Pazar"),
        BistStockInfo("DEVA", "Deva Holding İlaç", BistSector.DIGER, isExporter = true, bistTier = "Yıldız Pazar"),
        BistStockInfo("GENIL", "Gen İlaç ve Sağlık", BistSector.DIGER, isExporter = false, bistTier = "Yıldız Pazar"),
        BistStockInfo("KMPUR", "Kimteks Poliüretan", BistSector.DIGER, isExporter = true, bistTier = "Yıldız Pazar")
    )

    private val bySymbol: Map<String, BistStockInfo> = allStocks.associateBy { it.symbol }

    val allSymbols: List<String> = allStocks.map { it.symbol }

    fun normalizeSymbol(raw: String): String {
        return raw.trim()
            .uppercase(Locale.US)
            .removeSuffix(".IS")
            .replace(Regex("[^A-Z0-9]"), "")
    }

    fun toYahooTicker(symbol: String): String {
        val clean = normalizeSymbol(symbol)
        return "$clean.IS"
    }

    fun findOrCreate(symbol: String, apiLongName: String? = null): BistStockInfo {
        val clean = normalizeSymbol(symbol)
        bySymbol[clean]?.let { return it }
        return BistStockInfo(
            symbol = clean,
            name = apiLongName?.takeIf { it.isNotBlank() } ?: "$clean (BIST)",
            sector = BistSector.DIGER,
            isExporter = false,
            bistTier = "BIST"
        )
    }
}
