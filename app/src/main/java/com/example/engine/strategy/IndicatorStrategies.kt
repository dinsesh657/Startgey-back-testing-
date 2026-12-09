package com.example.engine.strategy

import com.example.domain.model.DataRequirement
import com.example.domain.model.MarketRegime
import com.example.domain.model.SignalType
import com.example.domain.model.StrategyCategory
import com.example.domain.model.StrategySignal
import com.example.engine.indicators.Indicators
import kotlin.math.max
import kotlin.math.min

object IndicatorStrategies {

    fun all(): List<TradingStrategy> = listOf(
        smaCrossover(),
        emaCrossover(),
        rsiReversal(),
        rsiDivergence(),
        macdCrossover(),
        bollingerBandReversal(),
        bollingerSqueeze(),
        stochasticStrategy(),
        adxTrend(),
        supertrend(),
        ichimokuStrategy(),
        cciStrategy(),
        parabolicSar(),
        donchianChannel(),
        keltnerChannel(),
        atrBreakout(),
        obvStrategy(),
        mfiStrategy()
    )

    private fun smaCrossover() = RuleDrivenStrategy(
        id = "ind_sma_crossover",
        name = "SMA Crossover",
        category = StrategyCategory.INDICATOR,
        description = "Classic dual Simple Moving Average crossover capturing sustained directional trend transitions.",
        entryConditions = "Fast SMA crosses above Slow SMA (Long) or below Slow SMA (Short).",
        exitConditions = "Opposite SMA crossover or SL/TP trigger.",
        stopLossRules = "Percentage stop below entry or slow SMA breach.",
        takeProfitRules = "Trend-following target or exit on reverse cross.",
        defaultParams = mapOf("fastPeriod" to 10.0, "slowPeriod" to 30.0),
        defaultStopLossPct = 2.5,
        defaultTakeProfitPct = 6.0,
        requiredData = DataRequirement.OHLC,
        longConditions = "SMA(fast)[i] > SMA(slow)[i] AND SMA(fast)[i-1] <= SMA(slow)[i-1]",
        shortConditions = "SMA(fast)[i] < SMA(slow)[i] AND SMA(fast)[i-1] >= SMA(slow)[i-1]",
        marketRegimeCompatibility = listOf(MarketRegime.STRONG_UPTREND, MarketRegime.STRONG_DOWNTREND)
    ) { candles, rule ->
        val fastP = rule.intParam("fastPeriod", 10)
        val slowP = rule.intParam("slowPeriod", 30)
        val closes = DoubleArray(candles.size) { candles[it].close }
        val fast = Indicators.sma(closes, fastP)
        val slow = Indicators.sma(closes, slowP)
        val out = MutableList(candles.size) { StrategySignal() }
        for (i in 1 until candles.size) {
            if (fast[i].isNaN() || slow[i].isNaN() || fast[i - 1].isNaN() || slow[i - 1].isNaN()) continue
            if (fast[i] > slow[i] && fast[i - 1] <= slow[i - 1]) out[i] = StrategySignal(SignalType.ENTER_LONG)
            else if (fast[i] < slow[i] && fast[i - 1] >= slow[i - 1]) out[i] = StrategySignal(SignalType.ENTER_SHORT)
        }
        out
    }

    fun emaCrossover() = RuleDrivenStrategy(
        id = "ind_ema_crossover",
        name = "EMA Crossover",
        category = StrategyCategory.INDICATOR,
        description = "Exponential Moving Average fast/slow crossover with faster responsiveness to recent price momentum.",
        entryConditions = "EMA(fast) crosses above EMA(slow) for Long; crosses below for Short.",
        exitConditions = "Opposite EMA crossover, Stop Loss, or Take Profit.",
        stopLossRules = "Configured fixed % Stop Loss.",
        takeProfitRules = "Configured fixed % Take Profit or crossover reversal.",
        defaultParams = mapOf("emaFast" to 9.0, "emaSlow" to 21.0),
        defaultStopLossPct = 2.0,
        defaultTakeProfitPct = 5.0,
        requiredData = DataRequirement.OHLC,
        longConditions = "EMA(fast)[i] > EMA(slow)[i] AND EMA(fast)[i-1] <= EMA(slow)[i-1]",
        shortConditions = "EMA(fast)[i] < EMA(slow)[i] AND EMA(fast)[i-1] >= EMA(slow)[i-1]",
        marketRegimeCompatibility = listOf(MarketRegime.STRONG_UPTREND, MarketRegime.STRONG_DOWNTREND, MarketRegime.VOLATILITY_EXPANSION)
    ) { candles, rule ->
        val fastP = rule.intParam("emaFast", 9)
        val slowP = rule.intParam("emaSlow", 21)
        val closes = DoubleArray(candles.size) { candles[it].close }
        val fast = Indicators.ema(closes, fastP)
        val slow = Indicators.ema(closes, slowP)
        val out = MutableList(candles.size) { StrategySignal() }
        for (i in 1 until candles.size) {
            if (fast[i].isNaN() || slow[i].isNaN() || fast[i - 1].isNaN() || slow[i - 1].isNaN()) continue
            if (fast[i] > slow[i] && fast[i - 1] <= slow[i - 1]) out[i] = StrategySignal(SignalType.ENTER_LONG)
            else if (fast[i] < slow[i] && fast[i - 1] >= slow[i - 1]) out[i] = StrategySignal(SignalType.ENTER_SHORT)
        }
        out
    }

    private fun rsiReversal() = RuleDrivenStrategy(
        id = "ind_rsi_reversal",
        name = "RSI Reversal",
        category = StrategyCategory.INDICATOR,
        description = "Enters when Wilder RSI recovers from oversold territory or drops out of overbought territory.",
        entryConditions = "RSI crosses above oversold threshold (Long) or below overbought threshold (Short).",
        exitConditions = "RSI reaches neutral/opposite extreme or SL/TP hit.",
        stopLossRules = "Fixed % Stop Loss below reversal swing.",
        takeProfitRules = "Target RSI midline/opposite band or TP%.",
        defaultParams = mapOf("rsiPeriod" to 14.0, "oversold" to 30.0, "overbought" to 70.0),
        defaultStopLossPct = 2.0,
        defaultTakeProfitPct = 3.5,
        requiredData = DataRequirement.OHLC,
        longConditions = "RSI[i-1] < oversold AND RSI[i] >= oversold",
        shortConditions = "RSI[i-1] > overbought AND RSI[i] <= overbought",
        marketRegimeCompatibility = listOf(MarketRegime.SIDEWAYS_MARKET, MarketRegime.RANGE_CONDITIONS, MarketRegime.TREND_REVERSAL_CONDITIONS)
    ) { candles, rule ->
        val p = rule.intParam("rsiPeriod", 14)
        val os = rule.param("oversold", 30.0)
        val ob = rule.param("overbought", 70.0)
        val closes = DoubleArray(candles.size) { candles[it].close }
        val rsi = Indicators.rsi(closes, p)
        val out = MutableList(candles.size) { StrategySignal() }
        for (i in 1 until candles.size) {
            if (rsi[i].isNaN() || rsi[i - 1].isNaN()) continue
            if (rsi[i - 1] < os && rsi[i] >= os) out[i] = StrategySignal(SignalType.ENTER_LONG)
            else if (rsi[i - 1] > ob && rsi[i] <= ob) out[i] = StrategySignal(SignalType.ENTER_SHORT)
        }
        out
    }

    private fun rsiDivergence() = RuleDrivenStrategy(
        id = "ind_rsi_divergence",
        name = "RSI Divergence",
        category = StrategyCategory.INDICATOR,
        description = "Detects regular bullish/bearish divergence between rolling price extremes and Wilder RSI.",
        entryConditions = "Price makes lower low while RSI makes higher low (Bullish), or vice versa (Bearish).",
        exitConditions = "Divergence target reached or opposite signal.",
        stopLossRules = "Below divergence low / above divergence high.",
        takeProfitRules = "2.2x risk.",
        defaultParams = mapOf("rsiPeriod" to 14.0, "divLookback" to 15.0),
        defaultStopLossPct = 2.0,
        defaultTakeProfitPct = 4.2,
        requiredData = DataRequirement.OHLC,
        longConditions = "Low[i] < min(Low[i-N..i-3]) AND RSI[i] > min(RSI[i-N..i-3]) + 3 AND RSI[i] < 45",
        shortConditions = "High[i] > max(High[i-N..i-3]) AND RSI[i] < max(RSI[i-N..i-3]) - 3 AND RSI[i] > 55",
        marketRegimeCompatibility = listOf(MarketRegime.TREND_REVERSAL_CONDITIONS, MarketRegime.WEAK_UPTREND, MarketRegime.WEAK_DOWNTREND)
    ) { candles, rule ->
        val p = rule.intParam("rsiPeriod", 14)
        val lb = rule.intParam("divLookback", 15).coerceAtLeast(6)
        val closes = DoubleArray(candles.size) { candles[it].close }
        val rsi = Indicators.rsi(closes, p)
        val out = MutableList(candles.size) { StrategySignal() }
        for (i in (p + lb) until candles.size) {
            if (rsi[i].isNaN()) continue
            var prevMinLow = Double.MAX_VALUE; var prevMinRsi = Double.MAX_VALUE
            var prevMaxHigh = -Double.MAX_VALUE; var prevMaxRsi = -Double.MAX_VALUE
            for (j in (i - lb)..(i - 3)) {
                prevMinLow = min(prevMinLow, candles[j].low)
                prevMaxHigh = max(prevMaxHigh, candles[j].high)
                if (!rsi[j].isNaN()) {
                    prevMinRsi = min(prevMinRsi, rsi[j])
                    prevMaxRsi = max(prevMaxRsi, rsi[j])
                }
            }
            if (candles[i].low < prevMinLow && rsi[i] > prevMinRsi + 3.0 && rsi[i] < 45.0 && candles[i].close > candles[i].open) {
                out[i] = StrategySignal(SignalType.ENTER_LONG)
            } else if (candles[i].high > prevMaxHigh && rsi[i] < prevMaxRsi - 3.0 && rsi[i] > 55.0 && candles[i].close < candles[i].open) {
                out[i] = StrategySignal(SignalType.ENTER_SHORT)
            }
        }
        out
    }

    private fun macdCrossover() = RuleDrivenStrategy(
        id = "ind_macd_crossover",
        name = "MACD Crossover",
        category = StrategyCategory.INDICATOR,
        description = "Trades MACD line crossovers against its signal line with histogram momentum confirmation.",
        entryConditions = "MACD line crosses above Signal line (Long) or below Signal line (Short).",
        exitConditions = "Opposite MACD crossover or SL/TP.",
        stopLossRules = "Fixed % Stop Loss.",
        takeProfitRules = "Configured % Take Profit.",
        defaultParams = mapOf("fast" to 12.0, "slow" to 26.0, "signal" to 9.0),
        defaultStopLossPct = 2.2,
        defaultTakeProfitPct = 4.8,
        requiredData = DataRequirement.OHLC,
        longConditions = "MACD[i] > Signal[i] AND MACD[i-1] <= Signal[i-1]",
        shortConditions = "MACD[i] < Signal[i] AND MACD[i-1] >= Signal[i-1]",
        marketRegimeCompatibility = listOf(MarketRegime.STRONG_UPTREND, MarketRegime.STRONG_DOWNTREND, MarketRegime.WEAK_UPTREND)
    ) { candles, rule ->
        val f = rule.intParam("fast", 12)
        val s = rule.intParam("slow", 26)
        val sig = rule.intParam("signal", 9)
        val closes = DoubleArray(candles.size) { candles[it].close }
        val m = Indicators.macd(closes, f, s, sig)
        val out = MutableList(candles.size) { StrategySignal() }
        for (i in 1 until candles.size) {
            if (m.macdLine[i].isNaN() || m.signalLine[i].isNaN() || m.macdLine[i - 1].isNaN() || m.signalLine[i - 1].isNaN()) continue
            if (m.macdLine[i] > m.signalLine[i] && m.macdLine[i - 1] <= m.signalLine[i - 1]) out[i] = StrategySignal(SignalType.ENTER_LONG)
            else if (m.macdLine[i] < m.signalLine[i] && m.macdLine[i - 1] >= m.signalLine[i - 1]) out[i] = StrategySignal(SignalType.ENTER_SHORT)
        }
        out
    }

    private fun bollingerBandReversal() = RuleDrivenStrategy(
        id = "ind_bb_reversal",
        name = "Bollinger Band Reversal",
        category = StrategyCategory.INDICATOR,
        description = "Fades extreme outer-band excursions when price closes back inside the 2-sigma Bollinger envelope.",
        entryConditions = "Previous close outside band, current close re-enters inside band.",
        exitConditions = "Middle SMA(20) reversion or SL/TP.",
        stopLossRules = "Outside outer band extreme.",
        takeProfitRules = "Opposing band or configured TP%.",
        defaultParams = mapOf("period" to 20.0, "stdDev" to 2.0),
        defaultStopLossPct = 1.8,
        defaultTakeProfitPct = 3.2,
        requiredData = DataRequirement.OHLC,
        longConditions = "Close[i-1] < Lower[i-1] AND Close[i] >= Lower[i]",
        shortConditions = "Close[i-1] > Upper[i-1] AND Close[i] <= Upper[i]",
        marketRegimeCompatibility = listOf(MarketRegime.SIDEWAYS_MARKET, MarketRegime.RANGE_CONDITIONS)
    ) { candles, rule ->
        val p = rule.intParam("period", 20)
        val sd = rule.param("stdDev", 2.0)
        val closes = DoubleArray(candles.size) { candles[it].close }
        val bb = Indicators.bollingerBands(closes, p, sd)
        val out = MutableList(candles.size) { StrategySignal() }
        for (i in 1 until candles.size) {
            if (bb.lower[i].isNaN() || bb.lower[i - 1].isNaN()) continue
            if (closes[i - 1] < bb.lower[i - 1] && closes[i] >= bb.lower[i]) out[i] = StrategySignal(SignalType.ENTER_LONG)
            else if (closes[i - 1] > bb.upper[i - 1] && closes[i] <= bb.upper[i]) out[i] = StrategySignal(SignalType.ENTER_SHORT)
            else if (closes[i - 1] < bb.middle[i - 1] && closes[i] >= bb.middle[i]) out[i] = StrategySignal(SignalType.EXIT_LONG)
            else if (closes[i - 1] > bb.middle[i - 1] && closes[i] <= bb.middle[i]) out[i] = StrategySignal(SignalType.EXIT_SHORT)
        }
        out
    }

    private fun bollingerSqueeze() = RuleDrivenStrategy(
        id = "ind_bb_squeeze",
        name = "Bollinger Squeeze",
        category = StrategyCategory.INDICATOR,
        description = "Waits for multi-bar BandWidth compression then trades the directional outer-band expansion.",
        entryConditions = "Prior BandWidth at 20-bar low followed by close outside Upper/Lower band.",
        exitConditions = "Close crosses back inside Middle Band.",
        stopLossRules = "Middle Band / configured SL%.",
        takeProfitRules = "Expansion target TP%.",
        defaultParams = mapOf("period" to 20.0, "stdDev" to 2.0),
        defaultStopLossPct = 2.0,
        defaultTakeProfitPct = 5.0,
        requiredData = DataRequirement.OHLC,
        longConditions = "Min BandWidth squeeze recently AND Close > Upper Band",
        shortConditions = "Min BandWidth squeeze recently AND Close < Lower Band",
        marketRegimeCompatibility = listOf(MarketRegime.VOLATILITY_CONTRACTION, MarketRegime.VOLATILITY_EXPANSION, MarketRegime.BREAKOUT_CONDITIONS)
    ) { candles, rule ->
        val p = rule.intParam("period", 20)
        val sd = rule.param("stdDev", 2.0)
        val closes = DoubleArray(candles.size) { candles[it].close }
        val bb = Indicators.bollingerBands(closes, p, sd)
        val out = MutableList(candles.size) { StrategySignal() }
        for (i in (p + 20) until candles.size) {
            if (bb.bandWidth[i].isNaN()) continue
            var minBw = Double.MAX_VALUE
            for (j in (i - 20) until i) {
                if (!bb.bandWidth[j].isNaN()) minBw = min(minBw, bb.bandWidth[j])
            }
            val wasSqueezed = bb.bandWidth[i - 1] <= minBw * 1.15
            if (wasSqueezed && closes[i] > bb.upper[i]) out[i] = StrategySignal(SignalType.ENTER_LONG)
            else if (wasSqueezed && closes[i] < bb.lower[i]) out[i] = StrategySignal(SignalType.ENTER_SHORT)
        }
        out
    }

    private fun stochasticStrategy() = RuleDrivenStrategy(
        id = "ind_stochastic",
        name = "Stochastic",
        category = StrategyCategory.INDICATOR,
        description = "Stochastic %K/%D crossover inside oversold (<25) and overbought (>75) zones.",
        entryConditions = "%K crosses above %D below 25 (Long) or below %D above 75 (Short).",
        exitConditions = "Opposite %K/%D cross or SL/TP.",
        stopLossRules = "Fixed % Stop Loss.",
        takeProfitRules = "Fixed % Take Profit.",
        defaultParams = mapOf("kPeriod" to 14.0, "dPeriod" to 3.0),
        defaultStopLossPct = 1.8,
        defaultTakeProfitPct = 3.5,
        requiredData = DataRequirement.OHLC,
        longConditions = "%K[i] > %D[i] AND %K[i-1] <= %D[i-1] AND %K[i] < 30",
        shortConditions = "%K[i] < %D[i] AND %K[i-1] >= %D[i-1] AND %K[i] > 70",
        marketRegimeCompatibility = listOf(MarketRegime.SIDEWAYS_MARKET, MarketRegime.RANGE_CONDITIONS)
    ) { candles, rule ->
        val kP = rule.intParam("kPeriod", 14)
        val dP = rule.intParam("dPeriod", 3)
        val st = Indicators.stochastic(candles, kP, dP)
        val out = MutableList(candles.size) { StrategySignal() }
        for (i in 1 until candles.size) {
            if (st.k[i].isNaN() || st.d[i].isNaN() || st.k[i - 1].isNaN() || st.d[i - 1].isNaN()) continue
            if (st.k[i] > st.d[i] && st.k[i - 1] <= st.d[i - 1] && st.k[i] < 30.0) out[i] = StrategySignal(SignalType.ENTER_LONG)
            else if (st.k[i] < st.d[i] && st.k[i - 1] >= st.d[i - 1] && st.k[i] > 70.0) out[i] = StrategySignal(SignalType.ENTER_SHORT)
        }
        out
    }

    private fun adxTrend() = RuleDrivenStrategy(
        id = "ind_adx_trend",
        name = "ADX Trend",
        category = StrategyCategory.INDICATOR,
        description = "Uses ADX trend strength filter (>= 22) paired with +DI / -DI directional crossovers.",
        entryConditions = "ADX >= threshold AND +DI crosses above -DI (Long) or -DI crosses above +DI (Short).",
        exitConditions = "DI reversal cross or ADX drops below 16.",
        stopLossRules = "2.2% SL or DI cross.",
        takeProfitRules = "5.5% TP.",
        defaultParams = mapOf("adxPeriod" to 14.0, "adxMin" to 22.0),
        defaultStopLossPct = 2.2,
        defaultTakeProfitPct = 5.5,
        requiredData = DataRequirement.OHLC,
        longConditions = "ADX >= adxMin AND +DI > -DI (crossover)",
        shortConditions = "ADX >= adxMin AND -DI > +DI (crossover)",
        marketRegimeCompatibility = listOf(MarketRegime.STRONG_UPTREND, MarketRegime.STRONG_DOWNTREND)
    ) { candles, rule ->
        val p = rule.intParam("adxPeriod", 14)
        val minAdx = rule.param("adxMin", 22.0)
        val res = Indicators.adx(candles, p)
        val out = MutableList(candles.size) { StrategySignal() }
        for (i in 1 until candles.size) {
            if (res.adx[i].isNaN() || res.plusDi[i - 1].isNaN()) continue
            if (res.adx[i] >= minAdx) {
                if (res.plusDi[i] > res.minusDi[i] && res.plusDi[i - 1] <= res.minusDi[i - 1]) out[i] = StrategySignal(SignalType.ENTER_LONG)
                else if (res.minusDi[i] > res.plusDi[i] && res.minusDi[i - 1] <= res.plusDi[i - 1]) out[i] = StrategySignal(SignalType.ENTER_SHORT)
            } else if (res.adx[i] < 16.0) {
                out[i] = StrategySignal(SignalType.EXIT_ALL)
            }
        }
        out
    }

    private fun supertrend() = RuleDrivenStrategy(
        id = "ind_supertrend",
        name = "Supertrend",
        category = StrategyCategory.INDICATOR,
        description = "Volatility-adaptive ATR Supertrend flip strategy.",
        entryConditions = "Supertrend flips from bearish to bullish (Long) or bullish to bearish (Short).",
        exitConditions = "Opposite Supertrend flip.",
        stopLossRules = "Supertrend band / SL%.",
        takeProfitRules = "Trail until trend flip or TP%.",
        defaultParams = mapOf("atrPeriod" to 10.0, "multiplier" to 3.0),
        defaultStopLossPct = 2.5,
        defaultTakeProfitPct = 6.5,
        requiredData = DataRequirement.OHLC,
        longConditions = "Supertrend.isUptrend[i] == true AND Supertrend.isUptrend[i-1] == false",
        shortConditions = "Supertrend.isUptrend[i] == false AND Supertrend.isUptrend[i-1] == true",
        marketRegimeCompatibility = listOf(MarketRegime.STRONG_UPTREND, MarketRegime.STRONG_DOWNTREND, MarketRegime.HIGH_VOLATILITY)
    ) { candles, rule ->
        val p = rule.intParam("atrPeriod", 10)
        val m = rule.param("multiplier", 3.0)
        val st = Indicators.supertrend(candles, p, m)
        val out = MutableList(candles.size) { StrategySignal() }
        for (i in (p + 1) until candles.size) {
            if (st.isUptrend[i] && !st.isUptrend[i - 1]) out[i] = StrategySignal(SignalType.ENTER_LONG)
            else if (!st.isUptrend[i] && st.isUptrend[i - 1]) out[i] = StrategySignal(SignalType.ENTER_SHORT)
        }
        out
    }

    private fun ichimokuStrategy() = RuleDrivenStrategy(
        id = "ind_ichimoku",
        name = "Ichimoku",
        category = StrategyCategory.INDICATOR,
        description = "Causal Ichimoku Tenkan/Kijun crossover filtered by Kumo Cloud trend alignment.",
        entryConditions = "Tenkan crosses Kijun above Kumo Cloud (Long) or below Kumo Cloud (Short).",
        exitConditions = "Opposite Tenkan/Kijun cross.",
        stopLossRules = "Below Kijun / Cloud edge.",
        takeProfitRules = "Trend continuation TP%.",
        defaultParams = mapOf("tenkan" to 9.0, "kijun" to 26.0, "senkouB" to 52.0),
        defaultStopLossPct = 2.4,
        defaultTakeProfitPct = 5.5,
        requiredData = DataRequirement.OHLC,
        longConditions = "Tenkan > Kijun cross AND Close > max(SenkouA, SenkouB)",
        shortConditions = "Tenkan < Kijun cross AND Close < min(SenkouA, SenkouB)",
        marketRegimeCompatibility = listOf(MarketRegime.STRONG_UPTREND, MarketRegime.STRONG_DOWNTREND)
    ) { candles, rule ->
        val t = rule.intParam("tenkan", 9)
        val k = rule.intParam("kijun", 26)
        val sb = rule.intParam("senkouB", 52)
        val ich = Indicators.ichimoku(candles, t, k, sb)
        val out = MutableList(candles.size) { StrategySignal() }
        for (i in 1 until candles.size) {
            if (ich.tenkan[i].isNaN() || ich.kijun[i].isNaN() || ich.senkouA[i].isNaN() || ich.senkouB[i].isNaN()) continue
            val cloudTop = max(ich.senkouA[i], ich.senkouB[i])
            val cloudBot = min(ich.senkouA[i], ich.senkouB[i])
            if (ich.tenkan[i] > ich.kijun[i] && ich.tenkan[i - 1] <= ich.kijun[i - 1] && candles[i].close > cloudTop) {
                out[i] = StrategySignal(SignalType.ENTER_LONG)
            } else if (ich.tenkan[i] < ich.kijun[i] && ich.tenkan[i - 1] >= ich.kijun[i - 1] && candles[i].close < cloudBot) {
                out[i] = StrategySignal(SignalType.ENTER_SHORT)
            }
        }
        out
    }

    private fun cciStrategy() = RuleDrivenStrategy(
        id = "ind_cci",
        name = "CCI",
        category = StrategyCategory.INDICATOR,
        description = "Commodity Channel Index mean-reversion cross back across +/-100 levels.",
        entryConditions = "CCI crosses back above -100 (Long) or below +100 (Short).",
        exitConditions = "CCI crosses 0 or opposite extreme.",
        stopLossRules = "1.8% SL.",
        takeProfitRules = "3.6% TP.",
        defaultParams = mapOf("cciPeriod" to 20.0, "threshold" to 100.0),
        defaultStopLossPct = 1.8,
        defaultTakeProfitPct = 3.6,
        requiredData = DataRequirement.OHLC,
        longConditions = "CCI[i-1] < -100 AND CCI[i] >= -100",
        shortConditions = "CCI[i-1] > +100 AND CCI[i] <= +100",
        marketRegimeCompatibility = listOf(MarketRegime.RANGE_CONDITIONS, MarketRegime.SIDEWAYS_MARKET)
    ) { candles, rule ->
        val p = rule.intParam("cciPeriod", 20)
        val th = rule.param("threshold", 100.0)
        val cci = Indicators.cci(candles, p)
        val out = MutableList(candles.size) { StrategySignal() }
        for (i in 1 until candles.size) {
            if (cci[i].isNaN() || cci[i - 1].isNaN()) continue
            if (cci[i - 1] < -th && cci[i] >= -th) out[i] = StrategySignal(SignalType.ENTER_LONG)
            else if (cci[i - 1] > th && cci[i] <= th) out[i] = StrategySignal(SignalType.ENTER_SHORT)
        }
        out
    }

    private fun parabolicSar() = RuleDrivenStrategy(
        id = "ind_parabolic_sar",
        name = "Parabolic SAR",
        category = StrategyCategory.INDICATOR,
        description = "Stop-and-Reverse parabolic acceleration system tracking accelerating trends.",
        entryConditions = "Price flips above SAR dots (Long) or below SAR dots (Short).",
        exitConditions = "SAR flip reversal.",
        stopLossRules = "SAR value / SL%.",
        takeProfitRules = "Trail until SAR flip.",
        defaultParams = mapOf("step" to 0.02, "maxStep" to 0.2),
        defaultStopLossPct = 2.2,
        defaultTakeProfitPct = 5.0,
        requiredData = DataRequirement.OHLC,
        longConditions = "Close[i] > SAR[i] AND Close[i-1] <= SAR[i-1]",
        shortConditions = "Close[i] < SAR[i] AND Close[i-1] >= SAR[i-1]",
        marketRegimeCompatibility = listOf(MarketRegime.STRONG_UPTREND, MarketRegime.STRONG_DOWNTREND)
    ) { candles, rule ->
        val step = rule.param("step", 0.02)
        val maxS = rule.param("maxStep", 0.2)
        val sar = Indicators.parabolicSar(candles, step, maxS)
        val out = MutableList(candles.size) { StrategySignal() }
        for (i in 2 until candles.size) {
            if (sar[i].isNaN() || sar[i - 1].isNaN()) continue
            if (candles[i].close > sar[i] && candles[i - 1].close <= sar[i - 1]) out[i] = StrategySignal(SignalType.ENTER_LONG)
            else if (candles[i].close < sar[i] && candles[i - 1].close >= sar[i - 1]) out[i] = StrategySignal(SignalType.ENTER_SHORT)
        }
        out
    }

    private fun donchianChannel() = RuleDrivenStrategy(
        id = "ind_donchian_channel",
        name = "Donchian Channel",
        category = StrategyCategory.INDICATOR,
        description = "Turtle-style N-bar Donchian channel breakout with trailing exit on M-bar channel.",
        entryConditions = "Close breaks above prior N-bar Donchian Upper (Long) or below Lower (Short).",
        exitConditions = "Close crosses opposing Donchian Midline or SL/TP.",
        stopLossRules = "2.2% SL or channel midpoint.",
        takeProfitRules = "6.0% TP or trailing exit.",
        defaultParams = mapOf("entryPeriod" to 20.0, "exitPeriod" to 10.0),
        defaultStopLossPct = 2.2,
        defaultTakeProfitPct = 6.0,
        requiredData = DataRequirement.OHLC,
        longConditions = "Close[i] > DonchianUpper(entryPeriod)[i-1]",
        shortConditions = "Close[i] < DonchianLower(entryPeriod)[i-1]",
        marketRegimeCompatibility = listOf(MarketRegime.BREAKOUT_CONDITIONS, MarketRegime.STRONG_UPTREND, MarketRegime.STRONG_DOWNTREND)
    ) { candles, rule ->
        val ep = rule.intParam("entryPeriod", 20)
        val xp = rule.intParam("exitPeriod", 10)
        val donEntry = Indicators.donchian(candles, ep)
        val donExit = Indicators.donchian(candles, xp)
        val out = MutableList(candles.size) { StrategySignal() }
        for (i in 1 until candles.size) {
            val u = donEntry.upper[i - 1]
            val l = donEntry.lower[i - 1]
            if (u.isNaN() || l.isNaN()) continue
            val c = candles[i].close
            if (c > u) out[i] = StrategySignal(SignalType.ENTER_LONG)
            else if (c < l) out[i] = StrategySignal(SignalType.ENTER_SHORT)
            else if (!donExit.lower[i - 1].isNaN() && c < donExit.lower[i - 1]) out[i] = StrategySignal(SignalType.EXIT_LONG)
            else if (!donExit.upper[i - 1].isNaN() && c > donExit.upper[i - 1]) out[i] = StrategySignal(SignalType.EXIT_SHORT)
        }
        out
    }

    private fun keltnerChannel() = RuleDrivenStrategy(
        id = "ind_keltner_channel",
        name = "Keltner Channel",
        category = StrategyCategory.INDICATOR,
        description = "ATR-envelope EMA channel breakout capturing volatility-adjusted trend bursts.",
        entryConditions = "Close breaks outside EMA +/- k*ATR channel.",
        exitConditions = "Close crosses back through EMA midline.",
        stopLossRules = "Midline EMA or SL%.",
        takeProfitRules = "5.0% TP.",
        defaultParams = mapOf("period" to 20.0, "atrMult" to 2.0),
        defaultStopLossPct = 2.0,
        defaultTakeProfitPct = 5.0,
        requiredData = DataRequirement.OHLC,
        longConditions = "Close[i] > KeltnerUpper[i] AND Close[i-1] <= KeltnerUpper[i-1]",
        shortConditions = "Close[i] < KeltnerLower[i] AND Close[i-1] >= KeltnerLower[i-1]",
        marketRegimeCompatibility = listOf(MarketRegime.VOLATILITY_EXPANSION, MarketRegime.BREAKOUT_CONDITIONS)
    ) { candles, rule ->
        val p = rule.intParam("period", 20)
        val m = rule.param("atrMult", 2.0)
        val kc = Indicators.keltner(candles, p, m)
        val out = MutableList(candles.size) { StrategySignal() }
        for (i in 1 until candles.size) {
            if (kc.upper[i].isNaN() || kc.upper[i - 1].isNaN()) continue
            val c = candles[i].close
            val prev = candles[i - 1].close
            if (c > kc.upper[i] && prev <= kc.upper[i - 1]) out[i] = StrategySignal(SignalType.ENTER_LONG)
            else if (c < kc.lower[i] && prev >= kc.lower[i - 1]) out[i] = StrategySignal(SignalType.ENTER_SHORT)
        }
        out
    }

    private fun atrBreakout() = RuleDrivenStrategy(
        id = "ind_atr_breakout",
        name = "ATR Breakout",
        category = StrategyCategory.INDICATOR,
        description = "Volatility expansion breakout triggered when bar move exceeds prevClose +/- k * ATR.",
        entryConditions = "Close > prevClose + k*ATR (Long) or < prevClose - k*ATR (Short).",
        exitConditions = "ATR trailing stop or TP.",
        stopLossRules = "1.5x ATR / SL%.",
        takeProfitRules = "3.0x ATR / TP%.",
        defaultParams = mapOf("atrPeriod" to 14.0, "atrMult" to 1.5),
        defaultStopLossPct = 2.0,
        defaultTakeProfitPct = 4.5,
        defaultTrailingAtrMult = 2.0,
        requiredData = DataRequirement.OHLC,
        longConditions = "Close[i] > Close[i-1] + atrMult * ATR(14)[i-1]",
        shortConditions = "Close[i] < Close[i-1] - atrMult * ATR(14)[i-1]",
        marketRegimeCompatibility = listOf(MarketRegime.VOLATILITY_EXPANSION, MarketRegime.HIGH_VOLATILITY)
    ) { candles, rule ->
        val p = rule.intParam("atrPeriod", 14)
        val m = rule.param("atrMult", 1.5)
        val atr = Indicators.atr(candles, p)
        val out = MutableList(candles.size) { StrategySignal() }
        for (i in (p + 1) until candles.size) {
            val a = atr[i - 1]
            if (a.isNaN()) continue
            val prev = candles[i - 1].close
            if (candles[i].close > prev + m * a) out[i] = StrategySignal(SignalType.ENTER_LONG)
            else if (candles[i].close < prev - m * a) out[i] = StrategySignal(SignalType.ENTER_SHORT)
        }
        out
    }

    private fun obvStrategy() = RuleDrivenStrategy(
        id = "ind_obv",
        name = "OBV",
        category = StrategyCategory.INDICATOR,
        description = "On-Balance Volume trend confirmation crossing its moving average alongside price trend.",
        entryConditions = "OBV crosses above OBV-EMA while price > EMA(20) (Long) or inverse (Short).",
        exitConditions = "OBV crosses back against OBV-EMA.",
        stopLossRules = "2.0% SL.",
        takeProfitRules = "4.5% TP.",
        defaultParams = mapOf("obvMa" to 20.0),
        defaultStopLossPct = 2.0,
        defaultTakeProfitPct = 4.5,
        requiredData = DataRequirement.OHLCV,
        longConditions = "OBV > EMA(OBV) cross AND Close > EMA(20)",
        shortConditions = "OBV < EMA(OBV) cross AND Close < EMA(20)",
        marketRegimeCompatibility = listOf(MarketRegime.STRONG_UPTREND, MarketRegime.BREAKOUT_CONDITIONS)
    ) { candles, rule ->
        val p = rule.intParam("obvMa", 20)
        val obv = Indicators.obv(candles)
        val obvMa = Indicators.ema(obv, p)
        val closes = DoubleArray(candles.size) { candles[it].close }
        val priceMa = Indicators.ema(closes, p)
        val out = MutableList(candles.size) { StrategySignal() }
        for (i in 1 until candles.size) {
            if (obvMa[i].isNaN() || obvMa[i - 1].isNaN() || priceMa[i].isNaN()) continue
            if (obv[i] > obvMa[i] && obv[i - 1] <= obvMa[i - 1] && closes[i] > priceMa[i]) {
                out[i] = StrategySignal(SignalType.ENTER_LONG)
            } else if (obv[i] < obvMa[i] && obv[i - 1] >= obvMa[i - 1] && closes[i] < priceMa[i]) {
                out[i] = StrategySignal(SignalType.ENTER_SHORT)
            }
        }
        out
    }

    private fun mfiStrategy() = RuleDrivenStrategy(
        id = "ind_mfi",
        name = "MFI",
        category = StrategyCategory.INDICATOR,
        description = "Money Flow Index volume-weighted oscillator reversing from 20/80 extremes.",
        entryConditions = "MFI crosses above 20 (Long) or below 80 (Short).",
        exitConditions = "MFI reaches opposite zone or SL/TP.",
        stopLossRules = "1.9% SL.",
        takeProfitRules = "3.8% TP.",
        defaultParams = mapOf("mfiPeriod" to 14.0, "oversold" to 20.0, "overbought" to 80.0),
        defaultStopLossPct = 1.9,
        defaultTakeProfitPct = 3.8,
        requiredData = DataRequirement.OHLCV,
        longConditions = "MFI[i-1] < 20 AND MFI[i] >= 20",
        shortConditions = "MFI[i-1] > 80 AND MFI[i] <= 80",
        marketRegimeCompatibility = listOf(MarketRegime.RANGE_CONDITIONS, MarketRegime.SIDEWAYS_MARKET)
    ) { candles, rule ->
        val p = rule.intParam("mfiPeriod", 14)
        val os = rule.param("oversold", 20.0)
        val ob = rule.param("overbought", 80.0)
        val mfi = Indicators.mfi(candles, p)
        val out = MutableList(candles.size) { StrategySignal() }
        for (i in 1 until candles.size) {
            if (mfi[i].isNaN() || mfi[i - 1].isNaN()) continue
            if (mfi[i - 1] < os && mfi[i] >= os) out[i] = StrategySignal(SignalType.ENTER_LONG)
            else if (mfi[i - 1] > ob && mfi[i] <= ob) out[i] = StrategySignal(SignalType.ENTER_SHORT)
        }
        out
    }
}
