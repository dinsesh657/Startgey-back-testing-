package com.example.engine.strategy

import com.example.domain.model.Candle
import com.example.domain.model.DataRequirement
import com.example.domain.model.EditableRuleConfig
import com.example.domain.model.MarketRegime
import com.example.domain.model.StrategyCategory
import com.example.domain.model.StrategySignal
import com.example.domain.model.Timeframe

interface TradingStrategy {
    val id: String
    val name: String
    val category: StrategyCategory
    val description: String
    val entryConditions: String
    val exitConditions: String
    val stopLossRules: String
    val takeProfitRules: String
    val defaultParams: Map<String, Double>
    val defaultStopLossPct: Double
    val defaultTakeProfitPct: Double
    val defaultTrailingAtrMult: Double get() = 0.0
    val requiredData: DataRequirement
    val supportedTimeframes: List<Timeframe>
    val longConditions: String
    val shortConditions: String
    val marketRegimeCompatibility: List<MarketRegime>

    fun toDefaultEditableRule(): EditableRuleConfig = EditableRuleConfig(
        strategyId = id,
        customName = name,
        entryConditions = entryConditions,
        exitConditions = exitConditions,
        stopLossRules = stopLossRules,
        takeProfitRules = takeProfitRules,
        longConditions = longConditions,
        shortConditions = shortConditions,
        params = defaultParams,
        stopLossPct = defaultStopLossPct,
        takeProfitPct = defaultTakeProfitPct,
        trailingAtrMult = defaultTrailingAtrMult,
        allowLong = true,
        allowShort = true,
        supportedTimeframes = supportedTimeframes,
        compatibleRegimes = marketRegimeCompatibility
    )

    /**
     * Generates causal bar-by-bar signals. Implementations MUST NOT read candles[j] for j > i
     * when producing signals[i].
     */
    fun generateSignals(candles: List<Candle>, rule: EditableRuleConfig): List<StrategySignal>
}

class RuleDrivenStrategy(
    override val id: String,
    override val name: String,
    override val category: StrategyCategory,
    override val description: String,
    override val entryConditions: String,
    override val exitConditions: String,
    override val stopLossRules: String,
    override val takeProfitRules: String,
    override val defaultParams: Map<String, Double>,
    override val defaultStopLossPct: Double = 2.0,
    override val defaultTakeProfitPct: Double = 4.0,
    override val defaultTrailingAtrMult: Double = 0.0,
    override val requiredData: DataRequirement = DataRequirement.OHLCV,
    override val supportedTimeframes: List<Timeframe> = Timeframe.entries,
    override val longConditions: String,
    override val shortConditions: String,
    override val marketRegimeCompatibility: List<MarketRegime>,
    private val signalGenerator: (List<Candle>, EditableRuleConfig) -> List<StrategySignal>
) : TradingStrategy {
    override fun generateSignals(candles: List<Candle>, rule: EditableRuleConfig): List<StrategySignal> =
        signalGenerator(candles, rule)
}

internal fun EditableRuleConfig.param(key: String, fallback: Double): Double =
    params[key] ?: fallback

internal fun EditableRuleConfig.intParam(key: String, fallback: Int): Int =
    (params[key] ?: fallback.toDouble()).toInt().coerceAtLeast(1)
