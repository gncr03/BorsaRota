package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.AnalysisTimeframe
import com.example.model.StockAnalysis
import com.example.ui.BistFormatters
import com.example.ui.theme.LocalMarketColors
import com.example.ui.theme.NumericLabelStyle
import com.example.ui.theme.NumericTitleStyle
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun StockTradeChartCard(
    analysis: StockAnalysis,
    modifier: Modifier = Modifier
) {
    val marketColors = LocalMarketColors.current
    val surfaceColor = MaterialTheme.colorScheme.surface
    val textSecondary = MaterialTheme.colorScheme.onSurfaceVariant
    val textPrimary = MaterialTheme.colorScheme.onSurface

    var showCandles by remember { mutableStateOf(true) }
    var showEma by remember { mutableStateOf(true) }
    var selectedCandleIndex by remember(analysis.symbol, analysis.timeframe) {
        mutableStateOf<Int?>(null)
    }

    val visibleCount = min(65, analysis.candles.size)
    val startIndex = analysis.candles.size - visibleCount
    val visibleCandles = remember(analysis) { analysis.candles.subList(startIndex, analysis.candles.size) }
    val visibleEma20 = remember(analysis) { analysis.ema20Series.subList(startIndex, analysis.ema20Series.size) }
    val visibleEma50 = remember(analysis) { analysis.ema50Series.subList(startIndex, analysis.ema50Series.size) }

    val plan = analysis.tradePlan
    val isIntraday = analysis.timeframe == AnalysisTimeframe.SHORT_TERM

    // Compute vertical bounds so Buy Zone, Stop-Loss, and Target 1 are always cleanly framed
    val minPrice = remember(visibleCandles, plan) {
        val candleMin = visibleCandles.minOf { it.low }
        min(candleMin, plan.stopLoss) * 0.985
    }
    val maxPrice = remember(visibleCandles, plan) {
        val candleMax = visibleCandles.maxOf { it.high }
        max(candleMax, plan.target1) * 1.015
    }
    val priceSpan = max(maxPrice - minPrice, 0.05)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(surfaceColor)
            .border(1.dp, marketColors.cardBorder, RoundedCornerShape(20.dp))
            .padding(16.dp)
    ) {
        // Chart Controls Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = showCandles,
                    onClick = { showCandles = true },
                    label = { Text(stringResource(R.string.label_chart_candle), style = MaterialTheme.typography.labelMedium) },
                    modifier = Modifier.testTag("chart_mode_candle"),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = marketColors.bullishContainer,
                        selectedLabelColor = marketColors.bullish
                    )
                )
                FilterChip(
                    selected = !showCandles,
                    onClick = { showCandles = false },
                    label = { Text(stringResource(R.string.label_chart_line), style = MaterialTheme.typography.labelMedium) },
                    modifier = Modifier.testTag("chart_mode_line"),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = marketColors.bullishContainer,
                        selectedLabelColor = marketColors.bullish
                    )
                )
            }
            FilterChip(
                selected = showEma,
                onClick = { showEma = !showEma },
                label = { Text(stringResource(R.string.label_ema_overlay), style = MaterialTheme.typography.labelMedium) },
                modifier = Modifier.testTag("chart_toggle_ema"),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    selectedLabelColor = marketColors.emaFast
                )
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Scrubbed candle readout or concise legend
        val inspected = selectedCandleIndex?.let { visibleCandles.getOrNull(it) }
        if (inspected != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = BistFormatters.formatCandleDate(inspected.timestampSec, isIntraday),
                    style = MaterialTheme.typography.labelMedium,
                    color = textSecondary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "A:${BistFormatters.formatPricePlain(inspected.open)}",
                        style = NumericLabelStyle,
                        color = textSecondary
                    )
                    Text(
                        text = "K:${BistFormatters.formatPricePlain(inspected.close)}",
                        style = NumericLabelStyle.copy(fontWeight = FontWeight.Bold),
                        color = if (inspected.close >= inspected.open) marketColors.bullish else marketColors.bearish
                    )
                    Text(
                        text = "H:${BistFormatters.formatVolume(inspected.volume)}",
                        style = NumericLabelStyle,
                        color = textSecondary
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ChartLegendDot(color = marketColors.bullish, label = "Alım Bölgesi")
                ChartLegendDot(color = marketColors.neutral, label = "Hedef")
                ChartLegendDot(color = marketColors.bearish, label = "Stop")
                if (showEma) {
                    ChartLegendDot(color = marketColors.emaFast, label = "EMA20")
                    ChartLegendDot(color = marketColors.emaSlow, label = "EMA50")
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Interactive Canvas + Right Price Labels
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(240.dp)
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("interactive_trade_chart")
                    .pointerInput(visibleCandles) {
                        detectTapGestures { offset ->
                            if (visibleCandles.isNotEmpty() && size.width > 0) {
                                val chartWidth = size.width * 0.84f
                                val fraction = (offset.x / chartWidth).coerceIn(0f, 1f)
                                val idx = (fraction * (visibleCandles.size - 1)).roundToInt()
                                selectedCandleIndex = if (selectedCandleIndex == idx) null else idx
                            }
                        }
                    }
                    .pointerInput(visibleCandles) {
                        detectHorizontalDragGestures(
                            onDragEnd = { selectedCandleIndex = null },
                            onDragCancel = { selectedCandleIndex = null },
                            onHorizontalDrag = { change, _ ->
                                change.consume()
                                if (visibleCandles.isNotEmpty() && size.width > 0) {
                                    val chartWidth = size.width * 0.84f
                                    val fraction = (change.position.x / chartWidth).coerceIn(0f, 1f)
                                    selectedCandleIndex = (fraction * (visibleCandles.size - 1)).roundToInt()
                                }
                            }
                        )
                    }
            ) {
                val chartWidth = size.width * 0.84f
                val priceChartHeight = size.height * 0.82f
                val volumeTop = size.height * 0.85f
                val volumeHeight = size.height - volumeTop

                fun yForPrice(price: Double): Float {
                    val norm = ((price - minPrice) / priceSpan).toFloat().coerceIn(0f, 1f)
                    return priceChartHeight * (1f - norm)
                }

                // Subtle horizontal grid lines
                val gridLines = 4
                for (i in 0..gridLines) {
                    val y = priceChartHeight * (i.toFloat() / gridLines)
                    drawLine(
                        color = marketColors.chartGrid,
                        start = Offset(0f, y),
                        end = Offset(chartWidth, y),
                        strokeWidth = 1.dp.toPx()
                    )
                }

                // Shaded Buy Zone ribbon
                val buyTopY = yForPrice(plan.buyZoneHigh)
                val buyBottomY = yForPrice(plan.buyZoneLow)
                drawRect(
                    color = marketColors.bullish.copy(alpha = 0.14f),
                    topLeft = Offset(0f, buyTopY),
                    size = Size(chartWidth, max(buyBottomY - buyTopY, 3.dp.toPx()))
                )
                drawLine(
                    color = marketColors.bullish.copy(alpha = 0.55f),
                    start = Offset(0f, buyTopY),
                    end = Offset(chartWidth, buyTopY),
                    strokeWidth = 1.dp.toPx()
                )
                drawLine(
                    color = marketColors.bullish.copy(alpha = 0.55f),
                    start = Offset(0f, buyBottomY),
                    end = Offset(chartWidth, buyBottomY),
                    strokeWidth = 1.dp.toPx()
                )

                val dashEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)

                // Target 1 dashed line
                val tp1Y = yForPrice(plan.target1)
                drawLine(
                    color = marketColors.neutral.copy(alpha = 0.9f),
                    start = Offset(0f, tp1Y),
                    end = Offset(chartWidth, tp1Y),
                    strokeWidth = 1.5.dp.toPx(),
                    pathEffect = dashEffect
                )

                // Stop-loss dashed line
                val stopY = yForPrice(plan.stopLoss)
                drawLine(
                    color = marketColors.bearish.copy(alpha = 0.9f),
                    start = Offset(0f, stopY),
                    end = Offset(chartWidth, stopY),
                    strokeWidth = 1.5.dp.toPx(),
                    pathEffect = dashEffect
                )

                // Volume bars at bottom
                val maxVol = visibleCandles.maxOfOrNull { it.volume }?.coerceAtLeast(1L) ?: 1L
                val stepX = chartWidth / max(visibleCandles.size, 1).toFloat()
                val barWidth = max(stepX * 0.62f, 2f)

                visibleCandles.forEachIndexed { idx, candle ->
                    val cx = idx * stepX + stepX / 2f
                    val isUp = candle.close >= candle.open
                    val volNorm = (candle.volume.toFloat() / maxVol.toFloat()).coerceIn(0f, 1f)
                    val vHeight = volNorm * volumeHeight
                    drawRect(
                        color = (if (isUp) marketColors.bullish else marketColors.bearish).copy(alpha = 0.28f),
                        topLeft = Offset(cx - barWidth / 2f, size.height - vHeight),
                        size = Size(barWidth, vHeight)
                    )
                }

                // Price series: Candlestick or Smooth Area Line
                if (showCandles) {
                    visibleCandles.forEachIndexed { idx, candle ->
                        val cx = idx * stepX + stepX / 2f
                        val isUp = candle.close >= candle.open
                        val color = if (isUp) marketColors.bullish else marketColors.bearish
                        val highY = yForPrice(candle.high)
                        val lowY = yForPrice(candle.low)
                        val openY = yForPrice(candle.open)
                        val closeY = yForPrice(candle.close)

                        drawLine(
                            color = color,
                            start = Offset(cx, highY),
                            end = Offset(cx, lowY),
                            strokeWidth = 1.3.dp.toPx()
                        )
                        val bodyTop = min(openY, closeY)
                        val bodyHeight = max(kotlin.math.abs(closeY - openY), 2.dp.toPx())
                        drawRect(
                            color = color,
                            topLeft = Offset(cx - barWidth / 2f, bodyTop),
                            size = Size(barWidth, bodyHeight)
                        )
                    }
                } else if (visibleCandles.size >= 2) {
                    val linePath = Path()
                    val fillPath = Path()
                    val trendUp = visibleCandles.last().close >= visibleCandles.first().close
                    val lineColor = if (trendUp) marketColors.bullish else marketColors.bearish

                    visibleCandles.forEachIndexed { idx, candle ->
                        val x = idx * stepX + stepX / 2f
                        val y = yForPrice(candle.close)
                        if (idx == 0) {
                            linePath.moveTo(x, y)
                            fillPath.moveTo(x, priceChartHeight)
                            fillPath.lineTo(x, y)
                        } else {
                            linePath.lineTo(x, y)
                            fillPath.lineTo(x, y)
                        }
                    }
                    val lastX = (visibleCandles.size - 1) * stepX + stepX / 2f
                    fillPath.lineTo(lastX, priceChartHeight)
                    fillPath.close()

                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(lineColor.copy(alpha = 0.28f), Color.Transparent),
                            startY = 0f,
                            endY = priceChartHeight
                        )
                    )
                    drawPath(
                        path = linePath,
                        color = lineColor,
                        style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
                    )
                }

                // EMA overlays
                if (showEma) {
                    drawEmaPath(visibleEma20, stepX, ::yForPrice, marketColors.emaFast, 1.4.dp.toPx())
                    drawEmaPath(visibleEma50, stepX, ::yForPrice, marketColors.emaSlow, 1.4.dp.toPx())
                }

                // Selected crosshair
                selectedCandleIndex?.let { selIdx ->
                    val candle = visibleCandles.getOrNull(selIdx) ?: return@let
                    val cx = selIdx * stepX + stepX / 2f
                    val cy = yForPrice(candle.close)
                    drawLine(
                        color = textPrimary.copy(alpha = 0.45f),
                        start = Offset(cx, 0f),
                        end = Offset(cx, priceChartHeight),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = dashEffect
                    )
                    drawCircle(
                        color = textPrimary,
                        radius = 4.dp.toPx(),
                        center = Offset(cx, cy)
                    )
                }
            }

            // Right-side clean Y-axis price tags
            Column(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxWidth(0.16f)
                    .height(200.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End
            ) {
                Text(
                    text = BistFormatters.formatPricePlain(plan.target1),
                    style = NumericLabelStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                    color = marketColors.neutral
                )
                Text(
                    text = BistFormatters.formatPricePlain(analysis.currentPrice),
                    style = NumericLabelStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                    color = textPrimary
                )
                Text(
                    text = BistFormatters.formatPricePlain(plan.idealEntry),
                    style = NumericLabelStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                    color = marketColors.bullish
                )
                Text(
                    text = BistFormatters.formatPricePlain(plan.stopLoss),
                    style = NumericLabelStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                    color = marketColors.bearish
                )
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawEmaPath(
    series: List<Double?>,
    stepX: Float,
    yForPrice: (Double) -> Float,
    color: Color,
    strokeWidth: Float
) {
    val path = Path()
    var started = false
    series.forEachIndexed { idx, value ->
        if (value != null) {
            val x = idx * stepX + stepX / 2f
            val y = yForPrice(value)
            if (!started) {
                path.moveTo(x, y)
                started = true
            } else {
                path.lineTo(x, y)
            }
        }
    }
    if (started) {
        drawPath(
            path = path,
            color = color.copy(alpha = 0.85f),
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
        )
    }
}

@Composable
private fun ChartLegendDot(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun SignalScoreGauge(
    score: Int,
    actionLabel: String,
    accentColor: Color,
    modifier: Modifier = Modifier,
    subtitleText: String? = null
) {
    val marketColors = LocalMarketColors.current
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHigh

    Box(
        modifier = modifier.size(width = 132.dp, height = 78.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 9.dp.toPx()
            val arcDiameter = min(size.width - stroke * 2, (size.height - stroke) * 2f)
            val topLeft = Offset((size.width - arcDiameter) / 2f, stroke)
            val arcSize = Size(arcDiameter, arcDiameter)

            // Background arc
            drawArc(
                color = trackColor,
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )

            // Three semantic segments (Bearish -> Neutral -> Bullish)
            drawArc(
                color = marketColors.bearish.copy(alpha = 0.75f),
                startAngle = 180f,
                sweepAngle = 58f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke * 0.55f, cap = StrokeCap.Round)
            )
            drawArc(
                color = marketColors.neutral.copy(alpha = 0.75f),
                startAngle = 241f,
                sweepAngle = 58f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke * 0.55f, cap = StrokeCap.Round)
            )
            drawArc(
                color = marketColors.bullish.copy(alpha = 0.85f),
                startAngle = 302f,
                sweepAngle = 58f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke * 0.55f, cap = StrokeCap.Round)
            )

            // Indicator marker on arc
            val normalized = ((score + 100) / 200f).coerceIn(0f, 1f)
            val angleRad = Math.toRadians((180.0 + normalized * 180.0))
            val radius = arcDiameter / 2f
            val center = Offset(size.width / 2f, stroke + radius)
            val marker = Offset(
                x = center.x + (radius * cos(angleRad)).toFloat(),
                y = center.y + (radius * sin(angleRad)).toFloat()
            )
            drawCircle(
                color = accentColor,
                radius = 6.5.dp.toPx(),
                center = marker
            )
            drawCircle(
                color = Color.White,
                radius = 2.6.dp.toPx(),
                center = marker
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = actionLabel,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = accentColor
            )
            Text(
                text = subtitleText ?: "Skor ${if (score > 0) "+$score" else score}",
                style = NumericLabelStyle.copy(fontSize = 11.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun SupportResistanceLadder(
    analysis: StockAnalysis,
    modifier: Modifier = Modifier
) {
    val marketColors = LocalMarketColors.current
    val levels = analysis.levels
    val current = analysis.currentPrice
    val minVal = min(levels.s2, current) * 0.99
    val maxVal = max(levels.r2, current) * 1.01
    val span = max(maxVal - minVal, 0.05)

    fun pos(v: Double): Float = ((v - minVal) / span).toFloat().coerceIn(0f, 1f)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, marketColors.cardBorder, RoundedCornerShape(18.dp))
            .padding(16.dp)
    ) {
        Text(
            text = stringResource(R.string.label_support_resistance),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(14.dp))

        // Visual Range Bar with current price pin
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp)
        ) {
            val barY = size.height / 2f
            drawLine(
                color = marketColors.chartGrid,
                start = Offset(0f, barY),
                end = Offset(size.width, barY),
                strokeWidth = 6.dp.toPx(),
                cap = StrokeCap.Round
            )
            // Buy zone highlight segment
            val bzStart = pos(analysis.tradePlan.buyZoneLow) * size.width
            val bzEnd = pos(analysis.tradePlan.buyZoneHigh) * size.width
            drawLine(
                color = marketColors.bullish.copy(alpha = 0.65f),
                start = Offset(bzStart, barY),
                end = Offset(max(bzEnd, bzStart + 8f), barY),
                strokeWidth = 8.dp.toPx(),
                cap = StrokeCap.Round
            )
            // Pivot tick
            val pivotX = pos(levels.pivot) * size.width
            drawLine(
                color = marketColors.neutral,
                start = Offset(pivotX, barY - 7.dp.toPx()),
                end = Offset(pivotX, barY + 7.dp.toPx()),
                strokeWidth = 2.dp.toPx()
            )
            // Current price dot
            val curX = pos(current) * size.width
            drawCircle(
                color = Color.White,
                radius = 7.dp.toPx(),
                center = Offset(curX, barY)
            )
            drawCircle(
                color = marketColors.bullish,
                radius = 4.dp.toPx(),
                center = Offset(curX, barY)
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            LevelChip("D2", levels.s2, marketColors.bullish)
            LevelChip("D1", levels.s1, marketColors.bullish)
            LevelChip("Pivot", levels.pivot, marketColors.neutral)
            LevelChip("R1", levels.r1, marketColors.bearish)
            LevelChip("R2", levels.r2, marketColors.bearish)
        }
    }
}

@Composable
private fun LevelChip(label: String, price: Double, accent: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = accent
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = BistFormatters.formatPricePlain(price),
            style = NumericTitleStyle.copy(fontSize = 12.5.sp),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
