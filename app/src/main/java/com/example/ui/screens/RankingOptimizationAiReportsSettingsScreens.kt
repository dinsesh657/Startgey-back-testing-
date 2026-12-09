package com.example.ui.screens

import android.content.Intent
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.AiReportEntity
import com.example.data.local.AppSettings
import com.example.domain.model.BacktestResult
import com.example.domain.model.OptimizationReport
import com.example.domain.model.RankedStrategyEntry
import com.example.domain.model.RankingCategory
import com.example.engine.strategy.TradingStrategy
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
import com.example.ui.viewmodel.AiAnalystUiState

// Screen 11: Strategy Rankings (Module 8)
@Composable
fun StrategyRankingsScreen(
    selectedCategory: RankingCategory,
    rankedEntries: List<RankedStrategyEntry>,
    onSelectCategory: (RankingCategory) -> Unit,
    onOpenStrategy: (String) -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("strategy_rankings_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            QuantSectionHeader(
                title = "Automatic Strategy Rankings",
                subtitle = "10 transparent quantitative leaderboards showing full underlying metrics"
            )
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                RankingCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { onSelectCategory(cat) },
                        label = { Text(cat.displayName) }
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
                border = BorderStroke(1.dp, QuantCyan.copy(alpha = 0.3f)),
                shape = RoundedCornerShape(10.dp)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text("Transparent Scoring Formula", style = MaterialTheme.typography.labelMedium, color = QuantCyan)
                    Text(selectedCategory.formulaSummary, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                }
            }
        }
        if (rankedEntries.isEmpty()) {
            item {
                Text("Run batch backtests to generate rankings for ${selectedCategory.displayName}.", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            }
        }
        items(rankedEntries, key = { it.strategyId }) { e ->
            Card(
                onClick = { onOpenStrategy(e.strategyId) },
                colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                border = BorderStroke(1.dp, OutlineSubtle),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("#${e.rank}  ${e.strategyName}", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                        StatusPill("Score ${"%.1f".format(e.compositeScore)}", QuantCyan)
                    }
                    Text(
                        "PF ${"%.2f".format(e.profitFactor)} | Exp $${"%.1f".format(e.expectancy)} | MaxDD ${"%.1f".format(e.maxDrawdownPct)}% | Sharpe ${"%.2f".format(e.sharpeRatio)}",
                        style = QuantMonoTextStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                        color = if (e.expectancy >= 0) QuantEmerald else QuantCrimson
                    )
                    Text(
                        "Sample: ${e.sampleSize} trades | Stability: ${"%.0f".format(e.stabilityScore)}% | Costs Survived: ${e.survivesCosts} | Best: ${e.bestCondition?.shortLabel ?: "N/A"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }
            }
        }
    }
}

// Screen 12: Optimization Lab (Module 9)
@Composable
fun OptimizationLabScreen(
    strategies: List<TradingStrategy>,
    selectedStrategyId: String,
    isOptimizing: Boolean,
    report: OptimizationReport?,
    onSelectStrategy: (String) -> Unit,
    onRunOptimization: (String) -> Unit
) {
    val strat = strategies.firstOrNull { it.id == selectedStrategyId } ?: strategies.first()
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("optimization_lab_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            QuantSectionHeader(
                title = "Optimization & Walk-Forward Lab",
                subtitle = "Chronological Train (55%) -> Validation (25%) -> Untouched Final Test (20%) + Overfitting Detection"
            )
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                strategies.take(20).forEach { s ->
                    FilterChip(selected = s.id == selectedStrategyId, onClick = { onSelectStrategy(s.id) }, label = { Text(s.name) })
                }
            }
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { onRunOptimization(strat.id) },
                enabled = !isOptimizing,
                modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("run_optimization_button"),
                colors = ButtonDefaults.buttonColors(containerColor = QuantCyan, contentColor = ObsidianBg)
            ) {
                if (isOptimizing) {
                    CircularProgressIndicator(modifier = Modifier.height(18.dp).width(18.dp), color = ObsidianBg)
                    Spacer(Modifier.width(8.dp))
                    Text("Running Grid + Walk-Forward...")
                } else {
                    Icon(Icons.Default.Science, contentDescription = "Run optimization")
                    Spacer(Modifier.width(8.dp))
                    Text("Optimize & Validate ${strat.name}", fontWeight = FontWeight.Bold)
                }
            }
        }
        if (report != null) {
            item {
                val diagColor = if (report.isLikelyOverfitted) QuantCrimson else QuantEmerald
                Card(
                    colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                    border = BorderStroke(1.dp, diagColor),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Overfitting Detection", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            StatusPill(if (report.isLikelyOverfitted) "OVERFIT RISK" else "ROBUST", diagColor)
                        }
                        Text(report.overfittingDiagnosis, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                }
            }
            report.bestValidationCombo?.let { best ->
                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        QuantKpiCard("Validation PF", "${"%.2f".format(best.validationProfitFactor)}", "Train PF ${"%.2f".format(best.trainProfitFactor)}", QuantCyan, Modifier.weight(1f))
                        QuantKpiCard("Final OOS PF", "${"%.2f".format(report.finalTestResult?.profitFactor ?: 0.0)}", "Sharpe ${"%.2f".format(report.finalTestResult?.sharpeRatio ?: 0.0)}", QuantEmerald, Modifier.weight(1f))
                    }
                }
            }
            if (report.walkForwardFolds.isNotEmpty()) {
                item {
                    QuantSectionHeader(title = "Walk-Forward Folds (${report.walkForwardFolds.size})")
                }
                items(report.walkForwardFolds, key = { it.foldIndex }) { fold ->
                    Card(colors = CardDefaults.cardColors(containerColor = SurfaceCard), border = BorderStroke(1.dp, OutlineSubtle)) {
                        Row(modifier = Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text("Fold ${fold.foldIndex} (OOS ${fold.testBars.first}..${fold.testBars.last})", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                                Text("IS PF ${"%.2f".format(fold.inSampleProfitFactor)} -> OOS PF ${"%.2f".format(fold.outOfSampleProfitFactor)}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            }
                            Text("${"%+.1f".format(fold.outOfSampleNetPct)}%", style = QuantMonoTextStyle, color = if (fold.outOfSampleNetPct >= 0) QuantEmerald else QuantCrimson)
                        }
                    }
                }
            }
            item {
                QuantSectionHeader(title = "Top Parameter Combinations (Selected Strictly on Validation)")
            }
            items(report.allTestedCombos.take(10)) { c ->
                Card(colors = CardDefaults.cardColors(containerColor = SurfaceCard), border = BorderStroke(1.dp, OutlineSubtle)) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            c.params.entries.joinToString(", ") { "${it.key}=${it.value}" } + " | SL ${c.stopLossPct}% TP ${c.takeProfitPct}%",
                            style = MaterialTheme.typography.labelMedium,
                            color = QuantCyan
                        )
                        Text(
                            "Train PF ${"%.2f".format(c.trainProfitFactor)} | Val PF ${"%.2f".format(c.validationProfitFactor)} | Val Sharpe ${"%.2f".format(c.validationSharpe)} | Val Net ${"%+.1f".format(c.validationNetProfitPct)}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        }
    }
}

// Screen 13: AI Strategy Analyst (Module 10)
@Composable
fun AiStrategyAnalystScreen(
    runs: List<BacktestResult>,
    aiState: AiAnalystUiState,
    savedReports: List<AiReportEntity>,
    defaultHindi: Boolean,
    onGenerateReport: (BacktestResult, Boolean) -> Unit
) {
    val testableRuns = remember(runs) { runs.filter { it.isTestable && it.totalTrades > 0 } }
    var selectedRunId by remember(testableRuns) { mutableStateOf(testableRuns.firstOrNull()?.runId ?: "") }
    var simpleHindi by remember(defaultHindi) { mutableStateOf(defaultHindi) }
    val activeRun = testableRuns.firstOrNull { it.runId == selectedRunId } ?: testableRuns.firstOrNull()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("ai_analyst_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            QuantSectionHeader(
                title = "AI Strategy Analyst",
                subtitle = "12-question evidence report in simple Hindi + English trading terminology via Gemini"
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Simple Hindi + English Terms", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                Switch(checked = simpleHindi, onCheckedChange = { simpleHindi = it })
            }
            Spacer(Modifier.height(6.dp))
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                testableRuns.take(15).forEach { r ->
                    FilterChip(
                        selected = r.runId == activeRun?.runId,
                        onClick = { selectedRunId = r.runId },
                        label = { Text("${r.strategyName} (${r.datasetSymbol})") }
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { if (activeRun != null) onGenerateReport(activeRun, simpleHindi) },
                enabled = activeRun != null && aiState !is AiAnalystUiState.Loading,
                modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("generate_ai_report_button"),
                colors = ButtonDefaults.buttonColors(containerColor = QuantCyan, contentColor = ObsidianBg)
            ) {
                Icon(Icons.Default.AutoAwesome, contentDescription = "Generate AI analysis")
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (activeRun != null) "Analyze ${activeRun.strategyName}" else "Run a Backtest First",
                    fontWeight = FontWeight.Bold
                )
            }
        }
        item {
            when (aiState) {
                is AiAnalystUiState.Idle -> {
                    Card(colors = CardDefaults.cardColors(containerColor = SurfaceCard), border = BorderStroke(1.dp, OutlineSubtle)) {
                        Text(
                            "Select any completed backtest above and tap Analyze to generate a 12-point empirical research report in simple Hindi with English trading terms.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
                is AiAnalystUiState.Loading -> {
                    Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircularProgressIndicator(color = QuantCyan)
                        Text("AI Analyst is inspecting backtest evidence...", color = TextPrimary)
                    }
                }
                is AiAnalystUiState.Streaming -> {
                    Card(colors = CardDefaults.cardColors(containerColor = SurfaceCard), border = BorderStroke(1.dp, QuantCyan)) {
                        Text(aiState.markdown, style = MaterialTheme.typography.bodyMedium, color = TextPrimary, modifier = Modifier.padding(14.dp))
                    }
                }
                is AiAnalystUiState.Success -> {
                    Card(colors = CardDefaults.cardColors(containerColor = SurfaceCard), border = BorderStroke(1.dp, QuantEmerald)) {
                        Text(aiState.markdown, style = MaterialTheme.typography.bodyMedium, color = TextPrimary, modifier = Modifier.padding(14.dp))
                    }
                }
                is AiAnalystUiState.Error -> {
                    Card(colors = CardDefaults.cardColors(containerColor = SurfaceCard), border = BorderStroke(1.dp, QuantCrimson)) {
                        Text("Analysis Error: ${aiState.message}", style = MaterialTheme.typography.bodyMedium, color = QuantCrimson, modifier = Modifier.padding(14.dp))
                    }
                }
            }
        }
        if (savedReports.isNotEmpty()) {
            item { QuantSectionHeader(title = "Saved AI Reports (${savedReports.size})") }
            items(savedReports.take(5), key = { it.id }) { rep ->
                Card(colors = CardDefaults.cardColors(containerColor = SurfaceCard), border = BorderStroke(1.dp, OutlineSubtle)) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("${rep.strategyName} (${rep.datasetSymbol} ${rep.timeframeCode})", style = MaterialTheme.typography.titleSmall, color = QuantViolet)
                        Text(rep.reportMarkdown, style = MaterialTheme.typography.bodySmall, color = TextSecondary, maxLines = 8)
                    }
                }
            }
        }
    }
}

// Screen 14: Backtest Reports
@Composable
fun BacktestReportsScreen(
    runs: List<BacktestResult>,
    onExportCsvText: (List<BacktestResult>) -> String,
    onDeleteRun: (String) -> Unit,
    onClearAll: () -> Unit,
    onOpenStrategy: (String) -> Unit
) {
    val context = LocalContext.current
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("reports_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            QuantSectionHeader(
                title = "Backtest Reports & Exports",
                subtitle = "${runs.size} saved runs stored locally in Room Database",
                trailing = {
                    Row {
                        IconButton(
                            onClick = {
                                val csv = onExportCsvText(runs)
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/csv"
                                    putExtra(Intent.EXTRA_SUBJECT, "DQR Strategy Intelligence Backtest Report")
                                    putExtra(Intent.EXTRA_TEXT, csv)
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Export Backtest CSV"))
                            },
                            enabled = runs.isNotEmpty(),
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Default.Share, contentDescription = "Share CSV report", tint = QuantCyan)
                        }
                        IconButton(onClick = onClearAll, enabled = runs.isNotEmpty(), modifier = Modifier.minimumInteractiveComponentSize()) {
                            Icon(Icons.Default.Delete, contentDescription = "Clear all reports", tint = QuantCrimson)
                        }
                    }
                }
            )
        }
        items(runs, key = { it.runId }) { r ->
            Card(
                onClick = { onOpenStrategy(r.strategyId) },
                colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                border = BorderStroke(1.dp, OutlineSubtle),
                shape = RoundedCornerShape(12.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${r.strategyName} (${r.datasetSymbol} ${r.timeframe.code})", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                        if (!r.isTestable) {
                            Text(r.notTestableReason ?: "NOT TESTABLE", style = MaterialTheme.typography.labelSmall, color = QuantAmber)
                        } else {
                            Text(
                                "Trades ${r.totalTrades} | PF ${"%.2f".format(r.profitFactor)} | Exp $${"%.1f".format(r.expectancy)} | Costs $${"%.0f".format(r.totalCosts)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (r.isTestable) {
                            Text("${"%+.1f".format(r.netProfitPct)}%", style = QuantMonoTextStyle, color = if (r.netProfit >= 0) QuantEmerald else QuantCrimson)
                        }
                        IconButton(onClick = { onDeleteRun(r.runId) }, modifier = Modifier.minimumInteractiveComponentSize()) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete run", tint = TextMuted)
                        }
                    }
                }
            }
        }
    }
}

// Screen 15: Settings
@Composable
fun SettingsScreen(
    settings: AppSettings,
    onSaveSettings: (AppSettings) -> Unit
) {
    var capital by remember(settings) { mutableStateOf(settings.backtestConfig.initialCapital.toString()) }
    var posSize by remember(settings) { mutableStateOf(settings.backtestConfig.positionSizePct.toString()) }
    var commBps by remember(settings) { mutableStateOf(settings.backtestConfig.commissionBps.toString()) }
    var slipBps by remember(settings) { mutableStateOf(settings.backtestConfig.slippageBps.toString()) }
    var spreadBps by remember(settings) { mutableStateOf(settings.backtestConfig.spreadBps.toString()) }
    var fundingBps by remember(settings) { mutableStateOf(settings.backtestConfig.fundingBpsPerDay.toString()) }
    var adxStrong by remember(settings) { mutableStateOf(settings.regimeConfig.adxStrongThreshold.toString()) }
    var adxWeak by remember(settings) { mutableStateOf(settings.regimeConfig.adxWeakThreshold.toString()) }
    var autoRerun by remember(settings) { mutableStateOf(settings.autoRerunOnImport) }
    var hindiDefault by remember(settings) { mutableStateOf(settings.defaultHindiReport) }
    var allowShort by remember(settings) { mutableStateOf(settings.backtestConfig.allowShorting) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("settings_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            QuantSectionHeader(
                title = "Engine & Regime Settings",
                subtitle = "Configure realistic transaction costs, capital, and mathematical market classifiers"
            )
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = SurfaceCard), border = BorderStroke(1.dp, OutlineSubtle)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Capital & Execution Costs", style = MaterialTheme.typography.titleSmall, color = QuantCyan)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = capital, onValueChange = { capital = it }, label = { Text("Initial Capital ($)") }, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = posSize, onValueChange = { posSize = it }, label = { Text("Position Size (%)") }, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = commBps, onValueChange = { commBps = it }, label = { Text("Commission (bps)") }, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = slipBps, onValueChange = { slipBps = it }, label = { Text("Slippage (bps)") }, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = spreadBps, onValueChange = { spreadBps = it }, label = { Text("Spread (bps)") }, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = fundingBps, onValueChange = { fundingBps = it }, label = { Text("Funding (bps/day)") }, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = SurfaceCard), border = BorderStroke(1.dp, OutlineSubtle)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Market Condition Classifier Thresholds", style = MaterialTheme.typography.titleSmall, color = QuantViolet)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = adxStrong, onValueChange = { adxStrong = it }, label = { Text("Strong ADX") }, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = adxWeak, onValueChange = { adxWeak = it }, label = { Text("Weak ADX") }, modifier = Modifier.weight(1f))
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Allow Short Selling", color = TextPrimary)
                        Switch(checked = allowShort, onCheckedChange = { allowShort = it })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Auto Re-run on CSV Import", color = TextPrimary)
                        Switch(checked = autoRerun, onCheckedChange = { autoRerun = it })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("AI Report in Simple Hindi", color = TextPrimary)
                        Switch(checked = hindiDefault, onCheckedChange = { hindiDefault = it })
                    }
                }
            }
        }
        item {
            Button(
                onClick = {
                    onSaveSettings(
                        settings.copy(
                            backtestConfig = settings.backtestConfig.copy(
                                initialCapital = capital.toDoubleOrNull() ?: 100_000.0,
                                positionSizePct = posSize.toDoubleOrNull()?.coerceIn(1.0, 100.0) ?: 25.0,
                                commissionBps = commBps.toDoubleOrNull() ?: 5.0,
                                slippageBps = slipBps.toDoubleOrNull() ?: 3.0,
                                spreadBps = spreadBps.toDoubleOrNull() ?: 2.0,
                                fundingBpsPerDay = fundingBps.toDoubleOrNull() ?: 1.5,
                                allowShorting = allowShort
                            ),
                            regimeConfig = settings.regimeConfig.copy(
                                adxStrongThreshold = adxStrong.toDoubleOrNull() ?: 25.0,
                                adxWeakThreshold = adxWeak.toDoubleOrNull() ?: 18.0
                            ),
                            autoRerunOnImport = autoRerun,
                            defaultHindiReport = hindiDefault
                        )
                    )
                },
                modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("save_settings_button"),
                colors = ButtonDefaults.buttonColors(containerColor = QuantEmerald, contentColor = ObsidianBg)
            ) {
                Text("Save Configuration", fontWeight = FontWeight.Bold)
            }
        }
    }
}
