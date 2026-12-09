package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "datasets")
data class DatasetEntity(
    @PrimaryKey val id: String,
    val name: String,
    val symbol: String,
    val assetClassName: String,
    val timeframeCode: String,
    val source: String,
    val filePath: String,
    val candleCount: Int,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val hasVolume: Boolean,
    val hasOrderFlowDelta: Boolean,
    val hasFootprint: Boolean,
    val hasOrderBook: Boolean,
    val hasOptionsChain: Boolean,
    val isBundled: Boolean,
    val createdAtMs: Long
)

@Entity(tableName = "strategy_rules")
data class StrategyRuleEntity(
    @PrimaryKey val strategyId: String,
    val customName: String,
    val entryConditions: String,
    val exitConditions: String,
    val stopLossRules: String,
    val takeProfitRules: String,
    val longConditions: String,
    val shortConditions: String,
    val paramsJson: String,
    val stopLossPct: Double,
    val takeProfitPct: Double,
    val trailingAtrMult: Double,
    val allowLong: Boolean,
    val allowShort: Boolean,
    val supportedTimeframesCsv: String,
    val compatibleRegimesCsv: String,
    val updatedAtMs: Long
)

@Entity(tableName = "backtest_runs")
data class BacktestRunEntity(
    @PrimaryKey val runId: String,
    val strategyId: String,
    val strategyName: String,
    val categoryName: String,
    val datasetId: String,
    val datasetSymbol: String,
    val assetClassName: String,
    val timeframeCode: String,
    val timestampMs: Long,
    val isTestable: Boolean,
    val notTestableReason: String?,
    val initialCapital: Double,
    val finalEquity: Double,
    val totalTrades: Int,
    val winningTrades: Int,
    val losingTrades: Int,
    val winRate: Double,
    val netProfit: Double,
    val netProfitPct: Double,
    val grossProfit: Double,
    val grossLoss: Double,
    val profitFactor: Double,
    val maxDrawdown: Double,
    val maxDrawdownPct: Double,
    val averageWin: Double,
    val averageLoss: Double,
    val averageRiskReward: Double,
    val expectancy: Double,
    val sharpeRatio: Double,
    val sortinoRatio: Double,
    val consecutiveWins: Int,
    val consecutiveLosses: Int,
    val averageHoldingBars: Double,
    val averageHoldingHours: Double,
    val totalCosts: Double,
    val grossPnlBeforeCosts: Double,
    val survivesTransactionCosts: Boolean,
    val bestConditionName: String?,
    val worstConditionName: String?,
    val bestSessionName: String?,
    val detailsJson: String
)

@Entity(tableName = "backtest_jobs")
data class BacktestJobEntity(
    @PrimaryKey val jobId: String,
    val title: String,
    val statusName: String,
    val completedStrategies: Int,
    val totalStrategies: Int,
    val currentStrategyName: String,
    val datasetId: String,
    val strategyIdsCsv: String,
    val updatedAtMs: Long
)

@Entity(tableName = "ai_reports")
data class AiReportEntity(
    @PrimaryKey val id: String,
    val runId: String,
    val strategyId: String,
    val strategyName: String,
    val datasetSymbol: String,
    val timeframeCode: String,
    val reportMarkdown: String,
    val createdAtMs: Long
)
