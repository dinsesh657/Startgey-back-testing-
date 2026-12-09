package com.example.engine.strategy

import com.example.domain.model.DataRequirement
import com.example.domain.model.MarketRegime
import com.example.domain.model.SignalType
import com.example.domain.model.StrategyCategory
import com.example.domain.model.StrategySignal
import com.example.domain.model.Timeframe
import com.example.engine.indicators.Indicators
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.math.max
import kotlin.math.min

object TrendMeanVolSessionStrategies {

    fun all(): List<TradingStrategy> =
        trendAndMomentum() + meanReversion() + volatility() + sessionStrategies()

    // --- E. TREND AND MOMENTUM (8) ---
    private fun trendAndMomentum(): List<TradingStrategy> = listOf(
        RuleDrivenStrategy(
            id = "tm_trend_following",
            name = "Trend Following",
            category = StrategyCategory.TREND_MOMENTUM,
            description = "Long-term EMA(20/60) alignment with ADX trend confirmation.",
            entryConditions = "EMA(20) > EMA(60) AND ADX > 20 (Long); inverse for Short.",
            exitConditions = "EMA alignment breaks.",
            stopLossRules = "2.5% SL.",
            takeProfitRules = "6.5% TP.",
            defaultParams = mapOf("fast" to 20.0, "slow" to 60.0),
            defaultStopLossPct = 2.5,
            defaultTakeProfitPct = 6.5,
            requiredData = DataRequirement.OHLC,
            longConditions = "EMA(20) crosses > EMA(60) with ADX >= 20",
            shortConditions = "EMA(20) crosses < EMA(60) with ADX >= 20",
            marketRegimeCompatibility = listOf(MarketRegime.STRONG_UPTREND, MarketRegime.STRONG_DOWNTREND)
        ) { candles, rule ->
            val f = rule.intParam("fast", 20); val s = rule.intParam("slow", 60)
            val c = DoubleArray(candles.size) { candles[it].close }
            val ef = Indicators.ema(c, f); val es = Indicators.ema(c, s)
            val adx = Indicators.adx(candles, 14).adx
            MutableList(candles.size) { i ->
                if (i > 0 && !ef[i].isNaN() && !es[i].isNaN() && !ef[i - 1].isNaN() && !adx[i].isNaN() && adx[i] >= 20.0) {
                    if (ef[i] > es[i] && ef[i - 1] <= es[i - 1]) StrategySignal(SignalType.ENTER_LONG)
                    else if (ef[i] < es[i] && ef[i - 1] >= es[i - 1]) StrategySignal(SignalType.ENTER_SHORT)
                    else StrategySignal()
                } else StrategySignal()
            }
        },
        RuleDrivenStrategy(
            id = "tm_momentum_breakout",
            name = "Momentum Breakout",
            category = StrategyCategory.TREND_MOMENTUM,
            description = "Enters N-bar ROC momentum surges breaking 15-bar price range.",
            entryConditions = "ROC(10) > +1.5% AND Close > 15-bar High.",
            exitConditions = "ROC flips sign or SL/TP.",
            stopLossRules = "2.0% SL.",
            takeProfitRules = "5.0% TP.",
            defaultParams = mapOf("rocPeriod" to 10.0, "rocThresh" to 1.5),
            defaultStopLossPct = 2.0,
            defaultTakeProfitPct = 5.0,
            requiredData = DataRequirement.OHLC,
            longConditions = "ROC(10) >= +1.5% AND Close > 15-bar High",
            shortConditions = "ROC(10) <= -1.5% AND Close < 15-bar Low",
            marketRegimeCompatibility = listOf(MarketRegime.BREAKOUT_CONDITIONS, MarketRegime.VOLATILITY_EXPANSION)
        ) { candles, rule ->
            val rp = rule.intParam("rocPeriod", 10); val rt = rule.param("rocThresh", 1.5)
            val out = MutableList(candles.size) { StrategySignal() }
            for (i in max(15, rp) until candles.size) {
                val roc = ((candles[i].close - candles[i - rp].close) / candles[i - rp].close) * 100.0
                var hi = -Double.MAX_VALUE; var lo = Double.MAX_VALUE
                for (j in (i - 15) until i) { hi = max(hi, candles[j].high); lo = min(lo, candles[j].low) }
                if (roc >= rt && candles[i].close > hi) out[i] = StrategySignal(SignalType.ENTER_LONG)
                else if (roc <= -rt && candles[i].close < lo) out[i] = StrategySignal(SignalType.ENTER_SHORT)
            }
            out
        },
        RuleDrivenStrategy(
            id = "tm_momentum_pullback",
            name = "Momentum Pullback",
            category = StrategyCategory.TREND_MOMENTUM,
            description = "Buys shallow RSI(14) pullbacks (<45) inside strong uptrends (Close > EMA50).",
            entryConditions = "Close > EMA(50) AND RSI dips < 45 then ticks up.",
            exitConditions = "RSI > 72 or EMA(50) breach.",
            stopLossRules = "1.9% SL.",
            takeProfitRules = "4.2% TP.",
            defaultParams = mapOf("trendEma" to 50.0, "rsiPullback" to 45.0),
            defaultStopLossPct = 1.9,
            defaultTakeProfitPct = 4.2,
            requiredData = DataRequirement.OHLC,
            longConditions = "Close > EMA(50) AND RSI[i-1] < 45 AND RSI[i] > RSI[i-1]",
            shortConditions = "Close < EMA(50) AND RSI[i-1] > 55 AND RSI[i] < RSI[i-1]",
            marketRegimeCompatibility = listOf(MarketRegime.STRONG_UPTREND, MarketRegime.WEAK_UPTREND)
        ) { candles, rule ->
            val ep = rule.intParam("trendEma", 50); val rp = rule.param("rsiPullback", 45.0)
            val c = DoubleArray(candles.size) { candles[it].close }
            val ema = Indicators.ema(c, ep); val rsi = Indicators.rsi(c, 14)
            MutableList(candles.size) { i ->
                if (i > 1 && !ema[i].isNaN() && !rsi[i].isNaN() && !rsi[i - 1].isNaN()) {
                    if (c[i] > ema[i] && rsi[i - 1] < rp && rsi[i] > rsi[i - 1]) StrategySignal(SignalType.ENTER_LONG)
                    else if (c[i] < ema[i] && rsi[i - 1] > (100.0 - rp) && rsi[i] < rsi[i - 1]) StrategySignal(SignalType.ENTER_SHORT)
                    else StrategySignal()
                } else StrategySignal()
            }
        },
        RuleDrivenStrategy(
            id = "tm_moving_average_trend",
            name = "Moving Average Trend",
            category = StrategyCategory.TREND_MOMENTUM,
            description = "Triple EMA ribbon (8/21/55) full stack alignment trend strategy.",
            entryConditions = "EMA8 > EMA21 > EMA55 (Long) or EMA8 < EMA21 < EMA55 (Short).",
            exitConditions = "EMA8 crosses EMA21.",
            stopLossRules = "2.2% SL.",
            takeProfitRules = "5.5% TP.",
            defaultParams = mapOf("e1" to 8.0, "e2" to 21.0, "e3" to 55.0),
            defaultStopLossPct = 2.2,
            defaultTakeProfitPct = 5.5,
            requiredData = DataRequirement.OHLC,
            longConditions = "EMA8 > EMA21 > EMA55 newly aligned",
            shortConditions = "EMA8 < EMA21 < EMA55 newly aligned",
            marketRegimeCompatibility = listOf(MarketRegime.STRONG_UPTREND, MarketRegime.STRONG_DOWNTREND)
        ) { candles, rule ->
            val c = DoubleArray(candles.size) { candles[it].close }
            val e1 = Indicators.ema(c, rule.intParam("e1", 8))
            val e2 = Indicators.ema(c, rule.intParam("e2", 21))
            val e3 = Indicators.ema(c, rule.intParam("e3", 55))
            MutableList(candles.size) { i ->
                if (i > 0 && !e3[i].isNaN() && !e3[i - 1].isNaN()) {
                    val bullNow = e1[i] > e2[i] && e2[i] > e3[i]
                    val bullPrev = e1[i - 1] > e2[i - 1] && e2[i - 1] > e3[i - 1]
                    val bearNow = e1[i] < e2[i] && e2[i] < e3[i]
                    val bearPrev = e1[i - 1] < e2[i - 1] && e2[i - 1] < e3[i - 1]
                    when {
                        bullNow && !bullPrev -> StrategySignal(SignalType.ENTER_LONG)
                        bearNow && !bearPrev -> StrategySignal(SignalType.ENTER_SHORT)
                        else -> StrategySignal()
                    }
                } else StrategySignal()
            }
        },
        RuleDrivenStrategy(
            id = "tm_mtf_trend",
            name = "Multi-Timeframe Trend",
            category = StrategyCategory.TREND_MOMENTUM,
            description = "Synthesizes a 4x higher-timeframe trend proxy (EMA 80) to filter fast EMA(12) entries.",
            entryConditions = "HTF proxy rising AND LTF EMA(12) crosses above EMA(26).",
            exitConditions = "LTF cross against HTF or SL/TP.",
            stopLossRules = "2.1% SL.",
            takeProfitRules = "5.2% TP.",
            defaultParams = mapOf("ltfFast" to 12.0, "htfEma" to 80.0),
            defaultStopLossPct = 2.1,
            defaultTakeProfitPct = 5.2,
            requiredData = DataRequirement.OHLC,
            longConditions = "Close > EMA(80) AND EMA(12) > EMA(26) cross",
            shortConditions = "Close < EMA(80) AND EMA(12) < EMA(26) cross",
            marketRegimeCompatibility = listOf(MarketRegime.STRONG_UPTREND, MarketRegime.STRONG_DOWNTREND)
        ) { candles, rule ->
            val c = DoubleArray(candles.size) { candles[it].close }
            val fast = Indicators.ema(c, rule.intParam("ltfFast", 12))
            val mid = Indicators.ema(c, 26)
            val htf = Indicators.ema(c, rule.intParam("htfEma", 80))
            MutableList(candles.size) { i ->
                if (i > 0 && !htf[i].isNaN() && !mid[i - 1].isNaN()) {
                    if (c[i] > htf[i] && fast[i] > mid[i] && fast[i - 1] <= mid[i - 1]) StrategySignal(SignalType.ENTER_LONG)
                    else if (c[i] < htf[i] && fast[i] < mid[i] && fast[i - 1] >= mid[i - 1]) StrategySignal(SignalType.ENTER_SHORT)
                    else StrategySignal()
                } else StrategySignal()
            }
        },
        RuleDrivenStrategy(
            id = "tm_donchian_breakout",
            name = "Donchian Breakout",
            category = StrategyCategory.TREND_MOMENTUM,
            description = "Classic N-period Donchian high/low breakout with M-period trailing channel exit.",
            entryConditions = "Close > prior N-bar Donchian High (Long) or < prior N-bar Donchian Low (Short).",
            exitConditions = "Close crosses M-bar exit channel or SL/TP.",
            stopLossRules = "2.2% SL or exit channel.",
            takeProfitRules = "6.0% TP.",
            defaultParams = mapOf("lookback" to 20.0, "exitLookback" to 10.0),
            defaultStopLossPct = 2.2,
            defaultTakeProfitPct = 6.0,
            requiredData = DataRequirement.OHLC,
            longConditions = "Close[i] > max(High[i-N..i-1])",
            shortConditions = "Close[i] < min(Low[i-N..i-1])",
            marketRegimeCompatibility = listOf(MarketRegime.BREAKOUT_CONDITIONS, MarketRegime.STRONG_UPTREND, MarketRegime.STRONG_DOWNTREND)
        ) { candles, rule ->
            val lb = rule.intParam("lookback", 20); val ex = rule.intParam("exitLookback", 10)
            val dE = Indicators.donchian(candles, lb); val dX = Indicators.donchian(candles, ex)
            MutableList(candles.size) { i ->
                if (i > 0 && !dE.upper[i - 1].isNaN()) {
                    val cl = candles[i].close
                    when {
                        cl > dE.upper[i - 1] -> StrategySignal(SignalType.ENTER_LONG)
                        cl < dE.lower[i - 1] -> StrategySignal(SignalType.ENTER_SHORT)
                        !dX.lower[i - 1].isNaN() && cl < dX.lower[i - 1] -> StrategySignal(SignalType.EXIT_LONG)
                        !dX.upper[i - 1].isNaN() && cl > dX.upper[i - 1] -> StrategySignal(SignalType.EXIT_SHORT)
                        else -> StrategySignal()
                    }
                } else StrategySignal()
            }
        },
        RuleDrivenStrategy(
            id = "tm_adx_trend_following",
            name = "ADX Trend Following",
            category = StrategyCategory.TREND_MOMENTUM,
            description = "Enters when ADX rises above 25 indicating emerging trend strength and rides until DI flip.",
            entryConditions = "ADX crosses above 25 with +DI > -DI (Long) or -DI > +DI (Short).",
            exitConditions = "DI crosses against position.",
            stopLossRules = "2.3% SL.",
            takeProfitRules = "6.0% TP.",
            defaultParams = mapOf("adxPeriod" to 14.0, "adxEntry" to 25.0),
            defaultStopLossPct = 2.3,
            defaultTakeProfitPct = 6.0,
            requiredData = DataRequirement.OHLC,
            longConditions = "ADX crosses > 25 AND +DI > -DI",
            shortConditions = "ADX crosses > 25 AND -DI > +DI",
            marketRegimeCompatibility = listOf(MarketRegime.STRONG_UPTREND, MarketRegime.STRONG_DOWNTREND)
        ) { candles, rule ->
            val res = Indicators.adx(candles, rule.intParam("adxPeriod", 14))
            val th = rule.param("adxEntry", 25.0)
            MutableList(candles.size) { i ->
                if (i > 0 && !res.adx[i].isNaN() && !res.adx[i - 1].isNaN()) {
                    when {
                        res.adx[i] >= th && res.adx[i - 1] < th && res.plusDi[i] > res.minusDi[i] -> StrategySignal(SignalType.ENTER_LONG)
                        res.adx[i] >= th && res.adx[i - 1] < th && res.minusDi[i] > res.plusDi[i] -> StrategySignal(SignalType.ENTER_SHORT)
                        res.plusDi[i] < res.minusDi[i] && res.plusDi[i - 1] >= res.minusDi[i - 1] -> StrategySignal(SignalType.EXIT_LONG)
                        res.minusDi[i] < res.plusDi[i] && res.minusDi[i - 1] >= res.plusDi[i - 1] -> StrategySignal(SignalType.EXIT_SHORT)
                        else -> StrategySignal()
                    }
                } else StrategySignal()
            }
        },
        RuleDrivenStrategy(
            id = "tm_supertrend_following",
            name = "Supertrend Trend Following",
            category = StrategyCategory.TREND_MOMENTUM,
            description = "Long-horizon Supertrend (ATR 14, mult 3.5) with ATR trailing protection.",
            entryConditions = "Supertrend flips bullish/bearish.",
            exitConditions = "Opposite Supertrend flip.",
            stopLossRules = "Supertrend trailing band.",
            takeProfitRules = "7.0% TP or flip.",
            defaultParams = mapOf("atrPeriod" to 14.0, "mult" to 3.5),
            defaultStopLossPct = 2.6,
            defaultTakeProfitPct = 7.0,
            defaultTrailingAtrMult = 2.5,
            requiredData = DataRequirement.OHLC,
            longConditions = "Supertrend flips bullish",
            shortConditions = "Supertrend flips bearish",
            marketRegimeCompatibility = listOf(MarketRegime.STRONG_UPTREND, MarketRegime.STRONG_DOWNTREND)
        ) { candles, rule ->
            val st = Indicators.supertrend(candles, rule.intParam("atrPeriod", 14), rule.param("mult", 3.5))
            MutableList(candles.size) { i ->
                if (i > 15) {
                    if (st.isUptrend[i] && !st.isUptrend[i - 1]) StrategySignal(SignalType.ENTER_LONG)
                    else if (!st.isUptrend[i] && st.isUptrend[i - 1]) StrategySignal(SignalType.ENTER_SHORT)
                    else StrategySignal()
                } else StrategySignal()
            }
        }
    )

    // --- F. MEAN REVERSION (7) ---
    private fun meanReversion(): List<TradingStrategy> = listOf(
        RuleDrivenStrategy(
            id = "mr_rsi_mean_reversion",
            name = "RSI Mean Reversion",
            category = StrategyCategory.MEAN_REVERSION,
            description = "Buys extreme RSI oversold dips (<30) and exits on return to RSI 50 equilibrium.",
            entryConditions = "RSI(period) <= oversold (Long) or >= overbought (Short).",
            exitConditions = "RSI returns across 50 midline or SL/TP.",
            stopLossRules = "2.0% SL.",
            takeProfitRules = "RSI 50 reversion or 3.5% TP.",
            defaultParams = mapOf("rsiPeriod" to 14.0, "oversold" to 30.0, "overbought" to 70.0),
            defaultStopLossPct = 2.0,
            defaultTakeProfitPct = 3.5,
            requiredData = DataRequirement.OHLC,
            longConditions = "RSI <= oversold",
            shortConditions = "RSI >= overbought",
            marketRegimeCompatibility = listOf(MarketRegime.SIDEWAYS_MARKET, MarketRegime.RANGE_CONDITIONS)
        ) { candles, rule ->
            val p = rule.intParam("rsiPeriod", 14)
            val os = rule.param("oversold", 30.0); val ob = rule.param("overbought", 70.0)
            val c = DoubleArray(candles.size) { candles[it].close }
            val rsi = Indicators.rsi(c, p)
            MutableList(candles.size) { i ->
                if (!rsi[i].isNaN()) {
                    when {
                        rsi[i] <= os -> StrategySignal(SignalType.ENTER_LONG)
                        rsi[i] >= ob -> StrategySignal(SignalType.ENTER_SHORT)
                        i > 0 && rsi[i - 1] < 50.0 && rsi[i] >= 50.0 -> StrategySignal(SignalType.EXIT_LONG)
                        i > 0 && rsi[i - 1] > 50.0 && rsi[i] <= 50.0 -> StrategySignal(SignalType.EXIT_SHORT)
                        else -> StrategySignal()
                    }
                } else StrategySignal()
            }
        },
        RuleDrivenStrategy(
            id = "mr_bollinger_mean_reversion",
            name = "Bollinger Mean Reversion",
            category = StrategyCategory.MEAN_REVERSION,
            description = "Fades outer 2-sigma Bollinger touches targeting the 20-period SMA center.",
            entryConditions = "Low <= Lower Band (Long) or High >= Upper Band (Short).",
            exitConditions = "Close crosses Middle SMA.",
            stopLossRules = "1.8% SL.",
            takeProfitRules = "Middle Band / 3.0% TP.",
            defaultParams = mapOf("period" to 20.0, "stdDev" to 2.0),
            defaultStopLossPct = 1.8,
            defaultTakeProfitPct = 3.0,
            requiredData = DataRequirement.OHLC,
            longConditions = "Close < Lower Band",
            shortConditions = "Close > Upper Band",
            marketRegimeCompatibility = listOf(MarketRegime.SIDEWAYS_MARKET, MarketRegime.RANGE_CONDITIONS)
        ) { candles, rule ->
            val c = DoubleArray(candles.size) { candles[it].close }
            val bb = Indicators.bollingerBands(c, rule.intParam("period", 20), rule.param("stdDev", 2.0))
            MutableList(candles.size) { i ->
                if (!bb.lower[i].isNaN()) {
                    when {
                        c[i] < bb.lower[i] -> StrategySignal(SignalType.ENTER_LONG)
                        c[i] > bb.upper[i] -> StrategySignal(SignalType.ENTER_SHORT)
                        i > 0 && c[i - 1] < bb.middle[i - 1] && c[i] >= bb.middle[i] -> StrategySignal(SignalType.EXIT_LONG)
                        i > 0 && c[i - 1] > bb.middle[i - 1] && c[i] <= bb.middle[i] -> StrategySignal(SignalType.EXIT_SHORT)
                        else -> StrategySignal()
                    }
                } else StrategySignal()
            }
        },
        RuleDrivenStrategy(
            id = "mr_vwap_mean_reversion",
            name = "VWAP Mean Reversion",
            category = StrategyCategory.MEAN_REVERSION,
            description = "Fades price deviations exceeding +/- 1.5% from rolling VWAP back to VWAP.",
            entryConditions = "Close deviates > devPct below/above VWAP.",
            exitConditions = "Close returns to VWAP.",
            stopLossRules = "1.8% SL.",
            takeProfitRules = "VWAP touch.",
            defaultParams = mapOf("vwapPeriod" to 30.0, "devPct" to 1.5),
            defaultStopLossPct = 1.8,
            defaultTakeProfitPct = 3.0,
            requiredData = DataRequirement.OHLCV,
            longConditions = "(Close - VWAP)/VWAP <= -devPct",
            shortConditions = "(Close - VWAP)/VWAP >= +devPct",
            marketRegimeCompatibility = listOf(MarketRegime.SIDEWAYS_MARKET, MarketRegime.RANGE_CONDITIONS)
        ) { candles, rule ->
            val vw = Indicators.rollingVwap(candles, rule.intParam("vwapPeriod", 30))
            val dev = rule.param("devPct", 1.5) / 100.0
            MutableList(candles.size) { i ->
                if (!vw[i].isNaN() && vw[i] > 0) {
                    val d = (candles[i].close - vw[i]) / vw[i]
                    when {
                        d <= -dev -> StrategySignal(SignalType.ENTER_LONG)
                        d >= dev -> StrategySignal(SignalType.ENTER_SHORT)
                        i > 0 && candles[i - 1].close < vw[i - 1] && candles[i].close >= vw[i] -> StrategySignal(SignalType.EXIT_LONG)
                        i > 0 && candles[i - 1].close > vw[i - 1] && candles[i].close <= vw[i] -> StrategySignal(SignalType.EXIT_SHORT)
                        else -> StrategySignal()
                    }
                } else StrategySignal()
            }
        },
        RuleDrivenStrategy(
            id = "mr_zscore_reversion",
            name = "Z-Score Reversion",
            category = StrategyCategory.MEAN_REVERSION,
            description = "Statistical Z-score mean reversion entering at +/-2.0 standard deviations.",
            entryConditions = "Z-Score(20) <= -2.0 (Long) or >= +2.0 (Short).",
            exitConditions = "Z-Score crosses 0.0.",
            stopLossRules = "1.9% SL.",
            takeProfitRules = "3.4% TP.",
            defaultParams = mapOf("period" to 20.0, "zEntry" to 2.0),
            defaultStopLossPct = 1.9,
            defaultTakeProfitPct = 3.4,
            requiredData = DataRequirement.OHLC,
            longConditions = "Z <= -zEntry",
            shortConditions = "Z >= +zEntry",
            marketRegimeCompatibility = listOf(MarketRegime.SIDEWAYS_MARKET, MarketRegime.LOW_VOLATILITY)
        ) { candles, rule ->
            val c = DoubleArray(candles.size) { candles[it].close }
            val z = Indicators.zScore(c, rule.intParam("period", 20))
            val ze = rule.param("zEntry", 2.0)
            MutableList(candles.size) { i ->
                if (!z[i].isNaN()) {
                    when {
                        z[i] <= -ze -> StrategySignal(SignalType.ENTER_LONG)
                        z[i] >= ze -> StrategySignal(SignalType.ENTER_SHORT)
                        i > 0 && z[i - 1] < 0.0 && z[i] >= 0.0 -> StrategySignal(SignalType.EXIT_LONG)
                        i > 0 && z[i - 1] > 0.0 && z[i] <= 0.0 -> StrategySignal(SignalType.EXIT_SHORT)
                        else -> StrategySignal()
                    }
                } else StrategySignal()
            }
        },
        RuleDrivenStrategy(
            id = "mr_ma_reversion",
            name = "Moving Average Reversion",
            category = StrategyCategory.MEAN_REVERSION,
            description = "Fades rubber-band extensions away from SMA(20) back toward equilibrium.",
            entryConditions = "Distance from SMA(20) exceeds +/- 2.0%.",
            exitConditions = "Close crosses SMA(20).",
            stopLossRules = "1.8% SL.",
            takeProfitRules = "3.2% TP.",
            defaultParams = mapOf("maPeriod" to 20.0, "stretchPct" to 2.0),
            defaultStopLossPct = 1.8,
            defaultTakeProfitPct = 3.2,
            requiredData = DataRequirement.OHLC,
            longConditions = "Close <= SMA(20) * (1 - stretchPct)",
            shortConditions = "Close >= SMA(20) * (1 + stretchPct)",
            marketRegimeCompatibility = listOf(MarketRegime.SIDEWAYS_MARKET, MarketRegime.RANGE_CONDITIONS)
        ) { candles, rule ->
            val c = DoubleArray(candles.size) { candles[it].close }
            val ma = Indicators.sma(c, rule.intParam("maPeriod", 20))
            val st = rule.param("stretchPct", 2.0) / 100.0
            MutableList(candles.size) { i ->
                if (!ma[i].isNaN()) {
                    when {
                        c[i] <= ma[i] * (1.0 - st) -> StrategySignal(SignalType.ENTER_LONG)
                        c[i] >= ma[i] * (1.0 + st) -> StrategySignal(SignalType.ENTER_SHORT)
                        i > 0 && c[i - 1] < ma[i - 1] && c[i] >= ma[i] -> StrategySignal(SignalType.EXIT_LONG)
                        i > 0 && c[i - 1] > ma[i - 1] && c[i] <= ma[i] -> StrategySignal(SignalType.EXIT_SHORT)
                        else -> StrategySignal()
                    }
                } else StrategySignal()
            }
        },
        RuleDrivenStrategy(
            id = "mr_keltner_reversion",
            name = "Keltner Reversion",
            category = StrategyCategory.MEAN_REVERSION,
            description = "Mean reversion back inside Keltner 2.2x ATR envelope targeting EMA(20).",
            entryConditions = "Close re-enters inside Keltner Channel after excursion.",
            exitConditions = "EMA(20) touch or SL/TP.",
            stopLossRules = "1.7% SL.",
            takeProfitRules = "3.0% TP.",
            defaultParams = mapOf("period" to 20.0, "atrMult" to 2.2),
            defaultStopLossPct = 1.7,
            defaultTakeProfitPct = 3.0,
            requiredData = DataRequirement.OHLC,
            longConditions = "Close[i-1] < KeltnerLower AND Close[i] >= KeltnerLower",
            shortConditions = "Close[i-1] > KeltnerUpper AND Close[i] <= KeltnerUpper",
            marketRegimeCompatibility = listOf(MarketRegime.RANGE_CONDITIONS, MarketRegime.SIDEWAYS_MARKET)
        ) { candles, rule ->
            val kc = Indicators.keltner(candles, rule.intParam("period", 20), rule.param("atrMult", 2.2))
            MutableList(candles.size) { i ->
                if (i > 0 && !kc.lower[i].isNaN() && !kc.lower[i - 1].isNaN()) {
                    when {
                        candles[i - 1].close < kc.lower[i - 1] && candles[i].close >= kc.lower[i] -> StrategySignal(SignalType.ENTER_LONG)
                        candles[i - 1].close > kc.upper[i - 1] && candles[i].close <= kc.upper[i] -> StrategySignal(SignalType.ENTER_SHORT)
                        else -> StrategySignal()
                    }
                } else StrategySignal()
            }
        },
        RuleDrivenStrategy(
            id = "mr_stat_pairs",
            name = "Statistical Pairs Trading",
            category = StrategyCategory.MEAN_REVERSION,
            description = "Trades log-price spread residual against adaptive Kalman equilibrium on single-asset or synthetic benchmark.",
            entryConditions = "Spread Z-score exceeds +/- 1.8 sigma.",
            exitConditions = "Spread returns to 0.0 sigma.",
            stopLossRules = "2.0% SL.",
            takeProfitRules = "3.6% TP.",
            defaultParams = mapOf("zPeriod" to 25.0, "zEntry" to 1.8),
            defaultStopLossPct = 2.0,
            defaultTakeProfitPct = 3.6,
            requiredData = DataRequirement.OHLC,
            longConditions = "Residual Z-score <= -1.8",
            shortConditions = "Residual Z-score >= +1.8",
            marketRegimeCompatibility = listOf(MarketRegime.SIDEWAYS_MARKET, MarketRegime.LOW_VOLATILITY)
        ) { candles, rule ->
            val c = DoubleArray(candles.size) { candles[it].close }
            val kf = Indicators.kalmanFilter(c, 0.01, 0.4)
            val spread = DoubleArray(candles.size) { i -> c[i] - kf[i] }
            val z = Indicators.zScore(spread, rule.intParam("zPeriod", 25))
            val ze = rule.param("zEntry", 1.8)
            MutableList(candles.size) { i ->
                if (!z[i].isNaN()) {
                    when {
                        z[i] <= -ze -> StrategySignal(SignalType.ENTER_LONG)
                        z[i] >= ze -> StrategySignal(SignalType.ENTER_SHORT)
                        else -> StrategySignal()
                    }
                } else StrategySignal()
            }
        }
    )

    // --- G. VOLATILITY (6) ---
    private fun volatility(): List<TradingStrategy> = listOf(
        RuleDrivenStrategy(
            id = "vol_atr_breakout",
            name = "ATR Breakout",
            category = StrategyCategory.VOLATILITY,
            description = "Enters directional surges exceeding 1.6x ATR above/below prior close.",
            entryConditions = "Close > prevClose + 1.6*ATR (Long) or < prevClose - 1.6*ATR (Short).",
            exitConditions = "2.0x ATR trailing stop or TP.",
            stopLossRules = "2.0% SL.",
            takeProfitRules = "5.0% TP.",
            defaultParams = mapOf("atrPeriod" to 14.0, "mult" to 1.6),
            defaultStopLossPct = 2.0,
            defaultTakeProfitPct = 5.0,
            defaultTrailingAtrMult = 2.0,
            requiredData = DataRequirement.OHLC,
            longConditions = "Close[i] > Close[i-1] + 1.6*ATR",
            shortConditions = "Close[i] < Close[i-1] - 1.6*ATR",
            marketRegimeCompatibility = listOf(MarketRegime.VOLATILITY_EXPANSION, MarketRegime.HIGH_VOLATILITY)
        ) { candles, rule ->
            val atr = Indicators.atr(candles, rule.intParam("atrPeriod", 14))
            val m = rule.param("mult", 1.6)
            MutableList(candles.size) { i ->
                if (i > 15 && !atr[i - 1].isNaN()) {
                    if (candles[i].close > candles[i - 1].close + m * atr[i - 1]) StrategySignal(SignalType.ENTER_LONG)
                    else if (candles[i].close < candles[i - 1].close - m * atr[i - 1]) StrategySignal(SignalType.ENTER_SHORT)
                    else StrategySignal()
                } else StrategySignal()
            }
        },
        RuleDrivenStrategy(
            id = "vol_squeeze",
            name = "Volatility Squeeze",
            category = StrategyCategory.VOLATILITY,
            description = "Detects ATR/BandWidth compression to 30-bar lows and trades the release bar.",
            entryConditions = "Prior bar BandWidth in bottom 25% of 30-bar range AND expansion breakout bar.",
            exitConditions = "Momentum reversal or SL/TP.",
            stopLossRules = "1.9% SL.",
            takeProfitRules = "4.8% TP.",
            defaultParams = mapOf("period" to 20.0),
            defaultStopLossPct = 1.9,
            defaultTakeProfitPct = 4.8,
            requiredData = DataRequirement.OHLC,
            longConditions = "BandWidth squeeze release AND Close > Upper Band",
            shortConditions = "BandWidth squeeze release AND Close < Lower Band",
            marketRegimeCompatibility = listOf(MarketRegime.VOLATILITY_CONTRACTION, MarketRegime.BREAKOUT_CONDITIONS)
        ) { candles, rule ->
            val c = DoubleArray(candles.size) { candles[it].close }
            val bb = Indicators.bollingerBands(c, rule.intParam("period", 20), 2.0)
            MutableList(candles.size) { i ->
                if (i > 35 && !bb.bandWidth[i - 1].isNaN()) {
                    var minBw = Double.MAX_VALUE
                    for (j in (i - 30) until i) if (!bb.bandWidth[j].isNaN()) minBw = min(minBw, bb.bandWidth[j])
                    if (bb.bandWidth[i - 1] <= minBw * 1.1) {
                        if (c[i] > bb.upper[i]) StrategySignal(SignalType.ENTER_LONG)
                        else if (c[i] < bb.lower[i]) StrategySignal(SignalType.ENTER_SHORT)
                        else StrategySignal()
                    } else StrategySignal()
                } else StrategySignal()
            }
        },
        RuleDrivenStrategy(
            id = "vol_expansion",
            name = "Volatility Expansion",
            category = StrategyCategory.VOLATILITY,
            description = "Trades bars whose True Range expands >= 1.8x rolling ATR in direction of bar close.",
            entryConditions = "TrueRange >= 1.8*ATR AND strong directional close.",
            exitConditions = "2.2x ATR trailing stop.",
            stopLossRules = "2.2% SL.",
            takeProfitRules = "5.5% TP.",
            defaultParams = mapOf("trMult" to 1.8),
            defaultStopLossPct = 2.2,
            defaultTakeProfitPct = 5.5,
            defaultTrailingAtrMult = 2.2,
            requiredData = DataRequirement.OHLC,
            longConditions = "(High - Low) >= 1.8*ATR AND Close > Open",
            shortConditions = "(High - Low) >= 1.8*ATR AND Close < Open",
            marketRegimeCompatibility = listOf(MarketRegime.VOLATILITY_EXPANSION, MarketRegime.HIGH_VOLATILITY)
        ) { candles, rule ->
            val atr = Indicators.atr(candles, 14); val m = rule.param("trMult", 1.8)
            MutableList(candles.size) { i ->
                if (i > 15 && !atr[i - 1].isNaN()) {
                    val tr = candles[i].high - candles[i].low
                    if (tr >= m * atr[i - 1]) {
                        if (candles[i].close > candles[i].open) StrategySignal(SignalType.ENTER_LONG)
                        else if (candles[i].close < candles[i].open) StrategySignal(SignalType.ENTER_SHORT)
                        else StrategySignal()
                    } else StrategySignal()
                } else StrategySignal()
            }
        },
        RuleDrivenStrategy(
            id = "vol_bb_keltner_squeeze",
            name = "Bollinger-Keltner Squeeze",
            category = StrategyCategory.VOLATILITY,
            description = "TTM-style Squeeze: Bollinger Bands contract inside Keltner Channel, firing on release.",
            entryConditions = "BB inside KC for >= 3 bars then BB expands outside KC with momentum.",
            exitConditions = "Momentum flips or SL/TP.",
            stopLossRules = "2.0% SL.",
            takeProfitRules = "5.2% TP.",
            defaultParams = mapOf("period" to 20.0),
            defaultStopLossPct = 2.0,
            defaultTakeProfitPct = 5.2,
            requiredData = DataRequirement.OHLC,
            longConditions = "Squeeze Fired + Close > EMA(20) + Momentum > 0",
            shortConditions = "Squeeze Fired + Close < EMA(20) + Momentum < 0",
            marketRegimeCompatibility = listOf(MarketRegime.VOLATILITY_CONTRACTION, MarketRegime.VOLATILITY_EXPANSION)
        ) { candles, rule ->
            val p = rule.intParam("period", 20)
            val c = DoubleArray(candles.size) { candles[it].close }
            val bb = Indicators.bollingerBands(c, p, 2.0)
            val kc = Indicators.keltner(candles, p, 1.5)
            MutableList(candles.size) { i ->
                if (i > p + 3 && !bb.upper[i].isNaN() && !kc.upper[i].isNaN()) {
                    val sqPrev = (1..3).all { k -> !bb.upper[i - k].isNaN() && !kc.upper[i - k].isNaN() && bb.upper[i - k] < kc.upper[i - k] && bb.lower[i - k] > kc.lower[i - k] }
                    val fired = bb.upper[i] > kc.upper[i] || bb.lower[i] < kc.lower[i]
                    if (sqPrev && fired) {
                        if (c[i] > kc.middle[i]) StrategySignal(SignalType.ENTER_LONG)
                        else StrategySignal(SignalType.ENTER_SHORT)
                    } else StrategySignal()
                } else StrategySignal()
            }
        },
        RuleDrivenStrategy(
            id = "vol_atr_trailing_stop",
            name = "ATR Trailing Stop",
            category = StrategyCategory.VOLATILITY,
            description = "Trend entry on EMA(13/34) cross managed strictly by dynamic 2.5x ATR Chandelier trailing stop.",
            entryConditions = "EMA(13) crosses EMA(34).",
            exitConditions = "2.5x ATR Trailing Stop.",
            stopLossRules = "2.5x ATR trailing stop.",
            takeProfitRules = "Open-ended trend ride (8.0% cap).",
            defaultParams = mapOf("fast" to 13.0, "slow" to 34.0),
            defaultStopLossPct = 2.5,
            defaultTakeProfitPct = 8.0,
            defaultTrailingAtrMult = 2.5,
            requiredData = DataRequirement.OHLC,
            longConditions = "EMA(13) > EMA(34) cross managed by ATR trailing",
            shortConditions = "EMA(13) < EMA(34) cross managed by ATR trailing",
            marketRegimeCompatibility = listOf(MarketRegime.STRONG_UPTREND, MarketRegime.STRONG_DOWNTREND)
        ) { candles, rule ->
            val c = DoubleArray(candles.size) { candles[it].close }
            val f = Indicators.ema(c, rule.intParam("fast", 13))
            val s = Indicators.ema(c, rule.intParam("slow", 34))
            MutableList(candles.size) { i ->
                if (i > 0 && !s[i - 1].isNaN()) {
                    if (f[i] > s[i] && f[i - 1] <= s[i - 1]) StrategySignal(SignalType.ENTER_LONG)
                    else if (f[i] < s[i] && f[i - 1] >= s[i - 1]) StrategySignal(SignalType.ENTER_SHORT)
                    else StrategySignal()
                } else StrategySignal()
            }
        },
        RuleDrivenStrategy(
            id = "vol_regime_strategy",
            name = "Volatility Regime Strategy",
            category = StrategyCategory.VOLATILITY,
            description = "Adapts automatically: trades mean reversion during low-ATR regimes and breakouts during high-ATR regimes.",
            entryConditions = "Low Vol -> BB mean reversion; High Vol -> Donchian breakout.",
            exitConditions = "Regime target or SL/TP.",
            stopLossRules = "2.0% SL.",
            takeProfitRules = "4.2% TP.",
            defaultParams = mapOf("period" to 20.0),
            defaultStopLossPct = 2.0,
            defaultTakeProfitPct = 4.2,
            requiredData = DataRequirement.OHLC,
            longConditions = "LowVol & Close < LowerBB OR HighVol & Close > DonchianHigh",
            shortConditions = "LowVol & Close > UpperBB OR HighVol & Close < DonchianLow",
            marketRegimeCompatibility = listOf(MarketRegime.LOW_VOLATILITY, MarketRegime.HIGH_VOLATILITY)
        ) { candles, rule ->
            val p = rule.intParam("period", 20)
            val c = DoubleArray(candles.size) { candles[it].close }
            val atr = Indicators.atr(candles, 14)
            val bb = Indicators.bollingerBands(c, p, 2.0)
            val don = Indicators.donchian(candles, p)
            MutableList(candles.size) { i ->
                if (i > p + 20 && !atr[i].isNaN() && !bb.lower[i].isNaN() && !don.upper[i - 1].isNaN()) {
                    val avgAtr = ((i - 20) until i).map { atr[it] }.filter { !it.isNaN() }.average()
                    val highVol = atr[i] > avgAtr
                    if (highVol) {
                        if (c[i] > don.upper[i - 1]) StrategySignal(SignalType.ENTER_LONG)
                        else if (c[i] < don.lower[i - 1]) StrategySignal(SignalType.ENTER_SHORT)
                        else StrategySignal()
                    } else {
                        if (c[i] < bb.lower[i]) StrategySignal(SignalType.ENTER_LONG)
                        else if (c[i] > bb.upper[i]) StrategySignal(SignalType.ENTER_SHORT)
                        else StrategySignal()
                    }
                } else StrategySignal()
            }
        }
    )

    // --- H. SESSION STRATEGIES (7) ---
    private fun sessionStrategies(): List<TradingStrategy> = listOf(
        sessionBreakout("sess_orb", "Opening Range Breakout", "Trades breakouts beyond the first 3 bars of the trading day/session.", 0, 23),
        RuleDrivenStrategy(
            id = "sess_orr",
            name = "Opening Range Retest",
            category = StrategyCategory.SESSION,
            description = "Waits for Opening Range breakout followed by pullback retest of the opening range boundary.",
            entryConditions = "Session range broken, price retests range high/low and confirms.",
            exitConditions = "End of session or SL/TP.",
            stopLossRules = "Inside opening range.",
            takeProfitRules = "3.8% TP.",
            defaultParams = mapOf("rangeBars" to 4.0),
            defaultStopLossPct = 1.6,
            defaultTakeProfitPct = 3.8,
            requiredData = DataRequirement.OHLC,
            supportedTimeframes = listOf(Timeframe.M1, Timeframe.M3, Timeframe.M5, Timeframe.M15, Timeframe.M30, Timeframe.H1),
            longConditions = "Retest of OR High after upside break",
            shortConditions = "Retest of OR Low after downside break",
            marketRegimeCompatibility = listOf(MarketRegime.BREAKOUT_CONDITIONS, MarketRegime.VOLATILITY_EXPANSION)
        ) { candles, rule ->
            val rb = rule.intParam("rangeBars", 4)
            val out = MutableList(candles.size) { StrategySignal() }
            var dayKey = -1L; var barInDay = 0
            var orHi = -Double.MAX_VALUE; var orLo = Double.MAX_VALUE
            var brokeUp = false; var brokeDn = false
            for (i in candles.indices) {
                val d = Instant.ofEpochMilli(candles[i].timestampMs).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay()
                if (d != dayKey) {
                    dayKey = d; barInDay = 0; orHi = -Double.MAX_VALUE; orLo = Double.MAX_VALUE
                    brokeUp = false; brokeDn = false
                }
                if (barInDay < rb) {
                    orHi = max(orHi, candles[i].high); orLo = min(orLo, candles[i].low)
                } else {
                    val c = candles[i]
                    if (c.close > orHi) brokeUp = true
                    else if (brokeUp && c.low <= orHi * 1.002 && c.close > orHi && c.close > c.open) {
                        out[i] = StrategySignal(SignalType.ENTER_LONG); brokeUp = false
                    }
                    if (c.close < orLo) brokeDn = true
                    else if (brokeDn && c.high >= orLo * 0.998 && c.close < orLo && c.close < c.open) {
                        out[i] = StrategySignal(SignalType.ENTER_SHORT); brokeDn = false
                    }
                }
                barInDay++
            }
            out
        },
        sessionWindowStrategy("sess_london_breakout", "London Breakout", "Captures London open (07:00-10:00 UTC) breakout above/below Asian session range.", 7, 10, ZoneOffset.UTC),
        sessionWindowStrategy("sess_ny_breakout", "New York Breakout", "Captures New York open (09:30-11:30 ET) breakout above/below London pre-market range.", 9, 12, ZoneId.of("America/New_York")),
        sessionWindowStrategy("sess_asian_breakout", "Asian Range Breakout", "Trades breakouts out of the tight Tokyo/Singapore Asian range.", 0, 7, ZoneOffset.UTC),
        RuleDrivenStrategy(
            id = "sess_opening_drive",
            name = "Opening Drive",
            category = StrategyCategory.SESSION,
            description = "Trades strong directional opening drive candles during the first 60 minutes of market open.",
            entryConditions = "First bar of day/session has strong body > 65% of range and > 1.2x ATR.",
            exitConditions = "End of session or SL/TP.",
            stopLossRules = "1.5% SL.",
            takeProfitRules = "3.4% TP.",
            defaultParams = mapOf("bodyRatio" to 0.65),
            defaultStopLossPct = 1.5,
            defaultTakeProfitPct = 3.4,
            requiredData = DataRequirement.OHLC,
            longConditions = "Session open bar bullish body >= 65% of range",
            shortConditions = "Session open bar bearish body >= 65% of range",
            marketRegimeCompatibility = listOf(MarketRegime.VOLATILITY_EXPANSION, MarketRegime.BREAKOUT_CONDITIONS)
        ) { candles, rule ->
            val br = rule.param("bodyRatio", 0.65)
            val out = MutableList(candles.size) { StrategySignal() }
            var lastDay = -1L
            for (i in candles.indices) {
                val d = Instant.ofEpochMilli(candles[i].timestampMs).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay()
                if (d != lastDay) {
                    lastDay = d
                    val c = candles[i]
                    val rng = (c.high - c.low).coerceAtLeast(1e-9)
                    if (c.close > c.open && (c.close - c.open) / rng >= br) out[i] = StrategySignal(SignalType.ENTER_LONG)
                    else if (c.open > c.close && (c.open - c.close) / rng >= br) out[i] = StrategySignal(SignalType.ENTER_SHORT)
                }
            }
            out
        },
        RuleDrivenStrategy(
            id = "sess_vwap",
            name = "Session VWAP",
            category = StrategyCategory.SESSION,
            description = "Resets cumulative VWAP at each UTC/exchange session open and trades pullbacks to Session VWAP.",
            entryConditions = "Price crosses Session VWAP in trend direction.",
            exitConditions = "Opposite Session VWAP cross or SL/TP.",
            stopLossRules = "1.6% SL.",
            takeProfitRules = "3.5% TP.",
            defaultParams = mapOf("minBarsInSession" to 3.0),
            defaultStopLossPct = 1.6,
            defaultTakeProfitPct = 3.5,
            requiredData = DataRequirement.OHLCV,
            longConditions = "Close crosses > intraday Session VWAP",
            shortConditions = "Close crosses < intraday Session VWAP",
            marketRegimeCompatibility = listOf(MarketRegime.WEAK_UPTREND, MarketRegime.WEAK_DOWNTREND)
        ) { candles, rule ->
            val minB = rule.intParam("minBarsInSession", 3)
            val out = MutableList(candles.size) { StrategySignal() }
            var lastDay = -1L; var pv = 0.0; var vol = 0.0; var bars = 0; var prevVwap = Double.NaN
            for (i in candles.indices) {
                val d = Instant.ofEpochMilli(candles[i].timestampMs).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay()
                if (d != lastDay) { lastDay = d; pv = 0.0; vol = 0.0; bars = 0; prevVwap = Double.NaN }
                val c = candles[i]
                val tp = (c.high + c.low + c.close) / 3.0
                pv += tp * c.volume; vol += c.volume; bars++
                val sv = if (vol > 0.0) pv / vol else c.close
                if (bars >= minB && i > 0 && !prevVwap.isNaN()) {
                    if (candles[i - 1].close <= prevVwap && c.close > sv) out[i] = StrategySignal(SignalType.ENTER_LONG)
                    else if (candles[i - 1].close >= prevVwap && c.close < sv) out[i] = StrategySignal(SignalType.ENTER_SHORT)
                }
                prevVwap = sv
            }
            out
        }
    )

    private fun sessionBreakout(id: String, name: String, desc: String, startH: Int, endH: Int) = RuleDrivenStrategy(
        id = id,
        name = name,
        category = StrategyCategory.SESSION,
        description = desc,
        entryConditions = "Breakout above/below first N opening bars of the session.",
        exitConditions = "End of session or SL/TP.",
        stopLossRules = "1.6% SL.",
        takeProfitRules = "3.6% TP.",
        defaultParams = mapOf("openingBars" to 3.0),
        defaultStopLossPct = 1.6,
        defaultTakeProfitPct = 3.6,
        requiredData = DataRequirement.OHLC,
        longConditions = "Close > Opening Range High",
        shortConditions = "Close < Opening Range Low",
        marketRegimeCompatibility = listOf(MarketRegime.BREAKOUT_CONDITIONS, MarketRegime.VOLATILITY_EXPANSION)
    ) { candles, rule ->
        val ob = rule.intParam("openingBars", 3)
        val out = MutableList(candles.size) { StrategySignal() }
        var day = -1L; var cnt = 0; var hi = -Double.MAX_VALUE; var lo = Double.MAX_VALUE; var traded = false
        for (i in candles.indices) {
            val zdt = Instant.ofEpochMilli(candles[i].timestampMs).atZone(ZoneOffset.UTC)
            val d = zdt.toLocalDate().toEpochDay()
            if (d != day) { day = d; cnt = 0; hi = -Double.MAX_VALUE; lo = Double.MAX_VALUE; traded = false }
            if (cnt < ob) {
                hi = max(hi, candles[i].high); lo = min(lo, candles[i].low)
            } else if (!traded && zdt.hour in startH..endH) {
                if (candles[i].close > hi) { out[i] = StrategySignal(SignalType.ENTER_LONG); traded = true }
                else if (candles[i].close < lo) { out[i] = StrategySignal(SignalType.ENTER_SHORT); traded = true }
            }
            cnt++
        }
        out
    }

    private fun sessionWindowStrategy(
        id: String,
        name: String,
        desc: String,
        winStartHour: Int,
        winEndHour: Int,
        zone: ZoneId
    ) = RuleDrivenStrategy(
        id = id,
        name = name,
        category = StrategyCategory.SESSION,
        description = desc,
        entryConditions = "Breaks prior 8-bar pre-session range during active target session window.",
        exitConditions = "SL/TP or opposite break.",
        stopLossRules = "1.7% SL.",
        takeProfitRules = "3.8% TP.",
        defaultParams = mapOf("preRangeBars" to 8.0),
        defaultStopLossPct = 1.7,
        defaultTakeProfitPct = 3.8,
        requiredData = DataRequirement.OHLC,
        longConditions = "In target session window AND Close > pre-session High",
        shortConditions = "In target session window AND Close < pre-session Low",
        marketRegimeCompatibility = listOf(MarketRegime.BREAKOUT_CONDITIONS, MarketRegime.HIGH_VOLATILITY)
    ) { candles, rule ->
        val pb = rule.intParam("preRangeBars", 8)
        val out = MutableList(candles.size) { StrategySignal() }
        for (i in pb until candles.size) {
            val hr = Instant.ofEpochMilli(candles[i].timestampMs).atZone(zone).hour
            if (hr in winStartHour..winEndHour) {
                var hi = -Double.MAX_VALUE; var lo = Double.MAX_VALUE
                for (j in (i - pb) until i) { hi = max(hi, candles[j].high); lo = min(lo, candles[j].low) }
                if (candles[i].close > hi && candles[i - 1].close <= hi) out[i] = StrategySignal(SignalType.ENTER_LONG)
                else if (candles[i].close < lo && candles[i - 1].close >= lo) out[i] = StrategySignal(SignalType.ENTER_SHORT)
            }
        }
        out
    }
}
