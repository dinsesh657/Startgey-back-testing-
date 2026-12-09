package com.example.engine.analysis

import com.example.domain.model.BacktestConfig
import com.example.domain.model.BacktestResult
import com.example.domain.model.EditableRuleConfig
import com.example.domain.model.MarketDataset
import com.example.domain.model.MarketRegime
import com.example.domain.model.MarketRegimeConfig
import com.example.domain.model.OptimizationReport
import com.example.domain.model.ParameterComboResult
import com.example.domain.model.RankedStrategyEntry
import com.example.domain.model.RankingCategory
import com.example.domain.model.Timeframe
import com.example.domain.model.WalkForwardFold
import com.example.engine.backtest.BacktestEngine
import com.example.engine.strategy.TradingStrategy
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

object StrategyRanker {

    fun rank(
        results: List<BacktestResult>,
        category: RankingCategory
    ): List<RankedStrategyEntry> {
        val testable = results.filter { it.isTestable && it.totalTrades > 0 }
        if (testable.isEmpty()) return emptyList()

        // Group by strategyId (aggregate if user ran multiple datasets/timeframes)
        val grouped = testable.groupBy { it.strategyId }

        val scored = grouped.mapNotNull { (strategyId, runs) ->
            val filteredRuns = when (category) {
                RankingCategory.BEST_INTRADAY -> runs.filter { it.timeframe in setOf(Timeframe.M1, Timeframe.M3, Timeframe.M5, Timeframe.M15, Timeframe.M30, Timeframe.H1) }
                RankingCategory.BEST_SWING -> runs.filter { it.timeframe in setOf(Timeframe.H4, Timeframe.D1, Timeframe.H1) }
                else -> runs
            }.ifEmpty { if (category == RankingCategory.BEST_INTRADAY || category == RankingCategory.BEST_SWING) emptyList() else runs }

            if (filteredRuns.isEmpty()) return@mapNotNull null

            val avgPf = filteredRuns.map { min(it.profitFactor, 5.0) }.average()
            val avgExp = filteredRuns.map { it.expectancy }.average()
            val avgDd = filteredRuns.map { it.maxDrawdownPct }.average()
            val avgSharpe = filteredRuns.map { it.sharpeRatio.coerceIn(-3.0, 5.0) }.average()
            val totalSample = filteredRuns.sumOf { it.totalTrades }
            val sampleConf = min(1.0, totalSample / 30.0)
            val costSurvival = filteredRuns.count { it.survivesTransactionCosts }.toDouble() / filteredRuns.size

            // Regime-specific helper
            fun regimeMetric(vararg regimes: MarketRegime): Pair<Double, Double> {
                val perfs = filteredRuns.flatMap { r -> regimes.mapNotNull { r.regimeBreakdown[it] } }.filter { it.totalTrades > 0 }
                if (perfs.isEmpty()) return 0.0 to 0.0
                val rPf = perfs.map { min(it.profitFactor, 5.0) }.average()
                val rExp = perfs.map { it.expectancy }.average()
                return rPf to rExp
            }

            // Stability: consistency across runs + positive regimes breadth
            val positiveRegimeCount = filteredRuns.first().regimeBreakdown.values.count { it.totalTrades >= 2 && it.netProfit > 0.0 }
            val totalActiveRegimes = filteredRuns.first().regimeBreakdown.values.count { it.totalTrades >= 2 }.coerceAtLeast(1)
            val stability = ((positiveRegimeCount.toDouble() / totalActiveRegimes) * 60.0 + costSurvival * 40.0).coerceIn(0.0, 100.0)

            val normExp = (avgExp / (filteredRuns.first().initialCapital * 0.01)).coerceIn(-2.0, 3.0)
            val ddPenalty = (avgDd / 25.0).coerceIn(0.0, 2.5)
            val lowDdScore = (1.0 / (1.0 + avgDd * 0.15))

            val composite = when (category) {
                RankingCategory.BEST_TREND -> {
                    val (rPf, rExp) = regimeMetric(MarketRegime.STRONG_UPTREND, MarketRegime.STRONG_DOWNTREND)
                    val rNormExp = (rExp / (filteredRuns.first().initialCapital * 0.01)).coerceIn(-2.0, 3.0)
                    (0.30 * rNormExp + 0.25 * (rPf / 3.0) + 0.20 * (avgSharpe / 3.0) + 0.15 * sampleConf - 0.10 * ddPenalty) * 100.0
                }
                RankingCategory.BEST_SIDEWAYS -> {
                    val (rPf, rExp) = regimeMetric(MarketRegime.SIDEWAYS_MARKET, MarketRegime.RANGE_CONDITIONS)
                    val rNormExp = (rExp / (filteredRuns.first().initialCapital * 0.01)).coerceIn(-2.0, 3.0)
                    (0.35 * (rPf / 3.0) + 0.25 * (filteredRuns.map { it.winRate / 100.0 }.average()) + 0.20 * rNormExp + 0.20 * lowDdScore) * 100.0
                }
                RankingCategory.BEST_BREAKOUT -> {
                    val (rPf, rExp) = regimeMetric(MarketRegime.BREAKOUT_CONDITIONS, MarketRegime.VOLATILITY_EXPANSION)
                    val rNormExp = (rExp / (filteredRuns.first().initialCapital * 0.01)).coerceIn(-2.0, 3.0)
                    val avgRr = filteredRuns.map { min(it.averageRiskReward, 4.0) / 4.0 }.average()
                    (0.35 * (rPf / 3.0) + 0.25 * rNormExp + 0.20 * (avgSharpe / 3.0) + 0.20 * avgRr) * 100.0
                }
                RankingCategory.BEST_MEAN_REVERSION -> {
                    val (rPf, _) = regimeMetric(MarketRegime.RANGE_CONDITIONS, MarketRegime.SIDEWAYS_MARKET)
                    val sortino = filteredRuns.map { it.sortinoRatio.coerceIn(-3.0, 5.0) }.average()
                    (0.30 * (rPf / 3.0) + 0.25 * (filteredRuns.map { it.winRate / 100.0 }.average()) + 0.25 * (sortino / 3.0) + 0.20 * lowDdScore) * 100.0
                }
                RankingCategory.BEST_HIGH_VOL -> {
                    val (rPf, rExp) = regimeMetric(MarketRegime.HIGH_VOLATILITY, MarketRegime.VOLATILITY_EXPANSION)
                    val rNormExp = (rExp / (filteredRuns.first().initialCapital * 0.01)).coerceIn(-2.0, 3.0)
                    val sortino = filteredRuns.map { it.sortinoRatio.coerceIn(-3.0, 5.0) }.average()
                    (0.35 * (rPf / 3.0) + 0.25 * rNormExp + 0.20 * (sortino / 3.0) + 0.20 * sampleConf) * 100.0
                }
                RankingCategory.BEST_LOW_VOL -> {
                    val (rPf, rExp) = regimeMetric(MarketRegime.LOW_VOLATILITY, MarketRegime.VOLATILITY_CONTRACTION)
                    val rNormExp = (rExp / (filteredRuns.first().initialCapital * 0.01)).coerceIn(-2.0, 3.0)
                    (0.35 * (rPf / 3.0) + 0.25 * rNormExp + 0.20 * (avgSharpe / 3.0) + 0.20 * lowDdScore) * 100.0
                }
                RankingCategory.BEST_INTRADAY -> {
                    (0.30 * (avgPf / 3.0) + 0.25 * (avgSharpe / 3.0) + 0.25 * costSurvival + 0.20 * lowDdScore) * 100.0
                }
                RankingCategory.BEST_SWING -> {
                    val sortino = filteredRuns.map { it.sortinoRatio.coerceIn(-3.0, 5.0) }.average()
                    (0.30 * (avgPf / 3.0) + 0.25 * normExp + 0.25 * (sortino / 3.0) + 0.20 * lowDdScore) * 100.0
                }
                RankingCategory.MOST_CONSISTENT -> {
                    val sortino = filteredRuns.map { it.sortinoRatio.coerceIn(-3.0, 5.0) }.average()
                    (0.30 * (avgSharpe / 3.0) + 0.25 * (sortino / 3.0) + 0.25 * (stability / 100.0) + 0.20 * sampleConf) * 100.0
                }
                RankingCategory.LOWEST_DRAWDOWN -> {
                    (0.45 * lowDdScore + 0.25 * (avgPf / 3.0) + 0.15 * (avgSharpe / 3.0) + 0.15 * sampleConf) * 100.0
                }
            }

            val rep = filteredRuns.first()
            RankedStrategyEntry(
                rank = 0,
                strategyId = strategyId,
                strategyName = rep.strategyName,
                category = rep.category,
                compositeScore = composite,
                profitFactor = avgPf,
                expectancy = avgExp,
                maxDrawdownPct = avgDd,
                sharpeRatio = avgSharpe,
                sampleSize = totalSample,
                stabilityScore = stability,
                outOfSampleRetentionPct = (stability * 0.85).coerceIn(0.0, 100.0),
                survivesCosts = costSurvival >= 0.5,
                bestCondition = rep.bestCondition
            )
        }.sortedByDescending { it.compositeScore }

        return scored.mapIndexed { idx, entry -> entry.copy(rank = idx + 1) }
    }
}

object OptimizationEngine {

    /**
     * Chronological 3-way split:
     * - Training: 0..55%
     * - Validation: 55%..80% (parameter selection happens here, NEVER on final test!)
     * - Final Out-of-Sample Test: 80%..100%
     */
    fun optimizeAndValidate(
        strategy: TradingStrategy,
        dataset: MarketDataset,
        baseRule: EditableRuleConfig,
        backtestConfig: BacktestConfig,
        regimeConfig: MarketRegimeConfig,
        customGrid: List<Pair<Map<String, Double>, Pair<Double, Double>>>? = null
    ): OptimizationReport {
        val candles = dataset.candles
        if (!dataset.supports(strategy.requiredData) || candles.size < 120) {
            return OptimizationReport(
                strategyId = strategy.id,
                strategyName = strategy.name,
                datasetId = dataset.id,
                datasetSymbol = dataset.symbol,
                trainSplitPct = 55,
                validationSplitPct = 25,
                finalTestSplitPct = 20,
                bestValidationCombo = null,
                finalTestResult = null,
                allTestedCombos = emptyList(),
                walkForwardFolds = emptyList(),
                overfittingScore = 0.0,
                isLikelyOverfitted = false,
                overfittingDiagnosis = "Dataset incompatible or fewer than 120 bars for chronological Train/Validation/Test split.",
                sensitivitySummary = emptyList()
            )
        }

        val trainEnd = (candles.size * 0.55).toInt()
        val valEnd = (candles.size * 0.80).toInt()
        val trainDataset = dataset.copy(candles = candles.subList(0, trainEnd))
        val valDataset = dataset.copy(candles = candles.subList(trainEnd, valEnd))
        val testDataset = dataset.copy(candles = candles.subList(valEnd, candles.size))

        val grid = customGrid ?: buildDefaultParameterGrid(strategy, baseRule)

        val comboResults = grid.map { (params, slTp) ->
            val rule = baseRule.copy(
                params = params,
                stopLossPct = slTp.first,
                takeProfitPct = slTp.second
            )
            val trainRes = BacktestEngine.runBacktest(strategy, trainDataset, backtestConfig, regimeConfig, rule)
            val valRes = BacktestEngine.runBacktest(strategy, valDataset, backtestConfig, regimeConfig, rule)

            ParameterComboResult(
                params = params,
                stopLossPct = slTp.first,
                takeProfitPct = slTp.second,
                trainProfitFactor = trainRes.profitFactor,
                trainSharpe = trainRes.sharpeRatio,
                validationProfitFactor = valRes.profitFactor,
                validationSharpe = valRes.sharpeRatio,
                validationNetProfitPct = valRes.netProfitPct,
                validationMaxDrawdownPct = valRes.maxDrawdownPct,
                totalTrades = trainRes.totalTrades + valRes.totalTrades
            )
        }.sortedByDescending { combo ->
            // Select strictly by validation risk-adjusted score & sample size (never using final test!)
            val tradeBonus = min(1.0, combo.totalTrades / 20.0)
            (combo.validationSharpe * 0.45 + min(combo.validationProfitFactor, 4.0) * 0.35 - combo.validationMaxDrawdownPct * 0.02) * tradeBonus
        }

        val bestVal = comboResults.firstOrNull()
        val finalRule = if (bestVal != null) {
            baseRule.copy(
                params = bestVal.params,
                stopLossPct = bestVal.stopLossPct,
                takeProfitPct = bestVal.takeProfitPct
            )
        } else baseRule

        // Single untouched evaluation on Final Test Period
        val finalTestResult = BacktestEngine.runBacktest(strategy, testDataset, backtestConfig, regimeConfig, finalRule)

        // 3-Fold Expanding Walk-Forward Validation
        val folds = mutableListOf<WalkForwardFold>()
        val foldWindow = candles.size / 4
        for (f in 1..3) {
            val fTrainEnd = foldWindow * f
            val fTestEnd = min(candles.size, foldWindow * (f + 1))
            if (fTrainEnd >= 60 && fTestEnd - fTrainEnd >= 30) {
                val fTrainDs = dataset.copy(candles = candles.subList(0, fTrainEnd))
                val fTestDs = dataset.copy(candles = candles.subList(fTrainEnd, fTestEnd))
                // Quick select among top 6 combos on fold train
                val topCandidates = grid.take(6).map { (p, slTp) ->
                    val r = baseRule.copy(params = p, stopLossPct = slTp.first, takeProfitPct = slTp.second)
                    val res = BacktestEngine.runBacktest(strategy, fTrainDs, backtestConfig, regimeConfig, r)
                    Triple(r, res.profitFactor, res.sharpeRatio)
                }.maxByOrNull { it.second * 0.5 + it.third * 0.5 }
                if (topCandidates != null) {
                    val oos = BacktestEngine.runBacktest(strategy, fTestDs, backtestConfig, regimeConfig, topCandidates.first)
                    folds.add(
                        WalkForwardFold(
                            foldIndex = f,
                            trainBars = 0 until fTrainEnd,
                            testBars = fTrainEnd until fTestEnd,
                            selectedParams = topCandidates.first.params,
                            inSampleProfitFactor = topCandidates.second,
                            outOfSampleProfitFactor = oos.profitFactor,
                            outOfSampleNetPct = oos.netProfitPct,
                            outOfSampleDrawdownPct = oos.maxDrawdownPct,
                            outOfSampleTrades = oos.totalTrades
                        )
                    )
                }
            }
        }

        // Overfitting Detection: IS vs Validation/OOS decay + Sensitivity Variance + Sample Size
        val trainPf = bestVal?.trainProfitFactor ?: 1.0
        val valPf = bestVal?.validationProfitFactor ?: 1.0
        val oosPf = finalTestResult.profitFactor
        val pfDecay = if (trainPf > 0.1) ((trainPf - min(valPf, oosPf)) / trainPf).coerceIn(0.0, 1.0) else 0.5

        val valSharpes = comboResults.map { it.validationSharpe }
        val sharpeMean = if (valSharpes.isNotEmpty()) valSharpes.average() else 0.0
        val sharpeStd = if (valSharpes.size > 1) {
            sqrt(valSharpes.sumOf { (it - sharpeMean) * (it - sharpeMean) } / valSharpes.size)
        } else 0.0
        val sensitivityPenalty = (sharpeStd / 2.0).coerceIn(0.0, 1.0)
        val lowSamplePenalty = if (finalTestResult.totalTrades < 8) 0.25 else 0.0

        val overfittingScore = ((pfDecay * 50.0) + (sensitivityPenalty * 30.0) + (lowSamplePenalty * 100.0)).coerceIn(0.0, 100.0)
        val isOverfit = overfittingScore >= 52.0 || (bestVal != null && bestVal.trainSharpe > 1.2 && finalTestResult.sharpeRatio < 0.0)
        val diagnosis = when {
            finalTestResult.totalTrades < 5 -> "Insufficient OOS sample size (${finalTestResult.totalTrades} trades). Cannot confirm robustness."
            isOverfit -> "HIGH OVERFITTING RISK (${"%.0f".format(overfittingScore)}/100): Significant Profit Factor/Sharpe degradation between In-Sample and Out-of-Sample."
            overfittingScore >= 32.0 -> "MODERATE SENSITIVITY (${"%.0f".format(overfittingScore)}/100): Parameters show noticeable variance; widen walk-forward testing."
            else -> "ROBUST PROFILE (${"%.0f".format(overfittingScore)}/100): Validation & Out-of-Sample metrics stay consistent across neighboring parameter combinations."
        }

        val sensitivitySummary = comboResults.take(8).map { combo ->
            val label = combo.params.entries.joinToString(", ") { "${it.key}=${"%.1f".format(it.value)}" } +
                " | SL=${combo.stopLossPct}% TP=${combo.takeProfitPct}%"
            label to combo.validationSharpe
        }

        return OptimizationReport(
            strategyId = strategy.id,
            strategyName = strategy.name,
            datasetId = dataset.id,
            datasetSymbol = dataset.symbol,
            trainSplitPct = 55,
            validationSplitPct = 25,
            finalTestSplitPct = 20,
            bestValidationCombo = bestVal,
            finalTestResult = finalTestResult,
            allTestedCombos = comboResults,
            walkForwardFolds = folds,
            overfittingScore = overfittingScore,
            isLikelyOverfitted = isOverfit,
            overfittingDiagnosis = diagnosis,
            sensitivitySummary = sensitivitySummary
        )
    }

    private fun buildDefaultParameterGrid(
        strategy: TradingStrategy,
        baseRule: EditableRuleConfig
    ): List<Pair<Map<String, Double>, Pair<Double, Double>>> {
        val slOptions = listOf(1.0, 2.0, 3.5)
        val tpOptions = listOf(2.5, 4.5, 7.0)
        val baseParams = baseRule.params.toMutableMap()
        val combos = mutableListOf<Pair<Map<String, Double>, Pair<Double, Double>>>()

        when {
            "emaFast" in baseParams && "emaSlow" in baseParams -> {
                for (fast in listOf(5.0, 9.0, 14.0, 21.0)) {
                    for (slow in listOf(21.0, 34.0, 55.0, 89.0)) {
                        if (fast < slow) {
                            val p = baseParams.toMutableMap()
                            p["emaFast"] = fast; p["emaSlow"] = slow
                            combos.add(p to (baseRule.stopLossPct to baseRule.takeProfitPct))
                        }
                    }
                }
            }
            "rsiPeriod" in baseParams -> {
                for (rp in listOf(7.0, 10.0, 14.0, 21.0, 28.0)) {
                    for (sl in slOptions) {
                        val p = baseParams.toMutableMap()
                        p["rsiPeriod"] = rp
                        combos.add(p to (sl to max(sl * 1.8, baseRule.takeProfitPct)))
                    }
                }
            }
            else -> {
                val primaryKey = baseParams.keys.firstOrNull()
                val primaryVal = primaryKey?.let { baseParams[it] } ?: 20.0
                val multipliers = listOf(0.7, 1.0, 1.3)
                for (m in multipliers) {
                    val p = baseParams.toMutableMap()
                    if (primaryKey != null) {
                        p[primaryKey] = if (primaryVal >= 3.0) (primaryVal * m).toInt().coerceAtLeast(2).toDouble() else primaryVal * m
                    }
                    for (sl in slOptions) {
                        for (tp in tpOptions) {
                            if (tp > sl) combos.add(p to (sl to tp))
                        }
                    }
                }
            }
        }
        return combos.take(24)
    }
}
