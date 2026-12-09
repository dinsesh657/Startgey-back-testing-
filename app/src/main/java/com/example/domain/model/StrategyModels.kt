package com.example.domain.model

enum class StrategyCategory(val code: String, val displayName: String) {
    PRICE_ACTION("A", "Price Action"),
    INDICATOR("B", "Indicator Strategies"),
    SMART_MONEY_CONCEPTS("C", "Smart Money Concepts"),
    VOLUME_ORDER_FLOW("D", "Volume & Order Flow"),
    TREND_MOMENTUM("E", "Trend & Momentum"),
    MEAN_REVERSION("F", "Mean Reversion"),
    VOLATILITY("G", "Volatility"),
    SESSION("H", "Session Strategies"),
    CHART_PATTERNS("I", "Chart & Candlestick Patterns"),
    ADVANCED_STATISTICAL("J", "Advanced Statistical"),
    PORTFOLIO("K", "Portfolio Strategies"),
    OPTIONS("L", "Options Strategies")
}

enum class TradeDirection {
    LONG,
    SHORT
}

enum class ExitReason(val label: String) {
    SIGNAL_EXIT("Rule Exit"),
    SIGNAL_REVERSE("Signal Reversal"),
    STOP_LOSS("Stop Loss"),
    TAKE_PROFIT("Take Profit"),
    TRAILING_STOP("Trailing Stop"),
    END_OF_DATA("End of Dataset")
}

enum class SignalType {
    NONE,
    ENTER_LONG,
    ENTER_SHORT,
    EXIT_LONG,
    EXIT_SHORT,
    EXIT_ALL
}

data class StrategySignal(
    val type: SignalType = SignalType.NONE,
    val customStopLoss: Double? = null,
    val customTakeProfit: Double? = null,
    val note: String = ""
)

data class EditableRuleConfig(
    val strategyId: String,
    val customName: String,
    val entryConditions: String,
    val exitConditions: String,
    val stopLossRules: String,
    val takeProfitRules: String,
    val longConditions: String,
    val shortConditions: String,
    val params: Map<String, Double>,
    val stopLossPct: Double,
    val takeProfitPct: Double,
    val trailingAtrMult: Double,
    val allowLong: Boolean = true,
    val allowShort: Boolean = true,
    val supportedTimeframes: List<Timeframe>,
    val compatibleRegimes: List<MarketRegime>
)

data class BacktestConfig(
    val initialCapital: Double = 100_000.0,
    val positionSizePct: Double = 25.0,
    val commissionBps: Double = 5.0,
    val slippageBps: Double = 3.0,
    val spreadBps: Double = 2.0,
    val fundingBpsPerDay: Double = 1.5,
    val useStopLossTakeProfit: Boolean = true,
    val allowShorting: Boolean = true
)

data class TradeRecord(
    val id: Int,
    val direction: TradeDirection,
    val entryBarIndex: Int,
    val exitBarIndex: Int,
    val entryTimeMs: Long,
    val exitTimeMs: Long,
    val entryPrice: Double,
    val exitPrice: Double,
    val quantity: Double,
    val grossPnl: Double,
    val commissionCost: Double,
    val slippageSpreadCost: Double,
    val fundingCost: Double,
    val netPnl: Double,
    val returnPct: Double,
    val rMultiple: Double,
    val holdingBars: Int,
    val holdingHours: Double,
    val exitReason: ExitReason,
    val entryRegimes: Set<MarketRegime>,
    val entrySession: TradingSession
)

data class EquityPoint(
    val barIndex: Int,
    val timestampMs: Long,
    val equity: Double,
    val drawdownPct: Double,
    val primaryRegime: MarketRegime
)

data class RegimePerformance(
    val regime: MarketRegime,
    val totalTrades: Int,
    val winningTrades: Int,
    val winRate: Double,
    val netProfit: Double,
    val grossProfit: Double,
    val grossLoss: Double,
    val profitFactor: Double,
    val expectancy: Double,
    val maxDrawdownPct: Double
)

data class SessionPerformance(
    val session: TradingSession,
    val totalTrades: Int,
    val winningTrades: Int,
    val winRate: Double,
    val netProfit: Double,
    val profitFactor: Double,
    val expectancy: Double
)

data class BacktestResult(
    val runId: String,
    val strategyId: String,
    val strategyName: String,
    val category: StrategyCategory,
    val datasetId: String,
    val datasetSymbol: String,
    val assetClass: AssetClass,
    val timeframe: Timeframe,
    val timestampMs: Long,
    val isTestable: Boolean,
    val notTestableReason: String? = null,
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
    val bestCondition: MarketRegime? = null,
    val worstCondition: MarketRegime? = null,
    val bestSession: TradingSession? = null,
    val trades: List<TradeRecord> = emptyList(),
    val equityCurve: List<EquityPoint> = emptyList(),
    val regimeBreakdown: Map<MarketRegime, RegimePerformance> = emptyMap(),
    val sessionBreakdown: Map<TradingSession, SessionPerformance> = emptyMap(),
    val paramsSnapshot: Map<String, Double> = emptyMap()
)

enum class RankingCategory(val displayName: String, val formulaSummary: String) {
    BEST_TREND(
        "Best Trend Strategies",
        "0.30*TrendExpectancy + 0.25*ProfitFactor + 0.20*Sharpe + 0.15*SampleConfidence - 0.10*Drawdown"
    ),
    BEST_SIDEWAYS(
        "Best Sideways Strategies",
        "0.35*SidewaysPF + 0.25*SidewaysWinRate + 0.20*SidewaysExpectancy + 0.20*LowDD"
    ),
    BEST_BREAKOUT(
        "Best Breakout Strategies",
        "0.35*BreakoutPF + 0.25*BreakoutExpectancy + 0.20*Sharpe + 0.20*PayoffRatio"
    ),
    BEST_MEAN_REVERSION(
        "Best Mean Reversion Strategies",
        "0.30*RangePF + 0.25*WinRate + 0.25*Sortino + 0.20*LowDD"
    ),
    BEST_HIGH_VOL(
        "Best High Volatility Strategies",
        "0.35*HighVolPF + 0.25*HighVolExpectancy + 0.20*Sortino + 0.20*SampleConfidence"
    ),
    BEST_LOW_VOL(
        "Best Low Volatility Strategies",
        "0.35*LowVolPF + 0.25*LowVolExpectancy + 0.20*Sharpe + 0.20*LowDD"
    ),
    BEST_INTRADAY(
        "Best Intraday Strategies",
        "0.30*IntradayPF + 0.25*Sharpe + 0.25*CostSurvival + 0.20*LowDD"
    ),
    BEST_SWING(
        "Best Swing Strategies",
        "0.30*SwingPF + 0.25*Expectancy + 0.25*Sortino + 0.20*LowDD"
    ),
    MOST_CONSISTENT(
        "Most Consistent Strategies",
        "0.30*Sharpe + 0.25*Sortino + 0.25*RegimeBreadth + 0.20*SampleConfidence"
    ),
    LOWEST_DRAWDOWN(
        "Lowest Drawdown Strategies",
        "0.45*(1/MaxDD) + 0.25*ProfitFactor + 0.15*Sharpe + 0.15*SampleConfidence"
    )
}

data class RankedStrategyEntry(
    val rank: Int,
    val strategyId: String,
    val strategyName: String,
    val category: StrategyCategory,
    val compositeScore: Double,
    val profitFactor: Double,
    val expectancy: Double,
    val maxDrawdownPct: Double,
    val sharpeRatio: Double,
    val sampleSize: Int,
    val stabilityScore: Double,
    val outOfSampleRetentionPct: Double,
    val survivesCosts: Boolean,
    val bestCondition: MarketRegime?
)

data class ParameterComboResult(
    val params: Map<String, Double>,
    val stopLossPct: Double,
    val takeProfitPct: Double,
    val trainProfitFactor: Double,
    val trainSharpe: Double,
    val validationProfitFactor: Double,
    val validationSharpe: Double,
    val validationNetProfitPct: Double,
    val validationMaxDrawdownPct: Double,
    val totalTrades: Int
)

data class WalkForwardFold(
    val foldIndex: Int,
    val trainBars: IntRange,
    val testBars: IntRange,
    val selectedParams: Map<String, Double>,
    val inSampleProfitFactor: Double,
    val outOfSampleProfitFactor: Double,
    val outOfSampleNetPct: Double,
    val outOfSampleDrawdownPct: Double,
    val outOfSampleTrades: Int
)

data class OptimizationReport(
    val strategyId: String,
    val strategyName: String,
    val datasetId: String,
    val datasetSymbol: String,
    val trainSplitPct: Int,
    val validationSplitPct: Int,
    val finalTestSplitPct: Int,
    val bestValidationCombo: ParameterComboResult?,
    val finalTestResult: BacktestResult?,
    val allTestedCombos: List<ParameterComboResult>,
    val walkForwardFolds: List<WalkForwardFold>,
    val overfittingScore: Double,
    val isLikelyOverfitted: Boolean,
    val overfittingDiagnosis: String,
    val sensitivitySummary: List<Pair<String, Double>>
)

enum class JobStatus(val label: String) {
    QUEUED("Queued"),
    RUNNING("Running"),
    PAUSED("Paused"),
    COMPLETED("Completed"),
    CANCELLED("Cancelled"),
    FAILED("Failed")
}

data class BacktestJobProgress(
    val jobId: String,
    val title: String,
    val status: JobStatus,
    val completedStrategies: Int,
    val totalStrategies: Int,
    val currentStrategyName: String,
    val datasetId: String,
    val strategyIds: List<String>,
    val updatedAtMs: Long
) {
    val progressFraction: Float
        get() = if (totalStrategies <= 0) 0f else (completedStrategies.toFloat() / totalStrategies.toFloat()).coerceIn(0f, 1f)
}
