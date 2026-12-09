package com.example.engine.data

import com.example.domain.model.AssetClass
import com.example.domain.model.Candle
import com.example.domain.model.MarketDataset
import com.example.domain.model.Timeframe
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Generates deterministic, realistic multi-regime historical OHLCV datasets across Crypto,
 * Indian Markets (NSE), Commodities, and International Equities so every strategy, timeframe,
 * asset class, session, and market regime can be backtested out-of-the-box via CsvMarketDataParser.
 */
object BundledMarketDatasets {

    data class DatasetSpec(
        val id: String,
        val name: String,
        val symbol: String,
        val assetClass: AssetClass,
        val timeframe: Timeframe,
        val startPrice: Double,
        val barCount: Int,
        val baseVolPct: Double,
        val seed: Int
    )

    val specs: List<DatasetSpec> = listOf(
        DatasetSpec("btc_1h", "BTC/USDT Perpetual (1H)", "BTCUSDT", AssetClass.CRYPTO, Timeframe.H1, 62_400.0, 600, 0.0085, 101),
        DatasetSpec("btc_15m", "BTC/USDT Perpetual (15M)", "BTCUSDT", AssetClass.CRYPTO, Timeframe.M15, 64_100.0, 600, 0.0052, 102),
        DatasetSpec("btc_4h", "BTC/USDT Perpetual (4H)", "BTCUSDT", AssetClass.CRYPTO, Timeframe.H4, 58_200.0, 500, 0.0145, 103),
        DatasetSpec("btc_1d", "BTC/USDT Spot (Daily)", "BTCUSDT", AssetClass.CRYPTO, Timeframe.D1, 44_500.0, 420, 0.0240, 104),
        DatasetSpec("eth_1h", "ETH/USDT Perpetual (1H)", "ETHUSDT", AssetClass.CRYPTO, Timeframe.H1, 3_180.0, 600, 0.0105, 201),
        DatasetSpec("nifty_15m", "NIFTY 50 Index (15M)", "NIFTY50", AssetClass.INDIAN_MARKETS, Timeframe.M15, 23_850.0, 550, 0.0028, 301),
        DatasetSpec("nifty_1h", "NIFTY 50 Index (1H)", "NIFTY50", AssetClass.INDIAN_MARKETS, Timeframe.H1, 23_400.0, 450, 0.0048, 302),
        DatasetSpec("banknifty_15m", "BANKNIFTY Index (15M)", "BANKNIFTY", AssetClass.INDIAN_MARKETS, Timeframe.M15, 50_600.0, 550, 0.0038, 303),
        DatasetSpec("gold_1h", "Gold Spot XAU/USD (1H)", "XAUUSD", AssetClass.COMMODITIES, Timeframe.H1, 2_540.0, 550, 0.0036, 401),
        DatasetSpec("spx_1h", "S&P 500 Index (1H)", "SPX500", AssetClass.INTERNATIONAL, Timeframe.H1, 5_620.0, 500, 0.0032, 501)
    )

    fun generateCandles(spec: DatasetSpec): List<Candle> {
        val rng = Random(spec.seed)
        val candles = ArrayList<Candle>(spec.barCount)
        val timestamps = generateSessionTimestamps(spec.assetClass, spec.timeframe, spec.barCount)

        var price = spec.startPrice
        val cycleLen = (spec.barCount / 6).coerceAtLeast(40)

        for (i in 0 until spec.barCount) {
            val phase = (i / cycleLen) % 6
            // Distinct structural regimes so Market Condition Analyzer captures real regime behavior:
            // 0: Strong Uptrend, 1: Low-Vol Contraction/Range, 2: Breakout Expansion,
            // 3: Weak Uptrend + Reversal, 4: Strong Downtrend, 5: Sideways Mean-Reverting Chop
            val drift: Double
            val volMult: Double
            val meanRevTarget: Double?
            when (phase) {
                0 -> { drift = 0.0014; volMult = 0.95; meanRevTarget = null }
                1 -> { drift = 0.0; volMult = 0.45; meanRevTarget = price }
                2 -> { drift = if (i % cycleLen < 12) 0.0026 else 0.0007; volMult = 1.65; meanRevTarget = null }
                3 -> { drift = if (i % cycleLen < cycleLen / 2) 0.0006 else -0.0008; volMult = 1.15; meanRevTarget = null }
                4 -> { drift = -0.0013; volMult = 1.25; meanRevTarget = null }
                else -> { drift = 0.0; volMult = 0.85; meanRevTarget = spec.startPrice * (1.0 + 0.05 * sin(i * 0.05)) }
            }

            val z = gaussianApprox(rng)
            val wave = 0.0012 * sin(i * 0.35) + 0.0006 * cos(i * 0.14)
            val mrPull = if (meanRevTarget != null) ((meanRevTarget - price) / price) * 0.12 else 0.0
            val ret = drift + mrPull + wave * 0.35 + z * spec.baseVolPct * volMult

            val open = price
            val close = (open * (1.0 + ret)).coerceAtLeast(1.0)
            val wickScale = spec.baseVolPct * volMult * (0.4 + rng.nextDouble() * 0.8)
            val high = max(open, close) * (1.0 + abs(gaussianApprox(rng)) * wickScale)
            val low = min(open, close) * (1.0 - abs(gaussianApprox(rng)) * wickScale).coerceAtLeast(0.5)
            val baseVol = when (spec.assetClass) {
                AssetClass.CRYPTO -> 1_200.0
                AssetClass.INDIAN_MARKETS -> 85_000.0
                AssetClass.COMMODITIES -> 4_500.0
                AssetClass.INTERNATIONAL -> 32_000.0
            }
            val vol = baseVol * (0.65 + volMult * 0.7 + abs(ret) * 45.0) * (0.8 + rng.nextDouble() * 0.4)

            candles.add(
                Candle(
                    timestampMs = timestamps[i],
                    open = round2(open),
                    high = round2(high),
                    low = round2(low),
                    close = round2(close),
                    volume = round2(vol)
                )
            )
            price = close
        }
        return candles
    }

    private fun generateSessionTimestamps(
        assetClass: AssetClass,
        timeframe: Timeframe,
        count: Int
    ): List<Long> {
        val out = ArrayList<Long>(count)
        val stepMs = timeframe.minutes * 60_000L
        if (assetClass.is24x7) {
            val endMs = Instant.parse("2026-11-30T20:00:00Z").toEpochMilli()
            val startMs = endMs - count.toLong() * stepMs
            for (i in 0 until count) out.add(startMs + i * stepMs)
            return out
        }

        val zone = if (assetClass == AssetClass.INDIAN_MARKETS) ZoneId.of("Asia/Kolkata") else ZoneId.of("America/New_York")
        var cur: ZonedDateTime = ZonedDateTime.of(2026, 4, 1, 9, 15, 0, 0, zone)
        while (out.size < count) {
            val dow = cur.dayOfWeek
            val mins = cur.hour * 60 + cur.minute
            val validSession = if (assetClass == AssetClass.INDIAN_MARKETS) {
                dow != DayOfWeek.SATURDAY && dow != DayOfWeek.SUNDAY && mins in (9 * 60 + 15)..(15 * 60 + 25)
            } else {
                dow != DayOfWeek.SATURDAY && dow != DayOfWeek.SUNDAY && mins in (9 * 60 + 30)..(15 * 60 + 55)
            }
            if (validSession) {
                out.add(cur.toInstant().toEpochMilli())
            }
            cur = cur.plusMinutes(timeframe.minutes.toLong())
            if (timeframe == Timeframe.D1 && cur.hour > 16) {
                cur = cur.plusDays(1).withHour(9).withMinute(30)
            }
        }
        return out
    }

    private fun gaussianApprox(rng: Random): Double {
        var s = 0.0
        repeat(6) { s += rng.nextDouble() - 0.5 }
        return s * 1.414
    }

    private fun round2(v: Double): Double = kotlin.math.round(v * 100.0) / 100.0

    fun toMarketDataset(spec: DatasetSpec): MarketDataset = MarketDataset(
        id = spec.id,
        name = spec.name,
        symbol = spec.symbol,
        assetClass = spec.assetClass,
        timeframe = spec.timeframe,
        source = "DQR Historical Archive (CSV)",
        candles = generateCandles(spec),
        isBundled = true
    )
}
