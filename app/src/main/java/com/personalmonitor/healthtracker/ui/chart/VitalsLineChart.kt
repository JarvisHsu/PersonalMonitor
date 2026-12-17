package com.personalmonitor.healthtracker.ui.chart

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personalmonitor.healthtracker.domain.ChartLabelLayout
import com.personalmonitor.healthtracker.domain.ChartMath
import com.personalmonitor.healthtracker.domain.HealthRules
import com.personalmonitor.healthtracker.domain.LabelLayout
import com.personalmonitor.healthtracker.domain.LabelSlot
import com.personalmonitor.healthtracker.domain.TimeUtils
import com.personalmonitor.healthtracker.ui.theme.SeverityDanger
import com.personalmonitor.healthtracker.ui.theme.SeverityNormal
import com.personalmonitor.healthtracker.ui.trend.ChartXAxis
import kotlin.math.roundToInt

data class ChartPoint(
    val time: Long,
    val value: Double,
)

data class ChartSeries(
    val name: String,
    val color: Color,
    val points: List<ChartPoint>,
    val unit: String,
)

data class ReferenceLine(
    val value: Double,
    val label: String,
    val color: Color,
)

private data class ValueLabel(
    val x: Float,
    val y: Float,
    val text: String,
    val width: Float,
    val seriesIndex: Int,
)

@Composable
fun VitalsLineChart(
    series: List<ChartSeries>,
    referenceLines: List<ReferenceLine>,
    sharedAxis: Boolean,
    axisUnit: String,
    modifier: Modifier = Modifier,
    height: Int = 240,
    emptyText: String = "暂无数据",
    showValues: Boolean = true,
    fillHeight: Boolean = false,
    fillBetweenSeries: Boolean = false,
    xAxis: ChartXAxis? = null,
) {
    val visibleSeries = series.filter { it.points.isNotEmpty() }
    if (visibleSeries.isEmpty()) {
        Box(
            modifier =
                if (fillHeight) {
                    modifier.fillMaxWidth()
                } else {
                    modifier.fillMaxWidth().height(height.dp)
                },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = emptyText,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        return
    }
    val textMeasurer = rememberTextMeasurer()
    val fontScale = 1f / LocalDensity.current.fontScale
    val axisColor = MaterialTheme.colorScheme.outlineVariant
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val surfaceColor = MaterialTheme.colorScheme.surface
    Column(modifier = modifier.fillMaxWidth()) {
        if (visibleSeries.size > 1 || visibleSeries.first().name.isNotEmpty()) {
            val dangerValues =
                referenceLines
                    .filter { it.color == SeverityDanger }
                    .map { formatAxisValue(it.value) }
            val normalValues =
                referenceLines
                    .filter { it.color == SeverityNormal }
                    .map { formatAxisValue(it.value) }
            ChartLegend(
                series = visibleSeries,
                normalized = !sharedAxis,
                axisUnit = axisUnit,
                dangerValues = dangerValues,
                normalValues = normalValues,
            )
        }
        // 点数多到一屏放不下（竖屏 30 天等）时按最小槽间距撑开绘图区并横向滚动，不再把数据压进一屏
        val rawSlotCount =
            xAxis?.times?.size
                ?: visibleSeries.flatMap { item -> item.points.map { point -> point.time } }.distinct().size
        val slotCount = rawSlotCount.coerceAtLeast(1)
        val scrollState = rememberScrollState()
        BoxWithConstraints(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .then(if (fillHeight) Modifier.weight(1f) else Modifier.height(height.dp)),
        ) {
            val contentWidth = ChartLabelLayout.chartContentWidthDp(maxWidth.value, slotCount).dp
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .horizontalScroll(scrollState),
            ) {
                Canvas(
                    modifier =
                        Modifier
                            .width(contentWidth)
                            .fillMaxHeight(),
                ) {
                    drawChart(
                        series = visibleSeries,
                        referenceLines = if (sharedAxis) referenceLines else emptyList(),
                        sharedAxis = sharedAxis,
                        axisUnit = axisUnit,
                        axisColor = axisColor,
                        labelColor = labelColor,
                        surfaceColor = surfaceColor,
                        textMeasurer = textMeasurer,
                        fontScale = fontScale,
                        showValues = showValues,
                        fillBetweenSeries = fillBetweenSeries,
                        xAxis = xAxis,
                    )
                }
            }
        }
    }
}

@Composable
private fun ChartLegend(
    series: List<ChartSeries>,
    normalized: Boolean,
    axisUnit: String,
    dangerValues: List<String> = emptyList(),
    normalValues: List<String> = emptyList(),
) {
    Column(modifier = Modifier.padding(bottom = 6.dp)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            series.forEach { chartSeries ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier =
                            Modifier
                                .size(8.dp)
                                .background(color = chartSeries.color, shape = CircleShape),
                    )
                    Text(
                        text = chartSeries.name,
                        modifier = Modifier.padding(start = 4.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
            if (axisUnit.isNotEmpty()) {
                Text(
                    text = "· $axisUnit",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
        if (dangerValues.isNotEmpty() || normalValues.isNotEmpty()) {
            Text(
                text =
                    buildString {
                        append("虚线：")
                        if (dangerValues.isNotEmpty()) {
                            append(dangerValues.joinToString("/"))
                            append(" 异常上限")
                        }
                        if (dangerValues.isNotEmpty() && normalValues.isNotEmpty()) {
                            append(" · ")
                        }
                        if (normalValues.isNotEmpty()) {
                            append(normalValues.joinToString("/"))
                            append(" 正常上限")
                        }
                    },
                modifier = Modifier.padding(top = 2.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall,
            )
        }
        if (normalized) {
            Text(
                text = "各指标已按自身量程缩放",
                modifier = Modifier.padding(top = 2.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

private fun DrawScope.drawChart(
    series: List<ChartSeries>,
    referenceLines: List<ReferenceLine>,
    sharedAxis: Boolean,
    axisUnit: String,
    axisColor: Color,
    labelColor: Color,
    surfaceColor: Color,
    textMeasurer: TextMeasurer,
    fontScale: Float,
    showValues: Boolean,
    fillBetweenSeries: Boolean,
    xAxis: ChartXAxis? = null,
) {
    fun xOf(
        maxTime: Long,
        minTime: Long,
        left: Float,
        width: Float,
        time: Long,
    ): Float =
        if (maxTime == minTime) {
            left + width / 2f
        } else {
            left + ((time - minTime).toDouble() / (maxTime - minTime).toDouble() * width).toFloat()
        }

    fun DrawScope.yForSeries(
        valueRange: Pair<Double, Double>?,
        baseline: Float,
        height: Float,
        value: Double,
        points: List<ChartPoint>,
    ): Float {
        val (minValue, maxValue) =
            valueRange ?: run {
                val min = points.minOf { it.value }
                val max = points.maxOf { it.value }
                val pad = ((max - min).takeIf { it > 0.0 } ?: 1.0) * 0.15
                (min - pad) to (max + pad)
            }
        val span = (maxValue - minValue).takeIf { it > 0.0 } ?: 1.0
        return baseline - (((value - minValue) / span).coerceIn(0.0, 1.0) * height).toFloat()
    }

    val leftPad = 46.dp.toPx()
    val rightPad = 36.dp.toPx()
    val topPad = 12.dp.toPx()
    val bottomPad = 30.dp.toPx()
    val rightEdge = size.width - rightPad
    val bottomEdge = size.height - bottomPad
    val plotWidth = rightEdge - leftPad
    val plotHeight = bottomEdge - topPad
    if (plotWidth <= 0f || plotHeight <= 0f) {
        return
    }
    val allPoints = series.flatMap { it.points }
    val minTime = allPoints.minOf { it.time }
    val maxTime = allPoints.maxOf { it.time }
    // 聚合视图（xAxis != null）：横坐标按桶序号等距排布；原始视图仍按真实时间线性映射
    val xSlotByTime = xAxis?.times?.withIndex()?.associate { it.value to it.index }
    val xSlotCount = xAxis?.times?.size ?: 0

    fun xFor(time: Long): Float {
        if (xAxis != null && xSlotCount > 0) {
            val slot = xSlotByTime?.get(time) ?: 0
            return leftPad + plotWidth * ChartLabelLayout.evenXRatio(slot, xSlotCount)
        }
        return xOf(maxTime, minTime, leftPad, plotWidth, time)
    }

    val axisRange =
        if (sharedAxis) {
            ChartMath.niceRange(allPoints.map { it.value }, referenceLines.map { it.value }, 5)
        } else {
            null
        }
    val valueRange = axisRange?.let { it.min to it.max }
    val axisTextStyle = TextStyle(color = labelColor, fontSize = 9.sp)
    val ticks = axisRange?.tickCount ?: 4
    for (i in 0..ticks) {
        val ratio = if (ticks == 0) 0.0 else i.toDouble() / ticks.toDouble()
        val y = bottomEdge - (ratio * plotHeight).toFloat()
        drawLine(
            color = axisColor,
            start = Offset(leftPad, y),
            end = Offset(rightEdge, y),
            strokeWidth = 1f,
        )
        if (axisRange != null) {
            val layout =
                textMeasurer.measure(
                    text = formatAxisValue(axisRange.min + axisRange.step * i),
                    style = axisTextStyle,
                )
            drawText(
                textLayoutResult = layout,
                topLeft =
                    Offset(
                        leftPad - layout.size.width.toInt() - 6.dp.toPx(),
                        y - layout.size.height.toInt() / 2f,
                    ),
            )
        }
    }
    for (referenceLine in referenceLines) {
        val y =
            yForSeries(
                valueRange = valueRange,
                baseline = bottomEdge,
                height = plotHeight,
                value = referenceLine.value,
                points = listOf(ChartPoint(0L, referenceLine.value)),
            )
        if (y >= topPad && y <= bottomEdge) {
            drawLine(
                color = referenceLine.color.copy(alpha = 0.5f),
                start = Offset(leftPad, y),
                end = Offset(rightEdge, y),
                strokeWidth = 1.2f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(9f, 7f), 0f),
            )
        }
    }
    val seriesY =
        series.map { chartSeries ->
            chartSeries.points.map { point ->
                yForSeries(
                    valueRange = valueRange,
                    baseline = bottomEdge,
                    height = plotHeight,
                    value = point.value,
                    points = chartSeries.points,
                )
            }
        }
    series.forEachIndexed { seriesIndex, chartSeries ->
        val pointsY = seriesY[seriesIndex]
        if (chartSeries.points.size >= 2) {
            val path = Path()
            chartSeries.points.forEachIndexed { index, point ->
                val x = xFor(point.time)
                val y = pointsY[index]
                if (index == 0) {
                    path.moveTo(x, y)
                } else {
                    path.lineTo(x, y)
                }
            }
            drawPath(
                path = path,
                color = chartSeries.color,
                style = Stroke(width = 2.2.dp.toPx()),
            )
        }
        chartSeries.points.forEachIndexed { index, point ->
            val center = Offset(xFor(point.time), pointsY[index])
            drawCircle(
                color = surfaceColor,
                radius = 3.6.dp.toPx(),
                center = center,
            )
            drawCircle(
                color = chartSeries.color,
                radius = 2.6.dp.toPx(),
                center = center,
            )
        }
    }
    if (fillBetweenSeries && series.size == 2 && sharedAxis) {
        val firstSeries = series[0]
        val secondSeries = series[1]
        if (
            firstSeries.points.size >= 2 &&
            firstSeries.points.size == secondSeries.points.size &&
            firstSeries.points.map { it.time } == secondSeries.points.map { it.time }
        ) {
            val path = Path()
            firstSeries.points.forEachIndexed { index, point ->
                val x = xFor(point.time)
                val y = yForSeries(valueRange, bottomEdge, plotHeight, point.value, firstSeries.points)
                if (index == 0) {
                    path.moveTo(x, y)
                } else {
                    path.lineTo(x, y)
                }
            }
            for (index in secondSeries.points.size - 1 downTo 0) {
                val point = secondSeries.points[index]
                path.lineTo(
                    xFor(point.time),
                    yForSeries(valueRange, bottomEdge, plotHeight, point.value, secondSeries.points),
                )
            }
            path.close()
            drawPath(
                path = path,
                color = firstSeries.color.copy(alpha = 0.1f),
            )
        }
    }
    if (showValues) {
        val valueTextStyle = TextStyle(color = labelColor, fontSize = (9.0f * fontScale).sp)
        val labels = ArrayList<ValueLabel>()
        series.forEachIndexed { seriesIndex, chartSeries ->
            chartSeries.points.forEachIndexed { pointIndex, point ->
                val text = HealthRules.formatOneDecimal(point.value)
                val width =
                    textMeasurer
                        .measure(text = text, style = valueTextStyle)
                        .size.width
                        .toInt()
                labels.add(
                    ValueLabel(
                        x = xFor(point.time),
                        y = seriesY[seriesIndex][pointIndex],
                        text = text,
                        width = width.toFloat(),
                        seriesIndex = seriesIndex,
                    ),
                )
            }
        }
        // 按画布宽度决定密度：点数多时尽量多标，点数 ≤15 时全部标注。
        // 间距用 6dp 而不是 6px，否则高密度屏上标签几乎贴在一起。
        val placements =
            LabelLayout.planDense(
                slots = labels.map { LabelSlot(it.x, it.seriesIndex, it.width) },
                plotWidth = plotWidth,
                minGap = 6.dp.toPx(),
            )
        val rowHeight =
            textMeasurer
                .measure(text = "0", style = valueTextStyle)
                .size.height
                .toInt() + 1.dp.toPx()
        labels.forEachIndexed { index, valueLabel ->
            val placement = placements[index]
            if (placement.draw) {
                val layout = textMeasurer.measure(text = valueLabel.text, style = valueTextStyle)
                val textWidth = layout.size.width.toInt()
                val textHeight = layout.size.height.toInt()
                val aboveTop = valueLabel.y - 11.dp.toPx() - textHeight - placement.layer * rowHeight
                // 顶部放不下时放到点下方：30 天视图里高值点不会整条标签被裁掉。
                val textTop =
                    if (aboveTop >= topPad) {
                        aboveTop
                    } else {
                        valueLabel.y + 12.dp.toPx() + placement.layer * rowHeight
                    }
                if (textTop >= topPad && textTop <= bottomEdge - textHeight) {
                    val textLeft = (valueLabel.x - textWidth / 2f).coerceIn(leftPad, rightEdge - textWidth)
                    drawRoundRect(
                        color = surfaceColor.copy(alpha = 0.82f),
                        topLeft = Offset(textLeft - 2.dp.toPx(), textTop - 1.dp.toPx()),
                        size = Size(textWidth + 4.dp.toPx(), textHeight + 2.dp.toPx()),
                        cornerRadius = CornerRadius(3.dp.toPx()),
                    )
                    drawText(
                        textLayoutResult = layout,
                        topLeft = Offset(textLeft, textTop),
                    )
                }
            }
        }
    }
    val times = xAxis?.times ?: allPoints.map { it.time }.distinct().sorted()
    if (times.size >= 2) {
        val labelTexts =
            xAxis?.labels?.takeIf { it.size == times.size }
                ?: times.map { TimeUtils.formatMonthDay(it) }
        val labelLayouts =
            labelTexts.map { text ->
                textMeasurer.measure(
                    text = text,
                    style = axisTextStyle,
                )
            }
        val axisPlacements =
            ChartLabelLayout.planTimeAxis(
                xPositions = times.map { time -> xFor(time) },
                labelWidths = labelLayouts.map { it.size.width.toFloat() },
                plotLeft = leftPad / 2f,
                plotRight = rightEdge,
                minGap = 6.dp.toPx(),
            )
        axisPlacements.forEach { placement ->
            drawText(
                textLayoutResult = labelLayouts[placement.index],
                topLeft = Offset(placement.left, bottomEdge + 6.dp.toPx()),
            )
        }
    }
}

private fun formatAxisValue(value: Double): String {
    val rounded = (value * 10).roundToInt().toDouble() / 10.0
    val intValue = rounded.toInt()
    return if (rounded == intValue.toDouble()) intValue.toString() else HealthRules.formatOneDecimal(rounded)
}
