package com.example.engine.strategy

import com.example.domain.model.DataRequirement
import com.example.domain.model.MarketRegime
import com.example.domain.model.SignalType
import com.example.domain.model.StrategyCategory
import com.example.domain.model.StrategySignal
import com.example.engine.indicators.Indicators
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

object SmartMoneyStrategies {

    fun all(): List<TradingStrategy> = listOf(
        bos(), choch(), orderBlock(), breakerBlock(), mitigationBlock(),
        fairValueGap(), liquiditySweep(), equalHighsEqualLows(),
        premiumDiscount(), inducement(), displacement(), liquidityGrab()
    )

    private fun bos() = RuleDrivenStrategy(
        id = "smc_bos",
        name = "BOS",
        category = StrategyCategory.SMART_MONEY_CONCEPTS,
        description = "Break of Structure continuation: trades aligned structure breaks after swing formation.",
        entryConditions = "Candle closes decisively above recent swing high in uptrend or below swing low in downtrend.",
        exitConditions = "Opposing CHOCH / BOS or SL/TP.",
        stopLossRules = "Below latest higher low / above lower high.",
        takeProfitRules = "2.5R structural projection.",
        defaultParams = mapOf("swingLen" to 12.0, "trendEma" to 50.0),
        defaultStopLossPct = 2.0,
        defaultTakeProfitPct = 5.0,
        requiredData = DataRequirement.OHLC,
        longConditions = "Close > EMA(50) AND Close[i] > max(High[i-N..i-1])",
        shortConditions = "Close < EMA(50) AND Close[i] < min(Low[i-N..i-1])",
        marketRegimeCompatibility = listOf(MarketRegime.STRONG_UPTREND, MarketRegime.STRONG_DOWNTREND, MarketRegime.BREAKOUT_CONDITIONS)
    ) { candles, rule ->
        val sw = rule.intParam("swingLen", 12)
        val emaP = rule.intParam("trendEma", 50)
        val closes = DoubleArray(candles.size) { candles[it].close }
        val ema = Indicators.ema(closes, emaP)
        val out = MutableList(candles.size) { StrategySignal() }
        for (i in max(sw, emaP) until candles.size) {
            var hi = -Double.MAX_VALUE; var lo = Double.MAX_VALUE
            for (j in (i - sw) until i) {
                hi = max(hi, candles[j].high)
                lo = min(lo, candles[j].low)
            }
            if (candles[i].close > ema[i] && candles[i].close > hi && candles[i - 1].close <= hi) {
                out[i] = StrategySignal(SignalType.ENTER_LONG)
            } else if (candles[i].close < ema[i] && candles[i].close < lo && candles[i - 1].close >= lo) {
                out[i] = StrategySignal(SignalType.ENTER_SHORT)
            }
        }
        out
    }

    private fun choch() = RuleDrivenStrategy(
        id = "smc_choch",
        name = "CHOCH",
        category = StrategyCategory.SMART_MONEY_CONCEPTS,
        description = "Change of Character: captures the first internal structure shift against the prior trend.",
        entryConditions = "First close beyond opposing minor swing after sustained directional trend.",
        exitConditions = "Opposite CHOCH or SL/TP.",
        stopLossRules = "Beyond reversal swing extreme.",
        takeProfitRules = "2.2R structural reversal target.",
        defaultParams = mapOf("swingLen" to 10.0, "trendEma" to 34.0),
        defaultStopLossPct = 1.9,
        defaultTakeProfitPct = 4.2,
        requiredData = DataRequirement.OHLC,
        longConditions = "Prior Close < EMA(34) AND Close[i] breaks above 10-bar Swing High",
        shortConditions = "Prior Close > EMA(34) AND Close[i] breaks below 10-bar Swing Low",
        marketRegimeCompatibility = listOf(MarketRegime.TREND_REVERSAL_CONDITIONS)
    ) { candles, rule ->
        val sw = rule.intParam("swingLen", 10)
        val emaP = rule.intParam("trendEma", 34)
        val closes = DoubleArray(candles.size) { candles[it].close }
        val ema = Indicators.ema(closes, emaP)
        val out = MutableList(candles.size) { StrategySignal() }
        for (i in max(sw, emaP) until candles.size) {
            var hi = -Double.MAX_VALUE; var lo = Double.MAX_VALUE
            for (j in (i - sw) until i) {
                hi = max(hi, candles[j].high)
                lo = min(lo, candles[j].low)
            }
            if (candles[i - 1].close < ema[i - 1] && candles[i].close > hi) {
                out[i] = StrategySignal(SignalType.ENTER_LONG)
            } else if (candles[i - 1].close > ema[i - 1] && candles[i].close < lo) {
                out[i] = StrategySignal(SignalType.ENTER_SHORT)
            }
        }
        out
    }

    private fun orderBlock() = RuleDrivenStrategy(
        id = "smc_order_block",
        name = "Order Block",
        category = StrategyCategory.SMART_MONEY_CONCEPTS,
        description = "Marks the last opposing candle before an ATR displacement impulse and enters on mitigation.",
        entryConditions = "Price mitigates active bullish/bearish Order Block zone and shows rejection close.",
        exitConditions = "Opposing OB or SL/TP.",
        stopLossRules = "Distal edge of Order Block.",
        takeProfitRules = "2.5R.",
        defaultParams = mapOf("atrPeriod" to 14.0, "dispMult" to 1.6),
        defaultStopLossPct = 1.8,
        defaultTakeProfitPct = 4.5,
        requiredData = DataRequirement.OHLC,
        longConditions = "Low mitigates Bullish OB [low, high] and closes > OB low",
        shortConditions = "High mitigates Bearish OB [low, high] and closes < OB high",
        marketRegimeCompatibility = listOf(MarketRegime.WEAK_UPTREND, MarketRegime.WEAK_DOWNTREND, MarketRegime.RANGE_CONDITIONS)
    ) { candles, rule ->
        val atrP = rule.intParam("atrPeriod", 14)
        val mult = rule.param("dispMult", 1.6)
        val atr = Indicators.atr(candles, atrP)
        val out = MutableList(candles.size) { StrategySignal() }
        var bullObLow = Double.NaN; var bullObHigh = Double.NaN
        var bearObLow = Double.NaN; var bearObHigh = Double.NaN
        for (i in (atrP + 2) until candles.size) {
            val a = atr[i - 1]
            if (!a.isNaN()) {
                val imp = candles[i - 1]
                val ob = candles[i - 2]
                if (imp.close - imp.open > mult * a && ob.close < ob.open) {
                    bullObLow = ob.low; bullObHigh = ob.high
                } else if (imp.open - imp.close > mult * a && ob.close > ob.open) {
                    bearObLow = ob.low; bearObHigh = ob.high
                }
            }
            val c = candles[i]
            if (!bullObLow.isNaN() && c.low <= bullObHigh && c.close > bullObLow && c.close > c.open) {
                out[i] = StrategySignal(SignalType.ENTER_LONG)
                bullObLow = Double.NaN
            } else if (!bearObLow.isNaN() && c.high >= bearObLow && c.close < bearObHigh && c.close < c.open) {
                out[i] = StrategySignal(SignalType.ENTER_SHORT)
                bearObLow = Double.NaN
            }
        }
        out
    }

    private fun breakerBlock() = RuleDrivenStrategy(
        id = "smc_breaker_block",
        name = "Breaker Block",
        category = StrategyCategory.SMART_MONEY_CONCEPTS,
        description = "Trades failed Order Blocks whose polarity flips from support to resistance (or vice versa).",
        entryConditions = "Prior OB violated decisively, then price retests the flipped zone.",
        exitConditions = "SL/TP or zone invalidation.",
        stopLossRules = "Beyond failed OB.",
        takeProfitRules = "2.4R.",
        defaultParams = mapOf("swingLen" to 12.0),
        defaultStopLossPct = 2.0,
        defaultTakeProfitPct = 4.6,
        requiredData = DataRequirement.OHLC,
        longConditions = "Failed bearish swing high flipped to support & retested with bullish close",
        shortConditions = "Failed bullish swing low flipped to resistance & retested with bearish close",
        marketRegimeCompatibility = listOf(MarketRegime.TREND_REVERSAL_CONDITIONS, MarketRegime.BREAKOUT_CONDITIONS)
    ) { candles, rule ->
        val sw = rule.intParam("swingLen", 12)
        val out = MutableList(candles.size) { StrategySignal() }
        var flippedBull = Double.NaN
        var flippedBear = Double.NaN
        for (i in sw until candles.size) {
            var hi = -Double.MAX_VALUE; var lo = Double.MAX_VALUE
            for (j in (i - sw) until i) {
                hi = max(hi, candles[j].high)
                lo = min(lo, candles[j].low)
            }
            val c = candles[i]
            if (candles[i - 1].close > hi && c.low <= hi * 1.003 && c.close > hi) {
                flippedBull = hi
            }
            if (candles[i - 1].close < lo && c.high >= lo * 0.997 && c.close < lo) {
                flippedBear = lo
            }
            if (!flippedBull.isNaN() && c.low <= flippedBull * 1.004 && c.close > flippedBull && c.close > c.open) {
                out[i] = StrategySignal(SignalType.ENTER_LONG)
                flippedBull = Double.NaN
            } else if (!flippedBear.isNaN() && c.high >= flippedBear * 0.996 && c.close < flippedBear && c.close < c.open) {
                out[i] = StrategySignal(SignalType.ENTER_SHORT)
                flippedBear = Double.NaN
            }
        }
        out
    }

    private fun mitigationBlock() = RuleDrivenStrategy(
        id = "smc_mitigation_block",
        name = "Mitigation Block",
        category = StrategyCategory.SMART_MONEY_CONCEPTS,
        description = "Enters when price returns to mitigate an un-swept internal swing failure block.",
        entryConditions = "Retest of prior failed swing body zone in direction of new BOS.",
        exitConditions = "SL/TP.",
        stopLossRules = "1.8% SL.",
        takeProfitRules = "4.0% TP.",
        defaultParams = mapOf("lookback" to 16.0),
        defaultStopLossPct = 1.8,
        defaultTakeProfitPct = 4.0,
        requiredData = DataRequirement.OHLC,
        longConditions = "Retest of prior internal high after bullish BOS",
        shortConditions = "Retest of prior internal low after bearish BOS",
        marketRegimeCompatibility = listOf(MarketRegime.WEAK_UPTREND, MarketRegime.WEAK_DOWNTREND)
    ) { candles, rule ->
        val lb = rule.intParam("lookback", 16)
        val out = MutableList(candles.size) { StrategySignal() }
        for (i in lb until candles.size) {
            val mid = (candles[i - lb / 2].high + candles[i - lb / 2].low) * 0.5
            val c = candles[i]
            if (c.close > candles[i - 1].close && candles[i - 1].low <= mid && c.close > mid && candles[i - 2].close > mid) {
                out[i] = StrategySignal(SignalType.ENTER_LONG)
            } else if (c.close < candles[i - 1].close && candles[i - 1].high >= mid && c.close < mid && candles[i - 2].close < mid) {
                out[i] = StrategySignal(SignalType.ENTER_SHORT)
            }
        }
        out
    }

    private fun fairValueGap() = RuleDrivenStrategy(
        id = "smc_fvg",
        name = "Fair Value Gap",
        category = StrategyCategory.SMART_MONEY_CONCEPTS,
        description = "Detects 3-candle Fair Value Gap imbalances (High[k-2] < Low[k]) and trades their fill.",
        entryConditions = "Price retraces into open Bullish/Bearish FVG and closes back in imbalance direction.",
        exitConditions = "FVG completely filled against trade or TP hit.",
        stopLossRules = "Opposite edge of 3-candle FVG.",
        takeProfitRules = "2.5R.",
        defaultParams = mapOf("minGapPct" to 0.15),
        defaultStopLossPct = 1.7,
        defaultTakeProfitPct = 4.2,
        requiredData = DataRequirement.OHLC,
        longConditions = "Open Bullish FVG [High[k-2], Low[k]] tapped and closed bullish",
        shortConditions = "Open Bearish FVG [High[k], Low[k-2]] tapped and closed bearish",
        marketRegimeCompatibility = listOf(MarketRegime.STRONG_UPTREND, MarketRegime.STRONG_DOWNTREND, MarketRegime.VOLATILITY_EXPANSION)
    ) { candles, rule ->
        val minGap = rule.param("minGapPct", 0.15) / 100.0
        val out = MutableList(candles.size) { StrategySignal() }
        var bullGapLo = Double.NaN; var bullGapHi = Double.NaN
        var bearGapLo = Double.NaN; var bearGapHi = Double.NaN
        for (i in 3 until candles.size) {
            val c0 = candles[i - 3]; val c2 = candles[i - 1]
            if (c2.low > c0.high * (1.0 + minGap)) {
                bullGapLo = c0.high; bullGapHi = c2.low
            }
            if (c2.high < c0.low * (1.0 - minGap)) {
                bearGapLo = c2.high; bearGapHi = c0.low
            }
            val c = candles[i]
            if (!bullGapLo.isNaN() && c.low <= bullGapHi && c.close >= bullGapLo && c.close > c.open) {
                out[i] = StrategySignal(SignalType.ENTER_LONG)
                bullGapLo = Double.NaN
            } else if (!bearGapLo.isNaN() && c.high >= bearGapLo && c.close <= bearGapHi && c.close < c.open) {
                out[i] = StrategySignal(SignalType.ENTER_SHORT)
                bearGapLo = Double.NaN
            }
        }
        out
    }

    private fun liquiditySweep() = RuleDrivenStrategy(
        id = "smc_liquidity_sweep",
        name = "Liquidity Sweep",
        category = StrategyCategory.SMART_MONEY_CONCEPTS,
        description = "Fades stop-runs where wick sweeps prior N-bar high/low but candle closes back inside range.",
        entryConditions = "Low < N-bar Low AND Close > N-bar Low (Bullish), or High > N-bar High AND Close < N-bar High (Bearish).",
        exitConditions = "Opposite sweep or SL/TP.",
        stopLossRules = "Beyond sweep wick.",
        takeProfitRules = "Opposing liquidity pool / 2.2R.",
        defaultParams = mapOf("lookback" to 20.0),
        defaultStopLossPct = 1.6,
        defaultTakeProfitPct = 3.8,
        requiredData = DataRequirement.OHLC,
        longConditions = "Low[i] < min(Low[i-N..i-1]) AND Close[i] > min(Low[i-N..i-1])",
        shortConditions = "High[i] > max(High[i-N..i-1]) AND Close[i] < max(High[i-N..i-1])",
        marketRegimeCompatibility = listOf(MarketRegime.RANGE_CONDITIONS, MarketRegime.TREND_REVERSAL_CONDITIONS)
    ) { candles, rule ->
        val lb = rule.intParam("lookback", 20)
        val out = MutableList(candles.size) { StrategySignal() }
        for (i in lb until candles.size) {
            var hi = -Double.MAX_VALUE; var lo = Double.MAX_VALUE
            for (j in (i - lb) until i) {
                hi = max(hi, candles[j].high)
                lo = min(lo, candles[j].low)
            }
            val c = candles[i]
            if (c.low < lo && c.close > lo) out[i] = StrategySignal(SignalType.ENTER_LONG)
            else if (c.high > hi && c.close < hi) out[i] = StrategySignal(SignalType.ENTER_SHORT)
        }
        out
    }

    private fun equalHighsEqualLows() = RuleDrivenStrategy(
        id = "smc_eqh_eql",
        name = "Equal Highs and Equal Lows",
        category = StrategyCategory.SMART_MONEY_CONCEPTS,
        description = "Identifies clustered Equal Highs / Equal Lows liquidity pools and trades the sweep-rejection.",
        entryConditions = "Two prior highs/lows within tolerance swept by wick and rejected on close.",
        exitConditions = "Opposing pool or SL/TP.",
        stopLossRules = "Beyond swept EQH/EQL.",
        takeProfitRules = "2.2R.",
        defaultParams = mapOf("lookback" to 25.0, "eqTolPct" to 0.25),
        defaultStopLossPct = 1.6,
        defaultTakeProfitPct = 3.6,
        requiredData = DataRequirement.OHLC,
        longConditions = "Clustered Equal Lows swept and reclaimed on close",
        shortConditions = "Clustered Equal Highs swept and rejected on close",
        marketRegimeCompatibility = listOf(MarketRegime.RANGE_CONDITIONS, MarketRegime.SIDEWAYS_MARKET)
    ) { candles, rule ->
        val lb = rule.intParam("lookback", 25)
        val tol = rule.param("eqTolPct", 0.25) / 100.0
        val out = MutableList(candles.size) { StrategySignal() }
        for (i in lb until candles.size) {
            var lo = Double.MAX_VALUE; var hi = -Double.MAX_VALUE
            for (j in (i - lb) until i) {
                lo = min(lo, candles[j].low)
                hi = max(hi, candles[j].high)
            }
            val nearLoCount = ((i - lb) until i).count { abs(candles[it].low - lo) / lo <= tol }
            val nearHiCount = ((i - lb) until i).count { abs(candles[it].high - hi) / hi <= tol }
            val c = candles[i]
            if (nearLoCount >= 2 && c.low < lo && c.close > lo) out[i] = StrategySignal(SignalType.ENTER_LONG)
            else if (nearHiCount >= 2 && c.high > hi && c.close < hi) out[i] = StrategySignal(SignalType.ENTER_SHORT)
        }
        out
    }

    private fun premiumDiscount() = RuleDrivenStrategy(
        id = "smc_premium_discount",
        name = "Premium and Discount",
        category = StrategyCategory.SMART_MONEY_CONCEPTS,
        description = "Uses dealing-range 50% equilibrium to buy only in Discount (<38.2%) and short in Premium (>61.8%).",
        entryConditions = "Close enters Discount zone in uptrend or Premium zone in downtrend with confirmation.",
        exitConditions = "Equilibrium/opposite extreme or SL/TP.",
        stopLossRules = "Dealing range extreme.",
        takeProfitRules = "Opposing 80% / 20% dealing level.",
        defaultParams = mapOf("rangeLookback" to 40.0),
        defaultStopLossPct = 2.0,
        defaultTakeProfitPct = 4.5,
        requiredData = DataRequirement.OHLC,
        longConditions = "Price <= 35% of dealing range AND EMA(50) rising AND Close > Open",
        shortConditions = "Price >= 65% of dealing range AND EMA(50) falling AND Close < Open",
        marketRegimeCompatibility = listOf(MarketRegime.WEAK_UPTREND, MarketRegime.WEAK_DOWNTREND, MarketRegime.RANGE_CONDITIONS)
    ) { candles, rule ->
        val lb = rule.intParam("rangeLookback", 40)
        val closes = DoubleArray(candles.size) { candles[it].close }
        val ema = Indicators.ema(closes, 50)
        val out = MutableList(candles.size) { StrategySignal() }
        for (i in max(lb, 51) until candles.size) {
            var hi = -Double.MAX_VALUE; var lo = Double.MAX_VALUE
            for (j in (i - lb) until i) {
                hi = max(hi, candles[j].high)
                lo = min(lo, candles[j].low)
            }
            val pos = (candles[i].close - lo) / (hi - lo).coerceAtLeast(1e-9)
            if (pos <= 0.35 && ema[i] > ema[i - 1] && candles[i].close > candles[i].open) {
                out[i] = StrategySignal(SignalType.ENTER_LONG)
            } else if (pos >= 0.65 && ema[i] < ema[i - 1] && candles[i].close < candles[i].open) {
                out[i] = StrategySignal(SignalType.ENTER_SHORT)
            }
        }
        out
    }

    private fun inducement() = RuleDrivenStrategy(
        id = "smc_inducement",
        name = "Inducement",
        category = StrategyCategory.SMART_MONEY_CONCEPTS,
        description = "Waits for internal minor-swing inducement sweep before entering in primary trend direction.",
        entryConditions = "Minor 5-bar low swept inside higher-timeframe uptrend (Long) or minor 5-bar high swept in downtrend.",
        exitConditions = "SL/TP or structure break.",
        stopLossRules = "Below inducement sweep.",
        takeProfitRules = "2.4R.",
        defaultParams = mapOf("minorLen" to 5.0, "trendEma" to 50.0),
        defaultStopLossPct = 1.7,
        defaultTakeProfitPct = 4.0,
        requiredData = DataRequirement.OHLC,
        longConditions = "Close > EMA(50) AND Low < 5-bar Low AND Close > 5-bar Low",
        shortConditions = "Close < EMA(50) AND High > 5-bar High AND Close < 5-bar High",
        marketRegimeCompatibility = listOf(MarketRegime.STRONG_UPTREND, MarketRegime.WEAK_UPTREND, MarketRegime.STRONG_DOWNTREND)
    ) { candles, rule ->
        val ml = rule.intParam("minorLen", 5)
        val emaP = rule.intParam("trendEma", 50)
        val closes = DoubleArray(candles.size) { candles[it].close }
        val ema = Indicators.ema(closes, emaP)
        val out = MutableList(candles.size) { StrategySignal() }
        for (i in max(ml, emaP) until candles.size) {
            var hi = -Double.MAX_VALUE; var lo = Double.MAX_VALUE
            for (j in (i - ml) until i) {
                hi = max(hi, candles[j].high)
                lo = min(lo, candles[j].low)
            }
            val c = candles[i]
            if (c.close > ema[i] && c.low < lo && c.close > lo) out[i] = StrategySignal(SignalType.ENTER_LONG)
            else if (c.close < ema[i] && c.high > hi && c.close < hi) out[i] = StrategySignal(SignalType.ENTER_SHORT)
        }
        out
    }

    private fun displacement() = RuleDrivenStrategy(
        id = "smc_displacement",
        name = "Displacement",
        category = StrategyCategory.SMART_MONEY_CONCEPTS,
        description = "Captures institutional displacement candles (>= 2.0x ATR wide body with minimal wicks).",
        entryConditions = "Candle body >= 2.0 * ATR(14) AND body >= 70% of candle range.",
        exitConditions = "Opposite displacement or SL/TP.",
        stopLossRules = "Midpoint of displacement bar / SL%.",
        takeProfitRules = "2.5R continuation.",
        defaultParams = mapOf("atrPeriod" to 14.0, "atrMult" to 2.0),
        defaultStopLossPct = 2.0,
        defaultTakeProfitPct = 4.8,
        requiredData = DataRequirement.OHLC,
        longConditions = "(Close - Open) >= 2.0*ATR AND body/range >= 0.70",
        shortConditions = "(Open - Close) >= 2.0*ATR AND body/range >= 0.70",
        marketRegimeCompatibility = listOf(MarketRegime.VOLATILITY_EXPANSION, MarketRegime.BREAKOUT_CONDITIONS)
    ) { candles, rule ->
        val p = rule.intParam("atrPeriod", 14)
        val m = rule.param("atrMult", 2.0)
        val atr = Indicators.atr(candles, p)
        val out = MutableList(candles.size) { StrategySignal() }
        for (i in (p + 1) until candles.size) {
            val a = atr[i - 1]
            if (a.isNaN()) continue
            val c = candles[i]
            val range = (c.high - c.low).coerceAtLeast(1e-9)
            val body = c.close - c.open
            if (body >= m * a && body / range >= 0.70) out[i] = StrategySignal(SignalType.ENTER_LONG)
            else if (-body >= m * a && (-body) / range >= 0.70) out[i] = StrategySignal(SignalType.ENTER_SHORT)
        }
        out
    }

    private fun liquidityGrab() = RuleDrivenStrategy(
        id = "smc_liquidity_grab",
        name = "Liquidity Grab",
        category = StrategyCategory.SMART_MONEY_CONCEPTS,
        description = "Enters on sharp long-wick spike grabs past prior swing extremes that close in reverse.",
        entryConditions = "Wick pierces prior 15-bar extreme AND opposing wick/body closes strongly inside.",
        exitConditions = "SL/TP.",
        stopLossRules = "Beyond liquidity grab wick.",
        takeProfitRules = "2.3R.",
        defaultParams = mapOf("lookback" to 15.0, "wickRatio" to 0.55),
        defaultStopLossPct = 1.6,
        defaultTakeProfitPct = 3.7,
        requiredData = DataRequirement.OHLC,
        longConditions = "Low sweeps 15-bar Low AND lowerWick/range >= 0.55 AND Close > Open",
        shortConditions = "High sweeps 15-bar High AND upperWick/range >= 0.55 AND Close < Open",
        marketRegimeCompatibility = listOf(MarketRegime.TREND_REVERSAL_CONDITIONS, MarketRegime.HIGH_VOLATILITY)
    ) { candles, rule ->
        val lb = rule.intParam("lookback", 15)
        val wr = rule.param("wickRatio", 0.55)
        val out = MutableList(candles.size) { StrategySignal() }
        for (i in lb until candles.size) {
            var hi = -Double.MAX_VALUE; var lo = Double.MAX_VALUE
            for (j in (i - lb) until i) {
                hi = max(hi, candles[j].high)
                lo = min(lo, candles[j].low)
            }
            val c = candles[i]
            val range = (c.high - c.low).coerceAtLeast(1e-9)
            val lowerWick = min(c.open, c.close) - c.low
            val upperWick = c.high - max(c.open, c.close)
            if (c.low < lo && lowerWick / range >= wr && c.close > c.open) out[i] = StrategySignal(SignalType.ENTER_LONG)
            else if (c.high > hi && upperWick / range >= wr && c.close < c.open) out[i] = StrategySignal(SignalType.ENTER_SHORT)
        }
        out
    }
}
