package com.personalmonitor.healthtracker.ui.chart

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personalmonitor.healthtracker.domain.AxisLabelPlacement
import com.personalmonitor.healthtracker.domain.ChartLabelLayout
import com.personalmonitor.healthtracker.domain.ChartMath
import com.personalmonitor.healthtracker.domain.HealthRules
import com.personalmonitor.healthtracker.domain.LabelCandidate
import com.personalmonitor.healthtracker.domain.LabelLayout
import com.personalmonitor.healthtracker.domain.TimeUtils
import com.personalmonitor.healthtracker.ui.trend.ChartXAxis

/** 日期轴高度。 */
private val SmallMultipleAxisHeight = 16.dp

@Composable
fun SmallMultiplesChart(
    series: List<ChartSeries>,
    modifier: Modifier = Modifier,
    rowHeight: Int = 96,
    xAxis: ChartXAxis? = null,
) {
    val visibleSeries = series.filter { it.points.isNotEmpty() }
    if (visibleSeries.isEmpty()) {
        Box(
            modifier = modifier.fillMaxWidth().height(rowHeight.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "暂无数据",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    } else {
        val textMeasurer = rememberTextMeasurer()
        val fontScale = 1.0f / LocalDensity.current.fontScale
        val gridColor = MaterialTheme.colorScheme.outlineVariant
        val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
        val surfaceColor = MaterialTheme.colorScheme.surface
        val times = visibleSeries.flatMap { item -> item.points.map { point -> point.time } }
        val minTime = times.min()
        val maxTime = times.max()
        val sortedTimes = xAxis?.times ?: times.distinct().sorted()
        val xSlotByTime = xAxis?.times?.withIndex()?.associate { it.value to it.index }
        val xSlotCount = xAxis?.times?.size ?: 0
        BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
            // 横屏全屏（高度有界）时不再按可用高度均分：4 行均分后每行只剩约 20dp，
            // 再高的波动也会被压平。每个子图固定用 rowHeight（调用方传 120dp），
            // 内容超出一屏时整块纵向滚动；父级本身是滚动容器（趋势页）时高度无界，
            // 由父级负责滚动，这里不嵌套第二层滚动。
            val scrollable = constraints.hasBoundedHeight
            val canvasHeight = rowHeight.dp
            val density = LocalDensity.current
            val axisPlotWidth = with(density) { (maxWidth - 8.dp).toPx() }
            val axisMinGap = with(density) { 4.dp.toPx() }
            val contentModifier =
                if (scrollable) {
                    Modifier.verticalScroll(rememberScrollState())
                } else {
                    Modifier
                }
            val axisTextStyle = TextStyle(color = labelColor, fontSize = (fontScale * 9.0f).sp)
            val axisLabelTexts =
                xAxis?.labels?.takeIf { it.size == sortedTimes.size }
                    ?: sortedTimes.map { TimeUtils.formatMonthDay(it) }
            val axisLabelLayouts =
                axisLabelTexts.map { text ->
                    textMeasurer.measure(
                        text,
                        axisTextStyle,
                    )
                }
            val axisPlacements =
                planSmallMultipleTimeAxis(
                    times = sortedTimes,
                    labelWidths = axisLabelLayouts.map { it.size.width.toFloat() },
                    plotWidth = axisPlotWidth,
                    minGap = axisMinGap,
                    evenSpacing = xAxis != null,
                )
            // 横屏全屏（高度有界）时：子图区滚动 + 时间轴固定贴在底部，首屏/滚动中都看得到日期；
            // 竖屏趋势页（高度无界，由父级滚动）沿用「子图 → 时间轴 → 时间点数」。
            Box(modifier = Modifier.fillMaxWidth().then(if (scrollable) Modifier.fillMaxHeight() else Modifier)) {
                Column(
                    modifier =
                        contentModifier
                            .fillMaxWidth()
                            .then(if (scrollable) Modifier.padding(bottom = SmallMultipleAxisHeight) else Modifier)
                            .testTag("chart-scroll"),
                ) {
                    visibleSeries.forEach { item ->
                        // 窄屏 + 大字号下，固定宽度的左右两列会把中间的图表压得只剩很窄一条，
                        // 右侧「min~max」还会被 72dp 定宽裁掉；改成标题行 + 整宽图表。
                        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(modifier = Modifier.size(7.dp).background(item.color, CircleShape))
                                Text(
                                    text = item.name,
                                    modifier = Modifier.padding(start = 4.dp),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    style = MaterialTheme.typography.labelMedium,
                                )
                                Spacer(modifier = Modifier.weight(1f))
                                val values = item.points.map { point -> point.value }
                                Text(
                                    text =
                                        HealthRules.formatOneDecimal(values.min()) +
                                            "~" + HealthRules.formatOneDecimal(values.max()),
                                    modifier = Modifier.padding(start = 6.dp),
                                    color = labelColor,
                                    style = MaterialTheme.typography.labelSmall,
                                    softWrap = false,
                                    maxLines = 1,
                                )
                            }
                            Canvas(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .height(canvasHeight)
                                        .testTag("chart-canvas-" + item.name),
                            ) {
                                val left = 4.dp.toPx()
                                val right = 4.dp.toPx()
                                val chartWidth = size.width - left - right
                                if (chartWidth <= 0.0f) {
                                    return@Canvas
                                }
                                val valueStyle =
                                    TextStyle(
                                        color = item.color,
                                        fontSize = ((if (item.points.size > 6) 8.0f else 9.0f) * fontScale).sp,
                                    )
                                // 顶部只为一行数值标签留位置。原来固定留 18dp，横屏里绘图带只剩约 9dp，
                                // 再大的波动也会被压成一条直线；这里按实际文本高度动态预留。
                                val labelHeight =
                                    textMeasurer
                                        .measure("0", valueStyle)
                                        .size.height
                                        .toFloat() + 1.dp.toPx()
                                val top = labelHeight + 2.dp.toPx()
                                val bottom = 2.dp.toPx()
                                val chartHeight = size.height - top - bottom
                                if (chartHeight < 2.dp.toPx()) {
                                    return@Canvas
                                }
                                // 每个子图用自己的 min~max 独立归一化，不能共用血压量程。
                                val scale = ChartMath.subplotScale(item.points.map { point -> point.value })

                                fun xOf(time: Long): Float =
                                    if (xAxis != null && xSlotCount > 0) {
                                        val slot = xSlotByTime?.get(time) ?: 0
                                        left + chartWidth * ChartLabelLayout.evenXRatio(slot, xSlotCount)
                                    } else if (maxTime == minTime) {
                                        left + chartWidth / 2.0f
                                    } else {
                                        val ratio = (time - minTime).toDouble() / (maxTime - minTime).toDouble()
                                        left + (ratio * chartWidth).toFloat()
                                    }

                                fun yOf(value: Double): Float =
                                    top + chartHeight - (scale.ratio(value) * chartHeight).toFloat()

                                listOf(scale.min, scale.max).forEach { value ->
                                    val y = yOf(value)
                                    drawLine(
                                        color = gridColor,
                                        start = Offset(left, y),
                                        end = Offset(left + chartWidth, y),
                                        strokeWidth = 1.0f,
                                    )
                                }
                                val path = Path()
                                item.points.forEachIndexed { index, point ->
                                    val x = xOf(point.time)
                                    val y = yOf(point.value)
                                    if (index == 0) {
                                        path.moveTo(x, y)
                                    } else {
                                        path.lineTo(x, y)
                                    }
                                }
                                if (item.points.size >= 2) {
                                    drawPath(
                                        path = path,
                                        color = item.color,
                                        style = Stroke(width = 1.8.dp.toPx()),
                                    )
                                }
                                item.points.forEach { point ->
                                    val center = Offset(xOf(point.time), yOf(point.value))
                                    drawCircle(color = surfaceColor, radius = 3.dp.toPx(), center = center)
                                    drawCircle(color = item.color, radius = 2.2.dp.toPx(), center = center)
                                }
                                // 标签数量按画布宽度自适应：宽度够时全部标出（不再写死上限 8 个），
                                // 放不下才抽稀——首末与极值优先，其余按画布等分位置补足，矩形绝不重叠。
                                val priorityIndices =
                                    setOf(
                                        item.points.indices.first(),
                                        item.points.indices.last(),
                                        item.points.indices.minByOrNull { index -> item.points[index].value }!!,
                                        item.points.indices.maxByOrNull { index -> item.points[index].value }!!,
                                    )
                                val candidates =
                                    item.points.mapIndexed { index, point ->
                                        LabelCandidate(
                                            x = xOf(point.time),
                                            width =
                                                textMeasurer
                                                    .measure(HealthRules.formatOneDecimal(point.value), valueStyle)
                                                    .size.width
                                                    .toFloat(),
                                            priority = priorityIndices.contains(index),
                                        )
                                    }
                                val placements =
                                    LabelLayout.planThinned(
                                        candidates = candidates,
                                        canvasWidth = size.width,
                                        minGap = 4.dp.toPx(),
                                        maxLabels = candidates.size,
                                    )
                                candidates.forEachIndexed { index, candidate ->
                                    if (!placements[index].draw) {
                                        return@forEachIndexed
                                    }
                                    val layout =
                                        textMeasurer.measure(
                                            HealthRules.formatOneDecimal(item.points[index].value),
                                            valueStyle,
                                        )
                                    val textWidth = layout.size.width.toFloat()
                                    val textHeight = layout.size.height.toFloat()
                                    val x = (candidate.x - textWidth / 2.0f).coerceIn(0.0f, size.width - textWidth)
                                    val y =
                                        (yOf(item.points[index].value) - textHeight - 2.dp.toPx())
                                            .coerceAtLeast(0.0f)
                                    drawRoundRect(
                                        color = surfaceColor.copy(alpha = 0.85f),
                                        topLeft = Offset(x - 2.dp.toPx(), y - 1.dp.toPx()),
                                        size =
                                            Size(
                                                width = textWidth + 4.dp.toPx(),
                                                height = textHeight + 2.dp.toPx(),
                                            ),
                                        cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                                    )
                                    drawText(textLayoutResult = layout, topLeft = Offset(x, y))
                                }
                            }
                        }
                    }
                    if (!scrollable) {
                        SmallMultiplesAxisStrip(axisPlacements, axisLabelLayouts)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Start,
                        verticalAlignment = Alignment.Top,
                    ) {
                        Text(
                            text = sortedTimes.size.toString() + " 个时间点",
                            modifier = Modifier.padding(start = 4.dp, top = 2.dp),
                            color = labelColor,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                    // 滚到底时最后一行与屏幕底部留一点呼吸空间，不贴着系统导航条。
                    Spacer(Modifier.height(6.dp))
                }
                if (scrollable) {
                    SmallMultiplesAxisStrip(
                        placements = axisPlacements,
                        labelLayouts = axisLabelLayouts,
                        modifier = Modifier.align(Alignment.BottomCenter).background(surfaceColor),
                    )
                }
            }
        }
    }
}

/** 小多图共享的时间轴（日期刻度），横屏全屏时固定在底部不随子图滚走。 */
@Composable
private fun SmallMultiplesAxisStrip(
    placements: List<AxisLabelPlacement>,
    labelLayouts: List<TextLayoutResult>,
    modifier: Modifier = Modifier,
) {
    Canvas(
        modifier =
            modifier
                .fillMaxWidth()
                // 与上方整宽图表的左右 4dp 内边距对齐，日期刻度不再左右缩进
                .padding(horizontal = 4.dp)
                .height(SmallMultipleAxisHeight)
                .testTag("chart-axis"),
    ) {
        placements.forEach { placement ->
            drawText(
                textLayoutResult = labelLayouts[placement.index],
                topLeft = Offset(placement.left, 0.0f),
            )
        }
    }
}

/**
 * 小多图 X 轴日期标签规划（纯函数，便于单测）。
 *
 * 与单指标大图共用 [ChartLabelLayout]：按实测文本宽度和画布宽度决定能放几个日期，
 * 上限 [ChartLabelLayout.MAX_TIME_AXIS_LABELS]，并保证标签互不重叠。
 * 30 天视图在标准横屏宽度下应显示 12 个日期，而不是旧实现的固定 5 个。
 */
internal fun planSmallMultipleTimeAxis(
    times: List<Long>,
    labelWidths: List<Float>,
    plotWidth: Float,
    minGap: Float,
    maxLabels: Int = ChartLabelLayout.MAX_TIME_AXIS_LABELS,
    evenSpacing: Boolean = false,
): List<AxisLabelPlacement> {
    if (times.isEmpty() || times.size != labelWidths.size || plotWidth <= 0f) {
        return emptyList()
    }
    val minTime = times.first()
    val maxTime = times.last()
    val span = (maxTime - minTime).toDouble()
    val xPositions =
        times.mapIndexed { index, time ->
            if (evenSpacing) {
                plotWidth * ChartLabelLayout.evenXRatio(index, times.size)
            } else if (span <= 0.0) {
                plotWidth / 2.0f
            } else {
                (((time - minTime) / span) * plotWidth).toFloat()
            }
        }
    return ChartLabelLayout.planTimeAxis(
        xPositions = xPositions,
        labelWidths = labelWidths,
        plotLeft = 0.0f,
        plotRight = plotWidth,
        minGap = minGap,
        maxLabels = maxLabels,
    )
}
