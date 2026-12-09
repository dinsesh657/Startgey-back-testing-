package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Leaderboard
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.DatasetEntity
import com.example.domain.model.BacktestJobProgress
import com.example.domain.model.BacktestResult
import com.example.domain.model.EditableRuleConfig
import com.example.domain.model.JobStatus
import com.example.domain.model.MarketRegime
import com.example.domain.model.StrategyCategory
import com.example.domain.model.Timeframe
import com.example.engine.strategy.TradingStrategy
import com.example.ui.components.DrawdownChart
import com.example.ui.components.EquityCurveChart
import com.example.ui.components.QuantKpiCard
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

// Screen 1: Main Dashboard
@Composable
fun MainDashboardScreen(
    strategiesCount: Int,
    datasets: List<DatasetEntity>,
    selectedDatasetId: String,
    runs: List<BacktestResult>,
    activeJob: BacktestJobProgress?,
    onSelectDataset: (String) -> Unit,
    onRunAllStrategies: () -> Unit,
    onPauseJob: () -> Unit,
    onResumeJob: () -> Unit,
    onCancelJob: () -> Unit,
    onNavigateRoute: (String) -> Unit,
    onOpenStrategyDetail: (String) -> Unit
) {
    val testableRuns = remember(runs) { runs.filter { it.isTestable && it.totalTrades > 0 } }
    val bestRun = remember(testableRuns) { testableRuns.maxByOrNull { it.sharpeRatio } }
    val activeDataset = remember(datasets, selectedDatasetId) {
        datasets.firstOrNull { it.id == selectedDatasetId }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("dashboard_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                border = BorderStroke(1.dp, QuantCyan.copy(alpha = 0.35f)),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "DQR STRATEGY INTELLIGENCE",
                                style = MaterialTheme.typography.labelMedium,
                                color = QuantCyan
                            )
                            Text(
                                text = "Quantitative Strategy Lab",
                                style = MaterialTheme.typography.headlineMedium,
                                color = TextPrimary
                            )
                        }
                        StatusPill(text = "$strategiesCount Rules", color = QuantEmerald)
                    }
                    Text(
                        text = "Evidence-only historical backtesting across 12 strategy families, 12 market regimes, multi-timeframe, multi-asset, and session discovery.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    // Dataset quick selector
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        datasets.forEach { ds ->
                            FilterChip(
                                selected = ds.id == selectedDatasetId,
                                onClick = { onSelectDataset(ds.id) },
                                label = { Text("${ds.symbol} ${ds.timeframeCode}") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = QuantCyan.copy(alpha = 0.2f),
                                    selectedLabelColor = QuantCyan
                                )
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onRunAllStrategies,
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("run_all_strategies_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = QuantCyan, contentColor = ObsidianBg)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = "Run all strategies")
                            Spacer(Modifier.width(6.dp))
                            Text("Run All Eligible", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = { onNavigateRoute("batch") },
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("open_batch_lab_button")
                        ) {
                            Icon(Icons.Default.CompareArrows, contentDescription = "Open batch comparison")
                            Spacer(Modifier.width(6.dp))
                            Text("Batch & Compare")
                        }
                    }
                }
            }
        }

        if (activeJob != null && (activeJob.status == JobStatus.RUNNING || activeJob.status == JobStatus.PAUSED)) {
            item {
                JobProgressBanner(
                    job = activeJob,
                    onPause = onPauseJob,
                    onResume = onResumeJob,
                    onCancel = onCancelJob
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                QuantKpiCard(
                    label = "Active Dataset",
                    value = activeDataset?.symbol ?: "BTCUSDT",
                    delta = "${activeDataset?.candleCount ?: 0} bars (${activeDataset?.timeframeCode ?: "1h"})",
                    accentColor = QuantCyan,
                    modifier = Modifier.weight(1f)
                )
                QuantKpiCard(
                    label = "Completed Runs",
                    value = "${runs.size}",
                    delta = "${testableRuns.size} testable | ${runs.size - testableRuns.size} gated",
                    accentColor = QuantViolet,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                QuantKpiCard(
                    label = "Top Sharpe Strategy",
                    value = bestRun?.let { "${"%.2f".format(it.sharpeRatio)}" } ?: "--",
                    delta = bestRun?.strategyName ?: "Run batch backtest",
                    accentColor = if ((bestRun?.sharpeRatio ?: 0.0) >= 0.0) QuantEmerald else QuantCrimson,
                    modifier = Modifier.weight(1f)
                )
                QuantKpiCard(
                    label = "Top Profit Factor",
                    value = bestRun?.let { "${"%.2f".format(it.profitFactor)}" } ?: "--",
                    delta = bestRun?.bestCondition?.shortLabel?.let { "Best: $it" } ?: "No regime data",
                    accentColor = QuantAmber,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            QuantSectionHeader(
                title = "Equity Curve Telemetry",
                subtitle = "Top recent testable strategies on ${activeDataset?.symbol ?: "selected dataset"}"
            )
            val chartSeries = testableRuns.take(4).map { it.strategyName to it.equityCurve }
            EquityCurveChart(
                series = chartSeries,
                initialCapital = testableRuns.firstOrNull()?.initialCapital ?: 100_000.0
            )
        }

        item {
            QuantSectionHeader(
                title = "15-Module Research Suite",
                subtitle = "Direct access to every discovery & backtesting lab"
            )
        }

        item {
            val modules = listOf(
                Triple("Strategy Library", "119 executable rules", "library" to Icons.Default.GridView),
                Triple("Historical Data", "CSV import & compat", "data" to Icons.Default.FolderOpen),
                Triple("Batch & Compare", "Mode A/B & multi-chart", "batch" to Icons.Default.CompareArrows),
                Triple("Market Regimes", "12-condition matrix", "conditions" to Icons.Default.Analytics),
                Triple("Timeframe Lab", "1m to Daily discovery", "timeframes" to Icons.Default.Timeline),
                Triple("Asset Comparison", "Crypto/NIFTY/Gold/SPX", "assets" to Icons.AutoMirrored.Filled.ShowChart),
                Triple("Session Analysis", "Asia/LDN/NY/NSE", "sessions" to Icons.Default.Schedule),
                Triple("Rankings", "10 scored leaderboards", "rankings" to Icons.Default.EmojiEvents),
                Triple("Optimization Lab", "Walk-Forward & Overfit", "optimization" to Icons.Default.Science),
                Triple("AI Analyst (Hindi)", "12-point Gemini report", "analyst" to Icons.Default.AutoAwesome),
                Triple("Saved Reports", "Trades & CSV export", "reports" to Icons.Default.Leaderboard),
                Triple("Settings", "Costs, Capital & Regimes", "settings" to Icons.Default.Settings)
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                modules.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        pair.forEach { (title, sub, dest) ->
                            ModuleTile(
                                title = title,
                                subtitle = sub,
                                icon = dest.second,
                                onClick = { onNavigateRoute(dest.first) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        if (testableRuns.isNotEmpty()) {
            item {
                QuantSectionHeader(title = "Recent Empirical Results", subtitle = "Tap any run to inspect full details")
            }
            items(testableRuns.take(6), key = { it.runId }) { run ->
                BacktestSummaryRow(
                    run = run,
                    onClick = { onOpenStrategyDetail(run.strategyId) }
                )
            }
        }
    }
}

@Composable
fun JobProgressBanner(
    job: BacktestJobProgress,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
        border = BorderStroke(1.dp, QuantAmber.copy(alpha = 0.5f)),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${job.title} (${job.completedStrategies}/${job.totalStrategies})",
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary
                )
                StatusPill(
                    text = job.status.label,
                    color = if (job.status == JobStatus.PAUSED) QuantAmber else QuantCyan
                )
            }
            Text(
                text = "Current: ${job.currentStrategyName}",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
            LinearProgressIndicator(
                progress = { job.progressFraction },
                modifier = Modifier.fillMaxWidth(),
                color = QuantCyan,
                trackColor = OutlineSubtle
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (job.status == JobStatus.RUNNING) {
                    OutlinedButton(onClick = onPause, modifier = Modifier.minimumInteractiveComponentSize()) {
                        Icon(Icons.Default.Pause, contentDescription = "Pause job")
                        Spacer(Modifier.width(4.dp))
                        Text("Pause")
                    }
                } else if (job.status == JobStatus.PAUSED) {
                    Button(onClick = onResume, modifier = Modifier.minimumInteractiveComponentSize()) {
                        Icon(Icons.Default.PlayArrow, contentDescription = "Resume job")
                        Spacer(Modifier.width(4.dp))
                        Text("Resume")
                    }
                }
                OutlinedButton(onClick = onCancel, modifier = Modifier.minimumInteractiveComponentSize()) {
                    Icon(Icons.Default.Cancel, contentDescription = "Cancel job")
                    Spacer(Modifier.width(4.dp))
                    Text("Cancel")
                }
            }
        }
    }
}

@Composable
private fun ModuleTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .testTag("module_tile_${title.lowercase().replace(' ', '_')}"),
        colors = CardDefaults.cardColors(containerColor = SurfaceCard),
        border = BorderStroke(1.dp, OutlineSubtle),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(icon, contentDescription = title, tint = QuantCyan, modifier = Modifier.size(22.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
fun BacktestSummaryRow(run: BacktestResult, onClick: () -> Unit) {
    val pnlColor = if (run.netProfit >= 0.0) QuantEmerald else QuantCrimson
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = SurfaceCard),
        border = BorderStroke(1.dp, OutlineSubtle),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(run.strategyName, style = MaterialTheme.typography.titleSmall, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "${run.datasetSymbol} • ${run.timeframe.code} • ${run.totalTrades} trades • WR ${"%.1f".format(run.winRate)}%",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "${"%+.2f".format(run.netProfitPct)}%",
                    style = QuantMonoTextStyle.copy(fontWeight = FontWeight.Bold),
                    color = pnlColor
                )
                Text(
                    text = "PF ${"%.2f".format(run.profitFactor)} | DD ${"%.1f".format(run.maxDrawdownPct)}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
            }
        }
    }
}

// Screen 2: Strategy Library
@Composable
fun StrategyLibraryScreen(
    strategies: List<TradingStrategy>,
    activeDataset: DatasetEntity?,
    runs: List<BacktestResult>,
    onOpenStrategy: (String) -> Unit,
    onEditRule: (String) -> Unit,
    onQuickRun: (String) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<StrategyCategory?>(null) }

    val latestByStrat = remember(runs) {
        runs.groupBy { it.strategyId }.mapValues { it.value.firstOrNull() }
    }

    val filtered = remember(strategies, query, selectedCategory) {
        strategies.filter { s ->
            val matchCat = selectedCategory == null || s.category == selectedCategory
            val matchQuery = query.isBlank() ||
                s.name.contains(query, ignoreCase = true) ||
                s.description.contains(query, ignoreCase = true) ||
                s.category.displayName.contains(query, ignoreCase = true)
            matchCat && matchQuery
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("strategy_library_screen")
            .padding(horizontal = 16.dp)
    ) {
        Spacer(Modifier.height(12.dp))
        QuantSectionHeader(
            title = "Master Strategy Library",
            subtitle = "${filtered.size} of ${strategies.size} executable strategies across 12 families"
        )
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search EMA, Order Block, VWAP, Kalman, Condor...") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search strategies") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("strategy_search_input")
        )
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = selectedCategory == null,
                onClick = { selectedCategory = null },
                label = { Text("All (${strategies.size})") }
            )
            StrategyCategory.entries.forEach { cat ->
                FilterChip(
                    selected = selectedCategory == cat,
                    onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                    label = { Text("${cat.code}. ${cat.displayName}") }
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 16.dp)
        ) {
            items(filtered, key = { it.id }) { strat ->
                val latest = latestByStrat[strat.id]
                val compatible = when (strat.requiredData) {
                    com.example.domain.model.DataRequirement.OHLC -> true
                    com.example.domain.model.DataRequirement.OHLCV -> activeDataset?.hasVolume ?: true
                    com.example.domain.model.DataRequirement.ORDER_FLOW_DELTA -> activeDataset?.hasOrderFlowDelta ?: false
                    com.example.domain.model.DataRequirement.FOOTPRINT -> activeDataset?.hasFootprint ?: false
                    com.example.domain.model.DataRequirement.ORDER_BOOK -> activeDataset?.hasOrderBook ?: false
                    com.example.domain.model.DataRequirement.OPTIONS_CHAIN -> activeDataset?.hasOptionsChain ?: false
                }
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenStrategy(strat.id) }
                        .testTag("strategy_card_${strat.id}"),
                    colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                    border = BorderStroke(1.dp, OutlineSubtle),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(strat.name, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                Text(
                                    "${strat.category.code}. ${strat.category.displayName} • ${strat.requiredData.displayName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                            StatusPill(
                                text = if (compatible) "TESTABLE" else "NEEDS DATA",
                                color = if (compatible) QuantEmerald else QuantAmber
                            )
                        }
                        Text(strat.description, style = MaterialTheme.typography.bodySmall, color = TextMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (latest != null && latest.isTestable) {
                                Text(
                                    "Last: ${"%+.1f".format(latest.netProfitPct)}% | PF ${"%.2f".format(latest.profitFactor)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (latest.netProfit >= 0) QuantEmerald else QuantCrimson
                                )
                            } else {
                                Text("Entry: ${strat.entryConditions}", style = MaterialTheme.typography.labelSmall, color = TextMuted, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Row {
                                IconButton(
                                    onClick = { onEditRule(strat.id) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = "Edit rules", tint = TextSecondary)
                                }
                                IconButton(
                                    onClick = { onQuickRun(strat.id) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = "Backtest strategy", tint = QuantCyan)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// Screen 3: Strategy Details
@Composable
fun StrategyDetailsScreen(
    strategy: TradingStrategy,
    rule: EditableRuleConfig,
    latestRun: BacktestResult?,
    onRunBacktest: () -> Unit,
    onRunMultiTimeframe: () -> Unit,
    onEditRules: () -> Unit,
    onOptimize: () -> Unit,
    onAnalyzeWithAi: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("strategy_details_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                border = BorderStroke(1.dp, OutlineSubtle),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(rule.customName, style = MaterialTheme.typography.headlineSmall, color = TextPrimary)
                            Text("${strategy.category.displayName} • ${strategy.requiredData.displayName}", style = MaterialTheme.typography.bodySmall, color = QuantCyan)
                        }
                        StatusPill(text = "SL ${rule.stopLossPct}% / TP ${rule.takeProfitPct}%", color = QuantViolet)
                    }
                    Text(strategy.description, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onRunBacktest,
                            modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("detail_run_backtest_btn"),
                            colors = ButtonDefaults.buttonColors(containerColor = QuantCyan, contentColor = ObsidianBg)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = "Run backtest")
                            Spacer(Modifier.width(4.dp))
                            Text("Backtest", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = onEditRules,
                            modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("detail_edit_rules_btn")
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = "Edit rules")
                            Spacer(Modifier.width(4.dp))
                            Text("Edit Rules")
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onRunMultiTimeframe,
                            modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Default.Timeline, contentDescription = "Scan all datasets")
                            Spacer(Modifier.width(4.dp))
                            Text("Scan All Data")
                        }
                        OutlinedButton(
                            onClick = onOptimize,
                            modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Default.Tune, contentDescription = "Optimize parameters")
                            Spacer(Modifier.width(4.dp))
                            Text("Optimize")
                        }
                        OutlinedButton(
                            onClick = onAnalyzeWithAi,
                            modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = "AI Analyst")
                            Spacer(Modifier.width(4.dp))
                            Text("AI Hindi")
                        }
                    }
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                border = BorderStroke(1.dp, OutlineSubtle),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Executable Rule Specification", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    RuleFieldLine("Entry", rule.entryConditions)
                    RuleFieldLine("Exit", rule.exitConditions)
                    RuleFieldLine("Long", rule.longConditions)
                    RuleFieldLine("Short", rule.shortConditions)
                    RuleFieldLine("Stop Loss", rule.stopLossRules)
                    RuleFieldLine("Take Profit", rule.takeProfitRules)
                    RuleFieldLine("Params", rule.params.entries.joinToString(", ") { "${it.key}=${it.value}" })
                    RuleFieldLine("Regimes", rule.compatibleRegimes.joinToString(", ") { it.shortLabel })
                }
            }
        }

        if (latestRun == null) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                    border = BorderStroke(1.dp, OutlineSubtle)
                ) {
                    Text(
                        "No backtest run yet for ${strategy.name}. Tap Backtest above to execute on the active dataset.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else if (!latestRun.isTestable) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = QuantAmber.copy(alpha = 0.1f)),
                    border = BorderStroke(1.dp, QuantAmber)
                ) {
                    Text(
                        latestRun.notTestableReason ?: "NOT TESTABLE on current dataset.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = QuantAmber,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    QuantKpiCard("Net Profit", "${"%+.2f".format(latestRun.netProfitPct)}%", "$${"%.0f".format(latestRun.netProfit)}", if (latestRun.netProfit >= 0) QuantEmerald else QuantCrimson, Modifier.weight(1f))
                    QuantKpiCard("Profit Factor", "${"%.2f".format(latestRun.profitFactor)}", "Exp: $${"%.1f".format(latestRun.expectancy)}", QuantCyan, Modifier.weight(1f))
                    QuantKpiCard("Sharpe / DD", "${"%.2f".format(latestRun.sharpeRatio)}", "-${"%.1f".format(latestRun.maxDrawdownPct)}% DD", QuantAmber, Modifier.weight(1f))
                }
            }
            item {
                EquityCurveChart(
                    series = listOf(latestRun.strategyName to latestRun.equityCurve),
                    initialCapital = latestRun.initialCapital
                )
            }
            item {
                DrawdownChart(points = latestRun.equityCurve)
            }
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                    border = BorderStroke(1.dp, OutlineSubtle),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Full Statistical Telemetry", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        RuleFieldLine("Trades", "${latestRun.totalTrades} (${latestRun.winningTrades}W / ${latestRun.losingTrades}L) • WR ${"%.1f".format(latestRun.winRate)}%")
                        RuleFieldLine("Avg Win / Loss", "$${"%.1f".format(latestRun.averageWin)} / $${"%.1f".format(latestRun.averageLoss)} (RR ${"%.2f".format(latestRun.averageRiskReward)})")
                        RuleFieldLine("Sortino / Streaks", "Sortino ${"%.2f".format(latestRun.sortinoRatio)} • Consec ${latestRun.consecutiveWins}W / ${latestRun.consecutiveLosses}L")
                        RuleFieldLine("Holding Time", "${"%.1f".format(latestRun.averageHoldingBars)} bars (${"%.1f".format(latestRun.averageHoldingHours)} hrs)")
                        RuleFieldLine("Costs Impact", "Gross $${"%.1f".format(latestRun.grossPnlBeforeCosts)} - Costs $${"%.1f".format(latestRun.totalCosts)} | Survives: ${latestRun.survivesTransactionCosts}")
                        RuleFieldLine("Best / Worst Regime", "${latestRun.bestCondition?.displayName ?: "N/A"} / ${latestRun.worstCondition?.displayName ?: "N/A"}")
                        RuleFieldLine("Best Session", latestRun.bestSession?.displayName ?: "N/A")
                    }
                }
            }
        }
    }
}

@Composable
private fun RuleFieldLine(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "$label:",
            style = MaterialTheme.typography.labelMedium,
            color = TextMuted,
            modifier = Modifier.width(105.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = TextPrimary,
            modifier = Modifier.weight(1f)
        )
    }
}

// Screen 4: Strategy Rules Editor
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StrategyRulesEditorScreen(
    strategy: TradingStrategy,
    initialRule: EditableRuleConfig,
    onSave: (EditableRuleConfig) -> Unit,
    onReset: () -> Unit
) {
    var customName by remember(initialRule) { mutableStateOf(initialRule.customName) }
    var entryText by remember(initialRule) { mutableStateOf(initialRule.entryConditions) }
    var exitText by remember(initialRule) { mutableStateOf(initialRule.exitConditions) }
    var slText by remember(initialRule) { mutableStateOf(initialRule.stopLossRules) }
    var tpText by remember(initialRule) { mutableStateOf(initialRule.takeProfitRules) }
    var longText by remember(initialRule) { mutableStateOf(initialRule.longConditions) }
    var shortText by remember(initialRule) { mutableStateOf(initialRule.shortConditions) }
    var slPct by remember(initialRule) { mutableStateOf(initialRule.stopLossPct.toString()) }
    var tpPct by remember(initialRule) { mutableStateOf(initialRule.takeProfitPct.toString()) }
    var trailAtr by remember(initialRule) { mutableStateOf(initialRule.trailingAtrMult.toString()) }
    var allowLong by remember(initialRule) { mutableStateOf(initialRule.allowLong) }
    var allowShort by remember(initialRule) { mutableStateOf(initialRule.allowShort) }
    var paramStrings by remember(initialRule) {
        mutableStateOf(initialRule.params.mapValues { it.value.toString() })
    }
    var selectedTfs by remember(initialRule) { mutableStateOf(initialRule.supportedTimeframes.toSet()) }
    var selectedRegimes by remember(initialRule) { mutableStateOf(initialRule.compatibleRegimes.toSet()) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("rules_editor_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            QuantSectionHeader(
                title = "Strategy Rules Editor",
                subtitle = "${strategy.category.displayName} • Edits directly control Backtesting Engine execution"
            )
        }
        item {
            OutlinedTextField(value = customName, onValueChange = { customName = it }, label = { Text("Strategy Name") }, modifier = Modifier.fillMaxWidth())
        }
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = slPct, onValueChange = { slPct = it }, label = { Text("Stop Loss %") }, modifier = Modifier.weight(1f))
                OutlinedTextField(value = tpPct, onValueChange = { tpPct = it }, label = { Text("Take Profit %") }, modifier = Modifier.weight(1f))
                OutlinedTextField(value = trailAtr, onValueChange = { trailAtr = it }, label = { Text("Trail ATR x") }, modifier = Modifier.weight(1f))
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = SurfaceCard), border = BorderStroke(1.dp, OutlineSubtle)) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Indicator & Rule Parameters", style = MaterialTheme.typography.titleSmall, color = QuantCyan)
                    paramStrings.entries.forEach { (k, v) ->
                        OutlinedTextField(
                            value = v,
                            onValueChange = { newVal -> paramStrings = paramStrings + (k to newVal) },
                            label = { Text(k) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Allow Long Entries", color = TextPrimary)
                        Switch(checked = allowLong, onCheckedChange = { allowLong = it })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Allow Short Entries", color = TextPrimary)
                        Switch(checked = allowShort, onCheckedChange = { allowShort = it })
                    }
                }
            }
        }
        item { OutlinedTextField(value = entryText, onValueChange = { entryText = it }, label = { Text("Entry Conditions") }, modifier = Modifier.fillMaxWidth()) }
        item { OutlinedTextField(value = exitText, onValueChange = { exitText = it }, label = { Text("Exit Conditions") }, modifier = Modifier.fillMaxWidth()) }
        item { OutlinedTextField(value = longText, onValueChange = { longText = it }, label = { Text("Long Conditions") }, modifier = Modifier.fillMaxWidth()) }
        item { OutlinedTextField(value = shortText, onValueChange = { shortText = it }, label = { Text("Short Conditions") }, modifier = Modifier.fillMaxWidth()) }
        item { OutlinedTextField(value = slText, onValueChange = { slText = it }, label = { Text("Stop Loss Rule") }, modifier = Modifier.fillMaxWidth()) }
        item { OutlinedTextField(value = tpText, onValueChange = { tpText = it }, label = { Text("Take Profit Rule") }, modifier = Modifier.fillMaxWidth()) }
        item {
            Text("Supported Timeframes", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Timeframe.entries.forEach { tf ->
                    FilterChip(
                        selected = tf in selectedTfs,
                        onClick = { selectedTfs = if (tf in selectedTfs) selectedTfs - tf else selectedTfs + tf },
                        label = { Text(tf.code) }
                    )
                }
            }
        }
        item {
            Text("Market Regime Compatibility", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MarketRegime.entries.forEach { reg ->
                    FilterChip(
                        selected = reg in selectedRegimes,
                        onClick = { selectedRegimes = if (reg in selectedRegimes) selectedRegimes - reg else selectedRegimes + reg },
                        label = { Text(reg.shortLabel) }
                    )
                }
            }
        }
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = {
                        val parsedParams = paramStrings.mapValues { (k, v) ->
                            v.toDoubleOrNull() ?: (initialRule.params[k] ?: 1.0)
                        }
                        onSave(
                            initialRule.copy(
                                customName = customName.ifBlank { strategy.name },
                                entryConditions = entryText,
                                exitConditions = exitText,
                                stopLossRules = slText,
                                takeProfitRules = tpText,
                                longConditions = longText,
                                shortConditions = shortText,
                                params = parsedParams,
                                stopLossPct = slPct.toDoubleOrNull() ?: initialRule.stopLossPct,
                                takeProfitPct = tpPct.toDoubleOrNull() ?: initialRule.takeProfitPct,
                                trailingAtrMult = trailAtr.toDoubleOrNull() ?: initialRule.trailingAtrMult,
                                allowLong = allowLong,
                                allowShort = allowShort,
                                supportedTimeframes = selectedTfs.toList().ifEmpty { Timeframe.entries },
                                compatibleRegimes = selectedRegimes.toList()
                            )
                        )
                    },
                    modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("save_rules_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = QuantEmerald, contentColor = ObsidianBg)
                ) {
                    Text("Save Rule Changes", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onReset,
                    modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                ) {
                    Text("Reset Defaults")
                }
            }
        }
    }
}
