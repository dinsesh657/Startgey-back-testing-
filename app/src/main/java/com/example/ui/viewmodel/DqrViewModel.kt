package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiStrategyAnalyst
import com.example.ai.AnalystStreamEvent
import com.example.data.local.AiReportEntity
import com.example.data.local.AppSettings
import com.example.data.local.DatasetEntity
import com.example.data.repository.DqrRepository
import com.example.domain.model.AssetClass
import com.example.domain.model.BacktestJobProgress
import com.example.domain.model.BacktestResult
import com.example.domain.model.Candle
import com.example.domain.model.EditableRuleConfig
import com.example.domain.model.JobStatus
import com.example.domain.model.OptimizationReport
import com.example.domain.model.RankedStrategyEntry
import com.example.domain.model.RankingCategory
import com.example.domain.model.Timeframe
import com.example.engine.analysis.OptimizationEngine
import com.example.engine.analysis.StrategyRanker
import com.example.engine.backtest.BacktestEngine
import com.example.engine.strategy.StrategyRegistry
import com.example.engine.strategy.TradingStrategy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

sealed interface AiAnalystUiState {
    data object Idle : AiAnalystUiState
    data object Loading : AiAnalystUiState
    data class Streaming(val markdown: String) : AiAnalystUiState
    data class Success(val markdown: String) : AiAnalystUiState
    data class Error(val message: String) : AiAnalystUiState
}

enum class BatchExecutionMode(val label: String) {
    INDIVIDUAL("Mode A: Individual"),
    BATCH("Mode B: Batch Dataset")
}

class DqrViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = DqrRepository(application)
    private val aiAnalyst = AiStrategyAnalyst()

    val allStrategies: List<TradingStrategy> = StrategyRegistry.allStrategies()

    val settings: StateFlow<AppSettings> = repository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    val datasets: StateFlow<List<DatasetEntity>> = repository.datasetsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val editedRules: StateFlow<Map<String, EditableRuleConfig>> = repository.rulesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val backtestRuns: StateFlow<List<BacktestResult>> = repository.backtestRunsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val jobHistory: StateFlow<List<BacktestJobProgress>> = repository.jobsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val savedAiReports: StateFlow<List<AiReportEntity>> = repository.aiReportsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _selectedDatasetId = MutableStateFlow("btc_1h")
    val selectedDatasetId: StateFlow<String> = _selectedDatasetId.asStateFlow()

    private val _selectedStrategyId = MutableStateFlow("ind_ema_crossover")
    val selectedStrategyId: StateFlow<String> = _selectedStrategyId.asStateFlow()

    private val _previewCandles = MutableStateFlow<List<Candle>>(emptyList())
    val previewCandles: StateFlow<List<Candle>> = _previewCandles.asStateFlow()

    private val _batchSelectedStrategyIds = MutableStateFlow(
        setOf("ind_ema_crossover", "mr_rsi_mean_reversion", "tm_donchian_breakout")
    )
    val batchSelectedStrategyIds: StateFlow<Set<String>> = _batchSelectedStrategyIds.asStateFlow()

    private val _batchMode = MutableStateFlow(BatchExecutionMode.BATCH)
    val batchMode: StateFlow<BatchExecutionMode> = _batchMode.asStateFlow()

    private val _activeJob = MutableStateFlow<BacktestJobProgress?>(null)
    val activeJob: StateFlow<BacktestJobProgress?> = _activeJob.asStateFlow()

    private val _selectedRankingCategory = MutableStateFlow(RankingCategory.BEST_TREND)
    val selectedRankingCategory: StateFlow<RankingCategory> = _selectedRankingCategory.asStateFlow()

    val rankedStrategies: StateFlow<List<RankedStrategyEntry>> = combine(
        backtestRuns,
        _selectedRankingCategory
    ) { runs, category ->
        StrategyRanker.rank(runs, category)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _optimizationReport = MutableStateFlow<OptimizationReport?>(null)
    val optimizationReport: StateFlow<OptimizationReport?> = _optimizationReport.asStateFlow()

    private val _isOptimizing = MutableStateFlow(false)
    val isOptimizing: StateFlow<Boolean> = _isOptimizing.asStateFlow()

    private val _aiState = MutableStateFlow<AiAnalystUiState>(AiAnalystUiState.Idle)
    val aiState: StateFlow<AiAnalystUiState> = _aiState.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _comparisonRunIds = MutableStateFlow<Set<String>>(emptySet())
    val comparisonRunIds: StateFlow<Set<String>> = _comparisonRunIds.asStateFlow()

    private var batchJobCoroutine: Job? = null
    @Volatile
    private var pauseRequested = false
    @Volatile
    private var cancelRequested = false

    init {
        viewModelScope.launch {
            repository.ensureBundledDatasetsInitialized()
            loadDatasetPreview("btc_1h")
            val resumable = repository.getResumableJob()
            if (resumable != null && resumable.status == JobStatus.PAUSED) {
                _activeJob.value = resumable
            }
            val existingRuns = repository.backtestRunsFlow.first()
            if (existingRuns.isEmpty()) {
                // Seed baseline empirical backtest for the 3 priority strategies on BTCUSDT 1H
                runStrategiesInternal(
                    title = "Initial Priority Backtest (Core 3)",
                    strategyIds = listOf("ind_ema_crossover", "mr_rsi_mean_reversion", "tm_donchian_breakout"),
                    datasetId = "btc_1h",
                    startIndex = 0,
                    existingJobId = null
                )
            }
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun selectDataset(datasetId: String) {
        _selectedDatasetId.value = datasetId
        viewModelScope.launch { loadDatasetPreview(datasetId) }
    }

    private suspend fun loadDatasetPreview(datasetId: String) {
        val ds = repository.loadDataset(datasetId)
        _previewCandles.value = ds?.candles?.takeLast(120) ?: emptyList()
    }

    fun selectStrategy(strategyId: String) {
        _selectedStrategyId.value = strategyId
    }

    fun setBatchMode(mode: BatchExecutionMode) {
        _batchMode.value = mode
    }

    fun toggleBatchStrategy(strategyId: String) {
        val cur = _batchSelectedStrategyIds.value.toMutableSet()
        if (!cur.add(strategyId)) cur.remove(strategyId)
        _batchSelectedStrategyIds.value = cur
    }

    fun selectBatchPreset(count: Int?) {
        _batchSelectedStrategyIds.value = when (count) {
            null -> allStrategies.map { it.id }.toSet()
            else -> allStrategies.take(count).map { it.id }.toSet()
        }
    }

    fun setRankingCategory(category: RankingCategory) {
        _selectedRankingCategory.value = category
    }

    fun toggleComparisonRun(runId: String) {
        val cur = _comparisonRunIds.value.toMutableSet()
        if (!cur.add(runId)) cur.remove(runId)
        _comparisonRunIds.value = cur
    }

    fun effectiveRule(strategyId: String): EditableRuleConfig {
        val strat = StrategyRegistry.getById(strategyId) ?: allStrategies.first()
        return editedRules.value[strategyId] ?: strat.toDefaultEditableRule()
    }

    fun saveStrategyRule(rule: EditableRuleConfig) {
        viewModelScope.launch {
            repository.saveRule(rule)
            _statusMessage.value = "Saved rule edits for ${rule.customName}."
        }
    }

    fun resetStrategyRule(strategyId: String) {
        viewModelScope.launch {
            repository.resetRule(strategyId)
            _statusMessage.value = "Reset strategy rules to defaults."
        }
    }

    fun runSingleBacktest(strategyId: String, datasetId: String = _selectedDatasetId.value) {
        val strat = StrategyRegistry.getById(strategyId) ?: return
        viewModelScope.launch {
            val ds = repository.loadDataset(datasetId)
            if (ds == null) {
                _statusMessage.value = "Selected dataset not found."
                return@launch
            }
            val cfg = settings.value
            val rule = effectiveRule(strategyId)
            val result = withContext(Dispatchers.Default) {
                BacktestEngine.runBacktest(strat, ds, cfg.backtestConfig, cfg.regimeConfig, rule)
            }
            repository.saveBacktestResult(result)
            _comparisonRunIds.value = (_comparisonRunIds.value + result.runId)
            _statusMessage.value = if (result.isTestable) {
                "${result.strategyName} on ${ds.symbol} (${ds.timeframe.code}): ${result.totalTrades} trades, PF ${"%.2f".format(result.profitFactor)}"
            } else {
                result.notTestableReason ?: "Strategy not testable on ${ds.symbol}"
            }
        }
    }

    fun runBatchBacktest(
        strategyIds: List<String> = _batchSelectedStrategyIds.value.toList(),
        datasetId: String = _selectedDatasetId.value,
        title: String = "Batch Backtest (${strategyIds.size} strategies)"
    ) {
        if (strategyIds.isEmpty()) {
            _statusMessage.value = "Select at least 1 strategy to backtest."
            return
        }
        batchJobCoroutine?.cancel()
        pauseRequested = false
        cancelRequested = false
        batchJobCoroutine = viewModelScope.launch {
            runStrategiesInternal(title, strategyIds, datasetId, 0, null)
        }
    }

    fun runAllStrategies() {
        runBatchBacktest(
            strategyIds = allStrategies.map { it.id },
            datasetId = _selectedDatasetId.value,
            title = "All-Strategy Discovery (${allStrategies.size})"
        )
    }

    fun pauseActiveJob() {
        pauseRequested = true
    }

    fun cancelActiveJob() {
        cancelRequested = true
    }

    fun resumeSavedJob() {
        val job = _activeJob.value ?: return
        if (job.status != JobStatus.PAUSED) return
        pauseRequested = false
        cancelRequested = false
        batchJobCoroutine?.cancel()
        batchJobCoroutine = viewModelScope.launch {
            runStrategiesInternal(
                title = job.title,
                strategyIds = job.strategyIds,
                datasetId = job.datasetId,
                startIndex = job.completedStrategies,
                existingJobId = job.jobId
            )
        }
    }

    private suspend fun runStrategiesInternal(
        title: String,
        strategyIds: List<String>,
        datasetId: String,
        startIndex: Int,
        existingJobId: String?
    ) {
        val ds = repository.loadDataset(datasetId) ?: return
        val cfg = settings.value
        val jobId = existingJobId ?: UUID.randomUUID().toString()
        val rulesMap = editedRules.value
        val collected = mutableListOf<BacktestResult>()

        for (idx in startIndex until strategyIds.size) {
            if (cancelRequested) {
                val cancelled = BacktestJobProgress(
                    jobId = jobId,
                    title = title,
                    status = JobStatus.CANCELLED,
                    completedStrategies = idx,
                    totalStrategies = strategyIds.size,
                    currentStrategyName = "Cancelled",
                    datasetId = datasetId,
                    strategyIds = strategyIds,
                    updatedAtMs = System.currentTimeMillis()
                )
                _activeJob.value = cancelled
                repository.saveJobProgress(cancelled)
                return
            }
            if (pauseRequested) {
                if (collected.isNotEmpty()) repository.saveBacktestResults(collected)
                val paused = BacktestJobProgress(
                    jobId = jobId,
                    title = title,
                    status = JobStatus.PAUSED,
                    completedStrategies = idx,
                    totalStrategies = strategyIds.size,
                    currentStrategyName = StrategyRegistry.getById(strategyIds[idx])?.name ?: "",
                    datasetId = datasetId,
                    strategyIds = strategyIds,
                    updatedAtMs = System.currentTimeMillis()
                )
                _activeJob.value = paused
                repository.saveJobProgress(paused)
                _statusMessage.value = "Job paused at $idx/${strategyIds.size}. You can resume anytime."
                return
            }

            val sid = strategyIds[idx]
            val strat = StrategyRegistry.getById(sid) ?: continue
            val progress = BacktestJobProgress(
                jobId = jobId,
                title = title,
                status = JobStatus.RUNNING,
                completedStrategies = idx,
                totalStrategies = strategyIds.size,
                currentStrategyName = strat.name,
                datasetId = datasetId,
                strategyIds = strategyIds,
                updatedAtMs = System.currentTimeMillis()
            )
            _activeJob.value = progress

            val rule = rulesMap[sid] ?: strat.toDefaultEditableRule()
            val res = withContext(Dispatchers.Default) {
                BacktestEngine.runBacktest(strat, ds, cfg.backtestConfig, cfg.regimeConfig, rule)
            }
            collected.add(res)

            // Flush periodically in batches of 10 so partial progress is durable
            if (collected.size >= 10) {
                repository.saveBacktestResults(collected.toList())
                collected.clear()
            }
        }

        if (collected.isNotEmpty()) {
            repository.saveBacktestResults(collected)
        }

        val done = BacktestJobProgress(
            jobId = jobId,
            title = title,
            status = JobStatus.COMPLETED,
            completedStrategies = strategyIds.size,
            totalStrategies = strategyIds.size,
            currentStrategyName = "Done",
            datasetId = datasetId,
            strategyIds = strategyIds,
            updatedAtMs = System.currentTimeMillis()
        )
        _activeJob.value = done
        repository.saveJobProgress(done)
        _statusMessage.value = "Completed $title on ${ds.symbol} (${ds.timeframe.code})."
    }

    fun runMultiTimeframeDiscovery(strategyId: String) {
        val strat = StrategyRegistry.getById(strategyId) ?: return
        viewModelScope.launch {
            val allDs = datasets.value
            val cfg = settings.value
            val rule = effectiveRule(strategyId)
            val results = mutableListOf<BacktestResult>()
            for (dsEntity in allDs) {
                val ds = repository.loadDataset(dsEntity.id) ?: continue
                val res = withContext(Dispatchers.Default) {
                    BacktestEngine.runBacktest(strat, ds, cfg.backtestConfig, cfg.regimeConfig, rule)
                }
                results.add(res)
            }
            repository.saveBacktestResults(results)
            _statusMessage.value = "Tested ${strat.name} across ${results.size} datasets & timeframes."
        }
    }

    fun importCsv(
        uri: Uri,
        name: String,
        symbol: String,
        assetClass: AssetClass,
        timeframe: Timeframe
    ) {
        viewModelScope.launch {
            val res = repository.importCsvFromUri(uri, name, symbol, assetClass, timeframe)
            res.onSuccess { ds ->
                _selectedDatasetId.value = ds.id
                loadDatasetPreview(ds.id)
                _statusMessage.value = "Imported ${ds.symbol} (${ds.candles.size} bars)."
                if (settings.value.autoRerunOnImport) {
                    runBatchBacktest(
                        strategyIds = _batchSelectedStrategyIds.value.toList(),
                        datasetId = ds.id,
                        title = "Auto-Backtest on ${ds.symbol}"
                    )
                }
            }.onFailure { err ->
                _statusMessage.value = "CSV import failed: ${err.localizedMessage}"
            }
        }
    }

    fun deleteDataset(id: String) {
        viewModelScope.launch {
            repository.deleteDataset(id)
            if (_selectedDatasetId.value == id) selectDataset("btc_1h")
        }
    }

    fun runOptimization(strategyId: String, datasetId: String = _selectedDatasetId.value) {
        val strat = StrategyRegistry.getById(strategyId) ?: return
        viewModelScope.launch {
            _isOptimizing.value = true
            val ds = repository.loadDataset(datasetId)
            if (ds == null) {
                _isOptimizing.value = false
                _statusMessage.value = "Dataset not found."
                return@launch
            }
            val cfg = settings.value
            val rule = effectiveRule(strategyId)
            val report = withContext(Dispatchers.Default) {
                OptimizationEngine.optimizeAndValidate(strat, ds, rule, cfg.backtestConfig, cfg.regimeConfig)
            }
            _optimizationReport.value = report
            _isOptimizing.value = false
            _statusMessage.value = "Optimization complete: ${report.allTestedCombos.size} parameter sets tested."
        }
    }

    fun generateAiReport(run: BacktestResult, inSimpleHindi: Boolean) {
        val strat = StrategyRegistry.getById(run.strategyId)
        val relatedRuns = backtestRuns.value.filter { it.strategyId == run.strategyId && it.isTestable }
        val opt = _optimizationReport.value?.takeIf { it.strategyId == run.strategyId }

        viewModelScope.launch {
            aiAnalyst.streamAnalysis(
                strategy = strat,
                primaryResult = run,
                allRunsForStrategy = relatedRuns,
                optimizationReport = opt,
                inSimpleHindi = inSimpleHindi
            ).collect { event ->
                when (event) {
                    is AnalystStreamEvent.Loading -> _aiState.value = AiAnalystUiState.Loading
                    is AnalystStreamEvent.Partial -> _aiState.value = AiAnalystUiState.Streaming(event.markdown)
                    is AnalystStreamEvent.Completed -> {
                        _aiState.value = AiAnalystUiState.Success(event.markdown)
                        repository.saveAiReport(
                            AiReportEntity(
                                id = UUID.randomUUID().toString(),
                                runId = run.runId,
                                strategyId = run.strategyId,
                                strategyName = run.strategyName,
                                datasetSymbol = run.datasetSymbol,
                                timeframeCode = run.timeframe.code,
                                reportMarkdown = event.markdown,
                                createdAtMs = System.currentTimeMillis()
                            )
                        )
                    }
                    is AnalystStreamEvent.Error -> _aiState.value = AiAnalystUiState.Error(event.message)
                }
            }
        }
    }

    fun exportResultsCsv(results: List<BacktestResult>): String =
        repository.exportBacktestResultsCsv(results)

    fun deleteBacktestRun(runId: String) {
        viewModelScope.launch { repository.deleteBacktestRun(runId) }
    }

    fun clearAllBacktestRuns() {
        viewModelScope.launch { repository.clearAllBacktestRuns() }
    }

    fun updateSettings(updated: AppSettings) {
        viewModelScope.launch {
            repository.updateSettings(updated)
            _statusMessage.value = "Settings saved."
        }
    }
}
