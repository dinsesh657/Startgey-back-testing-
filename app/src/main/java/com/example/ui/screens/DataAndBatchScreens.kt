package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import com.example.data.local.DatasetEntity
import com.example.domain.model.AssetClass
import com.example.domain.model.BacktestJobProgress
import com.example.domain.model.BacktestResult
import com.example.domain.model.Candle
import com.example.domain.model.JobStatus
import com.example.domain.model.Timeframe
import com.example.engine.strategy.TradingStrategy
import com.example.ui.components.CandlestickPreviewChart
import com.example.ui.components.EquityCurveChart
import com.example.ui.components.QuantSectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.QuantAmber
import com.example.ui.theme.QuantCrimson
import com.example.ui.theme.QuantCyan
import com.example.ui.theme.QuantEmerald
import com.example.ui.theme.QuantMonoTextStyle
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.BatchExecutionMode

// Screen 5: Historical Data Manager
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HistoricalDataManagerScreen(
    datasets: List<DatasetEntity>,
    selectedDatasetId: String,
    previewCandles: List<Candle>,
    onSelectDataset: (String) -> Unit,
    onImportCsv: (Uri, String, String, AssetClass, Timeframe) -> Unit,
    onDeleteDataset: (String) -> Unit
) {
    var importName by remember { mutableStateOf("") }
    var importSymbol by remember { mutableStateOf("CUSTOM") }
    var importAssetClass by remember { mutableStateOf(AssetClass.CRYPTO) }
    var importTimeframe by remember { mutableStateOf(Timeframe.H1) }

    val csvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onImportCsv(uri, importName, importSymbol, importAssetClass, importTimeframe)
        }
    }

    val selected = remember(datasets, selectedDatasetId) {
        datasets.firstOrNull { it.id == selectedDatasetId }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("data_manager_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            QuantSectionHeader(
                title = "Historical Data Manager",
                subtitle = "OHLCV & specialized order-flow / options CSV ingestion with strict data gating"
            )
        }
        item {
            CandlestickPreviewChart(
                candles = previewCandles,
                symbol = selected?.symbol ?: "BTCUSDT"
            )
        }
        if (selected != null) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                    border = BorderStroke(1.dp, OutlineSubtle),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Data Compatibility Matrix (${selected.symbol})", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            StatusPill("OHLC: Ready", QuantEmerald)
                            StatusPill(if (selected.hasVolume) "Volume: Ready" else "Volume: Missing", if (selected.hasVolume) QuantEmerald else QuantAmber)
                            StatusPill(if (selected.hasOrderFlowDelta) "Delta/Bid-Ask: Ready" else "Order Flow: Missing", if (selected.hasOrderFlowDelta) QuantEmerald else QuantCrimson)
                            StatusPill(if (selected.hasFootprint) "Footprint: Ready" else "Footprint: Missing", if (selected.hasFootprint) QuantEmerald else QuantCrimson)
                            StatusPill(if (selected.hasOrderBook) "Order Book: Ready" else "Order Book: Missing", if (selected.hasOrderBook) QuantEmerald else QuantCrimson)
                            StatusPill(if (selected.hasOptionsChain) "Options Chain: Ready" else "Options Chain: Missing", if (selected.hasOptionsChain) QuantEmerald else QuantCrimson)
                        }
                        Text(
                            "Strategies requiring missing columns are transparently marked NOT TESTABLE and never fabricated.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                    }
                }
            }
        }
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                border = BorderStroke(1.dp, QuantCyan.copy(alpha = 0.4f)),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Import Market CSV", style = MaterialTheme.typography.titleMedium, color = QuantCyan)
                    Text(
                        "Columns: Timestamp, Open, High, Low, Close, Volume (+ optional Delta, Bid_Volume, Ask_Volume, Footprint_Imbalance, Order_Book_Imbalance, Implied_Vol, Option_Delta)",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = importSymbol,
                            onValueChange = { importSymbol = it },
                            label = { Text("Symbol") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = importName,
                            onValueChange = { importName = it },
                            label = { Text("Dataset Label") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AssetClass.entries.forEach { ac ->
                            FilterChip(
                                selected = importAssetClass == ac,
                                onClick = { importAssetClass = ac },
                                label = { Text(ac.displayName) }
                            )
                        }
                    }
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Timeframe.entries.forEach { tf ->
                            FilterChip(
                                selected = importTimeframe == tf,
                                onClick = { importTimeframe = tf },
                                label = { Text(tf.code) }
                            )
                        }
                    }
                    Button(
                        onClick = { csvLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain", "*/*")) },
                        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("import_csv_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = QuantCyan, contentColor = ObsidianBg)
                    ) {
                        Icon(Icons.Default.UploadFile, contentDescription = "Select CSV file")
                        Spacer(Modifier.width(8.dp))
                        Text("Choose CSV File to Import", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        item {
            QuantSectionHeader(title = "Available Historical Datasets (${datasets.size})")
        }
        items(datasets, key = { it.id }) { ds ->
            val isSel = ds.id == selectedDatasetId
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectDataset(ds.id) },
                colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                border = BorderStroke(1.dp, if (isSel) QuantCyan else OutlineSubtle),
                shape = RoundedCornerShape(12.dp)
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(ds.name, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                            if (isSel) Icon(Icons.Default.CheckCircle, contentDescription = "Selected", tint = QuantCyan)
                        }
                        Text(
                            "${ds.assetClassName} • ${ds.timeframeCode} • ${ds.candleCount} bars • ${ds.source}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    if (!ds.isBundled) {
                        IconButton(onClick = { onDeleteDataset(ds.id) }, modifier = Modifier.minimumInteractiveComponentSize()) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete dataset", tint = QuantCrimson)
                        }
                    }
                }
            }
        }
    }
}

// Screen 6: Batch Backtesting & Strategy Comparison (Module 3 + Module 11)
@Composable
fun BatchBacktestingScreen(
    strategies: List<TradingStrategy>,
    selectedStrategyIds: Set<String>,
    datasets: List<DatasetEntity>,
    selectedDatasetId: String,
    mode: BatchExecutionMode,
    activeJob: BacktestJobProgress?,
    runs: List<BacktestResult>,
    onSetMode: (BatchExecutionMode) -> Unit,
    onSelectDataset: (String) -> Unit,
    onToggleStrategy: (String) -> Unit,
    onSelectPreset: (Int?) -> Unit,
    onRunBatch: () -> Unit,
    onPauseJob: () -> Unit,
    onResumeJob: () -> Unit,
    onCancelJob: () -> Unit,
    onExportCsv: (List<BacktestResult>) -> Unit
) {
    val activeDs = datasets.firstOrNull { it.id == selectedDatasetId }
    val matchingRuns = remember(runs, selectedDatasetId) {
        runs.filter { it.datasetId == selectedDatasetId }.distinctBy { it.strategyId }
    }
    val testableComparison = remember(matchingRuns) {
        matchingRuns.filter { it.isTestable && it.totalTrades > 0 }
            .sortedByDescending { it.sharpeRatio }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("batch_backtest_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            QuantSectionHeader(
                title = "Batch Engine & Comparison",
                subtitle = "Run 1, 2, 5, 10, or all ${strategies.size} strategies on identical capital, timeframe, and costs"
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BatchExecutionMode.entries.forEach { m ->
                    FilterChip(
                        selected = mode == m,
                        onClick = { onSetMode(m) },
                        label = { Text(m.label) }
                    )
                }
            }
        }
        item {
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                datasets.forEach { ds ->
                    FilterChip(
                        selected = ds.id == selectedDatasetId,
                        onClick = { onSelectDataset(ds.id) },
                        label = { Text("${ds.symbol} ${ds.timeframeCode}") }
                    )
                }
            }
        }
        item {
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = { onSelectPreset(2) }) { Text("Select 2") }
                OutlinedButton(onClick = { onSelectPreset(5) }) { Text("Select 5") }
                OutlinedButton(onClick = { onSelectPreset(10) }) { Text("Select 10") }
                OutlinedButton(onClick = { onSelectPreset(25) }) { Text("Select 25") }
                OutlinedButton(onClick = { onSelectPreset(null) }) { Text("All ${strategies.size}") }
            }
        }
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onRunBatch,
                    modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("execute_batch_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = QuantCyan, contentColor = ObsidianBg)
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = "Execute backtest")
                    Spacer(Modifier.width(6.dp))
                    Text("Run (${selectedStrategyIds.size})", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = { onExportCsv(matchingRuns) },
                    enabled = matchingRuns.isNotEmpty(),
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Default.Download, contentDescription = "Export comparison CSV")
                    Spacer(Modifier.width(4.dp))
                    Text("Export")
                }
            }
        }
        if (activeJob != null && (activeJob.status == JobStatus.RUNNING || activeJob.status == JobStatus.PAUSED)) {
            item {
                JobProgressBanner(activeJob, onPauseJob, onResumeJob, onCancelJob)
            }
        }

        if (testableComparison.isNotEmpty()) {
            item {
                QuantSectionHeader(
                    title = "Side-by-Side Comparison (${activeDs?.symbol ?: selectedDatasetId})",
                    subtitle = "Top ${minOf(5, testableComparison.size)} equity curves on identical dataset & costs"
                )
                EquityCurveChart(
                    series = testableComparison.take(5).map { it.strategyName to it.equityCurve },
                    initialCapital = testableComparison.first().initialCapital
                )
            }
            items(matchingRuns, key = { it.runId }) { run ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                    border = BorderStroke(1.dp, OutlineSubtle),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(run.strategyName, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                            if (!run.isTestable) {
                                Text(run.notTestableReason ?: "NOT TESTABLE", style = MaterialTheme.typography.labelSmall, color = QuantAmber)
                            } else {
                                Text(
                                    "Trades ${run.totalTrades} | WR ${"%.0f".format(run.winRate)}% | PF ${"%.2f".format(run.profitFactor)} | Sharpe ${"%.2f".format(run.sharpeRatio)} | DD ${"%.1f".format(run.maxDrawdownPct)}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                        }
                        if (run.isTestable) {
                            Text(
                                "${"%+.1f".format(run.netProfitPct)}%",
                                style = QuantMonoTextStyle.copy(fontWeight = FontWeight.Bold),
                                color = if (run.netProfit >= 0) QuantEmerald else QuantCrimson
                            )
                        } else {
                            StatusPill("NOT TESTABLE", QuantAmber)
                        }
                    }
                }
            }
        }

        item {
            QuantSectionHeader(title = "Select Strategies (${selectedStrategyIds.size}/${strategies.size})")
        }
        items(strategies, key = { it.id }) { strat ->
            val checked = strat.id in selectedStrategyIds
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleStrategy(strat.id) }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(checked = checked, onCheckedChange = { onToggleStrategy(strat.id) })
                Column(modifier = Modifier.weight(1f)) {
                    Text(strat.name, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                    Text("${strat.category.displayName} • ${strat.requiredData.displayName}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                }
            }
        }
    }
}
