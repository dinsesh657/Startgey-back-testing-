package com.example.ai

import android.util.Log
import com.example.domain.model.BacktestResult
import com.example.domain.model.OptimizationReport
import com.example.engine.strategy.TradingStrategy
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout

private const val TAG = "AiStrategyAnalyst"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

sealed interface AnalystStreamEvent {
    data object Loading : AnalystStreamEvent
    data class Partial(val markdown: String) : AnalystStreamEvent
    data class Completed(val markdown: String) : AnalystStreamEvent
    data class Error(val message: String) : AnalystStreamEvent
}

class AiStrategyAnalyst {

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content {
                text(
                    "You are a senior quantitative trading researcher and backtesting analyst for DQR Strategy Intelligence. " +
                        "Never make profit guarantees or fabricate metrics. Only interpret the exact empirical backtest evidence provided. " +
                        "Clearly separate: (A) Historical Observations, (B) Hypotheses, and (C) Future Expectations & Next Tests."
                )
            }
        )

    private val primaryModel: GenerativeModel by lazy {
        createModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }

    private val fallbackModel: GenerativeModel by lazy {
        createModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient failure; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    fun streamAnalysis(
        strategy: TradingStrategy?,
        primaryResult: BacktestResult,
        allRunsForStrategy: List<BacktestResult>,
        optimizationReport: OptimizationReport?,
        inSimpleHindi: Boolean = true
    ): Flow<AnalystStreamEvent> = flow {
        emit(AnalystStreamEvent.Loading)
        val prompt = buildEvidencePrompt(
            strategy = strategy,
            result = primaryResult,
            allRuns = allRunsForStrategy,
            opt = optimizationReport,
            inSimpleHindi = inSimpleHindi
        )

        try {
            val fullText = runWithFallback { model ->
                val sb = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        sb.append(delta)
                        emit(AnalystStreamEvent.Partial(sb.toString()))
                    }
                }
                sb.toString()
            }
            if (fullText.isNotBlank()) {
                emit(AnalystStreamEvent.Completed(fullText))
            } else {
                emit(AnalystStreamEvent.Error("AI Analyst returned an empty response. Please retry."))
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI Strategy Analyst timed out", e)
            emit(AnalystStreamEvent.Error("Analysis timed out after failover. Please check connectivity and try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI Strategy Analyst failed", e)
            emit(AnalystStreamEvent.Error(e.localizedMessage ?: "Failed to generate AI strategy report."))
        }
    }

    private fun buildEvidencePrompt(
        strategy: TradingStrategy?,
        result: BacktestResult,
        allRuns: List<BacktestResult>,
        opt: OptimizationReport?,
        inSimpleHindi: Boolean
    ): String {
        val langInstruction = if (inSimpleHindi) {
            "Write the entire report in **simple, clear Hindi (Devanagari script)** while keeping **English trading terminology** " +
                "(such as Profit Factor, Maximum Drawdown, Sharpe Ratio, Sortino Ratio, Win Rate, Expectancy, Slippage, Overfitting, Out-of-Sample, Stop Loss, Take Profit)."
        } else {
            "Write the report in clear, concise institutional English."
        }

        val regimeSummary = result.regimeBreakdown.values
            .filter { it.totalTrades > 0 }
            .joinToString("\n") { rp ->
                "- ${rp.regime.displayName}: Trades=${rp.totalTrades}, WinRate=${"%.1f".format(rp.winRate)}%, NetPnL=${"%.2f".format(rp.netProfit)}, PF=${"%.2f".format(rp.profitFactor)}, Expectancy=${"%.2f".format(rp.expectancy)}"
            }.ifBlank { "No regime breakdown available." }

        val sessionSummary = result.sessionBreakdown.values
            .filter { it.totalTrades > 0 }
            .joinToString("\n") { sp ->
                "- ${sp.session.displayName}: Trades=${sp.totalTrades}, WinRate=${"%.1f".format(sp.winRate)}%, NetPnL=${"%.2f".format(sp.netProfit)}, PF=${"%.2f".format(sp.profitFactor)}"
            }.ifBlank { "No session breakdown available." }

        val crossRunsSummary = allRuns.take(10).joinToString("\n") { r ->
            "- ${r.datasetSymbol} (${r.timeframe.code}): Trades=${r.totalTrades}, Net=${"%.2f".format(r.netProfitPct)}%, PF=${"%.2f".format(r.profitFactor)}, DD=${"%.2f".format(r.maxDrawdownPct)}%, Sharpe=${"%.2f".format(r.sharpeRatio)}"
        }.ifBlank { "Only 1 dataset/timeframe tested so far." }

        val optSummary = if (opt != null) {
            "Overfitting Score: ${"%.1f".format(opt.overfittingScore)}/100 (LikelyOverfitted=${opt.isLikelyOverfitted}). " +
                "Diagnosis: ${opt.overfittingDiagnosis}. " +
                "Validation Best PF=${"%.2f".format(opt.bestValidationCombo?.validationProfitFactor ?: 0.0)}, " +
                "Final OOS Test PF=${"%.2f".format(opt.finalTestResult?.profitFactor ?: 0.0)}, " +
                "Final OOS Sharpe=${"%.2f".format(opt.finalTestResult?.sharpeRatio ?: 0.0)}, " +
                "Walk-Forward Folds=${opt.walkForwardFolds.size}."
        } else {
            "Walk-forward / Grid optimization has not yet been run for this strategy."
        }

        return """
$langInstruction

Analyze ONLY the following real backtest evidence for **${result.strategyName}** (${result.category.displayName}):
Strategy Description: ${strategy?.description ?: result.strategyName}
Entry Rule: ${strategy?.entryConditions ?: "See rule configuration"}
Exit Rule: ${strategy?.exitConditions ?: "See rule configuration"}
Primary Run: Symbol=${result.datasetSymbol} (${result.assetClass.displayName}), Timeframe=${result.timeframe.displayName}
Initial Capital: ${"%.2f".format(result.initialCapital)} | Final Equity: ${"%.2f".format(result.finalEquity)}
Total Trades: ${result.totalTrades} (Wins=${result.winningTrades}, Losses=${result.losingTrades}, WinRate=${"%.1f".format(result.winRate)}%)
Net Profit: ${"%.2f".format(result.netProfit)} (${"%.2f".format(result.netProfitPct)}%)
Gross PnL Before Costs: ${"%.2f".format(result.grossPnlBeforeCosts)} | Total Transaction Costs (Commission+Slippage+Spread+Funding): ${"%.2f".format(result.totalCosts)} | Survives Costs: ${result.survivesTransactionCosts}
Profit Factor: ${"%.2f".format(result.profitFactor)} | Expectancy/Trade: ${"%.2f".format(result.expectancy)} | Avg Risk:Reward: ${"%.2f".format(result.averageRiskReward)}
Max Drawdown: ${"%.2f".format(result.maxDrawdownPct)}% | Sharpe: ${"%.2f".format(result.sharpeRatio)} | Sortino: ${"%.2f".format(result.sortinoRatio)}
Consecutive Wins: ${result.consecutiveWins} | Consecutive Losses: ${result.consecutiveLosses} | Avg Holding Hours: ${"%.1f".format(result.averageHoldingHours)}h

Market Condition Breakdown:
$regimeSummary

Trading Session Breakdown:
$sessionSummary

Cross-Timeframe / Cross-Asset Evidence:
$crossRunsSummary

Optimization & Overfitting Evidence:
$optSummary

Answer ALL 12 questions in numbered sections (1 to 12) clearly:
1. What does this strategy do? (यह strategy क्या करती है?)
2. What is its actual historical performance?
3. Which market conditions produce the best results?
4. Which market conditions produce losses?
5. Which timeframe is most suitable?
6. Which instrument performs best?
7. Which trading session performs best?
8. What are the main weaknesses?
9. Is the strategy overfitted?
10. Is the sample size sufficient?
11. Does the strategy survive transaction costs?
12. What should be tested next?

At the end, include 3 clearly labeled bullet blocks:
- **Historical Observations** (what the numbers proved)
- **Hypotheses** (possible market microstructure reasons)
- **Future Expectations & Next Tests** (disciplined next validation steps, with NO guaranteed profit claims).
""".trimIndent()
    }
}
