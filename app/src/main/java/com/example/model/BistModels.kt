package com.example.model

enum class BistSector(val label: String) {
    ALL("Tümü"),
    BANKA("Bankacılık"),
    HOLDING("Holding"),
    SANAYI("Sanayi"),
    ULASIM("Ulaşım"),
    ENERJI("Enerji"),
    TEKNOLOJI("Teknoloji"),
    PERAKENDE("Perakende"),
    GYO("GYO & İnşaat"),
    GIDA("Gıda & İçecek"),
    MADEN("Madencilik"),
    DIGER("Diğer")
}

data class BistStockInfo(
    val symbol: String,
    val name: String,
    val sector: BistSector,
    val isExporter: Boolean = false,
    val bistTier: String = "BIST 100"
)

data class Candle(
    val timestampSec: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Long
)

enum class AnalysisTimeframe(
    val shortLabel: String,
    val displayTitle: String,
    val yahooRange: String,
    val yahooInterval: String
) {
    SHORT_TERM("15dk", "Kısa Vade (15dk)", "5d", "15m"),
    SWING("Günlük", "Swing (6 Ay)", "6mo", "1d"),
    MEDIUM("1 Yıl", "Trend (1 Yıl)", "1y", "1d"),
    LONG_TERM("Haftalık", "Uzun Vade (2 Yıl)", "2y", "1wk")
}

enum class RiskProfile(
    val label: String,
    val description: String,
    val stopAtrMultiplier: Double,
    val minRiskRewardTp1: Double,
    val target2Multiplier: Double,
    val buyZoneWidthAtr: Double
) {
    CONSERVATIVE(
        label = "Muhafazakar",
        description = "Daha derin desteklerden kademeli alım, geniş zarar kes payı ve gerçekçi ilk kâr al hedefleri.",
        stopAtrMultiplier = 1.45,
        minRiskRewardTp1 = 1.4,
        target2Multiplier = 2.4,
        buyZoneWidthAtr = 0.70
    ),
    BALANCED(
        label = "Dengeli",
        description = "Destek-direnç dengesiyle optimize edilmiş alım bölgesi, standart ATR zarar kes ve çift kâr hedefi.",
        stopAtrMultiplier = 1.15,
        minRiskRewardTp1 = 1.6,
        target2Multiplier = 2.8,
        buyZoneWidthAtr = 0.55
    ),
    AGGRESSIVE(
        label = "Agresif",
        description = "Güncel fiyata daha yakın giriş bölgesi, sıkı zarar kes ve yüksek risk/ödül hedefli satım planı.",
        stopAtrMultiplier = 0.85,
        minRiskRewardTp1 = 1.9,
        target2Multiplier = 3.3,
        buyZoneWidthAtr = 0.40
    )
}

enum class SignalAction(val label: String) {
    STRONG_BUY("GÜÇLÜ AL"),
    BUY("AL"),
    HOLD("BEKLE"),
    SELL("SAT"),
    STRONG_SELL("GÜÇLÜ SAT")
}

enum class IndicatorSignal(val label: String) {
    BULLISH("Al"),
    NEUTRAL("Nötr"),
    BEARISH("Sat")
}

data class IndicatorReading(
    val name: String,
    val valueFormatted: String,
    val signal: IndicatorSignal,
    val note: String
)

data class TradePlan(
    val buyZoneLow: Double,
    val buyZoneHigh: Double,
    val idealEntry: Double,
    val target1: Double,
    val target2: Double,
    val stopLoss: Double,
    val riskRewardTp1: Double,
    val riskRewardTp2: Double,
    val upsideTp1Pct: Double,
    val upsideTp2Pct: Double,
    val riskPct: Double,
    val distanceToBuyZonePct: Double,
    val entryStatusLabel: String,
    val isCurrentlyInBuyZone: Boolean,
    val isCurrentlyAtSellTarget: Boolean
)

data class SupportResistanceLevels(
    val s2: Double,
    val s1: Double,
    val pivot: Double,
    val r1: Double,
    val r2: Double,
    val swingLow20: Double,
    val swingHigh20: Double
)

enum class BreakoutStage(val label: String, val shortHint: String) {
    BREAKOUT_IMMINENT("Kırılım Eşiğinde", "Direnç altında sıkışma, kırılım onayı yakın"),
    SILENT_ACCUMULATION("Sessiz Birikim", "Fiyat yatayken hacim ve para girişi artıyor"),
    DIP_REVERSAL("Dip Dönüşü", "Destek bölgesinden momentum dönüş sinyali"),
    TREND_CONTINUATION("Trend Devamı", "Yükseliş trendinde sağlıklı geri çekilme"),
    OVEREXTENDED("Aşırı Uzamış", "Yükseliş gerçekleşmiş, kovalama riski yüksek"),
    WEAK_STRUCTURE("Zayıf Yapı", "Düşüş baskısı veya dağıtım görünümü")
}

data class PreBreakoutCatalyst(
    val title: String,
    val detail: String,
    val isPositive: Boolean
)

data class PreBreakoutSetup(
    val readinessScore: Int,
    val stage: BreakoutStage,
    val breakoutTriggerPrice: Double,
    val breakoutDistancePct: Double,
    val bollingerBandwidthPct: Double,
    val isSqueezeActive: Boolean,
    val obvAccumulationDetected: Boolean,
    val bullishDivergenceDetected: Boolean,
    val macdTurningUp: Boolean,
    val emaConvergingBullish: Boolean,
    val relativeStrengthVsBist100Pct: Double?,
    val catalysts: List<PreBreakoutCatalyst>,
    val executionSteps: List<String>
)

enum class DailyVerdict(val label: String) {
    TOP_PICK("GÜNÜN SEÇİMİ"),
    STRONG_DAILY("GÜNLÜK ALIM ADAYI"),
    WATCH("İZLEME"),
    AVOID("TEMKİNLİ / RİSKLİ")
}

data class DailyTradeSetup(
    val dailyScore: Int,
    val verdict: DailyVerdict,
    val entryLow: Double,
    val entryHigh: Double,
    val idealEntry: Double,
    val target1: Double,
    val target2: Double,
    val stopLoss: Double,
    val target1Pct: Double,
    val target2Pct: Double,
    val stopRiskPct: Double,
    val riskReward1: Double,
    val riskReward2: Double,
    val intradayAlphaVsBist100Pct: Double?,
    val reasons: List<String>,
    val dailyNote: String
)

data class StockAnalysis(
    val symbol: String,
    val displayName: String,
    val sector: BistSector,
    val timeframe: AnalysisTimeframe,
    val riskProfile: RiskProfile,
    val currentPrice: Double,
    val previousClose: Double,
    val changeAmount: Double,
    val changePercent: Double,
    val dayHigh: Double,
    val dayLow: Double,
    val volume: Long,
    val avgVolume20: Double,
    val turnoverTl: Double,
    val netMoneyFlowTl: Double,
    val fiveDayMoneyFlowTl: Double,
    val mfi14: Double,
    val candles: List<Candle>,
    val ema20Series: List<Double?>,
    val ema50Series: List<Double?>,
    val rsi14: Double,
    val macdLine: Double,
    val macdSignal: Double,
    val macdHistogram: Double,
    val bollingerUpper: Double,
    val bollingerMiddle: Double,
    val bollingerLower: Double,
    val atr14: Double,
    val score: Int,
    val action: SignalAction,
    val tradePlan: TradePlan,
    val levels: SupportResistanceLevels,
    val indicators: List<IndicatorReading>,
    val preBreakout: PreBreakoutSetup,
    val dailySetup: DailyTradeSetup,
    val summaryText: String,
    val lastUpdatedMillis: Long
)

data class MarketIndexQuote(
    val symbol: String,
    val name: String,
    val price: Double,
    val changeAmount: Double,
    val changePercent: Double,
    val ema20: Double? = null
) {
    val isBelowEma20: Boolean
        get() = ema20 != null && ema20 > 0.0 && price < ema20
}

enum class DepthSourceResolution(val label: String) {
    INTRADAY_1M("1dk Canlı Kademe"),
    INTRADAY_5M("5dk Seans Kademesi")
}

data class DepthLevel(
    val price: Double,
    val buyLots: Long,
    val sellLots: Long,
    val totalLots: Long,
    val totalTurnoverTl: Double,
    val tradeBarCount: Int,
    val isPoc: Boolean = false,
    val isCurrentPriceLevel: Boolean = false
)

data class MarketDepthProfile(
    val symbol: String,
    val currentPrice: Double,
    val tickStep: Double,
    val vwap: Double,
    val pocPrice: Double,
    val totalBuyLots: Long,
    val totalSellLots: Long,
    val totalLots: Long,
    val buyPressurePct: Double,
    val bidLevels: List<DepthLevel>,
    val askLevels: List<DepthLevel>,
    val ladderLevels: List<DepthLevel>,
    val resolution: DepthSourceResolution,
    val sampleBarCount: Int,
    val updatedAtMillis: Long
)

enum class PriceTickDirection {
    UP,
    DOWN,
    UNCHANGED
}

enum class MasterVerdict(val label: String, val shortHint: String) {
    STRONG_OPPORTUNITY("GÜÇLÜ FIRSAT", "Teknik, para akışı ve derinlik alım yönünde hizalı"),
    TACTICAL_BUY("KADEMELİ ALIM", "Destek ve VWAP civarı disiplinli kademeli giriş"),
    WAIT_CONFIRMATION("ONAY BEKLE", "Katmanlar karmaşık, kırılım veya alıcı teyidi beklenmeli"),
    HIGH_RISK_AVOID("RİSKLİ / UZAK DUR", "Satış baskısı veya zirve kovalama riski yüksek")
}

data class AnalysisPillar(
    val name: String,
    val score: Int,
    val metricSummary: String,
    val isBullish: Boolean
)

data class MasterDecisionReport(
    val symbol: String,
    val masterScore: Int,
    val verdict: MasterVerdict,
    val depthIncluded: Boolean,
    val fundamentalIncluded: Boolean = false,
    val macroNewsIncluded: Boolean = false,
    val activeLayerCount: Int = if (depthIncluded) 5 else 4,
    val totalLayerCount: Int = 7,
    val pillars: List<AnalysisPillar>,
    val refinedEntryLow: Double,
    val refinedEntryHigh: Double,
    val refinedTarget1: Double,
    val refinedTarget2: Double,
    val refinedStopLoss: Double,
    val refinedRiskReward: Double,
    val strongestBidWallPrice: Double?,
    val strongestAskWallPrice: Double?,
    val vwapPrice: Double?,
    val pocPrice: Double?,
    val buyerPressurePct: Double?,
    val forecastDirectionLabel: String = "Yatay / Seçici",
    val forecastExpectedMovePct: Double = 0.0,
    val forecastConfidencePct: Int = 55,
    val fundamentalCorrelationNote: String? = null,
    val keyConfirmations: List<String>,
    val riskWarnings: List<String>,
    val actionBriefing: String
)

enum class NewsSentiment(val label: String) {
    POSITIVE("Olumlu"),
    NEUTRAL("Nötr"),
    NEGATIVE("Olumsuz")
}

enum class NewsScope(val label: String) {
    TURKEY("Türkiye"),
    GLOBAL("Dünya"),
    COMPANY("Şirket")
}

enum class DisclosureCategory(val label: String) {
    GENERAL("Genel Haber"),
    SPK_KAP_REPORT("SPK / KAP Raporu"),
    PROFIT_LOSS("Bilanço / Kâr-Zarar"),
    BUSINESS_DEAL("İş Anlaşması / İhale")
}

data class MarketNewsItem(
    val title: String,
    val source: String,
    val publishedLabel: String,
    val link: String,
    val scope: NewsScope,
    val sentiment: NewsSentiment,
    val matchedKeywords: List<String> = emptyList(),
    val category: DisclosureCategory = DisclosureCategory.GENERAL
)

data class MacroQuote(
    val symbol: String,
    val label: String,
    val price: Double,
    val changePercent: Double,
    val unitSuffix: String = "",
    val isRiskGauge: Boolean = false
)

data class MacroAndNewsSnapshot(
    val usdTry: MacroQuote?,
    val eurTry: MacroQuote?,
    val goldOz: MacroQuote?,
    val brentOil: MacroQuote?,
    val sp500: MacroQuote?,
    val vix: MacroQuote?,
    val turkeyNews: List<MarketNewsItem>,
    val globalNews: List<MarketNewsItem>,
    val macroScore: Int,
    val turkeyNewsScore: Int,
    val globalNewsScore: Int,
    val macroRegimeLabel: String,
    val positiveFactors: List<String>,
    val negativeFactors: List<String>,
    val updatedAtMillis: Long
) {
    val allQuotes: List<MacroQuote>
        get() = listOfNotNull(usdTry, eurTry, goldOz, brentOil, sp500, vix)
}

data class CompanyFundamentals(
    val symbol: String,
    val companyName: String,
    val sector: BistSector,
    val bistTier: String,
    val isExporter: Boolean,
    val fiftyTwoWeekHigh: Double?,
    val fiftyTwoWeekLow: Double?,
    val fiftyTwoWeekPositionPct: Double?,
    val distanceFrom52wHighPct: Double?,
    val trailingPe: Double?,
    val priceToBook: Double?,
    val marketCapTl: Double?,
    val dividendYieldPct: Double?,
    val profitMarginPct: Double?,
    val returnOnEquityPct: Double?,
    val analystTargetPrice: Double?,
    val netIncomeTl: Double? = null,
    val totalRevenueTl: Double? = null,
    val revenueGrowthPct: Double? = null,
    val earningsGrowthPct: Double? = null,
    val ebitdaMarginPct: Double? = null,
    val debtToEquity: Double? = null,
    val spkKapScore: Int = 50,
    val spkStatusLabel: String = "SPK/KAP Nötr",
    val hasSpkWarning: Boolean = false,
    val financialHealthScore: Int = 50,
    val profitLossStatusLabel: String = "Bilanço Verisi Sınırlı",
    val isNetLossCompany: Boolean = false,
    val businessDealsScore: Int = 50,
    val businessDealsSummary: String = "Yeni iş anlaşması bildirimi yok",
    val spkKapReports: List<MarketNewsItem> = emptyList(),
    val businessDealNews: List<MarketNewsItem> = emptyList(),
    val companyNews: List<MarketNewsItem>,
    val companyNewsScore: Int,
    val fundamentalScore: Int,
    val positiveConditions: List<String>,
    val negativeConditions: List<String>,
    val updatedAtMillis: Long
)

enum class StabilityGrade(val label: String) {
    CONFIRMED_STABLE("İSTİKRARLI TEYİTLİ"),
    HIGH_CONVICTION("GÜÇLÜ FIRSAT"),
    EMERGING("GELİŞEN SİNYAL")
}

data class UpsideOpportunity(
    val symbol: String,
    val displayName: String,
    val sector: BistSector,
    val currentPrice: Double,
    val changePercent: Double,
    val entryLow: Double,
    val entryHigh: Double,
    val target1: Double,
    val target2: Double,
    val stopLoss: Double,
    val upsideTp1Pct: Double,
    val upsideTp2Pct: Double,
    val riskReward: Double,
    val masterScore: Int,
    val stabilityScore: Int,
    val stabilityGrade: StabilityGrade,
    val consecutiveConfirmations: Int,
    val alignedPillarCount: Int,
    val totalPillarCount: Int,
    val turnoverTl: Double,
    val netMoneyFlowTl: Double,
    val summaryReason: String,
    val detectedAtMillis: Long
)

enum class HighOpportunityFilter(val label: String) {
    ALL("Tümü (%3+)"),
    UPSIDE_5("%5+ Potansiyel"),
    UPSIDE_8("%8+ Yüksek"),
    UPSIDE_12("%12+ Süper"),
    IN_BUY_ZONE("Alım Bölgesinde")
}

data class HighOpportunityStock(
    val analysis: StockAnalysis,
    val symbol: String,
    val displayName: String,
    val sector: BistSector,
    val bistTier: String,
    val opportunityScore: Int,
    val badgeLabel: String,
    val currentPrice: Double,
    val changePercent: Double,
    val buyZoneLow: Double,
    val buyZoneHigh: Double,
    val target1: Double,
    val target2: Double,
    val stopLoss: Double,
    val upsideTp1Pct: Double,
    val upsideTp2Pct: Double,
    val riskReward: Double,
    val isInBuyZone: Boolean,
    val isSqueezeActive: Boolean,
    val masterScore: Int?,
    val netMoneyFlowTl: Double,
    val turnoverTl: Double,
    val highlights: List<String>,
    val finalDecision: SimpleVerdict = SimpleVerdict.AL
)

enum class AiTradeAction(val label: String) {
    STRONG_BUY("GÜÇLÜ AL"),
    BUY("KADEMELİ AL"),
    HOLD("BEKLE / NÖTR"),
    SELL("KADEMELİ SAT"),
    STRONG_SELL("GÜÇLÜ SAT");

    companion object {
        fun fromWire(value: String?): AiTradeAction {
            return when (value?.trim()?.uppercase()) {
                "STRONG_BUY", "GUCLU_AL", "GÜÇLÜ AL" -> STRONG_BUY
                "BUY", "AL", "KADEMELI_AL", "KADEMELİ AL" -> BUY
                "SELL", "SAT", "KADEMELI_SAT", "KADEMELİ SAT" -> SELL
                "STRONG_SELL", "GUCLU_SAT", "GÜÇLÜ SAT" -> STRONG_SELL
                else -> HOLD
            }
        }
    }
}

data class AiStockPrediction(
    val symbol: String,
    val action: AiTradeAction,
    val confidencePct: Int,
    val preBreakoutProbabilityPct: Int,
    val riskLevel: String,
    val horizonLabel: String,
    val expectedMovePct: Double,
    val entryLow: Double,
    val entryHigh: Double,
    val target1: Double,
    val target2: Double,
    val stopLoss: Double,
    val executiveSummary: String,
    val spkFinancialDealImpact: String,
    val bullishFactors: List<String>,
    val riskFactors: List<String>,
    val actionPlan: String,
    val dataLayersUsed: List<String>,
    val modelUsed: String,
    val generatedAtMillis: Long
)

sealed interface AiPredictionUiState {
    data object Idle : AiPredictionUiState
    data class CollectingData(val statusText: String) : AiPredictionUiState
    data class Analyzing(val statusText: String) : AiPredictionUiState
    data class Success(val prediction: AiStockPrediction) : AiPredictionUiState
    data class Error(val message: String) : AiPredictionUiState
}

data class AiPreBreakoutPick(
    val symbol: String,
    val displayName: String,
    val action: AiTradeAction,
    val preBreakoutScore: Int,
    val confidencePct: Int,
    val stageLabel: String,
    val currentPrice: Double,
    val triggerPrice: Double,
    val entryLow: Double,
    val entryHigh: Double,
    val target1: Double,
    val stopLoss: Double,
    val expectedUpsidePct: Double,
    val whyBeforeRally: String,
    val keyRisk: String
)

data class AiSellWarningItem(
    val symbol: String,
    val displayName: String,
    val action: AiTradeAction,
    val reason: String
)

data class AiPreBreakoutScanResult(
    val marketOutlook: String,
    val analyzedCandidateCount: Int,
    val dataLayersSummary: String,
    val topPreBreakoutPicks: List<AiPreBreakoutPick>,
    val sellWarnings: List<AiSellWarningItem>,
    val modelUsed: String,
    val generatedAtMillis: Long
)

sealed interface AiPreBreakoutUiState {
    data object Idle : AiPreBreakoutUiState
    data class CollectingData(val statusText: String) : AiPreBreakoutUiState
    data class Analyzing(val statusText: String) : AiPreBreakoutUiState
    data class Success(val result: AiPreBreakoutScanResult) : AiPreBreakoutUiState
    data class Error(val message: String) : AiPreBreakoutUiState
}

enum class SimpleVerdict(val label: String) {
    AL("AL"),
    BEKLE("BEKLE"),
    SAT("SAT")
}

enum class ConsensusAlignment(val label: String) {
    FULL_AGREEMENT("Tam Uyum"),
    PARTIAL_AGREEMENT("Güçlü Uyum"),
    CONFLICT_RESOLVED("Çelişkili sinyal")
}

data class FinalConsensusDecision(
    val action: SignalAction,
    val simpleDecision: SimpleVerdict,
    val hasSignalConflict: Boolean,
    val conflictBadge: String?,
    val consensusScore: Int,
    val finalScore100: Int,
    val confidencePct: Int,
    val sourceBadge: String,
    val alignment: ConsensusAlignment,
    val alignmentSummary: String,
    val technicalLabel: String,
    val masterLabel: String?,
    val aiLabel: String?,
    val includesAi: Boolean,
    val vetoReason: String? = null
) {
    val isVetoed: Boolean
        get() = vetoReason != null

    val isOpportunity: Boolean
        get() = simpleDecision == SimpleVerdict.AL &&
            finalScore100 > 75 &&
            !isVetoed
}




