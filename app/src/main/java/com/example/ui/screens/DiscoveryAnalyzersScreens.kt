package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.AppSettings
import com.example.domain.model.AssetClass
import com.example.domain.model.BacktestResult
import com.example.domain.model.MarketRegime
import com.example.domain.model.Timeframe
import com.example.domain.model.TradingSession
import com.example.engine.strategy.TradingStrategy
import com.example.ui.components.QuantSectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.QuantAmber
import com.example.ui.theme.QuantCrimson
import com.example.ui.theme.QuantCyan
import com.example.ui.theme.QuantEmerald
import com.example.ui.theme.QuantMonoTextStyle
import com.example.ui.theme.QuantViolet
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

// Screen 7: Market Condition Analyzer (Module 4 — Strategy vs Market Condition Matrix)
@Composable
fun MarketConditionAnalyzerScreen(
    runs: List<BacktestResult>,
    settings: AppSettings,
    onRunBatchOnCurrent: () -> Unit
) {
    val testable = remember(runs) {
        runs.filter { it.isTestable && it.totalTrades > 0 }.distinctBy { it.strategyId }
    }
    var selectedRegimeFilter by remember { mutableStateOf<MarketRegime?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("market_conditions_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            QuantSectionHeader(
                title = "Market Condition Discovery",
                subtitle = "12-regime empirical matrix populated strictly from executed backtest trades"
            )
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
                border = BorderStroke(1.dp, OutlineSubtle),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "Classifier Rules: Strong ADX >= ${settings.regimeConfig.adxStrongThreshold}, Weak ADX >= ${settings.regimeConfig.adxWeakThreshold}, HighVol >= ${(settings.regimeConfig.highVolPercentile * 100).toInt()}th pct, LowVol <= ${(settings.regimeConfig.lowVolPercentile * 100).toInt()}th pct, Breakout=${settings.regimeConfig.breakoutLookback} bars.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        }
        item {
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(
                    selected = selectedRegimeFilter == null,
                    onClick = { selectedRegimeFilter = null },
                    label = { Text("All 12 Regimes Matrix") }
                )
                MarketRegime.entries.forEach { reg ->
                    FilterChip(
                        selected = selectedRegimeFilter == reg,
                        onClick = { selectedRegimeFilter = if (selectedRegimeFilter == reg) null else reg },
                        label = { Text(reg.shortLabel) }
                    )
                }
            }
        }
        if (testable.isEmpty()) {
            item {
                Button(onClick = onRunBatchOnCurrent, modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize()) {
                    Text("Run Backtests to Populate Matrix")
                }
            }
        } else if (selectedRegimeFilter == null) {
            // Core Matrix table layout
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                    border = BorderStroke(1.dp, OutlineSubtle),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .horizontalScroll(rememberScrollState())
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Strategy", style = MaterialTheme.typography.labelMedium, color = QuantCyan, modifier = Modifier.width(150.dp))
                            Text("Strong Up", style = MaterialTheme.typography.labelMedium, color = TextSecondary, modifier = Modifier.width(85.dp))
                            Text("Strong Dn", style = MaterialTheme.typography.labelMedium, color = TextSecondary, modifier = Modifier.width(85.dp))
                            Text("Sideways", style = MaterialTheme.typography.labelMedium, color = TextSecondary, modifier = Modifier.width(85.dp))
                            Text("High Vol", style = MaterialTheme.typography.labelMedium, color = TextSecondary, modifier = Modifier.width(85.dp))
                            Text("Low Vol", style = MaterialTheme.typography.labelMedium, color = TextSecondary, modifier = Modifier.width(85.dp))
                            Text("Breakout", style = MaterialTheme.typography.labelMedium, color = TextSecondary, modifier = Modifier.width(85.dp))
                            Text("Reversal", style = MaterialTheme.typography.labelMedium, color = TextSecondary, modifier = Modifier.width(85.dp))
                            Text("Best Condition", style = MaterialTheme.typography.labelMedium, color = QuantEmerald, modifier = Modifier.width(120.dp))
                        }
                        testable.forEach { r ->
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(r.strategyName, style = MaterialTheme.typography.bodySmall, color = TextPrimary, modifier = Modifier.width(150.dp), maxLines = 1)
                                listOf(
                                    MarketRegime.STRONG_UPTREND,
                                    MarketRegime.STRONG_DOWNTREND,
                                    MarketRegime.SIDEWAYS_MARKET,
                                    MarketRegime.HIGH_VOLATILITY,
                                    MarketRegime.LOW_VOLATILITY,
                                    MarketRegime.BREAKOUT_CONDITIONS,
                                    MarketRegime.TREND_REVERSAL_CONDITIONS
                                ).forEach { reg ->
                                    val perf = r.regimeBreakdown[reg]
                                    val label = if (perf != null && perf.totalTrades > 0) {
                                        "PF ${"%.1f".format(perf.profitFactor)} (${perf.totalTrades})"
                                    } else "--"
                                    val col = when {
                                        perf == null || perf.totalTrades == 0 -> TextMuted
                                        perf.netProfit > 0 -> QuantEmerald
                                        else -> QuantCrimson
                                    }
                                    Text(label, style = QuantMonoTextStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize), color = col, modifier = Modifier.width(85.dp))
                                }
                                StatusPill(
                                    text = r.bestCondition?.shortLabel ?: "N/A",
                                    color = QuantCyan,
                                    modifier = Modifier.width(120.dp)
                                )
                            }
                        }
                    }
                }
            }
            items(testable, key = { it.runId }) { run ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                    border = BorderStroke(1.dp, OutlineSubtle),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(run.strategyName, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                            Text("Best: ${run.bestCondition?.displayName ?: "N/A"}", style = MaterialTheme.typography.labelSmall, color = QuantEmerald)
                        }
                        Text("Worst: ${run.worstCondition?.displayName ?: "N/A"}", style = MaterialTheme.typography.labelSmall, color = QuantCrimson)
                        run.regimeBreakdown.values.filter { it.totalTrades > 0 }.forEach { rp ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${rp.regime.displayName} (${rp.totalTrades}t)", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                Text(
                                    "WR ${"%.0f".format(rp.winRate)}% | PF ${"%.2f".format(rp.profitFactor)} | Exp $${"%.0f".format(rp.expectancy)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (rp.netProfit >= 0) QuantEmerald else QuantCrimson
                                )
                            }
                        }
                    }
                }
            }
        } else {
            val targetReg = selectedRegimeFilter!!
            val sortedForRegime = testable
                .mapNotNull { run -> run.regimeBreakdown[targetReg]?.takeIf { it.totalTrades > 0 }?.let { run to it } }
                .sortedByDescending { it.second.expectancy }
            items(sortedForRegime, key = { it.first.runId }) { (run, perf) ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                    border = BorderStroke(1.dp, OutlineSubtle),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(run.strategyName, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                            Text("${perf.totalTrades} trades • WR ${"%.1f".format(perf.winRate)}% • DD ${"%.1f".format(perf.maxDrawdownPct)}%", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("PF ${"%.2f".format(perf.profitFactor)}", style = QuantMonoTextStyle, color = if (perf.netProfit >= 0) QuantEmerald else QuantCrimson)
                            Text("Exp $${"%.1f".format(perf.expectancy)}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        }
                    }
                }
            }
        }
    }
}

// Screen 8: Timeframe Analyzer (Module 5)
@Composable
fun TimeframeAnalyzerScreen(
    strategies: List<TradingStrategy>,
    selectedStrategyId: String,
    runs: List<BacktestResult>,
    onSelectStrategy: (String) -> Unit,
    onScanAllTimeframesAndAssets: (String) -> Unit
) {
    val strat = strategies.firstOrNull { it.id == selectedStrategyId } ?: strategies.first()
    val stratRuns = remember(runs, selectedStrategyId) {
        runs.filter { it.strategyId == selectedStrategyId && it.isTestable && it.totalTrades > 0 }
    }
    val byTf = remember(stratRuns) {
        Timeframe.entries.mapNotNull { tf ->
            val list = stratRuns.filter { it.timeframe == tf }
            if (list.isEmpty()) null else tf to list
        }
    }
    // Winner selected by composite stability (PF + Expectancy + Sharpe - DD), never profit alone
    val bestTf = remember(byTf) {
        byTf.maxByOrNull { (_, list) ->
            list.map { (it.profitFactor.coerceAtMost(4.0) * 0.4 + it.sharpeRatio.coerceIn(-2.0, 4.0) * 0.4 - it.maxDrawdownPct * 0.02) }.average()
        }?.first
    }
    val worstTf = remember(byTf) {
        byTf.minByOrNull { (_, list) ->
            list.map { (it.profitFactor.coerceAtMost(4.0) * 0.4 + it.sharpeRatio.coerceIn(-2.0, 4.0) * 0.4 - it.maxDrawdownPct * 0.02) }.average()
        }?.first
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("timeframe_analyzer_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            QuantSectionHeader(
                title = "Timeframe Discovery",
                subtitle = "Evaluates 1m to Daily by Profit Factor, Drawdown, Expectancy & Stability (never profit alone)"
            )
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                strategies.take(25).forEach { s ->
                    FilterChip(
                        selected = s.id == selectedStrategyId,
                        onClick = { onSelectStrategy(s.id) },
                        label = { Text(s.name) }
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { onScanAllTimeframesAndAssets(strat.id) },
                modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("scan_timeframes_btn"),
                colors = ButtonDefaults.buttonColors(containerColor = QuantCyan, contentColor = ObsidianBg)
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = "Run multi-timeframe discovery")
                Spacer(Modifier.width(6.dp))
                Text("Discover Best Timeframe for ${strat.name}", fontWeight = FontWeight.Bold)
            }
        }
        if (bestTf != null) {
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusPill("Best TF: ${bestTf.displayName}", QuantEmerald, Modifier.weight(1f))
                    StatusPill("Worst TF: ${worstTf?.displayName ?: "N/A"}", QuantCrimson, Modifier.weight(1f))
                }
            }
        }
        items(byTf, key = { it.first.code }) { (tf, list) ->
            val avgPf = list.map { it.profitFactor }.average()
            val avgDd = list.map { it.maxDrawdownPct }.average()
            val avgExp = list.map { it.expectancy }.average()
            val avgSharpe = list.map { it.sharpeRatio }.average()
            val totalTrades = list.sumOf { it.totalTrades }
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                border = BorderStroke(1.dp, if (tf == bestTf) QuantEmerald else OutlineSubtle),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${tf.displayName} (${list.size} dataset(s))", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                        Text("Freq: $totalTrades trades", style = MaterialTheme.typography.labelSmall, color = QuantCyan)
                    }
                    Text(
                        "PF ${"%.2f".format(avgPf)} | Exp $${"%.1f".format(avgExp)} | MaxDD ${"%.1f".format(avgDd)}% | Sharpe ${"%.2f".format(avgSharpe)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (avgExp >= 0) QuantEmerald else QuantCrimson
                    )
                }
            }
        }
        if (byTf.isEmpty()) {
            item {
                Text(
                    "Tap 'Discover Best Timeframe' above to backtest ${strat.name} across all available timeframes & datasets.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }
        }
    }
}

// Screen 9: Asset and Market Comparison (Module 6)
@Composable
fun AssetComparisonScreen(
    strategies: List<TradingStrategy>,
    selectedStrategyId: String,
    runs: List<BacktestResult>,
    onSelectStrategy: (String) -> Unit,
    onScanAllAssets: (String) -> Unit
) {
    val strat = strategies.firstOrNull { it.id == selectedStrategyId } ?: strategies.first()
    val stratRuns = remember(runs, selectedStrategyId) {
        runs.filter { it.strategyId == selectedStrategyId && it.isTestable }
            .sortedByDescending { it.sharpeRatio }
    }
    var selectedAssetClass by remember { mutableStateOf<AssetClass?>(null) }
    val filtered = remember(stratRuns, selectedAssetClass) {
        if (selectedAssetClass == null) stratRuns else stratRuns.filter { it.assetClass == selectedAssetClass }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("asset_comparison_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            QuantSectionHeader(
                title = "Asset & Market Discovery",
                subtitle = "Empirical comparison across Crypto, Indian Markets (NIFTY/BANKNIFTY), Gold, and S&P 500"
            )
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = selectedAssetClass == null, onClick = { selectedAssetClass = null }, label = { Text("All Markets") })
                AssetClass.entries.forEach { ac ->
                    FilterChip(selected = selectedAssetClass == ac, onClick = { selectedAssetClass = ac }, label = { Text(ac.displayName) })
                }
            }
            Spacer(Modifier.height(6.dp))
            Button(
                onClick = { onScanAllAssets(strat.id) },
                modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("scan_assets_btn"),
                colors = ButtonDefaults.buttonColors(containerColor = QuantCyan, contentColor = ObsidianBg)
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = "Scan all markets")
                Spacer(Modifier.width(6.dp))
                Text("Compare ${strat.name} Across All Markets", fontWeight = FontWeight.Bold)
            }
        }
        items(filtered, key = { it.runId }) { r ->
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                border = BorderStroke(1.dp, OutlineSubtle),
                shape = RoundedCornerShape(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${r.datasetSymbol} (${r.timeframe.code})", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                        Text("${r.assetClass.displayName} • ${r.totalTrades} trades • WR ${"%.1f".format(r.winRate)}%", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        Text("Best Regime: ${r.bestCondition?.shortLabel ?: "N/A"} | Costs: $${"%.0f".format(r.totalCosts)}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("${"%+.2f".format(r.netProfitPct)}%", style = QuantMonoTextStyle.copy(fontWeight = FontWeight.Bold), color = if (r.netProfit >= 0) QuantEmerald else QuantCrimson)
                        Text("PF ${"%.2f".format(r.profitFactor)} | Sharpe ${"%.2f".format(r.sharpeRatio)}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    }
                }
            }
        }
    }
}

// Screen 10: Trading Session Analysis (Module 7)
@Composable
fun SessionAnalysisScreen(
    runs: List<BacktestResult>
) {
    val testable = remember(runs) { runs.filter { it.isTestable && it.totalTrades > 0 } }
    val sessionAgg = remember(testable) {
        TradingSession.entries.map { session ->
            val allPerfs = testable.mapNotNull { it.sessionBreakdown[session] }.filter { it.totalTrades > 0 }
            val trades = allPerfs.sumOf { it.totalTrades }
            val wins = allPerfs.sumOf { it.winningTrades }
            val netPnl = allPerfs.sumOf { it.netProfit }
            val avgPf = if (allPerfs.isNotEmpty()) allPerfs.map { it.profitFactor }.average() else 0.0
            val exp = if (trades > 0) netPnl / trades else 0.0
            Triple(session, trades to wins, Triple(netPnl, avgPf, exp))
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("session_analysis_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            QuantSectionHeader(
                title = "Trading Session Analysis",
                subtitle = "Timezone-converted exchange windows (IST NSE, Tokyo, London, NY, Overlap) with weekend/holiday filtering"
            )
        }
        items(sessionAgg, key = { it.first.name }) { (session, counts, stats) ->
            val (trades, wins) = counts
            val (netPnl, avgPf, exp) = stats
            val wr = if (trades > 0) (wins.toDouble() / trades) * 100.0 else 0.0
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                border = BorderStroke(1.dp, OutlineSubtle),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(session.displayName, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                        StatusPill("$trades trades", if (trades > 0) QuantCyan else TextMuted)
                    }
                    Text(session.description, style = MaterialTheme.typography.bodySmall, color = TextMuted)
                    if (trades > 0) {
                        Text(
                            "Win Rate ${"%.1f".format(wr)}% | Avg PF ${"%.2f".format(avgPf)} | Exp $${"%.1f".format(exp)} | Net $${"%.0f".format(netPnl)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (netPnl >= 0) QuantEmerald else QuantCrimson
                        )
                    }
                }
            }
        }
        if (testable.isNotEmpty()) {
            item {
                QuantSectionHeader(title = "Best Session by Strategy")
            }
            items(testable.distinctBy { it.strategyId }.take(20), key = { it.runId }) { r ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(r.strategyName, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                    Text(r.bestSession?.displayName ?: "N/A", style = MaterialTheme.typography.labelSmall, color = QuantViolet)
                }
            }
        }
    }
}
