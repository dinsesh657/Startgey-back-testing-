package com.example

import com.example.domain.model.AssetClass
import com.example.domain.model.BacktestConfig
import com.example.domain.model.Candle
import com.example.domain.model.DataRequirement
import com.example.domain.model.MarketDataset
import com.example.domain.model.MarketRegime
import com.example.domain.model.MarketRegimeConfig
import com.example.domain.model.RankingCategory
import com.example.domain.model.StrategyCategory
import com.example.domain.model.Timeframe
import com.example.engine.analysis.OptimizationEngine
import com.example.engine.analysis.StrategyRanker
import com.example.engine.backtest.BacktestEngine
import com.example.engine.data.BundledMarketDatasets
import com.example.engine.data.CsvMarketDataParser
import com.example.engine.indicators.Indicators
import com.example.engine.regime.MarketConditionClassifier
import com.example.engine.strategy.StrategyRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class BacktestEngineVerificationTest {

    private fun makeSeries(
        closes: List<Double>,
        startMs: Long = 1_760_000_000_000L,
        stepMs: Long = 3_600_000L,
        volume: Double = 1_000.0,
        delta: Double? = null,
        footprint: Double? = null,
        orderBookImb: Double? = null,
        impliedVol: Double? = null,
        optionDelta: Double? = null
    ): List<Candle> {
        return closes.mapIndexed { idx, c ->
            val prev = if (idx == 0) c * 0.999 else closes[idx - 1]
            val hi = maxOf(prev, c) * 1.003
            val lo = minOf(prev, c) * 0.997
            Candle(
                timestampMs = startMs + idx * stepMs,
                open = prev,
                high = hi,
                low = lo,
                close = c,
                volume = volume,
                delta = delta?.let { if (c >= prev) abs(it) else -abs(it) },
                footprintImbalance = footprint?.let { if (c >= prev) it else -it },
                orderBookImbalance = orderBookImb?.let { if (c >= prev) it else -it },
                impliedVol = impliedVol,
                optionDelta = optionDelta
            )
        }
    }

    @Test
    fun `strategy registry loads all 12 categories with unique IDs and non-empty rules`() {
        val all = StrategyRegistry.allStrategies()
        assertTrue("Expected at least 110 strategies, got ${all.size}", all.size >= 110)

        val uniqueIds = all.map { it.id }.toSet()
        assertEquals("Strategy IDs must be unique", all.size, uniqueIds.size)

        val coveredCategories = all.map { it.category }.toSet()
        assertEquals(StrategyCategory.entries.toSet(), coveredCategories)

        all.forEach { strategy ->
            assertTrue(strategy.name.isNotBlank())
            assertTrue(strategy.entryConditions.isNotBlank())
            assertTrue(strategy.exitConditions.isNotBlank())
            assertTrue(strategy.stopLossRules.isNotBlank())
            assertTrue(strategy.takeProfitRules.isNotBlank())
            assertTrue(strategy.marketRegimeCompatibility.isNotEmpty())
        }
    }

    @Test
    fun `ema crossover executes cleanly without lookahead and accounts for transaction costs`() {
        // Construct a clear down-then-strong-up-then-down cycle so EMA(9/21) crosses predictably
        val closes = buildList {
            var p = 100.0
            repeat(35) { p *= 0.995; add(p) }
            repeat(45) { p *= 1.012; add(p) }
            repeat(35) { p *= 0.992; add(p) }
        }
        val dataset = MarketDataset(
            id = "test_ema",
            name = "Test Trend Cycle",
            symbol = "TESTUSD",
            assetClass = AssetClass.CRYPTO,
            timeframe = Timeframe.H1,
            source = "UnitTest",
            candles = makeSeries(closes)
        )
        val emaStrategy = StrategyRegistry.getById("ind_ema_crossover")!!
        val cfg = BacktestConfig(
            initialCapital = 10_000.0,
            commissionBps = 5.0,
            slippageBps = 2.0,
            spreadBps = 2.0,
            positionSizePct = 100.0
        )

        val result = BacktestEngine.runBacktest(emaStrategy, dataset, cfg)
        assertTrue(result.isTestable)
        assertTrue("Expected >= 2 trades, got ${result.totalTrades}", result.totalTrades >= 2)
        assertTrue("Expected positive net profit on strong trend wave, got ${result.netProfit}", result.netProfit > 0.0)
        assertTrue("Total transaction costs must be > 0", result.totalCosts > 0.0)
        assertTrue(
            "Gross PnL before costs must exceed netProfit by roughly totalCosts",
            result.grossPnlBeforeCosts > result.netProfit
        )

        // Zero look-ahead check: signals at bar i must remain identical even if future bars are mutated
        val mutatedCloses = closes.toMutableList()
        mutatedCloses[80] = closes[80] * 3.0 // extreme spike later in series
        val signalsOrig = emaStrategy.generateSignals(dataset.candles, emaStrategy.toDefaultEditableRule())
        val signalsMut = emaStrategy.generateSignals(makeSeries(mutatedCloses), emaStrategy.toDefaultEditableRule())
        for (i in 0 until 80) {
            assertEquals("Signal at bar $i changed due to bar 80 mutation!", signalsOrig[i].type, signalsMut[i].type)
        }
    }

    @Test
    fun `rsi mean reversion captures oversold bounces on oscillating range`() {
        val closes = (0 until 144).map { i ->
            100.0 + 12.0 * sin(i * (2.0 * PI / 36.0))
        }
        val rsiVals = Indicators.rsi(closes.toDoubleArray(), 14)
        assertTrue("Expected RSI <= 30.0 in trough", rsiVals.any { !it.isNaN() && it <= 30.0 })
        assertTrue("Expected RSI >= 70.0 at peak", rsiVals.any { !it.isNaN() && it >= 70.0 })

        val dataset = MarketDataset(
            id = "test_rsi",
            name = "Oscillating Range",
            symbol = "RANGEUSD",
            assetClass = AssetClass.CRYPTO,
            timeframe = Timeframe.H1,
            source = "UnitTest",
            candles = makeSeries(closes)
        )
        val rsiMeanRev = StrategyRegistry.getById("mr_rsi_mean_reversion")!!
        val res = BacktestEngine.runBacktest(
            rsiMeanRev,
            dataset,
            BacktestConfig(initialCapital = 10_000.0, commissionBps = 2.0, slippageBps = 1.0, spreadBps = 1.0)
        )

        assertTrue(res.isTestable)
        assertTrue("RSI Mean Reversion should produce trades on sine wave, got ${res.totalTrades}", res.totalTrades >= 3)
        assertEquals(res.totalTrades, res.winningTrades + res.losingTrades)
    }

    @Test
    fun `donchian breakout enters on causal range breakouts without future leakage`() {
        val closes = buildList {
            repeat(30) { i -> add(100.0 + (i % 3) * 0.2) } // tight box
            repeat(30) { i -> add(102.0 + i * 1.4) }       // upward breakout trend
            repeat(30) { i -> add(143.0 - i * 1.5) }       // downward reversal breakout
        }
        val dataset = MarketDataset(
            id = "test_donchian",
            name = "Breakout Series",
            symbol = "BRKUSD",
            assetClass = AssetClass.CRYPTO,
            timeframe = Timeframe.H1,
            source = "UnitTest",
            candles = makeSeries(closes)
        )
        val donchian = StrategyRegistry.getById("tm_donchian_breakout")!!
        val res = BacktestEngine.runBacktest(donchian, dataset, BacktestConfig())

        assertTrue(res.isTestable)
        assertTrue("Expected Donchian trades >= 2, got ${res.totalTrades}", res.totalTrades >= 2)
        assertTrue("First entry should occur after lookback warm-up (bar 20)", res.trades.first().entryBarIndex >= 20)
    }

    @Test
    fun `strict data gating marks orderflow and options strategies NOT TESTABLE on plain OHLCV`() {
        val closes = (0 until 80).map { 100.0 + it * 0.3 }
        val plainDataset = MarketDataset(
            id = "plain_ohlcv",
            name = "Plain OHLCV",
            symbol = "BTCUSDT",
            assetClass = AssetClass.CRYPTO,
            timeframe = Timeframe.H1,
            source = "UnitTest",
            candles = makeSeries(closes) // no delta, footprint, orderbook, or options fields
        )

        val deltaStrat = StrategyRegistry.allStrategies().first { it.requiredData == DataRequirement.ORDER_FLOW_DELTA }
        val fpStrat = StrategyRegistry.allStrategies().first { it.requiredData == DataRequirement.FOOTPRINT }
        val obStrat = StrategyRegistry.allStrategies().first { it.requiredData == DataRequirement.ORDER_BOOK }
        val optStrat = StrategyRegistry.allStrategies().first { it.requiredData == DataRequirement.OPTIONS_CHAIN }

        listOf(deltaStrat, fpStrat, obStrat, optStrat).forEach { strat ->
            val res = BacktestEngine.runBacktest(strat, plainDataset, BacktestConfig())
            assertFalse("${strat.name} must NOT be testable on plain OHLCV", res.isTestable)
            assertTrue(res.notTestableReason?.startsWith("NOT TESTABLE") == true)
            assertEquals(0, res.totalTrades)
        }

        // Now verify delta strategy DOES run when real delta column is supplied
        val richDataset = plainDataset.copy(
            candles = makeSeries(closes, delta = 250.0)
        )
        val deltaRichRes = BacktestEngine.runBacktest(deltaStrat, richDataset, BacktestConfig())
        assertTrue(deltaRichRes.isTestable)
    }

    @Test
    fun `market condition classifier distinguishes trending vs sideways markets`() {
        val uptrendCloses = (0 until 100).map { 100.0 * Math.pow(1.006, it.toDouble()) }
        val sidewaysCloses = (0 until 100).map { 100.0 + 0.4 * sin(it * 0.6) }

        val upLabels = MarketConditionClassifier.classifySeries(makeSeries(uptrendCloses), MarketRegimeConfig())
        val sideLabels = MarketConditionClassifier.classifySeries(makeSeries(sidewaysCloses), MarketRegimeConfig())

        val tailUp = upLabels.takeLast(30)
        val tailSide = sideLabels.takeLast(30)

        assertTrue(
            "Uptrend tail should include STRONG_UPTREND or WEAK_UPTREND",
            tailUp.any { it.primaryTrendRegime == MarketRegime.STRONG_UPTREND || it.primaryTrendRegime == MarketRegime.WEAK_UPTREND }
        )
        assertTrue(
            "Sideways tail should classify predominantly as SIDEWAYS_MARKET",
            tailSide.count { it.primaryTrendRegime == MarketRegime.SIDEWAYS_MARKET } >= 20
        )
    }

    @Test
    fun `csv parser parses sorted unique timestamps and preserves specialized columns`() {
        val csv = """
            Timestamp,Open,High,Low,Close,Volume,Delta,Order_Book_Imbalance
            2026-10-01T02:00:00Z,101,103,100,102,500,45.0,0.35
            2026-10-01T01:00:00Z,100,102,99,101,420,-20.0,-0.15
            2026-10-01T01:00:00Z,100,102,99,101,420,-20.0,-0.15
        """.trimIndent()

        val summary = CsvMarketDataParser.parseCsv(ByteArrayInputStream(csv.toByteArray()))
        assertEquals(2, summary.candles.size) // sorted + deduplicated
        assertTrue(summary.candles[0].timestampMs < summary.candles[1].timestampMs)
        assertEquals(-20.0, summary.candles[0].delta!!, 1e-6)
        assertEquals(0.35, summary.candles[1].orderBookImbalance!!, 1e-6)
    }

    @Test
    fun `bundled datasets generate cleanly and optimization + ranking pipelines work end-to-end`() {
        val btcSpec = BundledMarketDatasets.specs.first { it.id == "btc_1h" }
        val btcCandles = BundledMarketDatasets.generateCandles(btcSpec)
        assertEquals(btcSpec.barCount, btcCandles.size)

        val dataset = MarketDataset(
            id = btcSpec.id,
            name = btcSpec.name,
            symbol = btcSpec.symbol,
            assetClass = btcSpec.assetClass,
            timeframe = btcSpec.timeframe,
            source = "Bundled",
            candles = btcCandles,
            isBundled = true
        )

        val ema = StrategyRegistry.getById("ind_ema_crossover")!!
        val rsi = StrategyRegistry.getById("mr_rsi_mean_reversion")!!
        val cfg = BacktestConfig()

        val emaRes = BacktestEngine.runBacktest(ema, dataset, cfg)
        val rsiRes = BacktestEngine.runBacktest(rsi, dataset, cfg)
        val ranked = StrategyRanker.rank(listOf(emaRes, rsiRes), RankingCategory.MOST_CONSISTENT)
        assertTrue(ranked.isNotEmpty())
        assertEquals(1, ranked.first().rank)

        val optReport = OptimizationEngine.optimizeAndValidate(
            strategy = ema,
            dataset = dataset,
            baseRule = ema.toDefaultEditableRule(),
            backtestConfig = cfg,
            regimeConfig = MarketRegimeConfig()
        )
        assertEquals(55, optReport.trainSplitPct)
        assertEquals(25, optReport.validationSplitPct)
        assertEquals(20, optReport.finalTestSplitPct)
        assertTrue(optReport.allTestedCombos.isNotEmpty())
        assertTrue(optReport.walkForwardFolds.isNotEmpty())
        assertTrue(optReport.finalTestResult != null)
    }
}
