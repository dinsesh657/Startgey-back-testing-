package com.example.engine.strategy

import com.example.domain.model.Candle
import com.example.domain.model.DataRequirement
import com.example.domain.model.MarketRegime
import com.example.domain.model.SignalType
import com.example.domain.model.StrategyCategory
import com.example.domain.model.StrategySignal
import com.example.engine.indicators.Indicators
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

object VolumeOrderFlowStrategies {

    fun all(): List<TradingStrategy> = listOf(
        volumeBreakout(), volumeProfile(), fixedRangeVolumeProfile(), pocTrading(),
        vahRejection(), valRejection(), hvnLvn(), vwapStrategy(), anchoredVwap(),
        deltaDivergence(), cvdDivergence(), orderBookImbalance(), absorption(),
        footprintImbalance(), aggressiveBuyingSelling()
    )

    private data class VpLevels(val poc: Double, val vah: Double, val valPrice: Double, val hvn: Double, val lvn: Double)

    private fun computeRollingVp(candles: List<Candle>, endIdx: Int, lookback: Int, bins: Int = 16): VpLevels? {
        val start = (endIdx - lookback).coerceAtLeast(0)
        if (endIdx - start < 5) return null
        var hi = -Double.MAX_VALUE; var lo = Double.MAX_VALUE
        for (j in start until endIdx) {
            hi = max(hi, candles[j].high)
            lo = min(lo, candles[j].low)
        }
        val span = hi - lo
        if (span <= 1e-9) return null
        val step = span / bins
        val volBins = DoubleArray(bins)
        for (j in start until endIdx) {
            val tp = (candles[j].high + candles[j].low + candles[j].close) / 3.0
            val idx = ((tp - lo) / step).toInt().coerceIn(0, bins - 1)
            volBins[idx] += candles[j].volume
        }
        val totalVol = volBins.sum()
        if (totalVol <= 0.0) return null
        val pocIdx = volBins.indices.maxByOrNull { volBins[it] } ?: 0
        var lIdx = pocIdx; var rIdx = pocIdx; var acc = volBins[pocIdx]
        while (acc < totalVol * 0.70 && (lIdx > 0 || rIdx < bins - 1)) {
            val leftV = if (lIdx > 0) volBins[lIdx - 1] else -1.0
            val rightV = if (rIdx < bins - 1) volBins[rIdx + 1] else -1.0
            if (rightV >= leftV && rIdx < bins - 1) { rIdx++; acc += volBins[rIdx] }
            else if (lIdx > 0) { lIdx--; acc += volBins[lIdx] }
            else break
        }
        val lvnIdx = volBins.indices.minByOrNull { volBins[it] } ?: 0
        fun mid(idx: Int) = lo + (idx + 0.5) * step
        return VpLevels(mid(pocIdx), lo + (rIdx + 1) * step, lo + lIdx * step, mid(pocIdx), mid(lvnIdx))
    }

    private fun volumeBreakout() = RuleDrivenStrategy(
        id = "vol_breakout",
        name = "Volume Breakout",
        category = StrategyCategory.VOLUME_ORDER_FLOW,
        description = "Enters N-bar price breakouts confirmed by volume exceeding M times rolling average volume.",
        entryConditions = "Close breaks N-bar range AND Volume >= mult * SMA(Volume, N).",
        exitConditions = "Opposite break or SL/TP.",
        stopLossRules = "2.0% SL.",
        takeProfitRules = "4.8% TP.",
        defaultParams = mapOf("lookback" to 20.0, "volMult" to 1.6),
        defaultStopLossPct = 2.0,
        defaultTakeProfitPct = 4.8,
        requiredData = DataRequirement.OHLCV,
        longConditions = "Close > 20-bar High AND Volume >= 1.6*AvgVol",
        shortConditions = "Close < 20-bar Low AND Volume >= 1.6*AvgVol",
        marketRegimeCompatibility = listOf(MarketRegime.BREAKOUT_CONDITIONS, MarketRegime.VOLATILITY_EXPANSION)
    ) { candles, rule ->
        val lb = rule.intParam("lookback", 20)
        val vm = rule.param("volMult", 1.6)
        val vols = DoubleArray(candles.size) { candles[it].volume }
        val avgVol = Indicators.sma(vols, lb)
        val out = MutableList(candles.size) { StrategySignal() }
        for (i in lb until candles.size) {
            if (avgVol[i].isNaN()) continue
            var hi = -Double.MAX_VALUE; var lo = Double.MAX_VALUE
            for (j in (i - lb) until i) { hi = max(hi, candles[j].high); lo = min(lo, candles[j].low) }
            if (candles[i].volume >= vm * avgVol[i]) {
                if (candles[i].close > hi) out[i] = StrategySignal(SignalType.ENTER_LONG)
                else if (candles[i].close < lo) out[i] = StrategySignal(SignalType.ENTER_SHORT)
            }
        }
        out
    }

    private fun volumeProfile() = RuleDrivenStrategy(
        id = "vol_profile",
        name = "Volume Profile",
        category = StrategyCategory.VOLUME_ORDER_FLOW,
        description = "Builds rolling OHLCV price-volume distribution and trades Value Area breakouts & mean reversions.",
        entryConditions = "Close accepts outside Value Area (VAH/VAL) with above-average volume.",
        exitConditions = "Re-entry into POC or SL/TP.",
        stopLossRules = "Back inside Value Area.",
        takeProfitRules = "4.2% TP.",
        defaultParams = mapOf("vpLookback" to 40.0),
        defaultStopLossPct = 1.9,
        defaultTakeProfitPct = 4.2,
        requiredData = DataRequirement.OHLCV,
        longConditions = "Close[i-1] <= VAH AND Close[i] > VAH",
        shortConditions = "Close[i-1] >= VAL AND Close[i] < VAL",
        marketRegimeCompatibility = listOf(MarketRegime.BREAKOUT_CONDITIONS, MarketRegime.STRONG_UPTREND)
    ) { candles, rule ->
        val lb = rule.intParam("vpLookback", 40)
        val out = MutableList(candles.size) { StrategySignal() }
        for (i in lb until candles.size) {
            val vp = computeRollingVp(candles, i, lb) ?: continue
            if (candles[i - 1].close <= vp.vah && candles[i].close > vp.vah) out[i] = StrategySignal(SignalType.ENTER_LONG)
            else if (candles[i - 1].close >= vp.valPrice && candles[i].close < vp.valPrice) out[i] = StrategySignal(SignalType.ENTER_SHORT)
        }
        out
    }

    private fun fixedRangeVolumeProfile() = RuleDrivenStrategy(
        id = "vol_fixed_range_vp",
        name = "Fixed Range Volume Profile",
        category = StrategyCategory.VOLUME_ORDER_FLOW,
        description = "Uses 60-bar fixed-window Volume Profile anchor to fade extended moves back toward value.",
        entryConditions = "Price stretches outside Value Area and snaps back across VAH/VAL.",
        exitConditions = "POC touch or SL/TP.",
        stopLossRules = "1.8% SL.",
        takeProfitRules = "3.6% TP.",
        defaultParams = mapOf("window" to 60.0),
        defaultStopLossPct = 1.8,
        defaultTakeProfitPct = 3.6,
        requiredData = DataRequirement.OHLCV,
        longConditions = "Low < VAL AND Close > VAL (rejection back into value)",
        shortConditions = "High > VAH AND Close < VAH (rejection back into value)",
        marketRegimeCompatibility = listOf(MarketRegime.RANGE_CONDITIONS, MarketRegime.SIDEWAYS_MARKET)
    ) { candles, rule ->
        val lb = rule.intParam("window", 60)
        val out = MutableList(candles.size) { StrategySignal() }
        for (i in lb until candles.size) {
            val anchor = (i / lb) * lb
            val vp = computeRollingVp(candles, i, (i - anchor).coerceAtLeast(15)) ?: continue
            val c = candles[i]
            if (c.low < vp.valPrice && c.close > vp.valPrice && c.close > c.open) out[i] = StrategySignal(SignalType.ENTER_LONG)
            else if (c.high > vp.vah && c.close < vp.vah && c.close < c.open) out[i] = StrategySignal(SignalType.ENTER_SHORT)
        }
        out
    }

    private fun pocTrading() = RuleDrivenStrategy(
        id = "vol_poc_trading",
        name = "POC Trading",
        category = StrategyCategory.VOLUME_ORDER_FLOW,
        description = "Point of Control magnet & bounce strategy trading reactions around highest-volume price node.",
        entryConditions = "Price approaches rolling POC and rejects in direction of short-term trend.",
        exitConditions = "VAH/VAL target or SL/TP.",
        stopLossRules = "1.6% SL.",
        takeProfitRules = "3.4% TP.",
        defaultParams = mapOf("vpLookback" to 36.0, "tolPct" to 0.35),
        defaultStopLossPct = 1.6,
        defaultTakeProfitPct = 3.4,
        requiredData = DataRequirement.OHLCV,
        longConditions = "Low <= POC*(1+tol) AND Close > POC AND Close > EMA(20)",
        shortConditions = "High >= POC*(1-tol) AND Close < POC AND Close < EMA(20)",
        marketRegimeCompatibility = listOf(MarketRegime.WEAK_UPTREND, MarketRegime.WEAK_DOWNTREND, MarketRegime.RANGE_CONDITIONS)
    ) { candles, rule ->
        val lb = rule.intParam("vpLookback", 36)
        val tol = rule.param("tolPct", 0.35) / 100.0
        val closes = DoubleArray(candles.size) { candles[it].close }
        val ema = Indicators.ema(closes, 20)
        val out = MutableList(candles.size) { StrategySignal() }
        for (i in lb until candles.size) {
            if (ema[i].isNaN()) continue
            val vp = computeRollingVp(candles, i, lb) ?: continue
            val c = candles[i]
            if (c.low <= vp.poc * (1.0 + tol) && c.close > vp.poc && c.close > ema[i]) out[i] = StrategySignal(SignalType.ENTER_LONG)
            else if (c.high >= vp.poc * (1.0 - tol) && c.close < vp.poc && c.close < ema[i]) out[i] = StrategySignal(SignalType.ENTER_SHORT)
        }
        out
    }

    private fun vahRejection() = RuleDrivenStrategy(
        id = "vol_vah_rejection",
        name = "VAH Rejection",
        category = StrategyCategory.VOLUME_ORDER_FLOW,
        description = "Shorts failed breakouts above Value Area High targeting rotation down to POC/VAL.",
        entryConditions = "High pierces VAH and candle closes back below VAH.",
        exitConditions = "POC reach or SL/TP.",
        stopLossRules = "Above VAH rejection wick.",
        takeProfitRules = "3.2% TP.",
        defaultParams = mapOf("vpLookback" to 40.0),
        defaultStopLossPct = 1.6,
        defaultTakeProfitPct = 3.2,
        requiredData = DataRequirement.OHLCV,
        longConditions = "Close reclaims VAH strongly on retest",
        shortConditions = "High > VAH AND Close < VAH AND Close < Open",
        marketRegimeCompatibility = listOf(MarketRegime.RANGE_CONDITIONS, MarketRegime.SIDEWAYS_MARKET)
    ) { candles, rule ->
        val lb = rule.intParam("vpLookback", 40)
        val out = MutableList(candles.size) { StrategySignal() }
        for (i in lb until candles.size) {
            val vp = computeRollingVp(candles, i, lb) ?: continue
            val c = candles[i]
            if (c.high > vp.vah && c.close < vp.vah && c.close < c.open) out[i] = StrategySignal(SignalType.ENTER_SHORT)
            else if (candles[i - 1].close > vp.vah && c.low <= vp.vah * 1.003 && c.close > vp.vah && c.close > c.open) {
                out[i] = StrategySignal(SignalType.ENTER_LONG)
            }
        }
        out
    }

    private fun valRejection() = RuleDrivenStrategy(
        id = "vol_val_rejection",
        name = "VAL Rejection",
        category = StrategyCategory.VOLUME_ORDER_FLOW,
        description = "Buys failed breakdowns below Value Area Low targeting rotation up toward POC/VAH.",
        entryConditions = "Low pierces VAL and candle closes back above VAL.",
        exitConditions = "POC reach or SL/TP.",
        stopLossRules = "Below VAL rejection wick.",
        takeProfitRules = "3.2% TP.",
        defaultParams = mapOf("vpLookback" to 40.0),
        defaultStopLossPct = 1.6,
        defaultTakeProfitPct = 3.2,
        requiredData = DataRequirement.OHLCV,
        longConditions = "Low < VAL AND Close > VAL AND Close > Open",
        shortConditions = "Failed reclaim of VAL after breakdown",
        marketRegimeCompatibility = listOf(MarketRegime.RANGE_CONDITIONS, MarketRegime.SIDEWAYS_MARKET)
    ) { candles, rule ->
        val lb = rule.intParam("vpLookback", 40)
        val out = MutableList(candles.size) { StrategySignal() }
        for (i in lb until candles.size) {
            val vp = computeRollingVp(candles, i, lb) ?: continue
            val c = candles[i]
            if (c.low < vp.valPrice && c.close > vp.valPrice && c.close > c.open) out[i] = StrategySignal(SignalType.ENTER_LONG)
            else if (candles[i - 1].close < vp.valPrice && c.high >= vp.valPrice * 0.997 && c.close < vp.valPrice && c.close < c.open) {
                out[i] = StrategySignal(SignalType.ENTER_SHORT)
            }
        }
        out
    }

    private fun hvnLvn() = RuleDrivenStrategy(
        id = "vol_hvn_lvn",
        name = "HVN and LVN",
        category = StrategyCategory.VOLUME_ORDER_FLOW,
        description = "Trades fast directional accelerations through Low Volume Nodes (LVN) toward High Volume Nodes (HVN).",
        entryConditions = "Price crosses LVN in direction of HVN magnet.",
        exitConditions = "HVN reached or SL/TP.",
        stopLossRules = "1.7% SL.",
        takeProfitRules = "3.6% TP.",
        defaultParams = mapOf("vpLookback" to 45.0),
        defaultStopLossPct = 1.7,
        defaultTakeProfitPct = 3.6,
        requiredData = DataRequirement.OHLCV,
        longConditions = "Close crosses above LVN when HVN > LVN",
        shortConditions = "Close crosses below LVN when HVN < LVN",
        marketRegimeCompatibility = listOf(MarketRegime.BREAKOUT_CONDITIONS, MarketRegime.VOLATILITY_EXPANSION)
    ) { candles, rule ->
        val lb = rule.intParam("vpLookback", 45)
        val out = MutableList(candles.size) { StrategySignal() }
        for (i in lb until candles.size) {
            val vp = computeRollingVp(candles, i, lb) ?: continue
            val c = candles[i]; val prev = candles[i - 1]
            if (vp.hvn > vp.lvn && prev.close <= vp.lvn && c.close > vp.lvn) out[i] = StrategySignal(SignalType.ENTER_LONG)
            else if (vp.hvn < vp.lvn && prev.close >= vp.lvn && c.close < vp.lvn) out[i] = StrategySignal(SignalType.ENTER_SHORT)
        }
        out
    }

    private fun vwapStrategy() = RuleDrivenStrategy(
        id = "vol_vwap",
        name = "VWAP",
        category = StrategyCategory.VOLUME_ORDER_FLOW,
        description = "Volume-Weighted Average Price crossover and trend continuation pullbacks.",
        entryConditions = "Close crosses above/below rolling VWAP.",
        exitConditions = "Opposite VWAP cross or SL/TP.",
        stopLossRules = "1.8% SL.",
        takeProfitRules = "4.0% TP.",
        defaultParams = mapOf("vwapPeriod" to 30.0),
        defaultStopLossPct = 1.8,
        defaultTakeProfitPct = 4.0,
        requiredData = DataRequirement.OHLCV,
        longConditions = "Close[i] > VWAP[i] AND Close[i-1] <= VWAP[i-1]",
        shortConditions = "Close[i] < VWAP[i] AND Close[i-1] >= VWAP[i-1]",
        marketRegimeCompatibility = listOf(MarketRegime.STRONG_UPTREND, MarketRegime.STRONG_DOWNTREND)
    ) { candles, rule ->
        val p = rule.intParam("vwapPeriod", 30)
        val vwap = Indicators.rollingVwap(candles, p)
        val out = MutableList(candles.size) { StrategySignal() }
        for (i in 1 until candles.size) {
            if (vwap[i].isNaN() || vwap[i - 1].isNaN()) continue
            if (candles[i].close > vwap[i] && candles[i - 1].close <= vwap[i - 1]) out[i] = StrategySignal(SignalType.ENTER_LONG)
            else if (candles[i].close < vwap[i] && candles[i - 1].close >= vwap[i - 1]) out[i] = StrategySignal(SignalType.ENTER_SHORT)
        }
        out
    }

    private fun anchoredVwap() = RuleDrivenStrategy(
        id = "vol_anchored_vwap",
        name = "Anchored VWAP",
        category = StrategyCategory.VOLUME_ORDER_FLOW,
        description = "Anchors cumulative VWAP to the most recent major N-bar swing high/low and trades reclaims.",
        entryConditions = "Price reclaims Anchored VWAP from recent swing low (Long) or rejects from swing high AVWAP (Short).",
        exitConditions = "Opposing AVWAP cross or SL/TP.",
        stopLossRules = "1.9% SL.",
        takeProfitRules = "4.2% TP.",
        defaultParams = mapOf("anchorLookback" to 40.0),
        defaultStopLossPct = 1.9,
        defaultTakeProfitPct = 4.2,
        requiredData = DataRequirement.OHLCV,
        longConditions = "Close crosses above Swing-Low Anchored VWAP",
        shortConditions = "Close crosses below Swing-High Anchored VWAP",
        marketRegimeCompatibility = listOf(MarketRegime.TREND_REVERSAL_CONDITIONS, MarketRegime.WEAK_UPTREND)
    ) { candles, rule ->
        val lb = rule.intParam("anchorLookback", 40)
        val out = MutableList(candles.size) { StrategySignal() }
        for (i in lb until candles.size) {
            var loIdx = i - lb; var hiIdx = i - lb
            for (j in (i - lb) until i) {
                if (candles[j].low < candles[loIdx].low) loIdx = j
                if (candles[j].high > candles[hiIdx].high) hiIdx = j
            }
            fun avwap(start: Int): Double {
                var pv = 0.0; var v = 0.0
                for (k in start..i) {
                    val tp = (candles[k].high + candles[k].low + candles[k].close) / 3.0
                    pv += tp * candles[k].volume; v += candles[k].volume
                }
                return if (v > 0.0) pv / v else candles[i].close
            }
            val avLo = avwap(loIdx)
            val avHi = avwap(hiIdx)
            if (candles[i - 1].close <= avLo && candles[i].close > avLo) out[i] = StrategySignal(SignalType.ENTER_LONG)
            else if (candles[i - 1].close >= avHi && candles[i].close < avHi) out[i] = StrategySignal(SignalType.ENTER_SHORT)
        }
        out
    }

    // --- Strict Order-Flow / Order-Book Strategies (Require true trade-level or L2 data) ---

    private fun deltaDivergence() = RuleDrivenStrategy(
        id = "of_delta_divergence",
        name = "Delta Divergence",
        category = StrategyCategory.VOLUME_ORDER_FLOW,
        description = "Detects divergence between price new highs/lows and genuine bid/ask order-flow Delta.",
        entryConditions = "Requires true bid/ask Delta column. Price makes lower low while Delta is positive (Long).",
        exitConditions = "Delta flip or SL/TP.",
        stopLossRules = "1.6% SL.",
        takeProfitRules = "3.8% TP.",
        defaultParams = mapOf("lookback" to 12.0),
        defaultStopLossPct = 1.6,
        defaultTakeProfitPct = 3.8,
        requiredData = DataRequirement.ORDER_FLOW_DELTA,
        longConditions = "Low < N-bar Low AND Delta > 0",
        shortConditions = "High > N-bar High AND Delta < 0",
        marketRegimeCompatibility = listOf(MarketRegime.TREND_REVERSAL_CONDITIONS, MarketRegime.RANGE_CONDITIONS)
    ) { candles, rule ->
        val lb = rule.intParam("lookback", 12)
        val out = MutableList(candles.size) { StrategySignal() }
        for (i in lb until candles.size) {
            val d = candles[i].delta ?: ((candles[i].askVolume ?: 0.0) - (candles[i].bidVolume ?: 0.0))
            var hi = -Double.MAX_VALUE; var lo = Double.MAX_VALUE
            for (j in (i - lb) until i) { hi = max(hi, candles[j].high); lo = min(lo, candles[j].low) }
            if (candles[i].low < lo && d > 0.0) out[i] = StrategySignal(SignalType.ENTER_LONG)
            else if (candles[i].high > hi && d < 0.0) out[i] = StrategySignal(SignalType.ENTER_SHORT)
        }
        out
    }

    private fun cvdDivergence() = RuleDrivenStrategy(
        id = "of_cvd_divergence",
        name = "CVD Divergence",
        category = StrategyCategory.VOLUME_ORDER_FLOW,
        description = "Cumulative Volume Delta divergence against price structure extremes.",
        entryConditions = "Requires trade-level Delta/Bid-Ask data. Price lower low with rising CVD.",
        exitConditions = "CVD trend shift or SL/TP.",
        stopLossRules = "1.7% SL.",
        takeProfitRules = "4.0% TP.",
        defaultParams = mapOf("lookback" to 15.0),
        defaultStopLossPct = 1.7,
        defaultTakeProfitPct = 4.0,
        requiredData = DataRequirement.ORDER_FLOW_DELTA,
        longConditions = "Price lower low vs N bars ago while CVD > N-bar CVD",
        shortConditions = "Price higher high vs N bars ago while CVD < N-bar CVD",
        marketRegimeCompatibility = listOf(MarketRegime.TREND_REVERSAL_CONDITIONS)
    ) { candles, rule ->
        val lb = rule.intParam("lookback", 15)
        val cvd = DoubleArray(candles.size)
        var acc = 0.0
        for (i in candles.indices) {
            val d = candles[i].delta ?: ((candles[i].askVolume ?: 0.0) - (candles[i].bidVolume ?: 0.0))
            acc += d
            cvd[i] = acc
        }
        val out = MutableList(candles.size) { StrategySignal() }
        for (i in lb until candles.size) {
            if (candles[i].low < candles[i - lb].low && cvd[i] > cvd[i - lb]) out[i] = StrategySignal(SignalType.ENTER_LONG)
            else if (candles[i].high > candles[i - lb].high && cvd[i] < cvd[i - lb]) out[i] = StrategySignal(SignalType.ENTER_SHORT)
        }
        out
    }

    private fun orderBookImbalance() = RuleDrivenStrategy(
        id = "of_order_book_imbalance",
        name = "Order Book Imbalance",
        category = StrategyCategory.VOLUME_ORDER_FLOW,
        description = "Trades extreme L2 bid/ask depth imbalances from historical order-book snapshots.",
        entryConditions = "Requires order_book_imbalance column exceeding threshold.",
        exitConditions = "Imbalance normalizes or SL/TP.",
        stopLossRules = "1.5% SL.",
        takeProfitRules = "3.2% TP.",
        defaultParams = mapOf("imbalanceThresh" to 0.35),
        defaultStopLossPct = 1.5,
        defaultTakeProfitPct = 3.2,
        requiredData = DataRequirement.ORDER_BOOK,
        longConditions = "orderBookImbalance >= +0.35",
        shortConditions = "orderBookImbalance <= -0.35",
        marketRegimeCompatibility = listOf(MarketRegime.BREAKOUT_CONDITIONS, MarketRegime.HIGH_VOLATILITY)
    ) { candles, rule ->
        val th = rule.param("imbalanceThresh", 0.35)
        val out = MutableList(candles.size) { StrategySignal() }
        for (i in 1 until candles.size) {
            val ob = candles[i].orderBookImbalance ?: continue
            if (ob >= th) out[i] = StrategySignal(SignalType.ENTER_LONG)
            else if (ob <= -th) out[i] = StrategySignal(SignalType.ENTER_SHORT)
        }
        out
    }

    private fun absorption() = RuleDrivenStrategy(
        id = "of_absorption",
        name = "Absorption",
        category = StrategyCategory.VOLUME_ORDER_FLOW,
        description = "Detects passive limit-order absorption when heavy delta fails to push price further.",
        entryConditions = "Requires order-book/delta data showing large negative delta absorbed without breakdown.",
        exitConditions = "SL/TP.",
        stopLossRules = "1.5% SL.",
        takeProfitRules = "3.5% TP.",
        defaultParams = mapOf("deltaThreshold" to 100.0),
        defaultStopLossPct = 1.5,
        defaultTakeProfitPct = 3.5,
        requiredData = DataRequirement.ORDER_FLOW_DELTA,
        longConditions = "Large negative delta with narrow bullish close",
        shortConditions = "Large positive delta with narrow bearish close",
        marketRegimeCompatibility = listOf(MarketRegime.TREND_REVERSAL_CONDITIONS, MarketRegime.RANGE_CONDITIONS)
    ) { candles, rule ->
        val th = rule.param("deltaThreshold", 100.0)
        val out = MutableList(candles.size) { StrategySignal() }
        for (i in 1 until candles.size) {
            val d = candles[i].delta ?: continue
            if (d <= -th && candles[i].close >= candles[i].open) out[i] = StrategySignal(SignalType.ENTER_LONG)
            else if (d >= th && candles[i].close <= candles[i].open) out[i] = StrategySignal(SignalType.ENTER_SHORT)
        }
        out
    }

    private fun footprintImbalance() = RuleDrivenStrategy(
        id = "of_footprint_imbalance",
        name = "Footprint Imbalance",
        category = StrategyCategory.VOLUME_ORDER_FLOW,
        description = "Trades stacked diagonal bid/ask imbalances inside bar footprint data.",
        entryConditions = "Requires footprint_imbalance column >= threshold.",
        exitConditions = "Opposite imbalance or SL/TP.",
        stopLossRules = "1.6% SL.",
        takeProfitRules = "3.6% TP.",
        defaultParams = mapOf("fpThresh" to 2.5),
        defaultStopLossPct = 1.6,
        defaultTakeProfitPct = 3.6,
        requiredData = DataRequirement.FOOTPRINT,
        longConditions = "footprintImbalance >= +2.5",
        shortConditions = "footprintImbalance <= -2.5",
        marketRegimeCompatibility = listOf(MarketRegime.BREAKOUT_CONDITIONS, MarketRegime.STRONG_UPTREND)
    ) { candles, rule ->
        val th = rule.param("fpThresh", 2.5)
        val out = MutableList(candles.size) { StrategySignal() }
        for (i in 1 until candles.size) {
            val fp = candles[i].footprintImbalance ?: continue
            if (fp >= th) out[i] = StrategySignal(SignalType.ENTER_LONG)
            else if (fp <= -th) out[i] = StrategySignal(SignalType.ENTER_SHORT)
        }
        out
    }

    private fun aggressiveBuyingSelling() = RuleDrivenStrategy(
        id = "of_aggressive_buying_selling",
        name = "Aggressive Buying and Selling",
        category = StrategyCategory.VOLUME_ORDER_FLOW,
        description = "Follows sustained multi-bar aggressive market-order dominance via genuine Ask vs Bid volume.",
        entryConditions = "Requires Bid/Ask volume columns showing >65% aggressor dominance.",
        exitConditions = "Aggressor dominance fades or SL/TP.",
        stopLossRules = "1.7% SL.",
        takeProfitRules = "3.9% TP.",
        defaultParams = mapOf("aggressorRatio" to 0.65),
        defaultStopLossPct = 1.7,
        defaultTakeProfitPct = 3.9,
        requiredData = DataRequirement.ORDER_FLOW_DELTA,
        longConditions = "AskVol / (AskVol + BidVol) >= 0.65",
        shortConditions = "BidVol / (AskVol + BidVol) >= 0.65",
        marketRegimeCompatibility = listOf(MarketRegime.VOLATILITY_EXPANSION, MarketRegime.STRONG_UPTREND)
    ) { candles, rule ->
        val ratio = rule.param("aggressorRatio", 0.65)
        val out = MutableList(candles.size) { StrategySignal() }
        for (i in 1 until candles.size) {
            val ask = candles[i].askVolume ?: continue
            val bid = candles[i].bidVolume ?: continue
            val tot = ask + bid
            if (tot <= 0.0) continue
            if (ask / tot >= ratio) out[i] = StrategySignal(SignalType.ENTER_LONG)
            else if (bid / tot >= ratio) out[i] = StrategySignal(SignalType.ENTER_SHORT)
        }
        out
    }
}
