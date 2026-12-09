package com.example.engine.data

import com.example.domain.model.AssetClass
import com.example.domain.model.Candle
import com.example.domain.model.MarketDataset
import com.example.domain.model.Timeframe
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

data class CsvParseSummary(
    val candles: List<Candle>,
    val skippedRows: Int,
    val detectedColumns: List<String>
)

object CsvMarketDataParser {

    fun parseCsv(inputStream: InputStream): CsvParseSummary {
        val reader = BufferedReader(InputStreamReader(inputStream))
        val lines = reader.readLines().filter { it.isNotBlank() }
        if (lines.isEmpty()) return CsvParseSummary(emptyList(), 0, emptyList())

        val firstParts = lines.first().split(',', ';', '\t').map { it.trim().lowercase() }
        val hasHeader = firstParts.any {
            it in setOf("timestamp", "time", "date", "datetime", "open", "high", "low", "close", "volume")
        }

        val colMap = mutableMapOf<String, Int>()
        val dataLines: List<String>
        if (hasHeader) {
            firstParts.forEachIndexed { idx, col -> colMap[col] = idx }
            dataLines = lines.drop(1)
        } else {
            colMap["timestamp"] = 0
            colMap["open"] = 1
            colMap["high"] = 2
            colMap["low"] = 3
            colMap["close"] = 4
            colMap["volume"] = 5
            dataLines = lines
        }

        val tsIdx = findCol(colMap, "timestamp", "time", "date", "datetime", "unix") ?: 0
        val oIdx = findCol(colMap, "open", "o") ?: 1
        val hIdx = findCol(colMap, "high", "h") ?: 2
        val lIdx = findCol(colMap, "low", "l") ?: 3
        val cIdx = findCol(colMap, "close", "c", "adj close") ?: 4
        val vIdx = findCol(colMap, "volume", "vol", "v")
        val bidVolIdx = findCol(colMap, "bid_volume", "bidvol", "bid_vol")
        val askVolIdx = findCol(colMap, "ask_volume", "askvol", "ask_vol")
        val deltaIdx = findCol(colMap, "delta", "orderflow_delta")
        val fpIdx = findCol(colMap, "footprint_imbalance", "footprint")
        val obIdx = findCol(colMap, "order_book_imbalance", "ob_imbalance")
        val ivIdx = findCol(colMap, "implied_vol", "iv")
        val optDeltaIdx = findCol(colMap, "option_delta", "opt_delta")

        val candles = ArrayList<Candle>(dataLines.size)
        var skipped = 0
        for (line in dataLines) {
            val parts = line.split(',', ';', '\t').map { it.trim() }
            if (parts.size < 5) {
                skipped++
                continue
            }
            val ts = parseTimestampMs(parts.getOrNull(tsIdx).orEmpty())
            val open = parts.getOrNull(oIdx)?.toDoubleOrNull()
            val high = parts.getOrNull(hIdx)?.toDoubleOrNull()
            val low = parts.getOrNull(lIdx)?.toDoubleOrNull()
            val close = parts.getOrNull(cIdx)?.toDoubleOrNull()
            if (ts == null || open == null || high == null || low == null || close == null ||
                open <= 0.0 || high <= 0.0 || low <= 0.0 || close <= 0.0
            ) {
                skipped++
                continue
            }
            val vol = vIdx?.let { parts.getOrNull(it)?.toDoubleOrNull() } ?: 0.0
            candles.add(
                Candle(
                    timestampMs = ts,
                    open = open,
                    high = maxOf(high, open, close),
                    low = minOf(low, open, close),
                    close = close,
                    volume = vol.coerceAtLeast(0.0),
                    bidVolume = bidVolIdx?.let { parts.getOrNull(it)?.toDoubleOrNull() },
                    askVolume = askVolIdx?.let { parts.getOrNull(it)?.toDoubleOrNull() },
                    delta = deltaIdx?.let { parts.getOrNull(it)?.toDoubleOrNull() },
                    footprintImbalance = fpIdx?.let { parts.getOrNull(it)?.toDoubleOrNull() },
                    orderBookImbalance = obIdx?.let { parts.getOrNull(it)?.toDoubleOrNull() },
                    impliedVol = ivIdx?.let { parts.getOrNull(it)?.toDoubleOrNull() },
                    optionDelta = optDeltaIdx?.let { parts.getOrNull(it)?.toDoubleOrNull() }
                )
            )
        }

        // Chronological sort & duplicate timestamp removal to prevent look-ahead / time-travel issues
        val sorted = candles
            .sortedBy { it.timestampMs }
            .distinctBy { it.timestampMs }

        return CsvParseSummary(
            candles = sorted,
            skippedRows = skipped,
            detectedColumns = firstParts
        )
    }

    fun toCsvString(candles: List<Candle>): String {
        val sb = StringBuilder()
        sb.append("Timestamp,Open,High,Low,Close,Volume")
        val hasDelta = candles.any { it.delta != null }
        val hasBidAsk = candles.any { it.bidVolume != null && it.askVolume != null }
        val hasFp = candles.any { it.footprintImbalance != null }
        val hasOb = candles.any { it.orderBookImbalance != null }
        val hasOpt = candles.any { it.impliedVol != null && it.optionDelta != null }
        if (hasBidAsk) sb.append(",Bid_Volume,Ask_Volume")
        if (hasDelta) sb.append(",Delta")
        if (hasFp) sb.append(",Footprint_Imbalance")
        if (hasOb) sb.append(",Order_Book_Imbalance")
        if (hasOpt) sb.append(",Implied_Vol,Option_Delta")
        sb.append('\n')
        for (c in candles) {
            sb.append("${c.timestampMs},${c.open},${c.high},${c.low},${c.close},${c.volume}")
            if (hasBidAsk) sb.append(",${c.bidVolume ?: ""},${c.askVolume ?: ""}")
            if (hasDelta) sb.append(",${c.delta ?: ""}")
            if (hasFp) sb.append(",${c.footprintImbalance ?: ""}")
            if (hasOb) sb.append(",${c.orderBookImbalance ?: ""}")
            if (hasOpt) sb.append(",${c.impliedVol ?: ""},${c.optionDelta ?: ""}")
            sb.append('\n')
        }
        return sb.toString()
    }

    fun buildDataset(
        id: String,
        name: String,
        symbol: String,
        assetClass: AssetClass,
        timeframe: Timeframe,
        source: String,
        candles: List<Candle>,
        isBundled: Boolean = false
    ): MarketDataset = MarketDataset(
        id = id,
        name = name,
        symbol = symbol,
        assetClass = assetClass,
        timeframe = timeframe,
        source = source,
        candles = candles,
        isBundled = isBundled
    )

    private fun findCol(map: Map<String, Int>, vararg candidates: String): Int? {
        for (c in candidates) {
            map[c]?.let { return it }
        }
        return null
    }

    fun parseTimestampMs(raw: String): Long? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        trimmed.toLongOrNull()?.let { num ->
            return if (num < 10_000_000_000L) num * 1000L else num
        }
        return try {
            Instant.parse(trimmed).toEpochMilli()
        } catch (_: Exception) {
            try {
                LocalDateTime.parse(trimmed.replace(' ', 'T'), DateTimeFormatter.ISO_LOCAL_DATE_TIME)
                    .toInstant(ZoneOffset.UTC)
                    .toEpochMilli()
            } catch (_: Exception) {
                try {
                    LocalDate.parse(trimmed, DateTimeFormatter.ISO_LOCAL_DATE)
                        .atStartOfDay()
                        .toInstant(ZoneOffset.UTC)
                        .toEpochMilli()
                } catch (_: Exception) {
                    null
                }
            }
        }
    }
}
