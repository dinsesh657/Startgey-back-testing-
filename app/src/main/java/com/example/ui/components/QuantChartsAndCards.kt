package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.Candle
import com.example.domain.model.EquityPoint
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.QuantAmber
import com.example.ui.theme.QuantCrimson
import com.example.ui.theme.QuantCyan
import com.example.ui.theme.QuantEmerald
import com.example.ui.theme.QuantMonoTextStyle
import com.example.ui.theme.QuantViolet
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.max
import kotlin.math.min

@Composable
fun QuantSectionHeader(
    title: String,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }
}

@Composable
fun QuantKpiCard(
    label: String,
    value: String,
    delta: String? = null,
    accentColor: Color = QuantCyan,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = SurfaceCard),
        border = BorderStroke(1.dp, OutlineSubtle),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = QuantMonoTextStyle.copy(
                    fontSize = MaterialTheme.typography.titleLarge.fontSize,
                    fontWeight = FontWeight.Bold
                ),
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (delta != null) {
                Text(
                    text = delta,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun StatusPill(
    text: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = color.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.35f)),
        shape = RoundedCornerShape(8.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun EquityCurveChart(
    series: List<Pair<String, List<EquityPoint>>>,
    initialCapital: Double,
    modifier: Modifier = Modifier
) {
    val palette = listOf(QuantCyan, QuantEmerald, QuantViolet, QuantAmber, QuantCrimson)
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = SurfaceCard),
        border = BorderStroke(1.dp, OutlineSubtle),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            if (series.isEmpty() || series.all { it.second.isEmpty() }) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Run a backtest to plot real equity curves.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    series.take(5).forEachIndexed { idx, (label, pts) ->
                        val lastEq = pts.lastOrNull()?.equity ?: initialCapital
                        val pct = if (initialCapital > 0) ((lastEq - initialCapital) / initialCapital) * 100.0 else 0.0
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .background(palette[idx % palette.size], RoundedCornerShape(2.dp))
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "${label.take(14)} (${"%+.1f".format(pct)}%)",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                maxLines = 1
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(170.dp)
                ) {
                    val allValues = series.flatMap { it.second.map { p -> p.equity } } + initialCapital
                    val minV = allValues.minOrNull() ?: 0.0
                    val maxV = allValues.maxOrNull() ?: 1.0
                    val span = (maxV - minV).coerceAtLeast(1.0)
                    val w = size.width
                    val h = size.height

                    // Horizontal reference grid
                    val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                    for (g in 0..3) {
                        val y = h * (g / 3f)
                        drawLine(
                            color = OutlineSubtle.copy(alpha = 0.6f),
                            start = Offset(0f, y),
                            end = Offset(w, y),
                            strokeWidth = 1f
                        )
                    }
                    val baseY = (h - ((initialCapital - minV) / span) * h).toFloat().coerceIn(0f, h)
                    drawLine(
                        color = TextMuted.copy(alpha = 0.7f),
                        start = Offset(0f, baseY),
                        end = Offset(w, baseY),
                        strokeWidth = 1.5f,
                        pathEffect = dash
                    )

                    series.take(5).forEachIndexed { idx, (_, pts) ->
                        if (pts.size < 2) return@forEachIndexed
                        val color = palette[idx % palette.size]
                        val linePath = Path()
                        val fillPath = Path()
                        pts.forEachIndexed { i, pt ->
                            val x = (i.toFloat() / (pts.size - 1)) * w
                            val y = (h - ((pt.equity - minV) / span) * h).toFloat().coerceIn(0f, h)
                            if (i == 0) {
                                linePath.moveTo(x, y)
                                fillPath.moveTo(x, h)
                                fillPath.lineTo(x, y)
                            } else {
                                linePath.lineTo(x, y)
                                fillPath.lineTo(x, y)
                            }
                        }
                        fillPath.lineTo(w, h)
                        fillPath.close()

                        if (idx == 0) {
                            drawPath(
                                path = fillPath,
                                brush = Brush.verticalGradient(
                                    colors = listOf(color.copy(alpha = 0.25f), Color.Transparent)
                                )
                            )
                        }
                        drawPath(
                            path = linePath,
                            color = color,
                            style = Stroke(width = 3f, cap = StrokeCap.Round)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun DrawdownChart(
    points: List<EquityPoint>,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = SurfaceCard),
        border = BorderStroke(1.dp, OutlineSubtle),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            val maxDd = points.maxOfOrNull { it.drawdownPct } ?: 0.0
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Drawdown Curve", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                Text(
                    "Max DD: -${"%.2f".format(maxDd)}%",
                    style = MaterialTheme.typography.labelMedium,
                    color = QuantCrimson
                )
            }
            Spacer(Modifier.height(8.dp))
            if (points.size < 2) {
                Box(Modifier.fillMaxWidth().height(90.dp), contentAlignment = Alignment.Center) {
                    Text("No drawdown data.", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                }
            } else {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(95.dp)
                ) {
                    val w = size.width
                    val h = size.height
                    val cap = max(maxDd, 1.0)
                    val path = Path()
                    val fill = Path()
                    points.forEachIndexed { i, pt ->
                        val x = (i.toFloat() / (points.size - 1)) * w
                        val y = ((pt.drawdownPct / cap) * h).toFloat().coerceIn(0f, h)
                        if (i == 0) {
                            path.moveTo(x, y)
                            fill.moveTo(x, 0f)
                            fill.lineTo(x, y)
                        } else {
                            path.lineTo(x, y)
                            fill.lineTo(x, y)
                        }
                    }
                    fill.lineTo(w, 0f)
                    fill.close()
                    drawPath(
                        path = fill,
                        brush = Brush.verticalGradient(listOf(QuantCrimson.copy(alpha = 0.35f), QuantCrimson.copy(alpha = 0.05f)))
                    )
                    drawPath(path = path, color = QuantCrimson, style = Stroke(width = 2.5f))
                }
            }
        }
    }
}

@Composable
fun CandlestickPreviewChart(
    candles: List<Candle>,
    symbol: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
        border = BorderStroke(1.dp, OutlineSubtle),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            val last = candles.lastOrNull()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("$symbol Price Action (Last ${candles.size} bars)", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                if (last != null) {
                    Text(
                        "${"%.2f".format(last.close)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = QuantCyan
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            if (candles.size < 2) {
                Box(Modifier.fillMaxWidth().height(110.dp), contentAlignment = Alignment.Center) {
                    Text("No candles loaded.", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                }
            } else {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp)
                ) {
                    val hi = candles.maxOf { it.high }
                    val lo = candles.minOf { it.low }
                    val span = (hi - lo).coerceAtLeast(1e-6)
                    val stepW = size.width / candles.size.toFloat()
                    val bodyW = (stepW * 0.62f).coerceAtLeast(2f)
                    candles.forEachIndexed { idx, c ->
                        val x = idx * stepW + stepW * 0.5f
                        val yHi = (size.height - ((c.high - lo) / span) * size.height).toFloat()
                        val yLo = (size.height - ((c.low - lo) / span) * size.height).toFloat()
                        val yOp = (size.height - ((c.open - lo) / span) * size.height).toFloat()
                        val yCl = (size.height - ((c.close - lo) / span) * size.height).toFloat()
                        val col = if (c.close >= c.open) QuantEmerald else QuantCrimson
                        drawLine(col, Offset(x, yHi), Offset(x, yLo), strokeWidth = 1.5f)
                        val top = min(yOp, yCl)
                        val bot = max(yOp, yCl).coerceAtLeast(top + 1.5f)
                        drawRect(
                            color = col,
                            topLeft = Offset(x - bodyW * 0.5f, top),
                            size = androidx.compose.ui.geometry.Size(bodyW, bot - top)
                        )
                    }
                }
            }
        }
    }
}
