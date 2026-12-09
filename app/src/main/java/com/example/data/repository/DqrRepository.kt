package com.example.data.repository

import android.content.Context
import android.net.Uri
import com.example.data.local.AiReportEntity
import com.example.data.local.AppSettings
import com.example.data.local.BacktestJobEntity
import com.example.data.local.BacktestRunEntity
import com.example.data.local.DatasetEntity
import com.example.data.local.DqrDatabase
import com.example.data.local.SettingsDataStore
import com.example.data.local.StrategyRuleEntity
import com.example.domain.model.AssetClass
import com.example.domain.model.BacktestJobProgress
import com.example.domain.model.BacktestResult
import com.example.domain.model.Candle
import com.example.domain.model.EditableRuleConfig
import com.example.domain.model.EquityPoint
import com.example.domain.model.ExitReason
import com.example.domain.model.JobStatus
import com.example.domain.model.MarketDataset
import com.example.domain.model.MarketRegime
import com.example.domain.model.RegimePerformance
import com.example.domain.model.SessionPerformance
import com.example.domain.model.StrategyCategory
import com.example.domain.model.Timeframe
import com.example.domain.model.TradeDirection
import com.example.domain.model.TradeRecord
import com.example.domain.model.TradingSession
import com.example.engine.data.BundledMarketDatasets
import com.example.engine.data.CsvMarketDataParser
import com.example.engine.strategy.StrategyRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

class DqrRepository(
    private val context: Context,
    private val db: DqrDatabase = DqrDatabase.getInstance(context),
    private val settingsStore: SettingsDataStore = SettingsDataStore(context)
) {
    private val datasetDir: File by lazy {
        File(context.filesDir, "datasets").apply { mkdirs() }
    }

    val settingsFlow: Flow<AppSettings> = settingsStore.settingsFlow

    val datasetsFlow: Flow<List<DatasetEntity>> = db.datasetDao().observeAll()

    val rulesFlow: Flow<Map<String, EditableRuleConfig>> = db.strategyRuleDao().observeAll().map { list ->
        list.associate { it.strategyId to it.toDomain() }
    }

    val backtestRunsFlow: Flow<List<BacktestResult>> = db.backtestRunDao().observeAll().map { list ->
        list.map { it.toDomain() }
    }

    val jobsFlow: Flow<List<BacktestJobProgress>> = db.backtestJobDao().observeAll().map { list ->
        list.map { it.toDomain() }
    }

    val aiReportsFlow: Flow<List<AiReportEntity>> = db.aiReportDao().observeAll()

    suspend fun ensureBundledDatasetsInitialized() = withContext(Dispatchers.IO) {
        val existing = db.datasetDao().getAllOnce().map { it.id }.toSet()
        for (spec in BundledMarketDatasets.specs) {
            if (spec.id !in existing) {
                val candles = BundledMarketDatasets.generateCandles(spec)
                val file = File(datasetDir, "${spec.id}.csv")
                file.writeText(CsvMarketDataParser.toCsvString(candles))
                val ds = CsvMarketDataParser.buildDataset(
                    id = spec.id,
                    name = spec.name,
                    symbol = spec.symbol,
                    assetClass = spec.assetClass,
                    timeframe = spec.timeframe,
                    source = "DQR Archive CSV",
                    candles = candles,
                    isBundled = true
                )
                db.datasetDao().upsert(ds.toEntity(file.absolutePath))
            }
        }
    }

    suspend fun loadDataset(datasetId: String): MarketDataset? = withContext(Dispatchers.IO) {
        val entity = db.datasetDao().getById(datasetId) ?: return@withContext null
        val file = File(entity.filePath)
        val candles = if (file.exists()) {
            file.inputStream().use { CsvMarketDataParser.parseCsv(it).candles }
        } else {
            BundledMarketDatasets.specs.firstOrNull { it.id == datasetId }?.let {
                BundledMarketDatasets.generateCandles(it)
            } ?: emptyList()
        }
        MarketDataset(
            id = entity.id,
            name = entity.name,
            symbol = entity.symbol,
            assetClass = runCatching { AssetClass.valueOf(entity.assetClassName) }.getOrDefault(AssetClass.CRYPTO),
            timeframe = Timeframe.fromCode(entity.timeframeCode),
            source = entity.source,
            candles = candles,
            isBundled = entity.isBundled
        )
    }

    suspend fun importCsvFromUri(
        uri: Uri,
        name: String,
        symbol: String,
        assetClass: AssetClass,
        timeframe: Timeframe
    ): Result<MarketDataset> = withContext(Dispatchers.IO) {
        runCatching {
            val stream = context.contentResolver.openInputStream(uri)
                ?: throw IllegalStateException("Unable to open selected CSV file.")
            val summary = stream.use { CsvMarketDataParser.parseCsv(it) }
            if (summary.candles.isEmpty()) {
                throw IllegalArgumentException("No valid OHLC rows found. Expected Timestamp, Open, High, Low, Close, Volume.")
            }
            val id = "csv_${UUID.randomUUID().toString().take(8)}"
            val file = File(datasetDir, "$id.csv")
            file.writeText(CsvMarketDataParser.toCsvString(summary.candles))
            val ds = MarketDataset(
                id = id,
                name = name.ifBlank { "$symbol (${timeframe.code})" },
                symbol = symbol.uppercase().ifBlank { "CUSTOM" },
                assetClass = assetClass,
                timeframe = timeframe,
                source = "Imported CSV (${summary.candles.size} bars, ${summary.skippedRows} skipped)",
                candles = summary.candles,
                isBundled = false
            )
            db.datasetDao().upsert(ds.toEntity(file.absolutePath))
            ds
        }
    }

    suspend fun deleteDataset(id: String) = withContext(Dispatchers.IO) {
        val entity = db.datasetDao().getById(id)
        if (entity != null && !entity.isBundled) {
            File(entity.filePath).delete()
            db.datasetDao().deleteById(id)
        }
    }

    suspend fun saveRule(rule: EditableRuleConfig) = withContext(Dispatchers.IO) {
        db.strategyRuleDao().upsert(rule.toEntity())
    }

    suspend fun resetRule(strategyId: String) = withContext(Dispatchers.IO) {
        db.strategyRuleDao().deleteById(strategyId)
    }

    suspend fun saveBacktestResults(results: List<BacktestResult>) = withContext(Dispatchers.IO) {
        db.backtestRunDao().insertAll(results.map { it.toEntity() })
    }

    suspend fun saveBacktestResult(result: BacktestResult) = withContext(Dispatchers.IO) {
        db.backtestRunDao().insert(result.toEntity())
    }

    suspend fun deleteBacktestRun(runId: String) = withContext(Dispatchers.IO) {
        db.backtestRunDao().deleteById(runId)
    }

    suspend fun clearAllBacktestRuns() = withContext(Dispatchers.IO) {
        db.backtestRunDao().clearAll()
    }

    suspend fun saveJobProgress(job: BacktestJobProgress) = withContext(Dispatchers.IO) {
        db.backtestJobDao().upsert(job.toEntity())
    }

    suspend fun getResumableJob(): BacktestJobProgress? = withContext(Dispatchers.IO) {
        db.backtestJobDao().getActiveOrPausedJob()?.toDomain()
    }

    suspend fun saveAiReport(report: AiReportEntity) = withContext(Dispatchers.IO) {
        db.aiReportDao().insert(report)
    }

    suspend fun updateSettings(settings: AppSettings) {
        settingsStore.updateSettings(settings)
    }

    fun exportBacktestResultsCsv(results: List<BacktestResult>): String {
        val sb = StringBuilder()
        sb.append("Strategy,Category,Symbol,Timeframe,Testable,TotalTrades,WinRatePct,NetProfit,NetProfitPct,ProfitFactor,MaxDrawdownPct,Expectancy,Sharpe,Sortino,TotalCosts,SurvivesCosts,BestCondition,BestSession\n")
        for (r in results) {
            sb.append(
                "\"${r.strategyName}\",\"${r.category.displayName}\",${r.datasetSymbol},${r.timeframe.code},${r.isTestable}," +
                    "${r.totalTrades},${"%.2f".format(r.winRate)},${"%.2f".format(r.netProfit)},${"%.2f".format(r.netProfitPct)}," +
                    "${"%.2f".format(r.profitFactor)},${"%.2f".format(r.maxDrawdownPct)},${"%.2f".format(r.expectancy)}," +
                    "${"%.2f".format(r.sharpeRatio)},${"%.2f".format(r.sortinoRatio)},${"%.2f".format(r.totalCosts)}," +
                    "${r.survivesTransactionCosts},${r.bestCondition?.displayName ?: "N/A"},${r.bestSession?.displayName ?: "N/A"}\n"
            )
        }
        return sb.toString()
    }

    // --- Mappers ---

    private fun MarketDataset.toEntity(filePath: String) = DatasetEntity(
        id = id,
        name = name,
        symbol = symbol,
        assetClassName = assetClass.name,
        timeframeCode = timeframe.code,
        source = source,
        filePath = filePath,
        candleCount = candles.size,
        startTimeMs = candles.firstOrNull()?.timestampMs ?: 0L,
        endTimeMs = candles.lastOrNull()?.timestampMs ?: 0L,
        hasVolume = hasVolume,
        hasOrderFlowDelta = hasOrderFlowDelta,
        hasFootprint = hasFootprint,
        hasOrderBook = hasOrderBook,
        hasOptionsChain = hasOptionsChain,
        isBundled = isBundled,
        createdAtMs = System.currentTimeMillis()
    )

    private fun EditableRuleConfig.toEntity(): StrategyRuleEntity {
        val pJson = JSONObject().apply { params.forEach { (k, v) -> put(k, v) } }.toString()
        return StrategyRuleEntity(
            strategyId = strategyId,
            customName = customName,
            entryConditions = entryConditions,
            exitConditions = exitConditions,
            stopLossRules = stopLossRules,
            takeProfitRules = takeProfitRules,
            longConditions = longConditions,
            shortConditions = shortConditions,
            paramsJson = pJson,
            stopLossPct = stopLossPct,
            takeProfitPct = takeProfitPct,
            trailingAtrMult = trailingAtrMult,
            allowLong = allowLong,
            allowShort = allowShort,
            supportedTimeframesCsv = supportedTimeframes.joinToString(",") { it.code },
            compatibleRegimesCsv = compatibleRegimes.joinToString(",") { it.name },
            updatedAtMs = System.currentTimeMillis()
        )
    }

    private fun StrategyRuleEntity.toDomain(): EditableRuleConfig {
        val pMap = mutableMapOf<String, Double>()
        runCatching {
            val obj = JSONObject(paramsJson)
            obj.keys().forEach { k -> pMap[k] = obj.getDouble(k) }
        }
        val tfs = supportedTimeframesCsv.split(',').filter { it.isNotBlank() }.map { Timeframe.fromCode(it) }
        val regs = compatibleRegimesCsv.split(',').filter { it.isNotBlank() }.mapNotNull {
            runCatching { MarketRegime.valueOf(it) }.getOrNull()
        }
        return EditableRuleConfig(
            strategyId = strategyId,
            customName = customName,
            entryConditions = entryConditions,
            exitConditions = exitConditions,
            stopLossRules = stopLossRules,
            takeProfitRules = takeProfitRules,
            longConditions = longConditions,
            shortConditions = shortConditions,
            params = pMap,
            stopLossPct = stopLossPct,
            takeProfitPct = takeProfitPct,
            trailingAtrMult = trailingAtrMult,
            allowLong = allowLong,
            allowShort = allowShort,
            supportedTimeframes = tfs.ifEmpty { Timeframe.entries },
            compatibleRegimes = regs
        )
    }

    private fun BacktestResult.toEntity(): BacktestRunEntity {
        val root = JSONObject()
        // Downsample equity curve to max 120 points for compact DB footprint
        val step = (equityCurve.size / 120).coerceAtLeast(1)
        val eqArr = JSONArray()
        for (idx in equityCurve.indices step step) {
            val p = equityCurve[idx]
            eqArr.put(JSONObject().apply {
                put("b", p.barIndex)
                put("t", p.timestampMs)
                put("e", p.equity)
                put("d", p.drawdownPct)
                put("r", p.primaryRegime.name)
            })
        }
        root.put("eq", eqArr)

        val regArr = JSONArray()
        regimeBreakdown.values.filter { it.totalTrades > 0 }.forEach { rp ->
            regArr.put(JSONObject().apply {
                put("reg", rp.regime.name)
                put("n", rp.totalTrades)
                put("w", rp.winningTrades)
                put("wr", rp.winRate)
                put("np", rp.netProfit)
                put("gp", rp.grossProfit)
                put("gl", rp.grossLoss)
                put("pf", rp.profitFactor)
                put("ex", rp.expectancy)
                put("dd", rp.maxDrawdownPct)
            })
        }
        root.put("reg", regArr)

        val sesArr = JSONArray()
        sessionBreakdown.values.filter { it.totalTrades > 0 }.forEach { sp ->
            sesArr.put(JSONObject().apply {
                put("s", sp.session.name)
                put("n", sp.totalTrades)
                put("w", sp.winningTrades)
                put("wr", sp.winRate)
                put("np", sp.netProfit)
                put("pf", sp.profitFactor)
                put("ex", sp.expectancy)
            })
        }
        root.put("ses", sesArr)

        val trArr = JSONArray()
        trades.take(150).forEach { t ->
            trArr.put(JSONObject().apply {
                put("id", t.id)
                put("dir", t.direction.name)
                put("eb", t.entryBarIndex)
                put("xb", t.exitBarIndex)
                put("et", t.entryTimeMs)
                put("xt", t.exitTimeMs)
                put("ep", t.entryPrice)
                put("xp", t.exitPrice)
                put("q", t.quantity)
                put("gp", t.grossPnl)
                put("c", t.commissionCost)
                put("sl", t.slippageSpreadCost)
                put("fn", t.fundingCost)
                put("np", t.netPnl)
                put("rp", t.returnPct)
                put("rm", t.rMultiple)
                put("hb", t.holdingBars)
                put("hh", t.holdingHours)
                put("er", t.exitReason.name)
                put("ss", t.entrySession.name)
            })
        }
        root.put("tr", trArr)

        return BacktestRunEntity(
            runId = runId,
            strategyId = strategyId,
            strategyName = strategyName,
            categoryName = category.name,
            datasetId = datasetId,
            datasetSymbol = datasetSymbol,
            assetClassName = assetClass.name,
            timeframeCode = timeframe.code,
            timestampMs = timestampMs,
            isTestable = isTestable,
            notTestableReason = notTestableReason,
            initialCapital = initialCapital,
            finalEquity = finalEquity,
            totalTrades = totalTrades,
            winningTrades = winningTrades,
            losingTrades = losingTrades,
            winRate = winRate,
            netProfit = netProfit,
            netProfitPct = netProfitPct,
            grossProfit = grossProfit,
            grossLoss = grossLoss,
            profitFactor = profitFactor,
            maxDrawdown = maxDrawdown,
            maxDrawdownPct = maxDrawdownPct,
            averageWin = averageWin,
            averageLoss = averageLoss,
            averageRiskReward = averageRiskReward,
            expectancy = expectancy,
            sharpeRatio = sharpeRatio,
            sortinoRatio = sortinoRatio,
            consecutiveWins = consecutiveWins,
            consecutiveLosses = consecutiveLosses,
            averageHoldingBars = averageHoldingBars,
            averageHoldingHours = averageHoldingHours,
            totalCosts = totalCosts,
            grossPnlBeforeCosts = grossPnlBeforeCosts,
            survivesTransactionCosts = survivesTransactionCosts,
            bestConditionName = bestCondition?.name,
            worstConditionName = worstCondition?.name,
            bestSessionName = bestSession?.name,
            detailsJson = root.toString()
        )
    }

    private fun BacktestRunEntity.toDomain(): BacktestResult {
        val eqList = mutableListOf<EquityPoint>()
        val regMap = mutableMapOf<MarketRegime, RegimePerformance>()
        val sesMap = mutableMapOf<TradingSession, SessionPerformance>()
        val trList = mutableListOf<TradeRecord>()
        runCatching {
            val root = JSONObject(detailsJson)
            root.optJSONArray("eq")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    eqList.add(
                        EquityPoint(
                            barIndex = o.getInt("b"),
                            timestampMs = o.getLong("t"),
                            equity = o.getDouble("e"),
                            drawdownPct = o.getDouble("d"),
                            primaryRegime = runCatching { MarketRegime.valueOf(o.getString("r")) }.getOrDefault(MarketRegime.SIDEWAYS_MARKET)
                        )
                    )
                }
            }
            root.optJSONArray("reg")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val reg = MarketRegime.valueOf(o.getString("reg"))
                    regMap[reg] = RegimePerformance(
                        regime = reg,
                        totalTrades = o.getInt("n"),
                        winningTrades = o.getInt("w"),
                        winRate = o.getDouble("wr"),
                        netProfit = o.getDouble("np"),
                        grossProfit = o.getDouble("gp"),
                        grossLoss = o.getDouble("gl"),
                        profitFactor = o.getDouble("pf"),
                        expectancy = o.getDouble("ex"),
                        maxDrawdownPct = o.getDouble("dd")
                    )
                }
            }
            root.optJSONArray("ses")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val ses = TradingSession.valueOf(o.getString("s"))
                    sesMap[ses] = SessionPerformance(
                        session = ses,
                        totalTrades = o.getInt("n"),
                        winningTrades = o.getInt("w"),
                        winRate = o.getDouble("wr"),
                        netProfit = o.getDouble("np"),
                        profitFactor = o.getDouble("pf"),
                        expectancy = o.getDouble("ex")
                    )
                }
            }
            root.optJSONArray("tr")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    trList.add(
                        TradeRecord(
                            id = o.getInt("id"),
                            direction = TradeDirection.valueOf(o.getString("dir")),
                            entryBarIndex = o.getInt("eb"),
                            exitBarIndex = o.getInt("xb"),
                            entryTimeMs = o.getLong("et"),
                            exitTimeMs = o.getLong("xt"),
                            entryPrice = o.getDouble("ep"),
                            exitPrice = o.getDouble("xp"),
                            quantity = o.getDouble("q"),
                            grossPnl = o.getDouble("gp"),
                            commissionCost = o.getDouble("c"),
                            slippageSpreadCost = o.getDouble("sl"),
                            fundingCost = o.getDouble("fn"),
                            netPnl = o.getDouble("np"),
                            returnPct = o.getDouble("rp"),
                            rMultiple = o.getDouble("rm"),
                            holdingBars = o.getInt("hb"),
                            holdingHours = o.getDouble("hh"),
                            exitReason = ExitReason.valueOf(o.getString("er")),
                            entryRegimes = emptySet(),
                            entrySession = runCatching { TradingSession.valueOf(o.getString("ss")) }.getOrDefault(TradingSession.OFF_HOURS)
                        )
                    )
                }
            }
        }
        return BacktestResult(
            runId = runId,
            strategyId = strategyId,
            strategyName = strategyName,
            category = runCatching { StrategyCategory.valueOf(categoryName) }.getOrDefault(StrategyCategory.INDICATOR),
            datasetId = datasetId,
            datasetSymbol = datasetSymbol,
            assetClass = runCatching { AssetClass.valueOf(assetClassName) }.getOrDefault(AssetClass.CRYPTO),
            timeframe = Timeframe.fromCode(timeframeCode),
            timestampMs = timestampMs,
            isTestable = isTestable,
            notTestableReason = notTestableReason,
            initialCapital = initialCapital,
            finalEquity = finalEquity,
            totalTrades = totalTrades,
            winningTrades = winningTrades,
            losingTrades = losingTrades,
            winRate = winRate,
            netProfit = netProfit,
            netProfitPct = netProfitPct,
            grossProfit = grossProfit,
            grossLoss = grossLoss,
            profitFactor = profitFactor,
            maxDrawdown = maxDrawdown,
            maxDrawdownPct = maxDrawdownPct,
            averageWin = averageWin,
            averageLoss = averageLoss,
            averageRiskReward = averageRiskReward,
            expectancy = expectancy,
            sharpeRatio = sharpeRatio,
            sortinoRatio = sortinoRatio,
            consecutiveWins = consecutiveWins,
            consecutiveLosses = consecutiveLosses,
            averageHoldingBars = averageHoldingBars,
            averageHoldingHours = averageHoldingHours,
            totalCosts = totalCosts,
            grossPnlBeforeCosts = grossPnlBeforeCosts,
            survivesTransactionCosts = survivesTransactionCosts,
            bestCondition = bestConditionName?.let { runCatching { MarketRegime.valueOf(it) }.getOrNull() },
            worstCondition = worstConditionName?.let { runCatching { MarketRegime.valueOf(it) }.getOrNull() },
            bestSession = bestSessionName?.let { runCatching { TradingSession.valueOf(it) }.getOrNull() },
            trades = trList,
            equityCurve = eqList,
            regimeBreakdown = regMap,
            sessionBreakdown = sesMap,
            paramsSnapshot = StrategyRegistry.getById(strategyId)?.defaultParams ?: emptyMap()
        )
    }

    private fun BacktestJobProgress.toEntity() = BacktestJobEntity(
        jobId = jobId,
        title = title,
        statusName = status.name,
        completedStrategies = completedStrategies,
        totalStrategies = totalStrategies,
        currentStrategyName = currentStrategyName,
        datasetId = datasetId,
        strategyIdsCsv = strategyIds.joinToString(","),
        updatedAtMs = updatedAtMs
    )

    private fun BacktestJobEntity.toDomain() = BacktestJobProgress(
        jobId = jobId,
        title = title,
        status = runCatching { JobStatus.valueOf(statusName) }.getOrDefault(JobStatus.COMPLETED),
        completedStrategies = completedStrategies,
        totalStrategies = totalStrategies,
        currentStrategyName = currentStrategyName,
        datasetId = datasetId,
        strategyIds = strategyIdsCsv.split(',').filter { it.isNotBlank() },
        updatedAtMs = updatedAtMs
    )
}
