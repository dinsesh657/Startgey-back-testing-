package com.example.engine.regime

import com.example.domain.model.AssetClass
import com.example.domain.model.BarRegimeLabel
import com.example.domain.model.Candle
import com.example.domain.model.MarketRegime
import com.example.domain.model.MarketRegimeConfig
import com.example.domain.model.TradingSession
import com.example.engine.indicators.Indicators
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.math.abs

object MarketConditionClassifier {

    fun classifySeries(
        candles: List<Candle>,
        config: MarketRegimeConfig = MarketRegimeConfig()
    ): List<BarRegimeLabel> {
        val n = candles.size
        if (n == 0) return emptyList()

        val closes = DoubleArray(n) { candles[it].close }
        val emaFast = Indicators.ema(closes, config.emaFastPeriod)
        val emaSlow = Indicators.ema(closes, config.emaSlowPeriod)
        val adxRes = Indicators.adx(candles, 14)
        val atrArr = Indicators.atr(candles, 14)
        val bb = Indicators.bollingerBands(closes, 20, 2.0)
        val donchian = Indicators.donchian(candles, config.breakoutLookback)

        val atrPctArr = DoubleArray(n) { i ->
            val a = atrArr[i]
            val c = closes[i]
            if (a.isNaN() || c <= 0.0) Double.NaN else (a / c) * 100.0
        }

        val labels = ArrayList<BarRegimeLabel>(n)
        for (i in 0 until n) {
            val adxVal = if (adxRes.adx[i].isNaN()) 15.0 else adxRes.adx[i]
            val pDi = if (adxRes.plusDi[i].isNaN()) 20.0 else adxRes.plusDi[i]
            val mDi = if (adxRes.minusDi[i].isNaN()) 20.0 else adxRes.minusDi[i]
            val fast = emaFast[i]
            val slow = emaSlow[i]
            val fastPrev = if (i >= 3 && !emaFast[i - 3].isNaN()) emaFast[i - 3] else fast
            val emaSlopeUp = !fast.isNaN() && !fastPrev.isNaN() && fast > fastPrev
            val emaSlopeDown = !fast.isNaN() && !fastPrev.isNaN() && fast < fastPrev
            val bullishAlign = (!fast.isNaN() && !slow.isNaN() && fast > slow) || (pDi > mDi && emaSlopeUp)
            val bearishAlign = (!fast.isNaN() && !slow.isNaN() && fast < slow) || (mDi > pDi && emaSlopeDown)

            val primaryTrend = when {
                adxVal >= config.adxStrongThreshold && bullishAlign && closes[i] >= (if (fast.isNaN()) closes[i] else fast * 0.995) ->
                    MarketRegime.STRONG_UPTREND
                adxVal >= config.adxWeakThreshold && bullishAlign ->
                    MarketRegime.WEAK_UPTREND
                adxVal >= config.adxStrongThreshold && bearishAlign && closes[i] <= (if (fast.isNaN()) closes[i] else fast * 1.005) ->
                    MarketRegime.STRONG_DOWNTREND
                adxVal >= config.adxWeakThreshold && bearishAlign ->
                    MarketRegime.WEAK_DOWNTREND
                else ->
                    MarketRegime.SIDEWAYS_MARKET
            }

            // Rolling percentile rank over past 50 bars (causal, zero look-ahead)
            val lookbackStart = (i - 50).coerceAtLeast(0)
            val atrWindow = (lookbackStart..i).mapNotNull { idx ->
                atrPctArr[idx].takeIf { !it.isNaN() }
            }.sorted()
            val curAtrPct = if (atrPctArr[i].isNaN()) 0.5 else atrPctArr[i]
            val atrRank = if (atrWindow.size >= 5) {
                val below = atrWindow.count { it <= curAtrPct }
                below.toDouble() / atrWindow.size.toDouble()
            } else 0.5

            val bwWindow = (lookbackStart..i).mapNotNull { idx ->
                bb.bandWidth[idx].takeIf { !it.isNaN() }
            }.sorted()
            val curBw = if (bb.bandWidth[i].isNaN()) 0.02 else bb.bandWidth[i]
            val bwRank = if (bwWindow.size >= 5) {
                val below = bwWindow.count { it <= curBw }
                below.toDouble() / bwWindow.size.toDouble()
            } else 0.5

            val volRegime = when {
                atrRank >= config.highVolPercentile -> MarketRegime.HIGH_VOLATILITY
                atrRank <= config.lowVolPercentile -> MarketRegime.LOW_VOLATILITY
                else -> if (curAtrPct > (atrWindow.getOrNull(atrWindow.size / 2) ?: curAtrPct)) {
                    MarketRegime.HIGH_VOLATILITY
                } else {
                    MarketRegime.LOW_VOLATILITY
                }
            }

            val tags = linkedSetOf(primaryTrend, volRegime)

            // Volatility Expansion vs Contraction
            val prevAtr = if (i >= 5 && !atrPctArr[i - 5].isNaN()) atrPctArr[i - 5] else curAtrPct
            if (curAtrPct >= prevAtr * config.expansionSlopeFactor && curAtrPct > 0.0) {
                tags.add(MarketRegime.VOLATILITY_EXPANSION)
            }
            if (bwRank <= config.squeezePercentile || curAtrPct < prevAtr * 0.85) {
                tags.add(MarketRegime.VOLATILITY_CONTRACTION)
            }

            // Breakout vs Range Conditions
            val prevDonHigh = if (i >= 1 && !donchian.upper[i - 1].isNaN()) donchian.upper[i - 1] else Double.NaN
            val prevDonLow = if (i >= 1 && !donchian.lower[i - 1].isNaN()) donchian.lower[i - 1] else Double.NaN
            val isBreakout = (!prevDonHigh.isNaN() && closes[i] > prevDonHigh) ||
                (!prevDonLow.isNaN() && closes[i] < prevDonLow)
            if (isBreakout) {
                tags.add(MarketRegime.BREAKOUT_CONDITIONS)
            }
            if (primaryTrend == MarketRegime.SIDEWAYS_MARKET || (adxVal < config.adxWeakThreshold && !isBreakout)) {
                tags.add(MarketRegime.RANGE_CONDITIONS)
            }

            // Trend Reversal Conditions: DI cross or fast/slow cross or extended distance snapping back
            val diCross = i >= 1 && !adxRes.plusDi[i - 1].isNaN() && !adxRes.minusDi[i - 1].isNaN() &&
                ((adxRes.plusDi[i] > adxRes.minusDi[i] && adxRes.plusDi[i - 1] <= adxRes.minusDi[i - 1]) ||
                    (adxRes.minusDi[i] > adxRes.plusDi[i] && adxRes.minusDi[i - 1] <= adxRes.plusDi[i - 1]))
            val emaCross = i >= 1 && !fast.isNaN() && !slow.isNaN() && !emaFast[i - 1].isNaN() && !emaSlow[i - 1].isNaN() &&
                ((fast > slow && emaFast[i - 1] <= emaSlow[i - 1]) ||
                    (fast < slow && emaFast[i - 1] >= emaSlow[i - 1]))
            val extremeSnap = i >= 2 && !bb.upper[i - 1].isNaN() && !bb.lower[i - 1].isNaN() &&
                ((candles[i - 1].high > bb.upper[i - 1] && candles[i].close < candles[i - 1].close && closes[i] < bb.upper[i]) ||
                    (candles[i - 1].low < bb.lower[i - 1] && candles[i].close > candles[i - 1].close && closes[i] > bb.lower[i]))
            if (diCross || emaCross || extremeSnap) {
                tags.add(MarketRegime.TREND_REVERSAL_CONDITIONS)
            }

            labels.add(
                BarRegimeLabel(
                    barIndex = i,
                    primaryTrendRegime = primaryTrend,
                    volatilityRegime = volRegime,
                    tags = tags,
                    adx = adxVal,
                    atrPercent = curAtrPct,
                    bandWidth = curBw
                )
            )
        }
        return labels
    }
}

object SessionClassifier {
    private val IST = ZoneId.of("Asia/Kolkata")
    private val LONDON = ZoneId.of("Europe/London")
    private val NEW_YORK = ZoneId.of("America/New_York")

    // Common NSE/NYSE fixed holidays (MM-DD) for exchange-calendar awareness
    private val HOLIDAY_MONTH_DAY = setOf("01-01", "01-26", "05-01", "08-15", "10-02", "12-25")

    fun isMarketOpen(timestampMs: Long, assetClass: AssetClass): Boolean {
        if (assetClass.is24x7) return true
        val instant = Instant.ofEpochMilli(timestampMs)
        val zone = when (assetClass) {
            AssetClass.INDIAN_MARKETS -> IST
            AssetClass.INTERNATIONAL, AssetClass.COMMODITIES -> NEW_YORK
            AssetClass.CRYPTO -> ZoneOffset.UTC
        }
        val zdt = instant.atZone(zone)
        if (zdt.dayOfWeek == DayOfWeek.SATURDAY || zdt.dayOfWeek == DayOfWeek.SUNDAY) return false
        val mmdd = "%02d-%02d".format(zdt.monthValue, zdt.dayOfMonth)
        return mmdd !in HOLIDAY_MONTH_DAY
    }

    fun classifySession(timestampMs: Long, assetClass: AssetClass): TradingSession {
        val instant = Instant.ofEpochMilli(timestampMs)
        if (assetClass == AssetClass.INDIAN_MARKETS) {
            val istTime = instant.atZone(IST)
            val mins = istTime.hour * 60 + istTime.minute
            return when {
                mins in (9 * 60 + 15)..(10 * 60 + 30) -> TradingSession.INDIAN_OPEN
                mins in (14 * 60 + 15)..(15 * 60 + 30) -> TradingSession.INDIAN_CLOSE
                mins in (10 * 60 + 31)..(14 * 60 + 14) -> TradingSession.ASIAN
                else -> TradingSession.OFF_HOURS
            }
        }

        val utcTime = instant.atZone(ZoneOffset.UTC)
        val utcHour = utcTime.hour
        val nyHour = instant.atZone(NEW_YORK).hour
        val lonHour = instant.atZone(LONDON).hour

        return when {
            utcHour in 13..15 -> TradingSession.LONDON_NY_OVERLAP
            lonHour in 8..16 -> TradingSession.LONDON
            nyHour in 9..16 -> TradingSession.NEW_YORK
            utcHour in 0..7 -> TradingSession.ASIAN
            else -> TradingSession.OFF_HOURS
        }
    }
}
