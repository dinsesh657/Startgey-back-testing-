package com.example.engine.backtest

import com.example.domain.model.BacktestConfig
import com.example.domain.model.BacktestResult
import com.example.domain.model.Candle
import com.example.domain.model.EditableRuleConfig
import com.example.domain.model.EquityPoint
import com.example.domain.model.ExitReason
import com.example.domain.model.MarketDataset
import com.example.domain.model.MarketRegime
import com.example.domain.model.MarketRegimeConfig
import com.example.domain.model.RegimePerformance
import com.example.domain.model.SessionPerformance
import com.example.domain.model.SignalType
import com.example.domain.model.StrategySignal
import com.example.domain.model.TradeDirection
import com.example.domain.model.TradeRecord
import com.example.domain.model.TradingSession
import com.example.engine.indicators.Indicators
import com.example.engine.regime.MarketConditionClassifier
import com.example.engine.regime.SessionClassifier
import com.example.engine.strategy.TradingStrategy
import java.util.UUID
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

object BacktestEngine {

    /**
     * Runs a zero-lookahead, bar-by-bar simulation:
     * - Signals generated at bar [i] close ONLY inspect candles[0..i].
     * - Entries and rule exits execute at bar [i + 1] open with slippage & half-spread.
     * - Stop loss / take profit are checked conservatively against bar [i + 1] OHLC.
     */
    fun runBacktest(
        strategy: TradingStrategy,
        dataset: MarketDataset,
        backtestConfig: BacktestConfig = BacktestConfig(),
        regimeConfig: MarketRegimeConfig = MarketRegimeConfig(),
        ruleOverride: EditableRuleConfig? = null,
        runId: String = UUID.randomUUID().toString()
    ): BacktestResult {
        val candles = dataset.candles
        val activeRule = ruleOverride ?: strategy.toDefaultEditableRule()
        val strategyDisplayName = activeRule.customName.ifBlank { strategy.name }

        val missingReason = dataset.missingReason(strategy.requiredData)
        if (missingReason != null || candles.size < 30) {
            val reason = missingReason ?: "Dataset has fewer than 30 candles (${candles.size})."
            return BacktestResult(
                runId = runId,
                strategyId = strategy.id,
                strategyName = strategyDisplayName,
                category = strategy.category,
                datasetId = dataset.id,
                datasetSymbol = dataset.symbol,
                assetClass = dataset.assetClass,
                timeframe = dataset.timeframe,
                timestampMs = System.currentTimeMillis(),
                isTestable = false,
                notTestableReason = "NOT TESTABLE: $reason",
                initialCapital = backtestConfig.initialCapital,
                finalEquity = backtestConfig.initialCapital,
                totalTrades = 0,
                winningTrades = 0,
                losingTrades = 0,
                winRate = 0.0,
                netProfit = 0.0,
                netProfitPct = 0.0,
                grossProfit = 0.0,
                grossLoss = 0.0,
                profitFactor = 0.0,
                maxDrawdown = 0.0,
                maxDrawdownPct = 0.0,
                averageWin = 0.0,
                averageLoss = 0.0,
                averageRiskReward = 0.0,
                expectancy = 0.0,
                sharpeRatio = 0.0,
                sortinoRatio = 0.0,
                consecutiveWins = 0,
                consecutiveLosses = 0,
                averageHoldingBars = 0.0,
                averageHoldingHours = 0.0,
                totalCosts = 0.0,
                grossPnlBeforeCosts = 0.0,
                survivesTransactionCosts = false,
                paramsSnapshot = activeRule.params
            )
        }

        val signals = strategy.generateSignals(candles, activeRule)
        val barRegimes = MarketConditionClassifier.classifySeries(candles, regimeConfig)
        val atrArr = Indicators.atr(candles, 14)

        var cashEquity = backtestConfig.initialCapital
        var peakEquity = cashEquity
        var maxDrawdown = 0.0
        var maxDrawdownPct = 0.0

        val trades = mutableListOf<TradeRecord>()
        val equityCurve = ArrayList<EquityPoint>(candles.size)
        val barReturns = ArrayList<Double>(candles.size)

        var openDirection: TradeDirection? = null
        var entryBar = -1
        var entryTimeMs = 0L
        var entryPrice = 0.0
        var entryCommission = 0.0
        var entrySlipSpread = 0.0
        var quantity = 0.0
        var stopPrice = Double.NaN
        var targetPrice = Double.NaN
        var riskPerUnit = 0.0
        var entryRegimes = emptySet<MarketRegime>()
        var entrySession = TradingSession.OFF_HOURS
        var prevEquity = cashEquity

        val slippageRate = backtestConfig.slippageBps / 10_000.0
        val halfSpreadRate = (backtestConfig.spreadBps * 0.5) / 10_000.0
        val execImpactRate = slippageRate + halfSpreadRate
        val commRate = backtestConfig.commissionBps / 10_000.0

        var tradeCounter = 0

        for (i in candles.indices) {
            val bar = candles[i]

            // 1) Process intra-bar SL / TP / Trailing stop on an already-open position
            if (openDirection != null && i > entryBar) {
                val dir = openDirection!!
                // Update ATR trailing stop if enabled
                if (activeRule.trailingAtrMult > 0.0 && !atrArr[i - 1].isNaN()) {
                    val trailDist = atrArr[i - 1] * activeRule.trailingAtrMult
                    if (dir == TradeDirection.LONG) {
                        val candidate = candles[i - 1].close - trailDist
                        if (stopPrice.isNaN() || candidate > stopPrice) stopPrice = candidate
                    } else {
                        val candidate = candles[i - 1].close + trailDist
                        if (stopPrice.isNaN() || candidate < stopPrice) stopPrice = candidate
                    }
                }

                var triggeredExitPrice: Double? = null
                var exitReason: ExitReason? = null

                if (backtestConfig.useStopLossTakeProfit) {
                    if (dir == TradeDirection.LONG) {
                        val slHit = !stopPrice.isNaN() && bar.low <= stopPrice
                        val tpHit = !targetPrice.isNaN() && bar.high >= targetPrice
                        if (slHit) {
                            // Conservative: assume SL fills before TP if both inside same candle
                            val rawExit = min(bar.open, stopPrice)
                            triggeredExitPrice = rawExit * (1.0 - execImpactRate)
                            exitReason = ExitReason.STOP_LOSS
                        } else if (tpHit) {
                            val rawExit = max(bar.open, targetPrice)
                            triggeredExitPrice = rawExit * (1.0 - execImpactRate)
                            exitReason = ExitReason.TAKE_PROFIT
                        }
                    } else {
                        val slHit = !stopPrice.isNaN() && bar.high >= stopPrice
                        val tpHit = !targetPrice.isNaN() && bar.low <= targetPrice
                        if (slHit) {
                            val rawExit = max(bar.open, stopPrice)
                            triggeredExitPrice = rawExit * (1.0 + execImpactRate)
                            exitReason = ExitReason.STOP_LOSS
                        } else if (tpHit) {
                            val rawExit = min(bar.open, targetPrice)
                            triggeredExitPrice = rawExit * (1.0 + execImpactRate)
                            exitReason = ExitReason.TAKE_PROFIT
                        }
                    }
                }

                if (triggeredExitPrice != null && exitReason != null) {
                    val record = closePosition(
                        id = ++tradeCounter,
                        direction = dir,
                        entryBar = entryBar,
                        exitBar = i,
                        entryTimeMs = entryTimeMs,
                        exitTimeMs = bar.timestampMs,
                        entryPrice = entryPrice,
                        exitPrice = triggeredExitPrice,
                        quantity = quantity,
                        entryCommission = entryCommission,
                        entrySlipSpread = entrySlipSpread,
                        commRate = commRate,
                        execImpactRate = execImpactRate,
                        fundingBpsPerDay = backtestConfig.fundingBpsPerDay,
                        riskPerUnit = riskPerUnit,
                        exitReason = exitReason,
                        entryRegimes = entryRegimes,
                        entrySession = entrySession
                    )
                    trades.add(record)
                    cashEquity += record.netPnl
                    openDirection = null
                }
            }

            // 2) Execute signal generated on bar (i - 1) at bar[i].open (strictly zero look-ahead)
            if (i > 0) {
                val prevSignal = signals.getOrElse(i - 1) { StrategySignal() }
                val marketOpen = SessionClassifier.isMarketOpen(bar.timestampMs, dataset.assetClass)

                if (marketOpen) {
                    val shouldCloseLong = openDirection == TradeDirection.LONG &&
                        (prevSignal.type == SignalType.EXIT_LONG ||
                            prevSignal.type == SignalType.EXIT_ALL ||
                            prevSignal.type == SignalType.ENTER_SHORT)
                    val shouldCloseShort = openDirection == TradeDirection.SHORT &&
                        (prevSignal.type == SignalType.EXIT_SHORT ||
                            prevSignal.type == SignalType.EXIT_ALL ||
                            prevSignal.type == SignalType.ENTER_LONG)

                    if (shouldCloseLong || shouldCloseShort) {
                        val dir = openDirection!!
                        val rawExit = bar.open
                        val fillExit = if (dir == TradeDirection.LONG) {
                            rawExit * (1.0 - execImpactRate)
                        } else {
                            rawExit * (1.0 + execImpactRate)
                        }
                        val reason = if (prevSignal.type == SignalType.ENTER_LONG || prevSignal.type == SignalType.ENTER_SHORT) {
                            ExitReason.SIGNAL_REVERSE
                        } else {
                            ExitReason.SIGNAL_EXIT
                        }
                        val record = closePosition(
                            id = ++tradeCounter,
                            direction = dir,
                            entryBar = entryBar,
                            exitBar = i,
                            entryTimeMs = entryTimeMs,
                            exitTimeMs = bar.timestampMs,
                            entryPrice = entryPrice,
                            exitPrice = fillExit,
                            quantity = quantity,
                            entryCommission = entryCommission,
                            entrySlipSpread = entrySlipSpread,
                            commRate = commRate,
                            execImpactRate = execImpactRate,
                            fundingBpsPerDay = backtestConfig.fundingBpsPerDay,
                            riskPerUnit = riskPerUnit,
                            exitReason = reason,
                            entryRegimes = entryRegimes,
                            entrySession = entrySession
                        )
                        trades.add(record)
                        cashEquity += record.netPnl
                        openDirection = null
                    }

                    val canOpenLong = openDirection == null &&
                        prevSignal.type == SignalType.ENTER_LONG &&
                        activeRule.allowLong &&
                        cashEquity > 0.0
                    val canOpenShort = openDirection == null &&
                        prevSignal.type == SignalType.ENTER_SHORT &&
                        activeRule.allowShort &&
                        backtestConfig.allowShorting &&
                        cashEquity > 0.0

                    if (canOpenLong || canOpenShort) {
                        val dir = if (canOpenLong) TradeDirection.LONG else TradeDirection.SHORT
                        val fillPrice = if (dir == TradeDirection.LONG) {
                            bar.open * (1.0 + execImpactRate)
                        } else {
                            bar.open * (1.0 - execImpactRate)
                        }
                        val notional = cashEquity * (backtestConfig.positionSizePct / 100.0)
                        if (fillPrice > 0.0 && notional > 0.0) {
                            quantity = notional / fillPrice
                            entryCommission = notional * commRate
                            entrySlipSpread = notional * execImpactRate
                            entryBar = i
                            entryTimeMs = bar.timestampMs
                            entryPrice = fillPrice
                            openDirection = dir
                            entryRegimes = barRegimes[i - 1].tags
                            entrySession = SessionClassifier.classifySession(bar.timestampMs, dataset.assetClass)

                            val slPct = activeRule.stopLossPct / 100.0
                            val tpPct = activeRule.takeProfitPct / 100.0
                            stopPrice = prevSignal.customStopLoss ?: if (slPct > 0.0) {
                                if (dir == TradeDirection.LONG) fillPrice * (1.0 - slPct) else fillPrice * (1.0 + slPct)
                            } else Double.NaN
                            targetPrice = prevSignal.customTakeProfit ?: if (tpPct > 0.0) {
                                if (dir == TradeDirection.LONG) fillPrice * (1.0 + tpPct) else fillPrice * (1.0 - tpPct)
                            } else Double.NaN
                            riskPerUnit = if (!stopPrice.isNaN()) abs(fillPrice - stopPrice).coerceAtLeast(fillPrice * 0.002) else fillPrice * 0.01
                        }
                    }
                }
            }

            // 3) Close remaining position on the final bar
            if (i == candles.lastIndex && openDirection != null) {
                val dir = openDirection!!
                val fillExit = if (dir == TradeDirection.LONG) {
                    bar.close * (1.0 - execImpactRate)
                } else {
                    bar.close * (1.0 + execImpactRate)
                }
                val record = closePosition(
                    id = ++tradeCounter,
                    direction = dir,
                    entryBar = entryBar,
                    exitBar = i,
                    entryTimeMs = entryTimeMs,
                    exitTimeMs = bar.timestampMs,
                    entryPrice = entryPrice,
                    exitPrice = fillExit,
                    quantity = quantity,
                    entryCommission = entryCommission,
                    entrySlipSpread = entrySlipSpread,
                    commRate = commRate,
                    execImpactRate = execImpactRate,
                    fundingBpsPerDay = backtestConfig.fundingBpsPerDay,
                    riskPerUnit = riskPerUnit,
                    exitReason = ExitReason.END_OF_DATA,
                    entryRegimes = entryRegimes,
                    entrySession = entrySession
                )
                trades.add(record)
                cashEquity += record.netPnl
                openDirection = null
            }

            // 4) Mark-to-market equity curve & drawdown
            val unrealized = if (openDirection == TradeDirection.LONG) {
                (bar.close - entryPrice) * quantity - entryCommission
            } else if (openDirection == TradeDirection.SHORT) {
                (entryPrice - bar.close) * quantity - entryCommission
            } else 0.0
            val mtmEquity = (cashEquity + unrealized).coerceAtLeast(0.0)

            if (mtmEquity > peakEquity) peakEquity = mtmEquity
            val dd = peakEquity - mtmEquity
            val ddPct = if (peakEquity > 0.0) (dd / peakEquity) * 100.0 else 0.0
            if (dd > maxDrawdown) maxDrawdown = dd
            if (ddPct > maxDrawdownPct) maxDrawdownPct = ddPct

            val barRet = if (prevEquity > 0.0) (mtmEquity - prevEquity) / prevEquity else 0.0
            barReturns.add(barRet)
            prevEquity = mtmEquity

            equityCurve.add(
                EquityPoint(
                    barIndex = i,
                    timestampMs = bar.timestampMs,
                    equity = mtmEquity,
                    drawdownPct = ddPct,
                    primaryRegime = barRegimes[i].primaryTrendRegime
                )
            )
        }

        return aggregateMetrics(
            runId = runId,
            strategy = strategy,
            strategyDisplayName = strategyDisplayName,
            dataset = dataset,
            initialCapital = backtestConfig.initialCapital,
            finalEquity = cashEquity,
            maxDrawdown = maxDrawdown,
            maxDrawdownPct = maxDrawdownPct,
            trades = trades,
            equityCurve = equityCurve,
            barReturns = barReturns,
            paramsSnapshot = activeRule.params
        )
    }

    private fun closePosition(
        id: Int,
        direction: TradeDirection,
        entryBar: Int,
        exitBar: Int,
        entryTimeMs: Long,
        exitTimeMs: Long,
        entryPrice: Double,
        exitPrice: Double,
        quantity: Double,
        entryCommission: Double,
        entrySlipSpread: Double,
        commRate: Double,
        execImpactRate: Double,
        fundingBpsPerDay: Double,
        riskPerUnit: Double,
        exitReason: ExitReason,
        entryRegimes: Set<MarketRegime>,
        entrySession: TradingSession
    ): TradeRecord {
        val rawGrossPnl = if (direction == TradeDirection.LONG) {
            (exitPrice - entryPrice) * quantity
        } else {
            (entryPrice - exitPrice) * quantity
        }
        val exitNotional = exitPrice * quantity
        val exitCommission = exitNotional * commRate
        val exitSlipSpread = exitNotional * execImpactRate
        val totalComm = entryCommission + exitCommission
        val totalSlipSpread = entrySlipSpread + exitSlipSpread

        val holdingHours = ((exitTimeMs - entryTimeMs).coerceAtLeast(0L)) / 3_600_000.0
        val avgNotional = ((entryPrice + exitPrice) * 0.5) * quantity
        val fundingCost = avgNotional * (fundingBpsPerDay / 10_000.0) * (holdingHours / 24.0)

        // Add back slippage/spread inside grossPnlBeforeCosts so cost impact is transparent
        val grossBeforeCosts = rawGrossPnl + totalSlipSpread
        val netPnl = rawGrossPnl - totalComm - fundingCost
        val entryNotional = entryPrice * quantity
        val retPct = if (entryNotional > 0.0) (netPnl / entryNotional) * 100.0 else 0.0
        val riskCapital = (riskPerUnit * quantity).coerceAtLeast(1.0)
        val rMult = netPnl / riskCapital

        return TradeRecord(
            id = id,
            direction = direction,
            entryBarIndex = entryBar,
            exitBarIndex = exitBar,
            entryTimeMs = entryTimeMs,
            exitTimeMs = exitTimeMs,
            entryPrice = entryPrice,
            exitPrice = exitPrice,
            quantity = quantity,
            grossPnl = grossBeforeCosts,
            commissionCost = totalComm,
            slippageSpreadCost = totalSlipSpread,
            fundingCost = fundingCost,
            netPnl = netPnl,
            returnPct = retPct,
            rMultiple = rMult,
            holdingBars = (exitBar - entryBar).coerceAtLeast(1),
            holdingHours = holdingHours,
            exitReason = exitReason,
            entryRegimes = entryRegimes,
            entrySession = entrySession
        )
    }

    private fun aggregateMetrics(
        runId: String,
        strategy: TradingStrategy,
        strategyDisplayName: String,
        dataset: MarketDataset,
        initialCapital: Double,
        finalEquity: Double,
        maxDrawdown: Double,
        maxDrawdownPct: Double,
        trades: List<TradeRecord>,
        equityCurve: List<EquityPoint>,
        barReturns: List<Double>,
        paramsSnapshot: Map<String, Double>
    ): BacktestResult {
        val totalTrades = trades.size
        val wins = trades.filter { it.netPnl > 0.0 }
        val losses = trades.filter { it.netPnl <= 0.0 }
        val winCount = wins.size
        val lossCount = losses.size
        val winRate = if (totalTrades > 0) (winCount.toDouble() / totalTrades) * 100.0 else 0.0

        val grossProfit = wins.sumOf { it.netPnl }
        val grossLoss = abs(losses.sumOf { it.netPnl })
        val netProfit = finalEquity - initialCapital
        val netProfitPct = if (initialCapital > 0.0) (netProfit / initialCapital) * 100.0 else 0.0
        val profitFactor = when {
            grossLoss > 0.0 -> grossProfit / grossLoss
            grossProfit > 0.0 -> 99.0
            else -> 0.0
        }

        val avgWin = if (winCount > 0) grossProfit / winCount else 0.0
        val avgLoss = if (lossCount > 0) grossLoss / lossCount else 0.0
        val avgRR = if (avgLoss > 0.0) avgWin / avgLoss else if (avgWin > 0.0) 9.9 else 0.0
        val expectancy = if (totalTrades > 0) trades.sumOf { it.netPnl } / totalTrades else 0.0

        var maxConsecWins = 0
        var maxConsecLosses = 0
        var curW = 0
        var curL = 0
        for (t in trades) {
            if (t.netPnl > 0.0) {
                curW++; curL = 0
                if (curW > maxConsecWins) maxConsecWins = curW
            } else {
                curL++; curW = 0
                if (curL > maxConsecLosses) maxConsecLosses = curL
            }
        }

        val avgHoldingBars = if (totalTrades > 0) trades.map { it.holdingBars }.average() else 0.0
        val avgHoldingHours = if (totalTrades > 0) trades.map { it.holdingHours }.average() else 0.0

        val totalCosts = trades.sumOf { it.commissionCost + it.slippageSpreadCost + it.fundingCost }
        val grossBeforeCosts = trades.sumOf { it.grossPnl }
        val survivesCosts = totalTrades > 0 && netProfit > 0.0

        // Annualized Sharpe & Sortino from bar-by-bar mark-to-market returns
        val meanRet = if (barReturns.isNotEmpty()) barReturns.average() else 0.0
        val annFactor = sqrt(dataset.timeframe.barsPerYear)
        val stdRet = if (barReturns.size > 1) {
            val v = barReturns.sumOf { (it - meanRet) * (it - meanRet) } / (barReturns.size - 1)
            sqrt(v)
        } else 0.0
        val downsideSq = if (barReturns.size > 1) {
            barReturns.sumOf { r -> if (r < 0.0) r * r else 0.0 } / (barReturns.size - 1)
        } else 0.0
        val downsideDev = sqrt(downsideSq)

        val sharpe = if (stdRet > 1e-10) (meanRet / stdRet) * annFactor else 0.0
        val sortino = if (downsideDev > 1e-10) (meanRet / downsideDev) * annFactor else 0.0

        // Market Condition Breakdown (Strictly evidence-based from executed trades!)
        val regimeBreakdown = MarketRegime.entries.associateWith { regime ->
            val rTrades = trades.filter { regime in it.entryRegimes }
            val rWins = rTrades.filter { it.netPnl > 0.0 }
            val rLosses = rTrades.filter { it.netPnl <= 0.0 }
            val gp = rWins.sumOf { it.netPnl }
            val gl = abs(rLosses.sumOf { it.netPnl })
            val np = rTrades.sumOf { it.netPnl }
            val pf = if (gl > 0.0) gp / gl else if (gp > 0.0) 9.9 else 0.0
            val exp = if (rTrades.isNotEmpty()) np / rTrades.size else 0.0
            val wr = if (rTrades.isNotEmpty()) (rWins.size.toDouble() / rTrades.size) * 100.0 else 0.0

            // Local DD over trades in that regime
            var eq = initialCapital
            var pk = eq
            var rMaxDd = 0.0
            for (rt in rTrades) {
                eq += rt.netPnl
                if (eq > pk) pk = eq
                val dPct = if (pk > 0.0) ((pk - eq) / pk) * 100.0 else 0.0
                if (dPct > rMaxDd) rMaxDd = dPct
            }

            RegimePerformance(
                regime = regime,
                totalTrades = rTrades.size,
                winningTrades = rWins.size,
                winRate = wr,
                netProfit = np,
                grossProfit = gp,
                grossLoss = gl,
                profitFactor = pf,
                expectancy = exp,
                maxDrawdownPct = rMaxDd
            )
        }

        val populatedRegimes = regimeBreakdown.values.filter { it.totalTrades >= 2 }
        val bestCondition = populatedRegimes.maxByOrNull { it.expectancy * (1.0 + min(it.profitFactor, 5.0) * 0.1) }?.regime
        val worstCondition = populatedRegimes.minByOrNull { it.expectancy }?.regime

        // Session Breakdown
        val sessionBreakdown = TradingSession.entries.associateWith { session ->
            val sTrades = trades.filter { it.entrySession == session }
            val sWins = sTrades.filter { it.netPnl > 0.0 }
            val gp = sWins.sumOf { it.netPnl }
            val gl = abs(sTrades.filter { it.netPnl <= 0.0 }.sumOf { it.netPnl })
            val np = sTrades.sumOf { it.netPnl }
            SessionPerformance(
                session = session,
                totalTrades = sTrades.size,
                winningTrades = sWins.size,
                winRate = if (sTrades.isNotEmpty()) (sWins.size.toDouble() / sTrades.size) * 100.0 else 0.0,
                netProfit = np,
                profitFactor = if (gl > 0.0) gp / gl else if (gp > 0.0) 9.9 else 0.0,
                expectancy = if (sTrades.isNotEmpty()) np / sTrades.size else 0.0
            )
        }
        val bestSession = sessionBreakdown.values
            .filter { it.totalTrades >= 2 }
            .maxByOrNull { it.expectancy }
            ?.session

        return BacktestResult(
            runId = runId,
            strategyId = strategy.id,
            strategyName = strategyDisplayName,
            category = strategy.category,
            datasetId = dataset.id,
            datasetSymbol = dataset.symbol,
            assetClass = dataset.assetClass,
            timeframe = dataset.timeframe,
            timestampMs = System.currentTimeMillis(),
            isTestable = true,
            initialCapital = initialCapital,
            finalEquity = finalEquity,
            totalTrades = totalTrades,
            winningTrades = winCount,
            losingTrades = lossCount,
            winRate = winRate,
            netProfit = netProfit,
            netProfitPct = netProfitPct,
            grossProfit = grossProfit,
            grossLoss = grossLoss,
            profitFactor = profitFactor,
            maxDrawdown = maxDrawdown,
            maxDrawdownPct = maxDrawdownPct,
            averageWin = avgWin,
            averageLoss = avgLoss,
            averageRiskReward = avgRR,
            expectancy = expectancy,
            sharpeRatio = sharpe,
            sortinoRatio = sortino,
            consecutiveWins = maxConsecWins,
            consecutiveLosses = maxConsecLosses,
            averageHoldingBars = avgHoldingBars,
            averageHoldingHours = avgHoldingHours,
            totalCosts = totalCosts,
            grossPnlBeforeCosts = grossBeforeCosts,
            survivesTransactionCosts = survivesCosts,
            bestCondition = bestCondition,
            worstCondition = worstCondition,
            bestSession = bestSession,
            trades = trades,
            equityCurve = equityCurve,
            regimeBreakdown = regimeBreakdown,
            sessionBreakdown = sessionBreakdown,
            paramsSnapshot = paramsSnapshot
        )
    }
}
