package com.example.engine.strategy

import com.example.domain.model.DataRequirement
import com.example.domain.model.MarketRegime
import com.example.domain.model.SignalType
import com.example.domain.model.StrategyCategory
import com.example.domain.model.StrategySignal
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

object ChartPatternStrategies {

    fun all(): List<TradingStrategy> = listOf(
        headAndShoulders(),
        inverseHeadAndShoulders(),
        doubleTop(),
        doubleBottom(),
        triangleBreakout(),
        flagAndPennant(),
        risingWedge(),
        fallingWedge(),
        hammer(),
        shootingStar(),
        engulfing(),
        morningStar(),
        eveningStar(),
        dojiReversal()
    )

    private fun headAndShoulders() = RuleDrivenStrategy(
        id = "pat_head_shoulders",
        name = "Head and Shoulders",
        category = StrategyCategory.CHART_PATTERNS,
        description = "Detects 3-peak Left Shoulder / higher Head / lower Right Shoulder structure breaking neckline.",
        entryConditions = "Head peak > both shoulders and price closes below neckline.",
        exitConditions = "SL/TP or neckline reclaim.",
        stopLossRules = "Above Right Shoulder.",
        takeProfitRules = "4.5% TP.",
        defaultParams = mapOf("window" to 24.0),
        defaultStopLossPct = 2.0,
        defaultTakeProfitPct = 4.5,
        requiredData = DataRequirement.OHLC,
        longConditions = "N/A (Bearish reversal pattern)",
        shortConditions = "Peak2 (Head) > Peak1 & Peak3 AND Close breaks below trough neckline",
        marketRegimeCompatibility = listOf(MarketRegime.TREND_REVERSAL_CONDITIONS)
    ) { candles, rule ->
        val w = rule.intParam("window", 24).coerceAtLeast(12)
        val seg = w / 3
        val out = MutableList(candles.size) { StrategySignal() }
        for (i in w until candles.size) {
            val ls = ((i - w) until (i - 2 * seg)).maxOf { candles[it].high }
            val hd = ((i - 2 * seg) until (i - seg)).maxOf { candles[it].high }
            val rs = ((i - seg) until i).maxOf { candles[it].high }
            val neck = ((i - 2 * seg) until i).minOf { candles[it].low }
            if (hd > ls * 1.003 && hd > rs * 1.003 && candles[i].close < neck && candles[i - 1].close >= neck) {
                out[i] = StrategySignal(SignalType.ENTER_SHORT)
            }
        }
        out
    }

    private fun inverseHeadAndShoulders() = RuleDrivenStrategy(
        id = "pat_inv_head_shoulders",
        name = "Inverse Head and Shoulders",
        category = StrategyCategory.CHART_PATTERNS,
        description = "Detects bullish 3-trough bottoming structure breaking upside neckline.",
        entryConditions = "Middle trough (Head) < both shoulders AND Close breaks above neckline.",
        exitConditions = "SL/TP.",
        stopLossRules = "Below Right Shoulder.",
        takeProfitRules = "4.5% TP.",
        defaultParams = mapOf("window" to 24.0),
        defaultStopLossPct = 2.0,
        defaultTakeProfitPct = 4.5,
        requiredData = DataRequirement.OHLC,
        longConditions = "Trough2 (Head) < Trough1 & Trough3 AND Close breaks above peak neckline",
        shortConditions = "N/A (Bullish reversal pattern)",
        marketRegimeCompatibility = listOf(MarketRegime.TREND_REVERSAL_CONDITIONS)
    ) { candles, rule ->
        val w = rule.intParam("window", 24).coerceAtLeast(12)
        val seg = w / 3
        val out = MutableList(candles.size) { StrategySignal() }
        for (i in w until candles.size) {
            val ls = ((i - w) until (i - 2 * seg)).minOf { candles[it].low }
            val hd = ((i - 2 * seg) until (i - seg)).minOf { candles[it].low }
            val rs = ((i - seg) until i).minOf { candles[it].low }
            val neck = ((i - 2 * seg) until i).maxOf { candles[it].high }
            if (hd < ls * 0.997 && hd < rs * 0.997 && candles[i].close > neck && candles[i - 1].close <= neck) {
                out[i] = StrategySignal(SignalType.ENTER_LONG)
            }
        }
        out
    }

    private fun doubleTop() = RuleDrivenStrategy(
        id = "pat_double_top",
        name = "Double Top",
        category = StrategyCategory.CHART_PATTERNS,
        description = "Identifies twin resistance peaks within tolerance followed by neckline breakdown.",
        entryConditions = "Two peaks within 0.6% AND close below intervening trough.",
        exitConditions = "SL/TP.",
        stopLossRules = "Above double top peak.",
        takeProfitRules = "4.0% TP.",
        defaultParams = mapOf("window" to 24.0, "tolPct" to 0.6),
        defaultStopLossPct = 1.8,
        defaultTakeProfitPct = 4.0,
        requiredData = DataRequirement.OHLC,
        longConditions = "N/A (Bearish pattern)",
        shortConditions = "Peak1 ~= Peak2 AND Close < midpoint trough",
        marketRegimeCompatibility = listOf(MarketRegime.TREND_REVERSAL_CONDITIONS, MarketRegime.RANGE_CONDITIONS)
    ) { candles, rule ->
        val w = rule.intParam("window", 24); val tol = rule.param("tolPct", 0.6) / 100.0
        val h = w / 2
        val out = MutableList(candles.size) { StrategySignal() }
        for (i in w until candles.size) {
            val p1 = ((i - w) until (i - h)).maxOf { candles[it].high }
            val p2 = ((i - h) until i).maxOf { candles[it].high }
            val neck = ((i - w + 2) until (i - 1)).minOf { candles[it].low }
            if (abs(p1 - p2) / p1 <= tol && candles[i].close < neck && candles[i - 1].close >= neck) {
                out[i] = StrategySignal(SignalType.ENTER_SHORT)
            }
        }
        out
    }

    private fun doubleBottom() = RuleDrivenStrategy(
        id = "pat_double_bottom",
        name = "Double Bottom",
        category = StrategyCategory.CHART_PATTERNS,
        description = "Identifies twin support troughs within tolerance followed by neckline breakout.",
        entryConditions = "Two troughs within 0.6% AND close above intervening peak.",
        exitConditions = "SL/TP.",
        stopLossRules = "Below double bottom low.",
        takeProfitRules = "4.0% TP.",
        defaultParams = mapOf("window" to 24.0, "tolPct" to 0.6),
        defaultStopLossPct = 1.8,
        defaultTakeProfitPct = 4.0,
        requiredData = DataRequirement.OHLC,
        longConditions = "Trough1 ~= Trough2 AND Close > midpoint peak",
        shortConditions = "N/A (Bullish pattern)",
        marketRegimeCompatibility = listOf(MarketRegime.TREND_REVERSAL_CONDITIONS, MarketRegime.RANGE_CONDITIONS)
    ) { candles, rule ->
        val w = rule.intParam("window", 24); val tol = rule.param("tolPct", 0.6) / 100.0
        val h = w / 2
        val out = MutableList(candles.size) { StrategySignal() }
        for (i in w until candles.size) {
            val b1 = ((i - w) until (i - h)).minOf { candles[it].low }
            val b2 = ((i - h) until i).minOf { candles[it].low }
            val neck = ((i - w + 2) until (i - 1)).maxOf { candles[it].high }
            if (abs(b1 - b2) / b1 <= tol && candles[i].close > neck && candles[i - 1].close <= neck) {
                out[i] = StrategySignal(SignalType.ENTER_LONG)
            }
        }
        out
    }

    private fun triangleBreakout() = RuleDrivenStrategy(
        id = "pat_triangle_breakout",
        name = "Triangle Breakout",
        category = StrategyCategory.CHART_PATTERNS,
        description = "Detects converging highs (falling) and lows (rising) symmetrical triangle compression then breakout.",
        entryConditions = "Range contracts >30% over 20 bars then Close breaks triangle boundary.",
        exitConditions = "SL/TP.",
        stopLossRules = "Inside triangle apex.",
        takeProfitRules = "4.8% TP.",
        defaultParams = mapOf("window" to 20.0),
        defaultStopLossPct = 1.9,
        defaultTakeProfitPct = 4.8,
        requiredData = DataRequirement.OHLC,
        longConditions = "Converging triangle + Close > recent triangle high",
        shortConditions = "Converging triangle + Close < recent triangle low",
        marketRegimeCompatibility = listOf(MarketRegime.VOLATILITY_CONTRACTION, MarketRegime.BREAKOUT_CONDITIONS)
    ) { candles, rule ->
        val w = rule.intParam("window", 20); val h = w / 2
        val out = MutableList(candles.size) { StrategySignal() }
        for (i in w until candles.size) {
            val h1 = ((i - w) until (i - h)).maxOf { candles[it].high }
            val l1 = ((i - w) until (i - h)).minOf { candles[it].low }
            val h2 = ((i - h) until i).maxOf { candles[it].high }
            val l2 = ((i - h) until i).minOf { candles[it].low }
            val converging = h2 < h1 && l2 > l1
            if (converging) {
                if (candles[i].close > h2) out[i] = StrategySignal(SignalType.ENTER_LONG)
                else if (candles[i].close < l2) out[i] = StrategySignal(SignalType.ENTER_SHORT)
            }
        }
        out
    }

    private fun flagAndPennant() = RuleDrivenStrategy(
        id = "pat_flag_pennant",
        name = "Flag and Pennant",
        category = StrategyCategory.CHART_PATTERNS,
        description = "Spots sharp flagpole impulse (>= 3% move) followed by tight 5-bar consolidation breakout.",
        entryConditions = "Strong prior pole + narrow consolidation + breakout in pole direction.",
        exitConditions = "SL/TP.",
        stopLossRules = "Opposite side of flag.",
        takeProfitRules = "4.8% TP.",
        defaultParams = mapOf("poleMovePct" to 2.5),
        defaultStopLossPct = 1.8,
        defaultTakeProfitPct = 4.8,
        requiredData = DataRequirement.OHLC,
        longConditions = "Prior up-pole >= 2.5% + tight flag + Close > flag High",
        shortConditions = "Prior down-pole >= 2.5% + tight flag + Close < flag Low",
        marketRegimeCompatibility = listOf(MarketRegime.STRONG_UPTREND, MarketRegime.STRONG_DOWNTREND)
    ) { candles, rule ->
        val pm = rule.param("poleMovePct", 2.5) / 100.0
        val out = MutableList(candles.size) { StrategySignal() }
        for (i in 12 until candles.size) {
            val poleRet = (candles[i - 5].close - candles[i - 10].close) / candles[i - 10].close
            val flagHi = ((i - 5) until i).maxOf { candles[it].high }
            val flagLo = ((i - 5) until i).minOf { candles[it].low }
            val flagRange = (flagHi - flagLo) / candles[i - 1].close
            if (flagRange < 0.025) {
                if (poleRet >= pm && candles[i].close > flagHi) out[i] = StrategySignal(SignalType.ENTER_LONG)
                else if (poleRet <= -pm && candles[i].close < flagLo) out[i] = StrategySignal(SignalType.ENTER_SHORT)
            }
        }
        out
    }

    private fun risingWedge() = RuleDrivenStrategy(
        id = "pat_rising_wedge",
        name = "Rising Wedge",
        category = StrategyCategory.CHART_PATTERNS,
        description = "Bearish narrowing upward wedge breaking down below its steeper rising support.",
        entryConditions = "Higher highs & steeper higher lows narrowing, followed by close < lower wedge line.",
        exitConditions = "SL/TP.",
        stopLossRules = "Above wedge apex.",
        takeProfitRules = "4.2% TP.",
        defaultParams = mapOf("window" to 18.0),
        defaultStopLossPct = 1.8,
        defaultTakeProfitPct = 4.2,
        requiredData = DataRequirement.OHLC,
        longConditions = "N/A (Bearish breakdown pattern)",
        shortConditions = "Rising converging highs/lows & Close breaks below recent wedge Low",
        marketRegimeCompatibility = listOf(MarketRegime.TREND_REVERSAL_CONDITIONS, MarketRegime.WEAK_UPTREND)
    ) { candles, rule ->
        val w = rule.intParam("window", 18); val h = w / 2
        val out = MutableList(candles.size) { StrategySignal() }
        for (i in w until candles.size) {
            val h1 = ((i - w) until (i - h)).maxOf { candles[it].high }
            val l1 = ((i - w) until (i - h)).minOf { candles[it].low }
            val h2 = ((i - h) until i).maxOf { candles[it].high }
            val l2 = ((i - h) until i).minOf { candles[it].low }
            if (h2 > h1 && l2 > l1 && (h2 - l2) < (h1 - l1) * 0.85 && candles[i].close < l2) {
                out[i] = StrategySignal(SignalType.ENTER_SHORT)
            }
        }
        out
    }

    private fun fallingWedge() = RuleDrivenStrategy(
        id = "pat_falling_wedge",
        name = "Falling Wedge",
        category = StrategyCategory.CHART_PATTERNS,
        description = "Bullish narrowing downward wedge breaking upward above its falling resistance.",
        entryConditions = "Lower lows & steeper lower highs narrowing, followed by close > upper wedge line.",
        exitConditions = "SL/TP.",
        stopLossRules = "Below wedge apex.",
        takeProfitRules = "4.2% TP.",
        defaultParams = mapOf("window" to 18.0),
        defaultStopLossPct = 1.8,
        defaultTakeProfitPct = 4.2,
        requiredData = DataRequirement.OHLC,
        longConditions = "Falling converging highs/lows & Close breaks above recent wedge High",
        shortConditions = "N/A (Bullish breakout pattern)",
        marketRegimeCompatibility = listOf(MarketRegime.TREND_REVERSAL_CONDITIONS, MarketRegime.WEAK_DOWNTREND)
    ) { candles, rule ->
        val w = rule.intParam("window", 18); val h = w / 2
        val out = MutableList(candles.size) { StrategySignal() }
        for (i in w until candles.size) {
            val h1 = ((i - w) until (i - h)).maxOf { candles[it].high }
            val l1 = ((i - w) until (i - h)).minOf { candles[it].low }
            val h2 = ((i - h) until i).maxOf { candles[it].high }
            val l2 = ((i - h) until i).minOf { candles[it].low }
            if (h2 < h1 && l2 < l1 && (h2 - l2) < (h1 - l1) * 0.85 && candles[i].close > h2) {
                out[i] = StrategySignal(SignalType.ENTER_LONG)
            }
        }
        out
    }

    private fun hammer() = RuleDrivenStrategy(
        id = "pat_hammer",
        name = "Hammer",
        category = StrategyCategory.CHART_PATTERNS,
        description = "Bullish Hammer candlestick (lower wick >= 2x body, tiny upper wick) after downward swing.",
        entryConditions = "Downswing + lowerWick >= 2*body + upperWick <= 0.4*body.",
        exitConditions = "SL/TP.",
        stopLossRules = "Below Hammer low.",
        takeProfitRules = "3.4% TP.",
        defaultParams = mapOf("wickMult" to 2.0),
        defaultStopLossPct = 1.6,
        defaultTakeProfitPct = 3.4,
        requiredData = DataRequirement.OHLC,
        longConditions = "Lower wick >= 2*body after 3-bar decline",
        shortConditions = "N/A",
        marketRegimeCompatibility = listOf(MarketRegime.TREND_REVERSAL_CONDITIONS)
    ) { candles, rule ->
        val m = rule.param("wickMult", 2.0)
        val out = MutableList(candles.size) { StrategySignal() }
        for (i in 3 until candles.size) {
            val c = candles[i]
            val body = abs(c.close - c.open).coerceAtLeast((c.high - c.low) * 0.05)
            val lw = min(c.open, c.close) - c.low
            val uw = c.high - max(c.open, c.close)
            if (candles[i - 1].close < candles[i - 3].close && lw >= m * body && uw <= 0.5 * body) {
                out[i] = StrategySignal(SignalType.ENTER_LONG)
            }
        }
        out
    }

    private fun shootingStar() = RuleDrivenStrategy(
        id = "pat_shooting_star",
        name = "Shooting Star",
        category = StrategyCategory.CHART_PATTERNS,
        description = "Bearish Shooting Star candlestick (upper wick >= 2x body, small lower wick) after upward swing.",
        entryConditions = "Upswing + upperWick >= 2*body + lowerWick <= 0.4*body.",
        exitConditions = "SL/TP.",
        stopLossRules = "Above Shooting Star high.",
        takeProfitRules = "3.4% TP.",
        defaultParams = mapOf("wickMult" to 2.0),
        defaultStopLossPct = 1.6,
        defaultTakeProfitPct = 3.4,
        requiredData = DataRequirement.OHLC,
        longConditions = "N/A",
        shortConditions = "Upper wick >= 2*body after 3-bar advance",
        marketRegimeCompatibility = listOf(MarketRegime.TREND_REVERSAL_CONDITIONS)
    ) { candles, rule ->
        val m = rule.param("wickMult", 2.0)
        val out = MutableList(candles.size) { StrategySignal() }
        for (i in 3 until candles.size) {
            val c = candles[i]
            val body = abs(c.close - c.open).coerceAtLeast((c.high - c.low) * 0.05)
            val lw = min(c.open, c.close) - c.low
            val uw = c.high - max(c.open, c.close)
            if (candles[i - 1].close > candles[i - 3].close && uw >= m * body && lw <= 0.5 * body) {
                out[i] = StrategySignal(SignalType.ENTER_SHORT)
            }
        }
        out
    }

    private fun engulfing() = RuleDrivenStrategy(
        id = "pat_engulfing",
        name = "Engulfing",
        category = StrategyCategory.CHART_PATTERNS,
        description = "Bullish and Bearish two-bar Engulfing reversal candles.",
        entryConditions = "Current candle body completely engulfs prior opposite candle body.",
        exitConditions = "SL/TP.",
        stopLossRules = "Beyond engulfing extreme.",
        takeProfitRules = "3.5% TP.",
        defaultParams = mapOf("minBodyPct" to 0.2),
        defaultStopLossPct = 1.7,
        defaultTakeProfitPct = 3.5,
        requiredData = DataRequirement.OHLC,
        longConditions = "Prev bearish, Curr bullish AND Open <= Prev.Close AND Close >= Prev.Open",
        shortConditions = "Prev bullish, Curr bearish AND Open >= Prev.Close AND Close <= Prev.Open",
        marketRegimeCompatibility = listOf(MarketRegime.TREND_REVERSAL_CONDITIONS, MarketRegime.RANGE_CONDITIONS)
    ) { candles, _ ->
        val out = MutableList(candles.size) { StrategySignal() }
        for (i in 1 until candles.size) {
            val p = candles[i - 1]; val c = candles[i]
            if (p.close < p.open && c.close > c.open && c.open <= p.close && c.close >= p.open) {
                out[i] = StrategySignal(SignalType.ENTER_LONG)
            } else if (p.close > p.open && c.close < c.open && c.open >= p.close && c.close <= p.open) {
                out[i] = StrategySignal(SignalType.ENTER_SHORT)
            }
        }
        out
    }

    private fun morningStar() = RuleDrivenStrategy(
        id = "pat_morning_star",
        name = "Morning Star",
        category = StrategyCategory.CHART_PATTERNS,
        description = "3-candle bullish Morning Star reversal pattern (large red -> small indecision -> strong green).",
        entryConditions = "Bar[i-2] bearish, Bar[i-1] small body, Bar[i] closes > midpoint of Bar[i-2].",
        exitConditions = "SL/TP.",
        stopLossRules = "Below Morning Star trough.",
        takeProfitRules = "3.8% TP.",
        defaultParams = mapOf("smallBodyMax" to 0.35),
        defaultStopLossPct = 1.7,
        defaultTakeProfitPct = 3.8,
        requiredData = DataRequirement.OHLC,
        longConditions = "Bearish bar -> small star bar -> bullish close > midpoint(bar[i-2])",
        shortConditions = "N/A",
        marketRegimeCompatibility = listOf(MarketRegime.TREND_REVERSAL_CONDITIONS)
    ) { candles, rule ->
        val sb = rule.param("smallBodyMax", 0.35)
        val out = MutableList(candles.size) { StrategySignal() }
        for (i in 2 until candles.size) {
            val c0 = candles[i - 2]; val c1 = candles[i - 1]; val c2 = candles[i]
            val b0 = c0.open - c0.close
            val b1 = abs(c1.close - c1.open)
            val r1 = (c1.high - c1.low).coerceAtLeast(1e-9)
            val mid0 = (c0.open + c0.close) * 0.5
            if (b0 > 0 && b1 / r1 <= sb && c2.close > c2.open && c2.close > mid0) {
                out[i] = StrategySignal(SignalType.ENTER_LONG)
            }
        }
        out
    }

    private fun eveningStar() = RuleDrivenStrategy(
        id = "pat_evening_star",
        name = "Evening Star",
        category = StrategyCategory.CHART_PATTERNS,
        description = "3-candle bearish Evening Star reversal pattern (large green -> small indecision -> strong red).",
        entryConditions = "Bar[i-2] bullish, Bar[i-1] small body, Bar[i] closes < midpoint of Bar[i-2].",
        exitConditions = "SL/TP.",
        stopLossRules = "Above Evening Star peak.",
        takeProfitRules = "3.8% TP.",
        defaultParams = mapOf("smallBodyMax" to 0.35),
        defaultStopLossPct = 1.7,
        defaultTakeProfitPct = 3.8,
        requiredData = DataRequirement.OHLC,
        longConditions = "N/A",
        shortConditions = "Bullish bar -> small star bar -> bearish close < midpoint(bar[i-2])",
        marketRegimeCompatibility = listOf(MarketRegime.TREND_REVERSAL_CONDITIONS)
    ) { candles, rule ->
        val sb = rule.param("smallBodyMax", 0.35)
        val out = MutableList(candles.size) { StrategySignal() }
        for (i in 2 until candles.size) {
            val c0 = candles[i - 2]; val c1 = candles[i - 1]; val c2 = candles[i]
            val b0 = c0.close - c0.open
            val b1 = abs(c1.close - c1.open)
            val r1 = (c1.high - c1.low).coerceAtLeast(1e-9)
            val mid0 = (c0.open + c0.close) * 0.5
            if (b0 > 0 && b1 / r1 <= sb && c2.close < c2.open && c2.close < mid0) {
                out[i] = StrategySignal(SignalType.ENTER_SHORT)
            }
        }
        out
    }

    private fun dojiReversal() = RuleDrivenStrategy(
        id = "pat_doji_reversal",
        name = "Doji Reversal",
        category = StrategyCategory.CHART_PATTERNS,
        description = "Trades confirmation candle breaking out of a prior indecision Doji (body <= 12% of range).",
        entryConditions = "Prior bar is Doji after 3-bar move, current bar confirms reversal.",
        exitConditions = "SL/TP.",
        stopLossRules = "Beyond Doji wick.",
        takeProfitRules = "3.2% TP.",
        defaultParams = mapOf("dojiMaxRatio" to 0.12),
        defaultStopLossPct = 1.5,
        defaultTakeProfitPct = 3.2,
        requiredData = DataRequirement.OHLC,
        longConditions = "Doji[i-1] after decline AND Close[i] > High[i-1]",
        shortConditions = "Doji[i-1] after rally AND Close[i] < Low[i-1]",
        marketRegimeCompatibility = listOf(MarketRegime.TREND_REVERSAL_CONDITIONS, MarketRegime.RANGE_CONDITIONS)
    ) { candles, rule ->
        val dr = rule.param("dojiMaxRatio", 0.12)
        val out = MutableList(candles.size) { StrategySignal() }
        for (i in 4 until candles.size) {
            val d = candles[i - 1]
            val rng = (d.high - d.low).coerceAtLeast(1e-9)
            val isDoji = abs(d.close - d.open) / rng <= dr
            if (isDoji) {
                if (candles[i - 2].close < candles[i - 4].close && candles[i].close > d.high) out[i] = StrategySignal(SignalType.ENTER_LONG)
                else if (candles[i - 2].close > candles[i - 4].close && candles[i].close < d.low) out[i] = StrategySignal(SignalType.ENTER_SHORT)
            }
        }
        out
    }
}
