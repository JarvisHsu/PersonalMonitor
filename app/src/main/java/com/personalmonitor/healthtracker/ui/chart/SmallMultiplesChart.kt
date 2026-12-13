package com.personalmonitor.healthtracker.ui.chart

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personalmonitor.healthtracker.domain.ChartMath
import com.personalmonitor.healthtracker.domain.HealthRules
import com.personalmonitor.healthtracker.domain.LabelCandidate
import com.personalmonitor.healthtracker.domain.LabelLayout
import com.personalmonitor.healthtracker.domain.TimeUtils

/** 每行标题（指标名 + 区间）占用的高度，用于在有限高度里给图表行留出空间。 */
private val SmallMultipleTitleHeight = 25.dp

/** 日期轴高度。 */
private val SmallMultipleAxisHeight = 16.dp

/** 底部「N 个时间点」一行的高度。 */
private val SmallMultipleFooterHeight = 22.dp

/** 行间距与取整余量。 */
private val SmallMultipleLayoutSlack = 4.dp

/** 图表行的最小绘图高度：再低折线会被压成一条直线。 */
private val SmallMultipleMinCanvasHeight = 24.dp

@Composable
fun SmallMultiplesChart(
    series: List<ChartSeries>,
    modifier: Modifier = Modifier,
    rowHeight: Int = 96,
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
        val sortedTimes = times.distinct().sorted()
        BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
            val boundedHeight = constraints.hasBoundedHeight
            val rows = visibleSeries.size
            val canvasHeight =
                if (boundedHeight) {
                    // 横屏可用高度有限：先按行数均分，再扣掉每行标题与坐标轴、底部说明的高度。
                    val usable =
                        maxHeight - SmallMultipleAxisHeight - SmallMultipleFooterHeight -
                            SmallMultipleLayoutSlack
                    ((usable / rows) - SmallMultipleTitleHeight)
                        .coerceIn(SmallMultipleMinCanvasHeight, rowHeight.dp)
                } else {
                    // 父级是竖向滚动容器（趋势页）时高度无界，保持原来的固定行高。
                    rowHeight.dp
                }
            val contentModifier =
                if (boundedHeight) {
                    Modifier.verticalScroll(rememberScrollState())
                } else {
                    Modifier
                }
            Column(modifier = contentModifier.fillMaxWidth()) {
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
                                if (maxTime == minTime) {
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
                            // 标签抽稀：首末与极值优先；其余按画布等分位置补足；矩形绝不重叠。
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
                                    maxLabels = 8,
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
                val tickIndices =
                    if (sortedTimes.size <= 5) {
                        sortedTimes.indices.toList()
                    } else {
                        listOf(
                            0,
                            sortedTimes.size / 4,
                            sortedTimes.size / 2,
                            (sortedTimes.size * 3) / 4,
                            sortedTimes.size - 1,
                        ).distinct()
                    }
                val axisTextStyle = TextStyle(color = labelColor, fontSize = (fontScale * 9.0f).sp)
                Canvas(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            // 与上方整宽图表的左右 4dp 内边距对齐，日期刻度不再左右缩进
                            .padding(horizontal = 4.dp)
                            .height(SmallMultipleAxisHeight),
                ) {
                    val width = size.width
                    val span = (maxTime - minTime).toDouble()
                    var lastRight = Float.NEGATIVE_INFINITY
                    tickIndices.forEach { index ->
                        val time = sortedTimes[index]
                        val layout = textMeasurer.measure(TimeUtils.formatMonthDay(time), axisTextStyle)
                        val textWidth = layout.size.width.toFloat()
                        val rawX =
                            if (span <= 0.0) {
                                width / 2.0f
                            } else {
                                (((time - minTime) / span) * width).toFloat()
                            }
                        val x =
                            (rawX - textWidth / 2.0f)
                                .coerceIn(0.0f, (width - textWidth).coerceAtLeast(0.0f))
                        if (x >= lastRight + 4.dp.toPx()) {
                            drawText(textLayoutResult = layout, topLeft = Offset(x, 0.0f))
                            lastRight = x + textWidth
                        }
                    }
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
            }
        }
    }
}
