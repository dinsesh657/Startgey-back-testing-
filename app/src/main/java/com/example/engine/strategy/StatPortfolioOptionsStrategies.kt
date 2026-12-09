package com.example.engine.strategy

import com.example.domain.model.DataRequirement
import com.example.domain.model.MarketRegime
import com.example.domain.model.SignalType
import com.example.domain.model.StrategyCategory
import com.example.domain.model.StrategySignal
import com.example.engine.indicators.Indicators
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.sqrt

object StatPortfolioOptionsStrategies {

    fun all(): List<TradingStrategy> = advancedStatistical() + portfolio() + options()

    // --- J. ADVANCED STATISTICAL STRATEGIES (9) ---
    private fun advancedStatistical(): List<TradingStrategy> = listOf(
        RuleDrivenStrategy(
            id = "stat_pairs_trading",
            name = "Pairs Trading",
            category = StrategyCategory.ADVANCED_STATISTICAL,
            description = "Stat-arb spread Z-score against rolling 40-bar fair value equilibrium.",
            entryConditions = "Normalized spread Z <= -1.9 (Long) or >= +1.9 (Short).",
            exitConditions = "Spread Z returns to 0.",
            stopLossRules = "2.0% SL.",
            takeProfitRules = "3.6% TP.",
            defaultParams = mapOf("window" to 40.0, "zThresh" to 1.9),
            defaultStopLossPct = 2.0,
            defaultTakeProfitPct = 3.6,
            requiredData = DataRequirement.OHLC,
            longConditions = "Spread Z <= -1.9",
            shortConditions = "Spread Z >= +1.9",
            marketRegimeCompatibility = listOf(MarketRegime.SIDEWAYS_MARKET, MarketRegime.LOW_VOLATILITY)
        ) { candles, rule ->
            val c = DoubleArray(candles.size) { candles[it].close }
            val z = Indicators.zScore(c, rule.intParam("window", 40))
            val zt = rule.param("zThresh", 1.9)
            MutableList(candles.size) { i ->
                if (!z[i].isNaN()) {
                    when {
                        z[i] <= -zt -> StrategySignal(SignalType.ENTER_LONG)
                        z[i] >= zt -> StrategySignal(SignalType.ENTER_SHORT)
                        i > 0 && z[i - 1] < 0.0 && z[i] >= 0.0 -> StrategySignal(SignalType.EXIT_LONG)
                        i > 0 && z[i - 1] > 0.0 && z[i] <= 0.0 -> StrategySignal(SignalType.EXIT_SHORT)
                        else -> StrategySignal()
                    }
                } else StrategySignal()
            }
        },
        RuleDrivenStrategy(
            id = "stat_cointegration",
            name = "Cointegration",
            category = StrategyCategory.ADVANCED_STATISTICAL,
            description = "Ornstein-Uhlenbeck mean-reverting residual spread model around slow trend baseline.",
            entryConditions = "Residual from EMA(60) reaches -2.0/+2.0 rolling std dev.",
            exitConditions = "Mean reversion to residual 0.",
            stopLossRules = "2.1% SL.",
            takeProfitRules = "3.8% TP.",
            defaultParams = mapOf("eqPeriod" to 60.0, "zEntry" to 2.0),
            defaultStopLossPct = 2.1,
            defaultTakeProfitPct = 3.8,
            requiredData = DataRequirement.OHLC,
            longConditions = "OU Residual Z <= -2.0",
            shortConditions = "OU Residual Z >= +2.0",
            marketRegimeCompatibility = listOf(MarketRegime.RANGE_CONDITIONS, MarketRegime.SIDEWAYS_MARKET)
        ) { candles, rule ->
            val c = DoubleArray(candles.size) { candles[it].close }
            val eq = Indicators.ema(c, rule.intParam("eqPeriod", 60))
            val res = DoubleArray(candles.size) { i -> if (eq[i].isNaN()) 0.0 else c[i] - eq[i] }
            val z = Indicators.zScore(res, 25)
            val ze = rule.param("zEntry", 2.0)
            MutableList(candles.size) { i ->
                if (!eq[i].isNaN() && !z[i].isNaN()) {
                    if (z[i] <= -ze) StrategySignal(SignalType.ENTER_LONG)
                    else if (z[i] >= ze) StrategySignal(SignalType.ENTER_SHORT)
                    else StrategySignal()
                } else StrategySignal()
            }
        },
        RuleDrivenStrategy(
            id = "stat_kalman_filter",
            name = "Kalman Filter",
            category = StrategyCategory.ADVANCED_STATISTICAL,
            description = "1D state-space Kalman filter tracking latent price fair value and innovation slope.",
            entryConditions = "Price crosses Kalman filtered state with positive state velocity.",
            exitConditions = "State velocity reverses.",
            stopLossRules = "2.0% SL.",
            takeProfitRules = "4.8% TP.",
            defaultParams = mapOf("processNoise" to 0.02, "measNoise" to 0.3),
            defaultStopLossPct = 2.0,
            defaultTakeProfitPct = 4.8,
            requiredData = DataRequirement.OHLC,
            longConditions = "Close > KalmanState AND KalmanState rising",
            shortConditions = "Close < KalmanState AND KalmanState falling",
            marketRegimeCompatibility = listOf(MarketRegime.STRONG_UPTREND, MarketRegime.WEAK_UPTREND, MarketRegime.STRONG_DOWNTREND)
        ) { candles, rule ->
            val c = DoubleArray(candles.size) { candles[it].close }
            val kf = Indicators.kalmanFilter(c, rule.param("processNoise", 0.02), rule.param("measNoise", 0.3))
            MutableList(candles.size) { i ->
                if (i > 10) {
                    if (c[i] > kf[i] && c[i - 1] <= kf[i - 1] && kf[i] > kf[i - 1]) StrategySignal(SignalType.ENTER_LONG)
                    else if (c[i] < kf[i] && c[i - 1] >= kf[i - 1] && kf[i] < kf[i - 1]) StrategySignal(SignalType.ENTER_SHORT)
                    else StrategySignal()
                } else StrategySignal()
            }
        },
        RuleDrivenStrategy(
            id = "stat_hurst_regime",
            name = "Hurst Exponent Regime Filter",
            category = StrategyCategory.ADVANCED_STATISTICAL,
            description = "Computes rolling R/S Hurst Exponent: follows momentum when H > 0.55 and fades extremes when H < 0.45.",
            entryConditions = "H > 0.55 -> EMA trend; H < 0.45 -> Z-score mean reversion.",
            exitConditions = "Regime shift or SL/TP.",
            stopLossRules = "2.0% SL.",
            takeProfitRules = "4.4% TP.",
            defaultParams = mapOf("window" to 40.0),
            defaultStopLossPct = 2.0,
            defaultTakeProfitPct = 4.4,
            requiredData = DataRequirement.OHLC,
            longConditions = "(H > 0.55 & Close > EMA20) OR (H < 0.45 & Z <= -1.6)",
            shortConditions = "(H > 0.55 & Close < EMA20) OR (H < 0.45 & Z >= +1.6)",
            marketRegimeCompatibility = listOf(MarketRegime.STRONG_UPTREND, MarketRegime.SIDEWAYS_MARKET)
        ) { candles, rule ->
            val w = rule.intParam("window", 40)
            val c = DoubleArray(candles.size) { candles[it].close }
            val h = Indicators.hurstExponent(c, w)
            val ema = Indicators.ema(c, 20)
            val z = Indicators.zScore(c, 20)
            MutableList(candles.size) { i ->
                if (i > w && !h[i].isNaN() && !ema[i].isNaN() && !z[i].isNaN()) {
                    when {
                        h[i] > 0.55 && c[i] > ema[i] && c[i - 1] <= ema[i - 1] -> StrategySignal(SignalType.ENTER_LONG)
                        h[i] > 0.55 && c[i] < ema[i] && c[i - 1] >= ema[i - 1] -> StrategySignal(SignalType.ENTER_SHORT)
                        h[i] < 0.45 && z[i] <= -1.6 -> StrategySignal(SignalType.ENTER_LONG)
                        h[i] < 0.45 && z[i] >= 1.6 -> StrategySignal(SignalType.ENTER_SHORT)
                        else -> StrategySignal()
                    }
                } else StrategySignal()
            }
        },
        RuleDrivenStrategy(
            id = "stat_fourier_cycle",
            name = "Fourier Cycle Analysis",
            category = StrategyCategory.ADVANCED_STATISTICAL,
            description = "Extracts dominant harmonic cycle via causal rolling DFT and trades phase zero-crossings.",
            entryConditions = "Dominant Fourier cycle slope flips from negative to positive (Long) or positive to negative (Short).",
            exitConditions = "Cycle half-period reversal or SL/TP.",
            stopLossRules = "1.9% SL.",
            takeProfitRules = "4.0% TP.",
            defaultParams = mapOf("dftWindow" to 32.0),
            defaultStopLossPct = 1.9,
            defaultTakeProfitPct = 4.0,
            requiredData = DataRequirement.OHLC,
            longConditions = "FourierCycleSlope flips > 0",
            shortConditions = "FourierCycleSlope flips < 0",
            marketRegimeCompatibility = listOf(MarketRegime.RANGE_CONDITIONS, MarketRegime.SIDEWAYS_MARKET)
        ) { candles, rule ->
            val c = DoubleArray(candles.size) { candles[it].close }
            val fs = Indicators.fourierCycleSlope(c, rule.intParam("dftWindow", 32))
            MutableList(candles.size) { i ->
                if (i > 0 && !fs[i].isNaN() && !fs[i - 1].isNaN()) {
                    if (fs[i] > 0.0 && fs[i - 1] <= 0.0) StrategySignal(SignalType.ENTER_LONG)
                    else if (fs[i] < 0.0 && fs[i - 1] >= 0.0) StrategySignal(SignalType.ENTER_SHORT)
                    else StrategySignal()
                } else StrategySignal()
            }
        },
        RuleDrivenStrategy(
            id = "stat_wavelet_signal",
            name = "Wavelet Signal Strategy",
            category = StrategyCategory.ADVANCED_STATISTICAL,
            description = "Multi-scale Haar wavelet detail coefficient denoising trend crossover.",
            entryConditions = "Haar wavelet detail crosses above +threshold (Long) or below -threshold (Short).",
            exitConditions = "Wavelet signal flips sign.",
            stopLossRules = "2.0% SL.",
            takeProfitRules = "4.4% TP.",
            defaultParams = mapOf("window" to 16.0, "thresh" to 0.004),
            defaultStopLossPct = 2.0,
            defaultTakeProfitPct = 4.4,
            requiredData = DataRequirement.OHLC,
            longConditions = "HaarDetail > +0.004 crossover",
            shortConditions = "HaarDetail < -0.004 crossover",
            marketRegimeCompatibility = listOf(MarketRegime.WEAK_UPTREND, MarketRegime.WEAK_DOWNTREND)
        ) { candles, rule ->
            val c = DoubleArray(candles.size) { candles[it].close }
            val wv = Indicators.haarWaveletSignal(c, rule.intParam("window", 16))
            val th = rule.param("thresh", 0.004)
            MutableList(candles.size) { i ->
                if (i > 0 && !wv[i].isNaN() && !wv[i - 1].isNaN()) {
                    if (wv[i] > th && wv[i - 1] <= th) StrategySignal(SignalType.ENTER_LONG)
                    else if (wv[i] < -th && wv[i - 1] >= -th) StrategySignal(SignalType.ENTER_SHORT)
                    else StrategySignal()
                } else StrategySignal()
            }
        },
        RuleDrivenStrategy(
            id = "stat_hmm",
            name = "Hidden Markov Model",
            category = StrategyCategory.ADVANCED_STATISTICAL,
            description = "2-state Gaussian volatility/drift Markov filter separating Bull-LowVol vs Bear-HighVol regimes.",
            entryConditions = "Posterior Bull-state probability > 0.65 (Long) or < 0.35 (Short).",
            exitConditions = "Regime state flip.",
            stopLossRules = "2.2% SL.",
            takeProfitRules = "5.0% TP.",
            defaultParams = mapOf("lookback" to 25.0),
            defaultStopLossPct = 2.2,
            defaultTakeProfitPct = 5.0,
            requiredData = DataRequirement.OHLC,
            longConditions = "P(BullState) crosses >= 0.65",
            shortConditions = "P(BullState) crosses <= 0.35",
            marketRegimeCompatibility = listOf(MarketRegime.STRONG_UPTREND, MarketRegime.HIGH_VOLATILITY)
        ) { candles, rule ->
            val lb = rule.intParam("lookback", 25)
            val out = MutableList(candles.size) { StrategySignal() }
            var prevProb = 0.5
            for (i in lb until candles.size) {
                val rets = (i - lb + 1..i).map { ln(candles[it].close / candles[it - 1].close) }
                val mu = rets.average()
                val sd = sqrt(rets.sumOf { (it - mu) * (it - mu) } / rets.size).coerceAtLeast(1e-6)
                val zDrift = (mu / sd) * sqrt(lb.toDouble())
                val bullProb = 1.0 / (1.0 + kotlin.math.exp(-zDrift))
                if (bullProb >= 0.65 && prevProb < 0.65) out[i] = StrategySignal(SignalType.ENTER_LONG)
                else if (bullProb <= 0.35 && prevProb > 0.35) out[i] = StrategySignal(SignalType.ENTER_SHORT)
                prevProb = bullProb
            }
            out
        },
        RuleDrivenStrategy(
            id = "stat_arbitrage",
            name = "Statistical Arbitrage",
            category = StrategyCategory.ADVANCED_STATISTICAL,
            description = "Short-term microstructure return-reversal capturing 3-bar cumulative overreactions.",
            entryConditions = "3-bar return z-score exceeds +/- 2.0.",
            exitConditions = "2-bar mean reversion or SL/TP.",
            stopLossRules = "1.6% SL.",
            takeProfitRules = "3.0% TP.",
            defaultParams = mapOf("zPeriod" to 30.0, "zThresh" to 2.0),
            defaultStopLossPct = 1.6,
            defaultTakeProfitPct = 3.0,
            requiredData = DataRequirement.OHLC,
            longConditions = "3-bar return Z <= -2.0",
            shortConditions = "3-bar return Z >= +2.0",
            marketRegimeCompatibility = listOf(MarketRegime.SIDEWAYS_MARKET, MarketRegime.HIGH_VOLATILITY)
        ) { candles, rule ->
            val r3 = DoubleArray(candles.size) { i ->
                if (i >= 3) (candles[i].close - candles[i - 3].close) / candles[i - 3].close else 0.0
            }
            val z = Indicators.zScore(r3, rule.intParam("zPeriod", 30))
            val th = rule.param("zThresh", 2.0)
            MutableList(candles.size) { i ->
                if (!z[i].isNaN()) {
                    if (z[i] <= -th) StrategySignal(SignalType.ENTER_LONG)
                    else if (z[i] >= th) StrategySignal(SignalType.ENTER_SHORT)
                    else StrategySignal()
                } else StrategySignal()
            }
        },
        RuleDrivenStrategy(
            id = "stat_cross_sectional_mom",
            name = "Cross-Sectional Momentum",
            category = StrategyCategory.ADVANCED_STATISTICAL,
            description = "Ranks rolling 20-bar risk-adjusted momentum (Sharpe proxy) relative to 60-bar baseline.",
            entryConditions = "20-bar risk-adjusted return exceeds 60-bar positive threshold.",
            exitConditions = "Risk-adjusted momentum turns negative.",
            stopLossRules = "2.2% SL.",
            takeProfitRules = "5.5% TP.",
            defaultParams = mapOf("momWindow" to 20.0),
            defaultStopLossPct = 2.2,
            defaultTakeProfitPct = 5.5,
            requiredData = DataRequirement.OHLC,
            longConditions = "SharpeProxy(20) crosses >= +0.35",
            shortConditions = "SharpeProxy(20) crosses <= -0.35",
            marketRegimeCompatibility = listOf(MarketRegime.STRONG_UPTREND, MarketRegime.STRONG_DOWNTREND)
        ) { candles, rule ->
            val w = rule.intParam("momWindow", 20)
            val out = MutableList(candles.size) { StrategySignal() }
            var prevS = 0.0
            for (i in (w + 1) until candles.size) {
                val rets = (i - w + 1..i).map { (candles[it].close - candles[it - 1].close) / candles[it - 1].close }
                val m = rets.average()
                val sd = sqrt(rets.sumOf { (it - m) * (it - m) } / w).coerceAtLeast(1e-6)
                val s = m / sd
                if (s >= 0.35 && prevS < 0.35) out[i] = StrategySignal(SignalType.ENTER_LONG)
                else if (s <= -0.35 && prevS > -0.35) out[i] = StrategySignal(SignalType.ENTER_SHORT)
                prevS = s
            }
            out
        }
    )

    // --- K. PORTFOLIO STRATEGIES (5) ---
    private fun portfolio(): List<TradingStrategy> = listOf(
        RuleDrivenStrategy(
            id = "port_grid_trading",
            name = "Grid Trading",
            category = StrategyCategory.PORTFOLIO,
            description = "Systematic grid-step accumulation and distribution inside bounded price steps.",
            entryConditions = "Price drops by 1 grid step (Long) or rises by 1 grid step (Short).",
            exitConditions = "1 grid step target or SL/TP.",
            stopLossRules = "2.5% grid breakout stop.",
            takeProfitRules = "2.5% grid step TP.",
            defaultParams = mapOf("gridStepPct" to 1.5),
            defaultStopLossPct = 2.5,
            defaultTakeProfitPct = 2.5,
            requiredData = DataRequirement.OHLC,
            longConditions = "Close drops >= gridStepPct below last anchor",
            shortConditions = "Close rises >= gridStepPct above last anchor",
            marketRegimeCompatibility = listOf(MarketRegime.SIDEWAYS_MARKET, MarketRegime.RANGE_CONDITIONS)
        ) { candles, rule ->
            val step = rule.param("gridStepPct", 1.5) / 100.0
            val out = MutableList(candles.size) { StrategySignal() }
            var anchor = candles.firstOrNull()?.close ?: 0.0
            for (i in 1 until candles.size) {
                val c = candles[i].close
                if (anchor > 0.0) {
                    if (c <= anchor * (1.0 - step)) { out[i] = StrategySignal(SignalType.ENTER_LONG); anchor = c }
                    else if (c >= anchor * (1.0 + step)) { out[i] = StrategySignal(SignalType.ENTER_SHORT); anchor = c }
                }
            }
            out
        },
        RuleDrivenStrategy(
            id = "port_dca",
            name = "Dollar Cost Averaging",
            category = StrategyCategory.PORTFOLIO,
            description = "Periodic interval long accumulation combined with take-profit rebalancing exits.",
            entryConditions = "Every N bars enter Long if flat, holding through pullbacks.",
            exitConditions = "TP target reached or long trend break.",
            stopLossRules = "4.0% SL.",
            takeProfitRules = "7.5% TP.",
            defaultParams = mapOf("intervalBars" to 12.0),
            defaultStopLossPct = 4.0,
            defaultTakeProfitPct = 7.5,
            requiredData = DataRequirement.OHLC,
            longConditions = "Bar index % intervalBars == 0",
            shortConditions = "Long-only accumulation strategy",
            marketRegimeCompatibility = listOf(MarketRegime.STRONG_UPTREND, MarketRegime.WEAK_UPTREND)
        ) { candles, rule ->
            val iv = rule.intParam("intervalBars", 12)
            MutableList(candles.size) { i ->
                if (i > 0 && i % iv == 0) StrategySignal(SignalType.ENTER_LONG) else StrategySignal()
            }
        },
        RuleDrivenStrategy(
            id = "port_trend_following",
            name = "Portfolio Trend Following",
            category = StrategyCategory.PORTFOLIO,
            description = "Macro dual-speed trend filter (EMA 30/90) designed for low-turnover portfolio allocation.",
            entryConditions = "EMA(30) > EMA(90) (Long) or < EMA(90) (Short).",
            exitConditions = "Opposite crossover.",
            stopLossRules = "3.0% SL.",
            takeProfitRules = "8.0% TP.",
            defaultParams = mapOf("fast" to 30.0, "slow" to 90.0),
            defaultStopLossPct = 3.0,
            defaultTakeProfitPct = 8.0,
            requiredData = DataRequirement.OHLC,
            longConditions = "EMA(30) crosses > EMA(90)",
            shortConditions = "EMA(30) crosses < EMA(90)",
            marketRegimeCompatibility = listOf(MarketRegime.STRONG_UPTREND, MarketRegime.STRONG_DOWNTREND)
        ) { candles, rule ->
            val c = DoubleArray(candles.size) { candles[it].close }
            val f = Indicators.ema(c, rule.intParam("fast", 30))
            val s = Indicators.ema(c, rule.intParam("slow", 90))
            MutableList(candles.size) { i ->
                if (i > 0 && !s[i - 1].isNaN()) {
                    if (f[i] > s[i] && f[i - 1] <= s[i - 1]) StrategySignal(SignalType.ENTER_LONG)
                    else if (f[i] < s[i] && f[i - 1] >= s[i - 1]) StrategySignal(SignalType.ENTER_SHORT)
                    else StrategySignal()
                } else StrategySignal()
            }
        },
        RuleDrivenStrategy(
            id = "port_risk_parity",
            name = "Risk Parity",
            category = StrategyCategory.PORTFOLIO,
            description = "Inverse-volatility exposure model entering only when ATR% stabilizes below threshold.",
            entryConditions = "ATR% < maxAtrPct AND Close > EMA(50) (Long) or < EMA(50) (Short).",
            exitConditions = "Volatility spike > 1.8x target or EMA flip.",
            stopLossRules = "2.2% SL.",
            takeProfitRules = "5.0% TP.",
            defaultParams = mapOf("maxAtrPct" to 2.5),
            defaultStopLossPct = 2.2,
            defaultTakeProfitPct = 5.0,
            requiredData = DataRequirement.OHLC,
            longConditions = "ATR% <= maxAtrPct AND Close crosses > EMA(50)",
            shortConditions = "ATR% <= maxAtrPct AND Close crosses < EMA(50)",
            marketRegimeCompatibility = listOf(MarketRegime.LOW_VOLATILITY, MarketRegime.WEAK_UPTREND)
        ) { candles, rule ->
            val maxA = rule.param("maxAtrPct", 2.5)
            val c = DoubleArray(candles.size) { candles[it].close }
            val ema = Indicators.ema(c, 50)
            val atr = Indicators.atr(candles, 14)
            MutableList(candles.size) { i ->
                if (i > 50 && !atr[i].isNaN() && !ema[i].isNaN()) {
                    val atrPct = (atr[i] / c[i]) * 100.0
                    if (atrPct <= maxA) {
                        if (c[i] > ema[i] && c[i - 1] <= ema[i - 1]) StrategySignal(SignalType.ENTER_LONG)
                        else if (c[i] < ema[i] && c[i - 1] >= ema[i - 1]) StrategySignal(SignalType.ENTER_SHORT)
                        else StrategySignal()
                    } else StrategySignal()
                } else StrategySignal()
            }
        },
        RuleDrivenStrategy(
            id = "port_vol_targeting",
            name = "Volatility Targeting",
            category = StrategyCategory.PORTFOLIO,
            description = "Scales out when realized volatility exceeds target annualized vol and enters when vol normalizes.",
            entryConditions = "Realized vol <= targetVol AND Close > EMA(20).",
            exitConditions = "Vol spike > 1.5*targetVol.",
            stopLossRules = "2.0% SL.",
            takeProfitRules = "5.0% TP.",
            defaultParams = mapOf("targetAtrPct" to 2.2),
            defaultStopLossPct = 2.0,
            defaultTakeProfitPct = 5.0,
            requiredData = DataRequirement.OHLC,
            longConditions = "ATR% <= targetAtrPct AND Close > EMA(20)",
            shortConditions = "ATR% > 1.5*targetAtrPct -> Exit all risk",
            marketRegimeCompatibility = listOf(MarketRegime.LOW_VOLATILITY, MarketRegime.VOLATILITY_CONTRACTION)
        ) { candles, rule ->
            val tgt = rule.param("targetAtrPct", 2.2)
            val c = DoubleArray(candles.size) { candles[it].close }
            val ema = Indicators.ema(c, 20)
            val atr = Indicators.atr(candles, 14)
            MutableList(candles.size) { i ->
                if (i > 20 && !atr[i].isNaN() && !ema[i].isNaN()) {
                    val atrPct = (atr[i] / c[i]) * 100.0
                    when {
                        atrPct > tgt * 1.5 -> StrategySignal(SignalType.EXIT_ALL)
                        atrPct <= tgt && c[i] > ema[i] && c[i - 1] <= ema[i - 1] -> StrategySignal(SignalType.ENTER_LONG)
                        atrPct <= tgt && c[i] < ema[i] && c[i - 1] >= ema[i - 1] -> StrategySignal(SignalType.ENTER_SHORT)
                        else -> StrategySignal()
                    }
                } else StrategySignal()
            }
        }
    )

    // --- L. OPTIONS STRATEGIES (9) — Strictly Require Historical Options Chain + IV/Greeks ---
    private fun options(): List<TradingStrategy> {
        fun optStrat(
            id: String,
            name: String,
            desc: String,
            entry: String,
            longCond: String,
            shortCond: String,
            regimes: List<MarketRegime>,
            fn: (Double, Double, Double, Double) -> SignalType // (iv, optDelta, close, ema)
        ) = RuleDrivenStrategy(
            id = id,
            name = name,
            category = StrategyCategory.OPTIONS,
            description = desc,
            entryConditions = entry,
            exitConditions = "IV normalization, delta shift, or SL/TP.",
            stopLossRules = "2.0% SL.",
            takeProfitRules = "4.0% TP.",
            defaultParams = mapOf("ivThreshold" to 0.25, "deltaTarget" to 0.30),
            defaultStopLossPct = 2.0,
            defaultTakeProfitPct = 4.0,
            requiredData = DataRequirement.OPTIONS_CHAIN,
            longConditions = longCond,
            shortConditions = shortCond,
            marketRegimeCompatibility = regimes
        ) { candles, rule ->
            val c = DoubleArray(candles.size) { candles[it].close }
            val ema = Indicators.ema(c, 20)
            val ivTh = rule.param("ivThreshold", 0.25)
            MutableList(candles.size) { i ->
                val iv = candles[i].impliedVol
                val od = candles[i].optionDelta
                if (iv != null && od != null && !ema[i].isNaN()) {
                    StrategySignal(fn(iv, od, c[i], ema[i]))
                } else StrategySignal()
            }
        }

        return listOf(
            optStrat("opt_covered_call", "Covered Call", "Sells OTM call overlay when IV rank is elevated in mild uptrends.", "Requires Options Chain (IV & Delta). Enter when IV >= threshold & Close > EMA.", "Close > EMA & IV >= 0.22", "N/A", listOf(MarketRegime.WEAK_UPTREND, MarketRegime.SIDEWAYS_MARKET)) { iv, _, cl, em -> if (iv >= 0.22 && cl > em) SignalType.ENTER_LONG else SignalType.NONE },
            optStrat("opt_protective_put", "Protective Put", "Hedges spot exposure with OTM put when IV spikes and price drops below EMA.", "Requires Options Chain (IV & Delta).", "IV < 0.20 & Close > EMA", "IV >= 0.30 & Close < EMA", listOf(MarketRegime.HIGH_VOLATILITY, MarketRegime.STRONG_DOWNTREND)) { iv, _, cl, em -> if (iv >= 0.30 && cl < em) SignalType.ENTER_SHORT else SignalType.NONE },
            optStrat("opt_bull_call_spread", "Bull Call Spread", "Vertical debit call spread in bullish low-to-moderate IV.", "Requires Options Chain (IV & Delta).", "Close > EMA & 0.25 <= Delta <= 0.65", "N/A", listOf(MarketRegime.STRONG_UPTREND, MarketRegime.WEAK_UPTREND)) { iv, d, cl, em -> if (cl > em && d in 0.25..0.65 && iv < 0.40) SignalType.ENTER_LONG else SignalType.NONE },
            optStrat("opt_bear_put_spread", "Bear Put Spread", "Vertical debit put spread in bearish regimes.", "Requires Options Chain (IV & Delta).", "N/A", "Close < EMA & Delta <= -0.25", listOf(MarketRegime.STRONG_DOWNTREND, MarketRegime.WEAK_DOWNTREND)) { iv, d, cl, em -> if (cl < em && d <= -0.25 && iv < 0.45) SignalType.ENTER_SHORT else SignalType.NONE },
            optStrat("opt_iron_condor", "Iron Condor", "Short OTM strangle + wing protection selling high IV in range markets.", "Requires Options Chain (IV & Delta).", "High IV >= 0.28 & near EMA", "N/A", listOf(MarketRegime.SIDEWAYS_MARKET, MarketRegime.RANGE_CONDITIONS)) { iv, d, _, _ -> if (iv >= 0.28 && abs(d) <= 0.25) SignalType.ENTER_LONG else SignalType.NONE },
            optStrat("opt_iron_butterfly", "Iron Butterfly", "ATM credit butterfly harvesting rapid theta decay after IV spikes.", "Requires Options Chain (IV & Delta).", "IV >= 0.32 & |Delta| ~ 0.50", "N/A", listOf(MarketRegime.SIDEWAYS_MARKET, MarketRegime.VOLATILITY_CONTRACTION)) { iv, d, _, _ -> if (iv >= 0.32 && abs(d) in 0.40..0.60) SignalType.ENTER_LONG else SignalType.NONE },
            optStrat("opt_long_straddle", "Long Straddle", "Buys ATM call+put ahead of volatility expansion from low IV base.", "Requires Options Chain (IV & Delta).", "IV <= 0.16 (cheap vol)", "N/A", listOf(MarketRegime.VOLATILITY_CONTRACTION, MarketRegime.VOLATILITY_EXPANSION)) { iv, _, _, _ -> if (iv <= 0.16) SignalType.ENTER_LONG else SignalType.NONE },
            optStrat("opt_long_strangle", "Long Strangle", "Buys OTM call+put capturing tail breakouts from ultra-low IV.", "Requires Options Chain (IV & Delta).", "IV <= 0.15 & |Delta| <= 0.30", "N/A", listOf(MarketRegime.VOLATILITY_CONTRACTION, MarketRegime.BREAKOUT_CONDITIONS)) { iv, d, _, _ -> if (iv <= 0.15 && abs(d) <= 0.30) SignalType.ENTER_LONG else SignalType.NONE },
            optStrat("opt_calendar_spread", "Calendar Spread", "Term-structure horizontal spread harvesting near-term theta in calm ranges.", "Requires Options Chain (IV & Delta).", "Moderate IV 0.18..0.28", "N/A", listOf(MarketRegime.LOW_VOLATILITY, MarketRegime.RANGE_CONDITIONS)) { iv, _, _, _ -> if (iv in 0.18..0.28) SignalType.ENTER_LONG else SignalType.NONE }
        )
    }
}
