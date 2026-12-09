package com.example.engine.indicators

import com.example.domain.model.Candle
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class MacdResult(
    val macdLine: DoubleArray,
    val signalLine: DoubleArray,
    val histogram: DoubleArray
)

data class BollingerResult(
    val upper: DoubleArray,
    val middle: DoubleArray,
    val lower: DoubleArray,
    val bandWidth: DoubleArray
)

data class AdxResult(
    val adx: DoubleArray,
    val plusDi: DoubleArray,
    val minusDi: DoubleArray
)

data class StochasticResult(
    val k: DoubleArray,
    val d: DoubleArray
)

data class SupertrendResult(
    val line: DoubleArray,
    val isUptrend: BooleanArray
)

data class IchimokuResult(
    val tenkan: DoubleArray,
    val kijun: DoubleArray,
    val senkouA: DoubleArray,
    val senkouB: DoubleArray
)

data class ChannelResult(
    val upper: DoubleArray,
    val middle: DoubleArray,
    val lower: DoubleArray
)

object Indicators {

    fun sma(values: DoubleArray, period: Int): DoubleArray {
        val n = values.size
        val out = DoubleArray(n) { Double.NaN }
        if (period <= 0 || n < period) return out
        var sum = 0.0
        for (i in 0 until n) {
            sum += values[i]
            if (i >= period) sum -= values[i - period]
            if (i >= period - 1) out[i] = sum / period
        }
        return out
    }

    fun ema(values: DoubleArray, period: Int): DoubleArray {
        val n = values.size
        val out = DoubleArray(n) { Double.NaN }
        if (period <= 0 || n < period) return out
        val k = 2.0 / (period + 1.0)
        var seed = 0.0
        for (i in 0 until period) seed += values[i]
        var prev = seed / period
        out[period - 1] = prev
        for (i in period until n) {
            prev = (values[i] - prev) * k + prev
            out[i] = prev
        }
        return out
    }

    fun rsi(closes: DoubleArray, period: Int = 14): DoubleArray {
        val n = closes.size
        val out = DoubleArray(n) { Double.NaN }
        if (period <= 0 || n <= period) return out

        var avgGain = 0.0
        var avgLoss = 0.0
        for (i in 1..period) {
            val change = closes[i] - closes[i - 1]
            if (change > 0) avgGain += change else avgLoss -= change
        }
        avgGain /= period
        avgLoss /= period
        out[period] = if (avgLoss == 0.0) 100.0 else 100.0 - (100.0 / (1.0 + avgGain / avgLoss))

        for (i in (period + 1) until n) {
            val change = closes[i] - closes[i - 1]
            val gain = if (change > 0) change else 0.0
            val loss = if (change < 0) -change else 0.0
            avgGain = ((avgGain * (period - 1)) + gain) / period
            avgLoss = ((avgLoss * (period - 1)) + loss) / period
            out[i] = when {
                avgLoss == 0.0 && avgGain == 0.0 -> 50.0
                avgLoss == 0.0 -> 100.0
                else -> 100.0 - (100.0 / (1.0 + avgGain / avgLoss))
            }
        }
        return out
    }

    fun macd(
        closes: DoubleArray,
        fastPeriod: Int = 12,
        slowPeriod: Int = 26,
        signalPeriod: Int = 9
    ): MacdResult {
        val n = closes.size
        val fast = ema(closes, fastPeriod)
        val slow = ema(closes, slowPeriod)
        val macdLine = DoubleArray(n) { i ->
            if (fast[i].isNaN() || slow[i].isNaN()) Double.NaN else fast[i] - slow[i]
        }
        val validStart = macdLine.indexOfFirst { !it.isNaN() }
        val signalLine = DoubleArray(n) { Double.NaN }
        val histogram = DoubleArray(n) { Double.NaN }
        if (validStart >= 0 && n - validStart >= signalPeriod) {
            val slice = macdLine.copyOfRange(validStart, n)
            val sigSlice = ema(slice, signalPeriod)
            for (j in sigSlice.indices) {
                val idx = validStart + j
                signalLine[idx] = sigSlice[j]
                if (!sigSlice[j].isNaN() && !macdLine[idx].isNaN()) {
                    histogram[idx] = macdLine[idx] - sigSlice[j]
                }
            }
        }
        return MacdResult(macdLine, signalLine, histogram)
    }

    fun bollingerBands(
        closes: DoubleArray,
        period: Int = 20,
        stdDevMult: Double = 2.0
    ): BollingerResult {
        val n = closes.size
        val mid = sma(closes, period)
        val upper = DoubleArray(n) { Double.NaN }
        val lower = DoubleArray(n) { Double.NaN }
        val bw = DoubleArray(n) { Double.NaN }
        if (period <= 1 || n < period) return BollingerResult(upper, mid, lower, bw)

        for (i in (period - 1) until n) {
            val mean = mid[i]
            var sqSum = 0.0
            for (j in (i - period + 1)..i) {
                val diff = closes[j] - mean
                sqSum += diff * diff
            }
            val sd = sqrt(sqSum / period)
            upper[i] = mean + stdDevMult * sd
            lower[i] = mean - stdDevMult * sd
            bw[i] = if (mean != 0.0) (upper[i] - lower[i]) / mean else 0.0
        }
        return BollingerResult(upper, mid, lower, bw)
    }

    fun atr(candles: List<Candle>, period: Int = 14): DoubleArray {
        val n = candles.size
        val out = DoubleArray(n) { Double.NaN }
        if (period <= 0 || n <= period) return out

        val tr = DoubleArray(n)
        tr[0] = candles[0].high - candles[0].low
        for (i in 1 until n) {
            val c = candles[i]
            val prevClose = candles[i - 1].close
            tr[i] = max(c.high - c.low, max(abs(c.high - prevClose), abs(c.low - prevClose)))
        }

        var sum = 0.0
        for (i in 1..period) sum += tr[i]
        var prevAtr = sum / period
        out[period] = prevAtr
        for (i in (period + 1) until n) {
            prevAtr = ((prevAtr * (period - 1)) + tr[i]) / period
            out[i] = prevAtr
        }
        return out
    }

    fun adx(candles: List<Candle>, period: Int = 14): AdxResult {
        val n = candles.size
        val adxArr = DoubleArray(n) { Double.NaN }
        val plusDiArr = DoubleArray(n) { Double.NaN }
        val minusDiArr = DoubleArray(n) { Double.NaN }
        if (period <= 1 || n < period * 2 + 1) return AdxResult(adxArr, plusDiArr, minusDiArr)

        val tr = DoubleArray(n)
        val plusDm = DoubleArray(n)
        val minusDm = DoubleArray(n)
        for (i in 1 until n) {
            val curr = candles[i]
            val prev = candles[i - 1]
            tr[i] = max(curr.high - curr.low, max(abs(curr.high - prev.close), abs(curr.low - prev.close)))
            val upMove = curr.high - prev.high
            val downMove = prev.low - curr.low
            plusDm[i] = if (upMove > downMove && upMove > 0) upMove else 0.0
            minusDm[i] = if (downMove > upMove && downMove > 0) downMove else 0.0
        }

        var smTr = 0.0
        var smPlus = 0.0
        var smMinus = 0.0
        for (i in 1..period) {
            smTr += tr[i]
            smPlus += plusDm[i]
            smMinus += minusDm[i]
        }

        val dx = DoubleArray(n) { Double.NaN }
        for (i in period until n) {
            if (i > period) {
                smTr = smTr - (smTr / period) + tr[i]
                smPlus = smPlus - (smPlus / period) + plusDm[i]
                smMinus = smMinus - (smMinus / period) + minusDm[i]
            }
            if (smTr > 0.0) {
                val pDi = 100.0 * (smPlus / smTr)
                val mDi = 100.0 * (smMinus / smTr)
                plusDiArr[i] = pDi
                minusDiArr[i] = mDi
                val denom = pDi + mDi
                dx[i] = if (denom > 0.0) 100.0 * abs(pDi - mDi) / denom else 0.0
            }
        }

        val startIdx = period * 2 - 1
        if (startIdx < n) {
            var dxSum = 0.0
            var count = 0
            for (i in period..startIdx) {
                if (!dx[i].isNaN()) {
                    dxSum += dx[i]
                    count++
                }
            }
            if (count > 0) {
                var prevAdx = dxSum / count
                adxArr[startIdx] = prevAdx
                for (i in (startIdx + 1) until n) {
                    if (!dx[i].isNaN()) {
                        prevAdx = ((prevAdx * (period - 1)) + dx[i]) / period
                        adxArr[i] = prevAdx
                    }
                }
            }
        }
        return AdxResult(adxArr, plusDiArr, minusDiArr)
    }

    fun stochastic(candles: List<Candle>, kPeriod: Int = 14, dPeriod: Int = 3): StochasticResult {
        val n = candles.size
        val kArr = DoubleArray(n) { Double.NaN }
        if (kPeriod <= 0 || n < kPeriod) return StochasticResult(kArr, DoubleArray(n) { Double.NaN })

        for (i in (kPeriod - 1) until n) {
            var lowest = Double.MAX_VALUE
            var highest = -Double.MAX_VALUE
            for (j in (i - kPeriod + 1)..i) {
                if (candles[j].low < lowest) lowest = candles[j].low
                if (candles[j].high > highest) highest = candles[j].high
            }
            val span = highest - lowest
            kArr[i] = if (span > 0.0) 100.0 * (candles[i].close - lowest) / span else 50.0
        }

        val dArr = DoubleArray(n) { Double.NaN }
        val validStart = kPeriod - 1
        for (i in (validStart + dPeriod - 1) until n) {
            var sum = 0.0
            for (j in (i - dPeriod + 1)..i) sum += kArr[j]
            dArr[i] = sum / dPeriod
        }
        return StochasticResult(kArr, dArr)
    }

    fun supertrend(candles: List<Candle>, period: Int = 10, multiplier: Double = 3.0): SupertrendResult {
        val n = candles.size
        val line = DoubleArray(n) { Double.NaN }
        val isUp = BooleanArray(n) { true }
        val atrArr = atr(candles, period)
        if (n <= period) return SupertrendResult(line, isUp)

        var finalUpper = 0.0
        var finalLower = 0.0
        var up = true
        for (i in period until n) {
            val a = atrArr[i]
            if (a.isNaN()) continue
            val hl2 = (candles[i].high + candles[i].low) * 0.5
            val basicUpper = hl2 + multiplier * a
            val basicLower = hl2 - multiplier * a
            if (i == period) {
                finalUpper = basicUpper
                finalLower = basicLower
                up = candles[i].close >= hl2
            } else {
                val prevClose = candles[i - 1].close
                finalUpper = if (basicUpper < finalUpper || prevClose > finalUpper) basicUpper else finalUpper
                finalLower = if (basicLower > finalLower || prevClose < finalLower) basicLower else finalLower
                up = when {
                    up && candles[i].close < finalLower -> false
                    !up && candles[i].close > finalUpper -> true
                    else -> up
                }
            }
            isUp[i] = up
            line[i] = if (up) finalLower else finalUpper
        }
        return SupertrendResult(line, isUp)
    }

    fun ichimoku(
        candles: List<Candle>,
        tenkanPeriod: Int = 9,
        kijunPeriod: Int = 26,
        senkouBPeriod: Int = 52
    ): IchimokuResult {
        val n = candles.size
        fun midpoint(idx: Int, len: Int): Double {
            if (idx < len - 1) return Double.NaN
            var hi = -Double.MAX_VALUE
            var lo = Double.MAX_VALUE
            for (j in (idx - len + 1)..idx) {
                if (candles[j].high > hi) hi = candles[j].high
                if (candles[j].low < lo) lo = candles[j].low
            }
            return (hi + lo) * 0.5
        }

        val tenkan = DoubleArray(n) { i -> midpoint(i, tenkanPeriod) }
        val kijun = DoubleArray(n) { i -> midpoint(i, kijunPeriod) }
        val senkouA = DoubleArray(n) { Double.NaN }
        val senkouB = DoubleArray(n) { Double.NaN }
        // Causal cloud aligned at current bar using non-future values (26 bars prior)
        for (i in kijunPeriod until n) {
            val pastIdx = i - kijunPeriod
            if (!tenkan[pastIdx].isNaN() && !kijun[pastIdx].isNaN()) {
                senkouA[i] = (tenkan[pastIdx] + kijun[pastIdx]) * 0.5
            }
            val sb = midpoint(pastIdx, senkouBPeriod)
            if (!sb.isNaN()) senkouB[i] = sb
        }
        return IchimokuResult(tenkan, kijun, senkouA, senkouB)
    }

    fun cci(candles: List<Candle>, period: Int = 20): DoubleArray {
        val n = candles.size
        val out = DoubleArray(n) { Double.NaN }
        if (period <= 1 || n < period) return out
        val tp = DoubleArray(n) { i -> (candles[i].high + candles[i].low + candles[i].close) / 3.0 }
        val smaTp = sma(tp, period)
        for (i in (period - 1) until n) {
            val mean = smaTp[i]
            var meanDev = 0.0
            for (j in (i - period + 1)..i) meanDev += abs(tp[j] - mean)
            meanDev /= period
            out[i] = if (meanDev > 0.0) (tp[i] - mean) / (0.015 * meanDev) else 0.0
        }
        return out
    }

    fun parabolicSar(candles: List<Candle>, step: Double = 0.02, maxStep: Double = 0.2): DoubleArray {
        val n = candles.size
        val sar = DoubleArray(n) { Double.NaN }
        if (n < 3) return sar
        var isLong = candles[1].close >= candles[0].close
        var af = step
        var ep = if (isLong) max(candles[0].high, candles[1].high) else min(candles[0].low, candles[1].low)
        var currSar = if (isLong) min(candles[0].low, candles[1].low) else max(candles[0].high, candles[1].high)
        sar[1] = currSar
        for (i in 2 until n) {
            var nextSar = currSar + af * (ep - currSar)
            if (isLong) {
                nextSar = min(nextSar, min(candles[i - 1].low, candles[i - 2].low))
                if (candles[i].low < nextSar) {
                    isLong = false
                    nextSar = ep
                    ep = candles[i].low
                    af = step
                } else {
                    if (candles[i].high > ep) {
                        ep = candles[i].high
                        af = min(af + step, maxStep)
                    }
                }
            } else {
                nextSar = max(nextSar, max(candles[i - 1].high, candles[i - 2].high))
                if (candles[i].high > nextSar) {
                    isLong = true
                    nextSar = ep
                    ep = candles[i].high
                    af = step
                } else {
                    if (candles[i].low < ep) {
                        ep = candles[i].low
                        af = min(af + step, maxStep)
                    }
                }
            }
            currSar = nextSar
            sar[i] = currSar
        }
        return sar
    }

    fun donchian(candles: List<Candle>, period: Int = 20): ChannelResult {
        val n = candles.size
        val upper = DoubleArray(n) { Double.NaN }
        val middle = DoubleArray(n) { Double.NaN }
        val lower = DoubleArray(n) { Double.NaN }
        if (period <= 0 || n < period) return ChannelResult(upper, middle, lower)
        for (i in (period - 1) until n) {
            var hi = -Double.MAX_VALUE
            var lo = Double.MAX_VALUE
            for (j in (i - period + 1)..i) {
                if (candles[j].high > hi) hi = candles[j].high
                if (candles[j].low < lo) lo = candles[j].low
            }
            upper[i] = hi
            lower[i] = lo
            middle[i] = (hi + lo) * 0.5
        }
        return ChannelResult(upper, middle, lower)
    }

    fun keltner(candles: List<Candle>, period: Int = 20, atrMult: Double = 2.0): ChannelResult {
        val closes = DoubleArray(candles.size) { candles[it].close }
        val mid = ema(closes, period)
        val atrArr = atr(candles, period)
        val n = candles.size
        val upper = DoubleArray(n) { Double.NaN }
        val lower = DoubleArray(n) { Double.NaN }
        for (i in 0 until n) {
            if (!mid[i].isNaN() && !atrArr[i].isNaN()) {
                upper[i] = mid[i] + atrMult * atrArr[i]
                lower[i] = mid[i] - atrMult * atrArr[i]
            }
        }
        return ChannelResult(upper, mid, lower)
    }

    fun obv(candles: List<Candle>): DoubleArray {
        val n = candles.size
        val out = DoubleArray(n)
        if (n == 0) return out
        out[0] = candles[0].volume
        for (i in 1 until n) {
            out[i] = when {
                candles[i].close > candles[i - 1].close -> out[i - 1] + candles[i].volume
                candles[i].close < candles[i - 1].close -> out[i - 1] - candles[i].volume
                else -> out[i - 1]
            }
        }
        return out
    }

    fun mfi(candles: List<Candle>, period: Int = 14): DoubleArray {
        val n = candles.size
        val out = DoubleArray(n) { Double.NaN }
        if (period <= 0 || n <= period) return out
        val tp = DoubleArray(n) { i -> (candles[i].high + candles[i].low + candles[i].close) / 3.0 }
        val pos = DoubleArray(n)
        val neg = DoubleArray(n)
        for (i in 1 until n) {
            val mf = tp[i] * candles[i].volume
            if (tp[i] > tp[i - 1]) pos[i] = mf else if (tp[i] < tp[i - 1]) neg[i] = mf
        }
        for (i in period until n) {
            var posSum = 0.0
            var negSum = 0.0
            for (j in (i - period + 1)..i) {
                posSum += pos[j]
                negSum += neg[j]
            }
            out[i] = if (negSum == 0.0) 100.0 else 100.0 - (100.0 / (1.0 + posSum / negSum))
        }
        return out
    }

    fun rollingVwap(candles: List<Candle>, period: Int = 30): DoubleArray {
        val n = candles.size
        val out = DoubleArray(n) { Double.NaN }
        if (n == 0) return out
        for (i in 0 until n) {
            val start = max(0, i - period + 1)
            var pv = 0.0
            var v = 0.0
            for (j in start..i) {
                val tp = (candles[j].high + candles[j].low + candles[j].close) / 3.0
                pv += tp * candles[j].volume
                v += candles[j].volume
            }
            out[i] = if (v > 0.0) pv / v else candles[i].close
        }
        return out
    }

    fun zScore(values: DoubleArray, period: Int = 20): DoubleArray {
        val n = values.size
        val out = DoubleArray(n) { Double.NaN }
        val meanArr = sma(values, period)
        if (period <= 1 || n < period) return out
        for (i in (period - 1) until n) {
            val mean = meanArr[i]
            var sq = 0.0
            for (j in (i - period + 1)..i) {
                val d = values[j] - mean
                sq += d * d
            }
            val sd = sqrt(sq / period)
            out[i] = if (sd > 1e-12) (values[i] - mean) / sd else 0.0
        }
        return out
    }

    fun kalmanFilter(values: DoubleArray, processNoise: Double = 0.01, measurementNoise: Double = 0.25): DoubleArray {
        val n = values.size
        val out = DoubleArray(n)
        if (n == 0) return out
        var x = values[0]
        var p = 1.0
        out[0] = x
        for (i in 1 until n) {
            p += processNoise
            val k = p / (p + measurementNoise)
            x += k * (values[i] - x)
            p *= (1.0 - k)
            out[i] = x
        }
        return out
    }

    fun hurstExponent(closes: DoubleArray, window: Int = 40): DoubleArray {
        val n = closes.size
        val out = DoubleArray(n) { Double.NaN }
        if (window < 16 || n < window) return out
        for (i in (window - 1) until n) {
            val slice = closes.copyOfRange(i - window + 1, i + 1)
            val rets = DoubleArray(slice.size - 1) { j ->
                if (slice[j] > 0.0 && slice[j + 1] > 0.0) ln(slice[j + 1] / slice[j]) else 0.0
            }
            val mean = rets.average()
            var cum = 0.0
            var minC = 0.0
            var maxC = 0.0
            var sq = 0.0
            for (r in rets) {
                val dev = r - mean
                cum += dev
                if (cum < minC) minC = cum
                if (cum > maxC) maxC = cum
                sq += dev * dev
            }
            val range = maxC - minC
            val std = sqrt(sq / rets.size.coerceAtLeast(1))
            out[i] = if (std > 1e-12 && range > 1e-12) {
                (ln(range / std) / ln(rets.size.toDouble())).coerceIn(0.05, 0.95)
            } else 0.5
        }
        return out
    }

    fun fourierCycleSlope(closes: DoubleArray, window: Int = 32): DoubleArray {
        val n = closes.size
        val out = DoubleArray(n) { Double.NaN }
        if (window < 8 || n < window) return out
        for (i in (window - 1) until n) {
            val start = i - window + 1
            val mean = (start..i).sumOf { closes[it] } / window
            // Dominant low-frequency harmonic projection derivative
            var bestAmp = -1.0
            var bestSlope = 0.0
            val maxK = min(6, window / 3)
            for (k in 1..maxK) {
                var re = 0.0
                var im = 0.0
                for (t in 0 until window) {
                    val angle = 2.0 * PI * k * t / window
                    val v = closes[start + t] - mean
                    re += v * cos(angle)
                    im -= v * sin(angle)
                }
                val amp = re * re + im * im
                if (amp > bestAmp) {
                    bestAmp = amp
                    val phase = 2.0 * PI * k * (window - 1) / window
                    val omega = 2.0 * PI * k / window
                    bestSlope = omega * (-re * sin(phase) - im * cos(phase)) / window
                }
            }
            out[i] = bestSlope
        }
        return out
    }

    fun haarWaveletSignal(closes: DoubleArray, window: Int = 16): DoubleArray {
        val n = closes.size
        val out = DoubleArray(n) { Double.NaN }
        if (window < 4 || n < window) return out
        val half = window / 2
        for (i in (window - 1) until n) {
            var early = 0.0
            var recent = 0.0
            for (j in 0 until half) {
                early += closes[i - window + 1 + j]
                recent += closes[i - half + 1 + j]
            }
            early /= half
            recent /= half
            out[i] = if (early != 0.0) (recent - early) / early else 0.0
        }
        return out
    }
}
