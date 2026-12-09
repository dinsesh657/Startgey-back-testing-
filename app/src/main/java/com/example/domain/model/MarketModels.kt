package com.example.domain.model

enum class AssetClass(val displayName: String, val is24x7: Boolean) {
    CRYPTO("Crypto", true),
    INDIAN_MARKETS("Indian Markets", false),
    COMMODITIES("Commodities", false),
    INTERNATIONAL("International Markets", false)
}

enum class Timeframe(
    val code: String,
    val displayName: String,
    val minutes: Int,
    val barsPerYear: Double
) {
    M1("1m", "1 Minute", 1, 252.0 * 390.0),
    M3("3m", "3 Minutes", 3, 252.0 * 130.0),
    M5("5m", "5 Minutes", 5, 252.0 * 78.0),
    M15("15m", "15 Minutes", 15, 252.0 * 26.0),
    M30("30m", "30 Minutes", 30, 252.0 * 13.0),
    H1("1h", "1 Hour", 60, 252.0 * 6.5),
    H4("4h", "4 Hours", 240, 252.0 * 2.0),
    D1("1d", "Daily", 1440, 252.0);

    companion object {
        fun fromCode(code: String): Timeframe =
            entries.firstOrNull { it.code.equals(code.trim(), ignoreCase = true) } ?: H1
    }
}

enum class DataRequirement(val displayName: String, val missingExplanation: String) {
    OHLC("OHLC Candles", "Requires Open, High, Low, Close price data."),
    OHLCV("OHLCV + Volume", "Requires valid non-zero volume column alongside OHLC."),
    ORDER_FLOW_DELTA(
        "Order-Flow Delta / Bid-Ask",
        "Requires trade-level Delta or Bid/Ask Volume columns. Ordinary candle volume is never substituted."
    ),
    FOOTPRINT(
        "Footprint Aggressor Data",
        "Requires trade-level price and aggressor-side (Ask/Bid) footprint data."
    ),
    ORDER_BOOK(
        "Order-Book L2 Snapshots",
        "Requires historical Order Book depth snapshots."
    ),
    OPTIONS_CHAIN(
        "Options Chain & IV/Greeks",
        "Requires historical options chain, implied volatility (IV), and Greeks data."
    )
}

enum class TradingSession(val displayName: String, val description: String) {
    ASIAN("Asian Session", "Tokyo / Singapore (00:00–08:00 UTC)"),
    LONDON("London Session", "European Open & Core (07:00–16:00 UTC)"),
    NEW_YORK("New York Session", "US Cash & Futures (13:00–21:00 UTC)"),
    LONDON_NY_OVERLAP("London / NY Overlap", "Peak Liquidity Window (13:00–16:00 UTC)"),
    INDIAN_OPEN("Indian Market Opening", "NSE/BSE Opening Drive (09:15–10:30 IST)"),
    INDIAN_CLOSE("Indian Market Closing", "NSE/BSE Closing Session (14:15–15:30 IST)"),
    OFF_HOURS("Extended / Off-Hours", "Low-liquidity or non-primary session window")
}

enum class MarketRegime(val displayName: String, val shortLabel: String) {
    STRONG_UPTREND("Strong Uptrend", "Strong Up"),
    WEAK_UPTREND("Weak Uptrend", "Weak Up"),
    STRONG_DOWNTREND("Strong Downtrend", "Strong Down"),
    WEAK_DOWNTREND("Weak Downtrend", "Weak Down"),
    SIDEWAYS_MARKET("Sideways Market", "Sideways"),
    HIGH_VOLATILITY("High Volatility", "High Vol"),
    LOW_VOLATILITY("Low Volatility", "Low Vol"),
    VOLATILITY_EXPANSION("Volatility Expansion", "Vol Expand"),
    VOLATILITY_CONTRACTION("Volatility Contraction", "Vol Contract"),
    BREAKOUT_CONDITIONS("Breakout Conditions", "Breakout"),
    RANGE_CONDITIONS("Range Conditions", "Range"),
    TREND_REVERSAL_CONDITIONS("Trend Reversal Conditions", "Reversal")
}

data class Candle(
    val timestampMs: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Double,
    val bidVolume: Double? = null,
    val askVolume: Double? = null,
    val delta: Double? = null,
    val footprintImbalance: Double? = null,
    val orderBookImbalance: Double? = null,
    val impliedVol: Double? = null,
    val optionDelta: Double? = null
)

data class MarketDataset(
    val id: String,
    val name: String,
    val symbol: String,
    val assetClass: AssetClass,
    val timeframe: Timeframe,
    val source: String,
    val candles: List<Candle>,
    val isBundled: Boolean = false
) {
    val hasOhlc: Boolean
        get() = candles.isNotEmpty()

    val hasVolume: Boolean
        get() = candles.isNotEmpty() && candles.count { it.volume > 0.0 } >= (candles.size * 0.5)

    val hasOrderFlowDelta: Boolean
        get() = candles.isNotEmpty() && candles.any { it.delta != null || (it.bidVolume != null && it.askVolume != null) }

    val hasFootprint: Boolean
        get() = candles.isNotEmpty() && candles.any { it.footprintImbalance != null }

    val hasOrderBook: Boolean
        get() = candles.isNotEmpty() && candles.any { it.orderBookImbalance != null }

    val hasOptionsChain: Boolean
        get() = candles.isNotEmpty() && candles.any { it.impliedVol != null && it.optionDelta != null }

    fun supports(requirement: DataRequirement): Boolean = when (requirement) {
        DataRequirement.OHLC -> hasOhlc
        DataRequirement.OHLCV -> hasVolume
        DataRequirement.ORDER_FLOW_DELTA -> hasOrderFlowDelta
        DataRequirement.FOOTPRINT -> hasFootprint
        DataRequirement.ORDER_BOOK -> hasOrderBook
        DataRequirement.OPTIONS_CHAIN -> hasOptionsChain
    }

    fun missingReason(requirement: DataRequirement): String? =
        if (supports(requirement)) null else requirement.missingExplanation
}

data class MarketRegimeConfig(
    val adxStrongThreshold: Double = 25.0,
    val adxWeakThreshold: Double = 18.0,
    val highVolPercentile: Double = 0.75,
    val lowVolPercentile: Double = 0.25,
    val squeezePercentile: Double = 0.25,
    val expansionSlopeFactor: Double = 1.25,
    val breakoutLookback: Int = 20,
    val emaFastPeriod: Int = 20,
    val emaSlowPeriod: Int = 50
)

data class BarRegimeLabel(
    val barIndex: Int,
    val primaryTrendRegime: MarketRegime,
    val volatilityRegime: MarketRegime,
    val tags: Set<MarketRegime>,
    val adx: Double,
    val atrPercent: Double,
    val bandWidth: Double
)
