package com.example.engine.strategy

import com.example.domain.model.Candle
import com.example.domain.model.DataRequirement
import com.example.domain.model.MarketRegime
import com.example.domain.model.SignalType
import com.example.domain.model.StrategyCategory
import com.example.domain.model.StrategySignal
import com.example.domain.model.Timeframe
import com.example.engine.indicators.Indicators
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

object PriceActionStrategies {

    fun all(): List<TradingStrategy> = listOf(
        supportResistanceBounce(),
        supportResistanceBreakout(),
        breakoutRetest(),
        trendlineBreakout(),
        trendlineBounce(),
        supplyDemand(),
        priceActionPullback(),
        rangeTrading(),
        candlestickReversal()
    )

    private fun supportResistanceBounce() = RuleDrivenStrategy(
        id = "pa_sr_bounce",
        name = "Support Resistance Bounce",
        category = StrategyCategory.PRICE_ACTION,
        description = "Buys bullish rejections off rolling structural support and shorts bearish rejections off rolling resistance.",
        entryConditions = "Price touches rolling Support/Resistance zone within tolerance and closes with rejection wick.",
        exitConditions = "Opposite S/R touch or Stop Loss / Take Profit hit.",
        stopLossRules = "Placed below support / above resistance using configured SL%.",
        takeProfitRules = "Targeted at opposing S/R level or configured TP%.",
        defaultParams = mapOf("lookback" to 24.0, "zoneTolPct" to 0.45),
        defaultStopLossPct = 1.8,
        defaultTakeProfitPct = 3.6,
        requiredData = DataRequirement.OHLC,
        longConditions = "Low <= rollingSupport * (1 + tol) AND Close > Open AND Close > midpoint",
        shortConditions = "High >= rollingResistance * (1 - tol) AND Close < Open AND Close < midpoint",
        marketRegimeCompatibility = listOf(MarketRegime.SIDEWAYS_MARKET, MarketRegime.RANGE_CONDITIONS, MarketRegime.LOW_VOLATILITY)
    ) { candles, rule ->
        val lb = rule.intParam("lookback", 24)
        val tol = rule.param("zoneTolPct", 0.45) / 100.0
        val out = MutableList(candles.size) { StrategySignal() }
        for (i in lb until candles.size) {
            var sup = Double.MAX_VALUE
            var res = -Double.MAX_VALUE
            for (j in (i - lb) until i) {
                if (candles[j].low < sup) sup = candles[j].low
                if (candles[j].high > res) res = candles[j].high
            }
            val c = candles[i]
            val mid = (c.high + c.low) * 0.5
            if (c.low <= sup * (1.0 + tol) && c.close > c.open && c.close > mid) {
                out[i] = StrategySignal(SignalType.ENTER_LONG)
            } else if (c.high >= res * (1.0 - tol) && c.close < c.open && c.close < mid) {
                out[i] = StrategySignal(SignalType.ENTER_SHORT)
            }
        }
        out
    }

    private fun supportResistanceBreakout() = RuleDrivenStrategy(
        id = "pa_sr_breakout",
        name = "Support Resistance Breakout",
        category = StrategyCategory.PRICE_ACTION,
        description = "Trades clean candle closes above rolling resistance or below rolling support.",
        entryConditions = "Close breaks beyond N-bar high/low with strong body ratio.",
        exitConditions = "Opposite breakout or SL/TP trigger.",
        stopLossRules = "Back inside broken level or configured SL%.",
        takeProfitRules = "2.0x risk projection or configured TP%.",
        defaultParams = mapOf("lookback" to 20.0, "minBodyRatio" to 0.45),
        defaultStopLossPct = 2.0,
        defaultTakeProfitPct = 4.5,
        requiredData = DataRequirement.OHLC,
        longConditions = "Close[i] > max(High[i-N..i-1]) AND body/range >= minBodyRatio",
        shortConditions = "Close[i] < min(Low[i-N..i-1]) AND body/range >= minBodyRatio",
        marketRegimeCompatibility = listOf(MarketRegime.BREAKOUT_CONDITIONS, MarketRegime.STRONG_UPTREND, MarketRegime.STRONG_DOWNTREND)
    ) { candles, rule ->
        val lb = rule.intParam("lookback", 20)
        val minBody = rule.param("minBodyRatio", 0.45)
        val out = MutableList(candles.size) { StrategySignal() }
        for (i in lb until candles.size) {
            var sup = Double.MAX_VALUE
            var res = -Double.MAX_VALUE
            for (j in (i - lb) until i) {
                if (candles[j].low < sup) sup = candles[j].low
                if (candles[j].high > res) res = candles[j].high
            }
            val c = candles[i]
            val range = (c.high - c.low).coerceAtLeast(1e-9)
            val bodyRatio = abs(c.close - c.open) / range
            if (c.close > res && c.close > c.open && bodyRatio >= minBody) {
                out[i] = StrategySignal(SignalType.ENTER_LONG)
            } else if (c.close < sup && c.close < c.open && bodyRatio >= minBody) {
                out[i] = StrategySignal(SignalType.ENTER_SHORT)
            }
        }
        out
    }

    private fun breakoutRetest() = RuleDrivenStrategy(
        id = "pa_breakout_retest",
        name = "Breakout Retest",
        category = StrategyCategory.PRICE_ACTION,
        description = "Waits for a structural level breakout and enters on the subsequent pullback retest confirmation.",
        entryConditions = "Prior breakout within M bars followed by retest of broken level and resumption close.",
        exitConditions = "Failure back across broken level or TP.",
        stopLossRules = "Below retest swing low / above retest swing high.",
        takeProfitRules = "2.5R or configured TP%.",
        defaultParams = mapOf("lookback" to 20.0, "retestWindow" to 6.0),
        defaultStopLossPct = 1.75,
        defaultTakeProfitPct = 4.2,
        requiredData = DataRequirement.OHLC,
        longConditions = "Recent breakout > res, Low dips near res, Close finishes > Open & > res",
        shortConditions = "Recent breakdown < sup, High pops near sup, Close finishes < Open & < sup",
        marketRegimeCompatibility = listOf(MarketRegime.BREAKOUT_CONDITIONS, MarketRegime.WEAK_UPTREND, MarketRegime.WEAK_DOWNTREND)
    ) { candles, rule ->
        val lb = rule.intParam("lookback", 20)
        val rw = rule.intParam("retestWindow", 6)
        val out = MutableList(candles.size) { StrategySignal() }
        var lastUpBreakBar = -999
        var lastUpLevel = 0.0
        var lastDnBreakBar = -999
        var lastDnLevel = 0.0
        for (i in lb until candles.size) {
            var sup = Double.MAX_VALUE
            var res = -Double.MAX_VALUE
            for (j in (i - lb) until i) {
                if (candles[j].low < sup) sup = candles[j].low
                if (candles[j].high > res) res = candles[j].high
            }
            val c = candles[i]
            if (c.close > res) {
                lastUpBreakBar = i
                lastUpLevel = res
            } else if (i - lastUpBreakBar in 1..rw && c.low <= lastUpLevel * 1.003 && c.close > lastUpLevel && c.close > c.open) {
                out[i] = StrategySignal(SignalType.ENTER_LONG)
                lastUpBreakBar = -999
            }
            if (c.close < sup) {
                lastDnBreakBar = i
                lastDnLevel = sup
            } else if (i - lastDnBreakBar in 1..rw && c.high >= lastDnLevel * 0.997 && c.close < lastDnLevel && c.close < c.open) {
                out[i] = StrategySignal(SignalType.ENTER_SHORT)
                lastDnBreakBar = -999
            }
        }
        out
    }

    private fun trendlineBreakout() = RuleDrivenStrategy(
        id = "pa_trendline_breakout",
        name = "Trendline Breakout",
        category = StrategyCategory.PRICE_ACTION,
        description = "Projects linear regression resistance/support trendlines over rolling highs/lows and enters on decisive break.",
        entryConditions = "Close crosses projected upper downward trendline or lower upward trendline.",
        exitConditions = "Opposite trendline break or SL/TP.",
        stopLossRules = "Opposite side of trendline + SL%.",
        takeProfitRules = "Configured TP%.",
        defaultParams = mapOf("window" to 24.0, "bufferPct" to 0.2),
        defaultStopLossPct = 2.0,
        defaultTakeProfitPct = 4.5,
        requiredData = DataRequirement.OHLC,
        longConditions = "Rolling high slope < 0 AND Close crosses above projected resistance line",
        shortConditions = "Rolling low slope > 0 AND Close crosses below projected support line",
        marketRegimeCompatibility = listOf(MarketRegime.TREND_REVERSAL_CONDITIONS, MarketRegime.BREAKOUT_CONDITIONS)
    ) { candles, rule ->
        val w = rule.intParam("window", 24).coerceAtLeast(6)
        val buf = rule.param("bufferPct", 0.2) / 100.0
        val out = MutableList(candles.size) { StrategySignal() }
        for (i in w until candles.size) {
            val half = w / 2
            var h1 = -Double.MAX_VALUE; var h2 = -Double.MAX_VALUE
            var l1 = Double.MAX_VALUE; var l2 = Double.MAX_VALUE
            for (j in (i - w) until (i - half)) {
                h1 = max(h1, candles[j].high)
                l1 = min(l1, candles[j].low)
            }
            for (j in (i - half) until i) {
                h2 = max(h2, candles[j].high)
                l2 = min(l2, candles[j].low)
            }
            val projRes = h2 + (h2 - h1) / half.toDouble()
            val projSup = l2 + (l2 - l1) / half.toDouble()
            val c = candles[i]
            val prev = candles[i - 1]
            if (h2 < h1 && prev.close <= projRes && c.close > projRes * (1.0 + buf)) {
                out[i] = StrategySignal(SignalType.ENTER_LONG)
            } else if (l2 > l1 && prev.close >= projSup && c.close < projSup * (1.0 - buf)) {
                out[i] = StrategySignal(SignalType.ENTER_SHORT)
            }
        }
        out
    }

    private fun trendlineBounce() = RuleDrivenStrategy(
        id = "pa_trendline_bounce",
        name = "Trendline Bounce",
        category = StrategyCategory.PRICE_ACTION,
        description = "Enters in trend direction when price touches an ascending support or descending resistance trendline.",
        entryConditions = "Rising lows / falling highs channel touch with rejection candle.",
        exitConditions = "Trendline break or TP.",
        stopLossRules = "Below ascending trendline / above descending trendline.",
        takeProfitRules = "2.2R target.",
        defaultParams = mapOf("window" to 24.0, "tolPct" to 0.35),
        defaultStopLossPct = 1.6,
        defaultTakeProfitPct = 3.5,
        requiredData = DataRequirement.OHLC,
        longConditions = "Ascending low trendline, Low <= projectedSupport*(1+tol) AND bullish close",
        shortConditions = "Descending high trendline, High >= projectedResistance*(1-tol) AND bearish close",
        marketRegimeCompatibility = listOf(MarketRegime.STRONG_UPTREND, MarketRegime.WEAK_UPTREND, MarketRegime.STRONG_DOWNTREND)
    ) { candles, rule ->
        val w = rule.intParam("window", 24).coerceAtLeast(6)
        val tol = rule.param("tolPct", 0.35) / 100.0
        val out = MutableList(candles.size) { StrategySignal() }
        for (i in w until candles.size) {
            val half = w / 2
            var h1 = -Double.MAX_VALUE; var h2 = -Double.MAX_VALUE
            var l1 = Double.MAX_VALUE; var l2 = Double.MAX_VALUE
            for (j in (i - w) until (i - half)) {
                h1 = max(h1, candles[j].high)
                l1 = min(l1, candles[j].low)
            }
            for (j in (i - half) until i) {
                h2 = max(h2, candles[j].high)
                l2 = min(l2, candles[j].low)
            }
            val projSup = l2 + (l2 - l1) / half.toDouble()
            val projRes = h2 + (h2 - h1) / half.toDouble()
            val c = candles[i]
            if (l2 > l1 && c.low <= projSup * (1.0 + tol) && c.close > projSup && c.close > c.open) {
                out[i] = StrategySignal(SignalType.ENTER_LONG)
            } else if (h2 < h1 && c.high >= projRes * (1.0 - tol) && c.close < projRes && c.close < c.open) {
                out[i] = StrategySignal(SignalType.ENTER_SHORT)
            }
        }
        out
    }

    private fun supplyDemand() = RuleDrivenStrategy(
        id = "pa_supply_demand",
        name = "Supply Demand",
        category = StrategyCategory.PRICE_ACTION,
        description = "Identifies base candles preceding impulsive ATR expansions as Supply/Demand zones and trades the return.",
        entryConditions = "Price revisits unmitigated Supply or Demand zone created by >1.8x ATR impulse.",
        exitConditions = "Zone invalidation or TP.",
        stopLossRules = "Beyond distal edge of Supply/Demand zone.",
        takeProfitRules = "2.5R or opposing zone.",
        defaultParams = mapOf("atrPeriod" to 14.0, "impulseMult" to 1.8),
        defaultStopLossPct = 1.8,
        defaultTakeProfitPct = 4.5,
        requiredData = DataRequirement.OHLC,
        longConditions = "Price enters recent Demand zone [low, high] and closes bullish",
        shortConditions = "Price enters recent Supply zone [low, high] and closes bearish",
        marketRegimeCompatibility = listOf(MarketRegime.RANGE_CONDITIONS, MarketRegime.WEAK_UPTREND, MarketRegime.WEAK_DOWNTREND)
    ) { candles, rule ->
        val atrPeriod = rule.intParam("atrPeriod", 14)
        val imp = rule.param("impulseMult", 1.8)
        val atrArr = Indicators.atr(candles, atrPeriod)
        val out = MutableList(candles.size) { StrategySignal() }
        var demLow = Double.NaN; var demHigh = Double.NaN
        var supLow = Double.NaN; var supHigh = Double.NaN
        for (i in (atrPeriod + 2) until candles.size) {
            val a = atrArr[i - 1]
            if (!a.isNaN()) {
                val prev = candles[i - 1]
                val body = prev.close - prev.open
                if (body > imp * a) {
                    demLow = candles[i - 2].low
                    demHigh = candles[i - 2].high
                } else if (-body > imp * a) {
                    supLow = candles[i - 2].low
                    supHigh = candles[i - 2].high
                }
            }
            val c = candles[i]
            if (!demLow.isNaN() && c.low <= demHigh && c.close >= demLow && c.close > c.open) {
                out[i] = StrategySignal(SignalType.ENTER_LONG)
                demLow = Double.NaN
            } else if (!supLow.isNaN() && c.high >= supLow && c.close <= supHigh && c.close < c.open) {
                out[i] = StrategySignal(SignalType.ENTER_SHORT)
                supLow = Double.NaN
            }
        }
        out
    }

    private fun priceActionPullback() = RuleDrivenStrategy(
        id = "pa_pullback",
        name = "Price Action Pullback",
        category = StrategyCategory.PRICE_ACTION,
        description = "Trades multi-bar pullbacks against a prevailing EMA trend followed by a momentum resumption bar.",
        entryConditions = "2+ counter-trend bars inside trend followed by strong resumption close.",
        exitConditions = "Trend reversal or SL/TP.",
        stopLossRules = "Pullback swing extreme.",
        takeProfitRules = "2.2x risk.",
        defaultParams = mapOf("trendEma" to 50.0, "pullbackBars" to 2.0),
        defaultStopLossPct = 1.8,
        defaultTakeProfitPct = 4.0,
        requiredData = DataRequirement.OHLC,
        longConditions = "Close > EMA(50), prior N bars bearish, current bar closes > prior High",
        shortConditions = "Close < EMA(50), prior N bars bullish, current bar closes < prior Low",
        marketRegimeCompatibility = listOf(MarketRegime.STRONG_UPTREND, MarketRegime.WEAK_UPTREND, MarketRegime.STRONG_DOWNTREND)
    ) { candles, rule ->
        val emaLen = rule.intParam("trendEma", 50)
        val pbBars = rule.intParam("pullbackBars", 2)
        val closes = DoubleArray(candles.size) { candles[it].close }
        val ema = Indicators.ema(closes, emaLen)
        val out = MutableList(candles.size) { StrategySignal() }
        for (i in max(emaLen, pbBars + 1) until candles.size) {
            val e = ema[i]
            if (e.isNaN()) continue
            val allBearPullback = (1..pbBars).all { k -> candles[i - k].close < candles[i - k].open }
            val allBullPullback = (1..pbBars).all { k -> candles[i - k].close > candles[i - k].open }
            val c = candles[i]
            if (c.close > e && allBearPullback && c.close > candles[i - 1].high) {
                out[i] = StrategySignal(SignalType.ENTER_LONG)
            } else if (c.close < e && allBullPullback && c.close < candles[i - 1].low) {
                out[i] = StrategySignal(SignalType.ENTER_SHORT)
            }
        }
        out
    }

    private fun rangeTrading() = RuleDrivenStrategy(
        id = "pa_range_trading",
        name = "Range Trading",
        category = StrategyCategory.PRICE_ACTION,
        description = "Buys bottom quartile and sells top quartile when ADX confirms a non-trending range.",
        entryConditions = "ADX < threshold AND Close enters bottom/top 20% of N-bar range.",
        exitConditions = "Mid-range reversion or breakout stop.",
        stopLossRules = "Outside range boundary.",
        takeProfitRules = "Opposing range quartile.",
        defaultParams = mapOf("lookback" to 25.0, "adxCap" to 22.0),
        defaultStopLossPct = 1.5,
        defaultTakeProfitPct = 2.8,
        requiredData = DataRequirement.OHLC,
        longConditions = "ADX < adxCap AND Close <= rangeLow + 0.2*rangeSpan AND Close > Open",
        shortConditions = "ADX < adxCap AND Close >= rangeHigh - 0.2*rangeSpan AND Close < Open",
        marketRegimeCompatibility = listOf(MarketRegime.SIDEWAYS_MARKET, MarketRegime.RANGE_CONDITIONS, MarketRegime.LOW_VOLATILITY)
    ) { candles, rule ->
        val lb = rule.intParam("lookback", 25)
        val adxCap = rule.param("adxCap", 22.0)
        val adx = Indicators.adx(candles, 14).adx
        val out = MutableList(candles.size) { StrategySignal() }
        for (i in max(lb, 30) until candles.size) {
            val a = adx[i]
            if (a.isNaN() || a >= adxCap) continue
            var hi = -Double.MAX_VALUE; var lo = Double.MAX_VALUE
            for (j in (i - lb) until i) {
                hi = max(hi, candles[j].high)
                lo = min(lo, candles[j].low)
            }
            val span = (hi - lo).coerceAtLeast(1e-9)
            val c = candles[i]
            if (c.close <= lo + 0.20 * span && c.close > c.open) {
                out[i] = StrategySignal(SignalType.ENTER_LONG)
            } else if (c.close >= hi - 0.20 * span && c.close < c.open) {
                out[i] = StrategySignal(SignalType.ENTER_SHORT)
            }
        }
        out
    }

    private fun candlestickReversal() = RuleDrivenStrategy(
        id = "pa_candlestick_reversal",
        name = "Candlestick Reversal",
        category = StrategyCategory.PRICE_ACTION,
        description = "Combines pin-bar wick rejection and engulfing confirmation after short directional swings.",
        entryConditions = "Rejection wick >= 2x body after 3-bar directional move.",
        exitConditions = "Opposing reversal candle or SL/TP.",
        stopLossRules = "Beyond pin-bar wick extreme.",
        takeProfitRules = "2.0R target.",
        defaultParams = mapOf("wickToBody" to 2.0, "trendBars" to 3.0),
        defaultStopLossPct = 1.6,
        defaultTakeProfitPct = 3.2,
        requiredData = DataRequirement.OHLC,
        longConditions = "Lower wick >= 2*body after 3 down closes",
        shortConditions = "Upper wick >= 2*body after 3 up closes",
        marketRegimeCompatibility = listOf(MarketRegime.TREND_REVERSAL_CONDITIONS, MarketRegime.RANGE_CONDITIONS)
    ) { candles, rule ->
        val mult = rule.param("wickToBody", 2.0)
        val tb = rule.intParam("trendBars", 3)
        val out = MutableList(candles.size) { StrategySignal() }
        for (i in tb until candles.size) {
            val c = candles[i]
            val body = abs(c.close - c.open).coerceAtLeast((c.high - c.low) * 0.05)
            val lowerWick = min(c.open, c.close) - c.low
            val upperWick = c.high - max(c.open, c.close)
            val priorDown = candles[i - 1].close < candles[i - tb].close
            val priorUp = candles[i - 1].close > candles[i - tb].close
            if (priorDown && lowerWick >= mult * body && c.close > c.open) {
                out[i] = StrategySignal(SignalType.ENTER_LONG)
            } else if (priorUp && upperWick >= mult * body && c.close < c.open) {
                out[i] = StrategySignal(SignalType.ENTER_SHORT)
            }
        }
        out
    }
}
