package com.example.engine.strategy

import com.example.domain.model.StrategyCategory

object StrategyRegistry {

    private val customStrategies = mutableListOf<TradingStrategy>()

    private val builtInStrategies: List<TradingStrategy> by lazy {
        PriceActionStrategies.all() +
            IndicatorStrategies.all() +
            SmartMoneyStrategies.all() +
            VolumeOrderFlowStrategies.all() +
            TrendMeanVolSessionStrategies.all() +
            ChartPatternStrategies.all() +
            StatPortfolioOptionsStrategies.all()
    }

    fun allStrategies(): List<TradingStrategy> = builtInStrategies + customStrategies

    fun getById(id: String): TradingStrategy? = allStrategies().firstOrNull { it.id == id }

    fun getByCategory(category: StrategyCategory): List<TradingStrategy> =
        allStrategies().filter { it.category == category }

    fun registerCustomStrategy(strategy: TradingStrategy) {
        if (allStrategies().none { it.id == strategy.id }) {
            customStrategies.add(strategy)
        }
    }
}
