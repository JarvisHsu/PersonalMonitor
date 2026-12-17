package com.personalmonitor.healthtracker.ui.export

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import com.personalmonitor.healthtracker.domain.ChartLabelLayout
import com.personalmonitor.healthtracker.domain.ChartMath
import com.personalmonitor.healthtracker.domain.HealthRules
import com.personalmonitor.healthtracker.domain.LabelLayout
import com.personalmonitor.healthtracker.domain.LabelSlot
import com.personalmonitor.healthtracker.domain.MeasurementPeriod
import com.personalmonitor.healthtracker.domain.ReportBuilder
import com.personalmonitor.healthtracker.domain.ReportChart
import com.personalmonitor.healthtracker.domain.ReportData
import com.personalmonitor.healthtracker.domain.ReportRow
import com.personalmonitor.healthtracker.domain.TimeUtils

object ReportRenderer {
    private const val MAX_HEIGHT = 14000
    const val WIDTH = 1080

    private val COLOR_INK = Color.parseColor("#201A18")
    private val COLOR_INK_MEDIUM = Color.parseColor("#5C524E")
    private val COLOR_INK_WEAK = Color.parseColor("#8A7F7A")
    private val COLOR_BRAND = Color.parseColor("#E8543F")
    private val COLOR_DIVIDER = Color.parseColor("#EFE5E1")
    private val COLOR_HEADER_BG = Color.parseColor("#F7F2F0")
    private val COLOR_GROUP_BG = Color.parseColor("#FDF3F1")
    private val COLOR_SYSTOLIC = Color.parseColor("#C62828")
    private val COLOR_DIASTOLIC = Color.parseColor("#EF6C00")
    private val COLOR_PULSE = Color.parseColor("#6A1B9A")
    private val COLOR_WEIGHT = Color.parseColor("#1565C0")
    private const val PADDING = 48.0f
    private val COL_X = floatArrayOf(PADDING, 228.0f, 368.0f, 508.0f, 668.0f, 848.0f)
    private val COL_TITLES = arrayOf("时间", "高压", "低压", "脉搏", "体重", "BMI")
    private val NORMAL_STYLE = ReportStyle(46.0f, 30.0f, 24.0f)
    private val COMPACT_STYLE = ReportStyle(36.0f, 26.0f, 21.0f)

    fun render(
        data: ReportData,
        metric: ReportChart = ReportChart.BLOOD_PRESSURE,
    ): Bitmap {
        var style = NORMAL_STYLE
        if (estimateHeight(data, style, metric) > MAX_HEIGHT) {
            style = COMPACT_STYLE
        }
        val bitmap =
            Bitmap.createBitmap(
                WIDTH,
                estimateHeight(data, style, metric).toInt().coerceAtLeast(400),
                Bitmap.Config.ARGB_8888,
            )
        val canvas = Canvas(bitmap)
        canvas.drawColor(-1)
        drawFooter(
            canvas,
            style,
            drawTable(
                canvas,
                data,
                style,
                drawChart(
                    canvas,
                    data,
                    style,
                    drawStats(canvas, data, style, drawHeader(canvas, data, style, PADDING)),
                    metric,
                ),
            ),
        )
        return bitmap
    }

    private fun estimateHeight(
        data: ReportData,
        layout: ReportStyle = NORMAL_STYLE,
        metric: ReportChart = ReportChart.BLOOD_PRESSURE,
    ): Float {
        val chartHeight =
            if (metric == ReportChart.ALL) {
                val flags =
                    listOf(
                        data.chartRows.any { it.systolic != null },
                        data.chartRows.any { it.diastolic != null },
                        data.chartRows.any { it.pulse != null },
                        data.chartRows.any { it.weightKg != null },
                    )
                flags.count { it }.coerceAtLeast(1) * 118.0f + 60.0f + 40.0f
            } else {
                420.0f
            }
        var height = 328.0f + chartHeight + layout.rowHeight + 16.0f
        for (group in data.dayGroups) {
            height += layout.rowHeight + 10.0f + group.rows.size * layout.rowHeight
        }
        return height + 110.0f + PADDING
    }

    private fun drawHeader(
        canvas: Canvas,
        data: ReportData,
        style: ReportStyle,
        top: Float,
    ): Float {
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG)
        titlePaint.color = COLOR_INK
        titlePaint.textSize = 46.0f
        titlePaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        canvas.drawText(data.name + " 的身体指标记录", PADDING, titlePaint.textSize + top, titlePaint)
        val rangeTop = top + 62.0f
        val rangePaint = Paint(Paint.ANTI_ALIAS_FLAG)
        rangePaint.color = COLOR_INK_MEDIUM
        rangePaint.textSize = style.smallSize + 4.0f
        canvas.drawText(
            TimeUtils.formatDate(data.startMillis) + " 至 " + TimeUtils.formatDate(data.endMillis),
            PADDING,
            rangePaint.textSize + rangeTop,
            rangePaint,
        )
        val metaTop = rangeTop + style.smallSize + 16.0f
        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        metaPaint.color = COLOR_INK_WEAK
        metaPaint.textSize = style.smallSize
        canvas.drawText(
            "身高 " + HealthRules.formatOneDecimal(data.heightCm) + " cm · 共 " + data.recordCount +
                " 次记录 · 生成于 " + TimeUtils.formatFull(data.generatedAt),
            PADDING,
            metaPaint.textSize + metaTop,
            metaPaint,
        )
        val dividerTop = metaTop + style.smallSize + 18.0f
        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        dividerPaint.color = COLOR_DIVIDER
        canvas.drawRect(PADDING, dividerTop, 1032.0f, dividerTop + 2.0f, dividerPaint)
        return dividerTop + 20.0f
    }

    private fun drawStats(
        canvas: Canvas,
        data: ReportData,
        style: ReportStyle,
        top: Float,
    ): Float {
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        labelPaint.color = COLOR_INK_WEAK
        labelPaint.textSize = style.smallSize
        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG)
        valuePaint.color = COLOR_INK
        valuePaint.textSize = style.textSize + 6.0f
        valuePaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        data.stats.forEachIndexed { index, stat ->
            val x = index * 246.0f + PADDING
            canvas.drawText(stat.label, x, labelPaint.textSize + top, labelPaint)
            val average = stat.stats?.let { "均 " + HealthRules.formatOneDecimal(it.average) } ?: "--"
            canvas.drawText(average, x, labelPaint.textSize + top + 12.0f + valuePaint.textSize, valuePaint)
            val range =
                stat.stats?.let {
                    HealthRules.formatOneDecimal(it.min) + " ~ " + HealthRules.formatOneDecimal(it.max)
                } ?: "无数据"
            canvas.drawText(
                range,
                x,
                labelPaint.textSize + top + 12.0f + valuePaint.textSize + style.smallSize + 6.0f,
                labelPaint,
            )
        }
        return top + 118.0f
    }

    private fun seriesFor(
        chart: List<ReportRow>,
        metric: ReportChart,
    ): List<ChartSeriesDef> =
        when (metric) {
            ReportChart.BLOOD_PRESSURE ->
                listOf(
                    ChartSeriesDef(
                        "高压",
                        COLOR_SYSTOLIC,
                        chart.filter { it.systolic != null }.map { it.measuredAt to it.systolic!!.toDouble() },
                    ),
                    ChartSeriesDef(
                        "低压",
                        COLOR_DIASTOLIC,
                        chart.filter { it.diastolic != null }.map { it.measuredAt to it.diastolic!!.toDouble() },
                    ),
                )

            ReportChart.PULSE ->
                listOf(
                    ChartSeriesDef(
                        "脉搏",
                        COLOR_PULSE,
                        chart.filter { it.pulse != null }.map { it.measuredAt to it.pulse!!.toDouble() },
                    ),
                )

            ReportChart.WEIGHT ->
                listOf(
                    ChartSeriesDef(
                        "体重",
                        COLOR_WEIGHT,
                        chart.filter { it.weightKg != null }.map { it.measuredAt to it.weightKg!! },
                    ),
                )

            ReportChart.ALL ->
                seriesFor(chart, ReportChart.BLOOD_PRESSURE) +
                    seriesFor(chart, ReportChart.PULSE) +
                    seriesFor(chart, ReportChart.WEIGHT)
        }

    private fun referenceValueFor(metric: ReportChart): Double? =
        when (metric) {
            ReportChart.BLOOD_PRESSURE -> 140.0
            ReportChart.PULSE -> 100.0
            ReportChart.WEIGHT, ReportChart.ALL -> null
        }

    private fun drawChart(
        canvas: Canvas,
        data: ReportData,
        style: ReportStyle,
        top: Float,
        metric: ReportChart,
    ): Float {
        val chartTop = top + 52.0f
        val chartBottom = chartTop + 330.0f
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG)
        titlePaint.color = COLOR_INK_MEDIUM
        titlePaint.textSize = style.smallSize
        val chart = if (data.chartRows.isNotEmpty()) data.chartRows else data.rows
        if (metric == ReportChart.ALL) {
            return drawSmallMultiples(canvas, chart, data, style, top, titlePaint)
        }
        val series = seriesFor(chart, metric).filter { it.points.isNotEmpty() }
        val maxPoints = series.maxOfOrNull { it.points.size } ?: 0
        canvas.drawText(
            metric.label + "趋势（" + metric.unit + "）" +
                (if (data.dayCount < data.recordCount) " · 按天聚合，每天一个点" else ""),
            PADDING,
            top + style.smallSize,
            titlePaint,
        )
        val chartLeft = 104.0f
        if (maxPoints < 2) {
            val emptyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            emptyPaint.color = COLOR_INK_WEAK
            emptyPaint.textSize = style.textSize
            canvas.drawText(
                "数据不足 2 条，无法绘制" + metric.label + "趋势图",
                104.0f,
                (chartTop + chartBottom) / 2,
                emptyPaint,
            )
            return chartBottom + 30.0f
        }
        val allValues = series.flatMap { def -> def.points.map { it.second } }
        val reference = referenceValueFor(metric)
        val (minValue, maxValue) =
            ChartMath.computeRange(
                allValues,
                if (reference != null) listOf(reference) else emptyList(),
            )
        val chartRight = 1032.0f
        // 横轴按天（桶）等距排布（#45 / #36 同类）：横坐标只由槽位序号决定，与桶内代表记录的测量时刻无关
        val bucketIndexByTime = chart.mapIndexed { index, row -> row.measuredAt to index }.toMap()
        val bucketCount = chart.size

        fun xOf(value: Long): Float =
            ChartLabelLayout.evenXPosition(bucketIndexByTime[value] ?: 0, bucketCount, chartLeft, chartRight)

        fun yOf(value: Double): Float =
            chartBottom - (ChartMath.valueToRatio(value, minValue, maxValue) * (chartBottom - chartTop)).toFloat()

        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        gridPaint.color = COLOR_DIVIDER
        val axisPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        axisPaint.color = COLOR_INK_WEAK
        axisPaint.textSize = style.smallSize - 3.0f
        for (i in 0 until 5) {
            val ratio = i / 4.0
            val y = chartBottom - ((chartBottom - chartTop) * ratio).toFloat()
            canvas.drawRect(104.0f, y, 1032.0f, y + 1.0f, gridPaint)
            val label = HealthRules.formatOneDecimal((maxValue - minValue) * ratio + minValue)
            canvas.drawText(label, (104.0f - axisPaint.measureText(label)) - 8.0f, y + 8.0f, axisPaint)
        }
        if (reference != null) {
            val referencePaint = Paint(Paint.ANTI_ALIAS_FLAG)
            referencePaint.color = Color.parseColor("#C62828")
            referencePaint.alpha = 70
            val referenceY = yOf(reference)
            if (chartTop <= referenceY && referenceY <= chartBottom) {
                var x = chartLeft
                while (x < chartRight) {
                    canvas.drawRect(x, referenceY, minOf(x + 12.0f, chartRight), referenceY + 2.0f, referencePaint)
                    x += 20.0f
                }
            }
        }
        val labels = ArrayList<ReportValueLabel>()
        series.forEachIndexed { seriesIndex, def ->
            labels.addAll(
                drawSeries(
                    canvas,
                    def.points,
                    { value -> xOf(value) },
                    { value -> yOf(value) },
                    def.color,
                    seriesIndex,
                ),
            )
        }
        val labelGap = 4.0f
        if (labels.isNotEmpty()) {
            val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            labelPaint.color = COLOR_INK_MEDIUM
            labelPaint.textSize = style.smallSize - 4.0f
            val placements =
                LabelLayout.plan(
                    labels.map { LabelSlot(it.x, it.seriesIndex, it.width) },
                    4.0f,
                )
            labels.forEachIndexed { index, label ->
                val placement = placements[index]
                if (placement.draw) {
                    val offsetY = -((placement.layer * (labelPaint.textSize + labelGap)) + 16.0f)
                    val x = (label.x - label.width / 2.0f).coerceIn(104.0f, chartRight - label.width)
                    val y = (label.y + offsetY).coerceIn(labelPaint.textSize + chartTop, chartBottom)
                    val backgroundPaint = Paint()
                    backgroundPaint.color = Color.argb(210, 255, 255, 255)
                    canvas.drawRect(
                        x - 3.0f,
                        y - labelPaint.textSize,
                        label.width + x + 3.0f,
                        y + labelGap,
                        backgroundPaint,
                    )
                    canvas.drawText(label.text, x, y, labelPaint)
                }
            }
        }
        val legendBaseline = chartBottom + style.smallSize + 8.0f
        var legendX = 104.0f
        for (def in series) {
            val swatchPaint = Paint()
            swatchPaint.color = def.color
            canvas.drawRect(legendX, legendBaseline - 12.0f, 24.0f + legendX, legendBaseline, swatchPaint)
            canvas.drawText(def.name, legendX + 32.0f, legendBaseline, titlePaint)
            legendX += titlePaint.measureText(def.name) + 32.0f + 40.0f
        }
        if (reference != null) {
            val text =
                if (metric == ReportChart.BLOOD_PRESSURE) {
                    "虚线：收缩压 " + reference.toInt() + " 为高血压阈值"
                } else {
                    "虚线：" + reference.toInt() + " 为参考上限"
                }
            val referenceLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            referenceLabelPaint.color = COLOR_INK_WEAK
            referenceLabelPaint.textSize = style.smallSize - labelGap
            canvas.drawText(text, legendX, legendBaseline, referenceLabelPaint)
        }
        return legendBaseline + 30.0f
    }

    private fun drawSmallMultiples(
        canvas: Canvas,
        chart: List<ReportRow>,
        data: ReportData,
        style: ReportStyle,
        top: Float,
        titlePaint: Paint,
    ): Float {
        canvas.drawText(
            "各指标趋势" + (if (data.dayCount < data.recordCount) " · 按天聚合，每天一个点" else ""),
            PADDING,
            top + style.smallSize,
            titlePaint,
        )
        val allSeries =
            listOf(
                Triple(
                    "高压",
                    COLOR_SYSTOLIC,
                    chart.filter { it.systolic != null }.map { it.measuredAt to it.systolic!!.toDouble() },
                ),
                Triple(
                    "低压",
                    COLOR_DIASTOLIC,
                    chart.filter { it.diastolic != null }.map { it.measuredAt to it.diastolic!!.toDouble() },
                ),
                Triple(
                    "脉搏",
                    COLOR_PULSE,
                    chart.filter { it.pulse != null }.map { it.measuredAt to it.pulse!!.toDouble() },
                ),
                Triple(
                    "体重",
                    COLOR_WEIGHT,
                    chart.filter { it.weightKg != null }.map { it.measuredAt to it.weightKg!! },
                ),
            ).filter { it.third.isNotEmpty() }
        if (allSeries.isEmpty()) {
            val emptyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            emptyPaint.color = COLOR_INK_WEAK
            emptyPaint.textSize = style.textSize
            canvas.drawText("所选区间没有可绘制的数据", 104.0f, top + 90.0f, emptyPaint)
            return top + 120.0f
        }
        val startMillis = chart.first().measuredAt
        val endMillis = chart.last().measuredAt
        // 横轴按天（桶）等距排布（#45 / #36 同类）：四个子图共用同一套桶序号，相邻两天永远等距
        val bucketIndexByTime = chart.mapIndexed { index, row -> row.measuredAt to index }.toMap()
        val bucketCount = chart.size
        val namePaint = Paint(Paint.ANTI_ALIAS_FLAG)
        namePaint.color = COLOR_INK_MEDIUM
        namePaint.textSize = style.smallSize
        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG)
        valuePaint.color = COLOR_INK_WEAK
        valuePaint.textSize = style.smallSize - 4.0f
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG)
        linePaint.style = Paint.Style.STROKE
        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        dividerPaint.color = COLOR_DIVIDER
        var cursor = top + 40.0f
        for (item in allSeries) {
            val name = item.first
            val color = item.second
            val points = item.third
            val values = points.map { it.second }
            val (minValue, maxValue) = ChartMath.computeRange(values)
            val lineTop = cursor + 14.0f
            val blockBottom = cursor + 118.0f
            val lineBottom = blockBottom - 14.0f
            canvas.drawRect(126.0f, lineTop, 922.0f, lineTop + 1.0f, dividerPaint)
            canvas.drawRect(126.0f, lineBottom, 922.0f, lineBottom + 1.0f, dividerPaint)
            dotPaint.color = color
            val nameBaseline = cursor + 59.0f
            canvas.drawCircle(56.0f, nameBaseline, 6.0f, dotPaint)
            canvas.drawText(name, 68.0f, 8.0f + nameBaseline, namePaint)
            linePaint.color = color
            linePaint.strokeWidth = 3.0f

            val px: (Long) -> Float = { time ->
                ChartLabelLayout.evenXPosition(bucketIndexByTime[time] ?: 0, bucketCount, 126.0f, 922.0f)
            }
            val py: (Double) -> Float = { value ->
                lineBottom - (ChartMath.valueToRatio(value, minValue, maxValue) * (lineBottom - lineTop)).toFloat()
            }

            if (points.size >= 2) {
                val path = Path()
                points.forEachIndexed { index, point ->
                    val x = px(point.first)
                    val y = py(point.second)
                    if (index == 0) {
                        path.moveTo(x, y)
                    } else {
                        path.lineTo(x, y)
                    }
                }
                canvas.drawPath(path, linePaint)
            }
            for (point in points) {
                val x = px(point.first)
                val y = py(point.second)
                canvas.drawCircle(x, y, 5.0f, dotPaint)
                val intValue = point.second.toInt()
                val text =
                    if (point.second == intValue.toDouble()) {
                        intValue.toString()
                    } else {
                        HealthRules.formatOneDecimal(point.second)
                    }
                val width = valuePaint.measureText(text)
                val labelX = (x - width / 2.0f).coerceIn(126.0f, 922.0f - width)
                val labelY = (y - 10.0f).coerceAtLeast(lineTop + valuePaint.textSize)
                val backgroundPaint = Paint()
                backgroundPaint.color = Color.argb(210, 255, 255, 255)
                canvas.drawRect(
                    labelX - 2.0f,
                    labelY - valuePaint.textSize,
                    width + labelX + 2.0f,
                    labelY + 3.0f,
                    backgroundPaint,
                )
                canvas.drawText(text, labelX, labelY, valuePaint)
            }
            canvas.drawText(
                HealthRules.formatOneDecimal(values.min()) + "~" + HealthRules.formatOneDecimal(values.max()),
                934.0f,
                nameBaseline + 6.0f,
                valuePaint,
            )
            cursor = blockBottom
        }
        val bottomPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        bottomPaint.color = COLOR_INK_WEAK
        bottomPaint.textSize = style.smallSize - 4.0f
        val startText = TimeUtils.formatMonthDay(startMillis)
        val endText = TimeUtils.formatMonthDay(endMillis)
        val bottomBaseline = cursor + 20.0f
        canvas.drawText(startText, 126.0f, bottomBaseline, bottomPaint)
        canvas.drawText(endText, 922.0f - bottomPaint.measureText(endText), bottomBaseline, bottomPaint)
        return cursor + 56.0f
    }

    private fun drawSeries(
        canvas: Canvas,
        points: List<Pair<Long, Double>>,
        xOf: (Long) -> Float,
        yOf: (Double) -> Float,
        color: Int,
        seriesIndex: Int,
    ): List<ReportValueLabel> {
        if (points.isEmpty()) {
            return emptyList()
        }
        val labels = ArrayList<ReportValueLabel>()
        val measurePaint = Paint(Paint.ANTI_ALIAS_FLAG)
        measurePaint.textSize = 22.0f
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG)
        linePaint.color = color
        linePaint.strokeWidth = 4.0f
        linePaint.strokeCap = Paint.Cap.ROUND
        linePaint.style = Paint.Style.STROKE
        if (points.size >= 2) {
            val path = Path()
            points.forEachIndexed { index, point ->
                val x = xOf(point.first)
                val y = yOf(point.second)
                if (index == 0) {
                    path.moveTo(x, y)
                } else {
                    path.lineTo(x, y)
                }
            }
            canvas.drawPath(path, linePaint)
        }
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        dotPaint.color = color
        dotPaint.style = Paint.Style.FILL
        for (point in points) {
            val x = xOf(point.first)
            val y = yOf(point.second)
            canvas.drawCircle(x, y, 6.0f, dotPaint)
            val intValue = point.second.toInt()
            val text =
                if (point.second == intValue.toDouble()) {
                    intValue.toString()
                } else {
                    HealthRules.formatOneDecimal(point.second)
                }
            labels.add(ReportValueLabel(x, y, text, measurePaint.measureText(text), seriesIndex))
        }
        return labels
    }

    private fun drawTable(
        canvas: Canvas,
        data: ReportData,
        style: ReportStyle,
        top: Float,
    ): Float {
        val headerPaint = Paint()
        headerPaint.color = COLOR_HEADER_BG
        val headerTextPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        headerTextPaint.color = COLOR_INK_MEDIUM
        headerTextPaint.textSize = style.smallSize
        headerTextPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        canvas.drawRect(PADDING, top, 1032.0f, top + style.rowHeight, headerPaint)
        val unitPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        unitPaint.color = COLOR_INK_WEAK
        unitPaint.textSize = style.smallSize - 3.0f
        canvas.drawText("血压 mmHg · 脉搏 次/分 · 体重 kg · BMI", PADDING, top - 8.0f, unitPaint)
        val titleTop = top + 12.0f
        canvas.drawRect(PADDING, titleTop, 1032.0f, titleTop + style.rowHeight, headerPaint)
        COL_TITLES.forEachIndexed { index, title ->
            canvas.drawText(
                title,
                if (index ==
                    0
                ) {
                    COL_X[index]
                } else {
                    (COL_X[index] + columnWidth(index)) - headerTextPaint.measureText(title)
                },
                (style.rowHeight + titleTop) - 14.0f,
                headerTextPaint,
            )
        }
        var rowTop = titleTop + style.rowHeight
        val groupPaint = Paint()
        groupPaint.color = COLOR_GROUP_BG
        val groupTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG)
        groupTitlePaint.color = COLOR_BRAND
        groupTitlePaint.textSize = style.smallSize
        groupTitlePaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        val cellPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        cellPaint.color = COLOR_INK
        cellPaint.textSize = style.textSize
        val rowDividerPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        rowDividerPaint.color = COLOR_DIVIDER
        for (group in data.dayGroups) {
            canvas.drawRect(PADDING, rowTop, 1032.0f, rowTop + style.rowHeight, groupPaint)
            canvas.drawText(group.title, COL_X[0], (style.rowHeight + rowTop) - 14.0f, groupTitlePaint)
            var dayTop = rowTop + style.rowHeight
            for (row in group.rows) {
                drawRow(canvas, row, style, cellPaint, dayTop)
                canvas.drawRect(
                    PADDING,
                    (dayTop + style.rowHeight) - 1.0f,
                    1032.0f,
                    dayTop + style.rowHeight,
                    rowDividerPaint,
                )
                dayTop += style.rowHeight
            }
            rowTop = dayTop
        }
        return rowTop + 24.0f
    }

    private fun drawRow(
        canvas: Canvas,
        row: ReportRow,
        style: ReportStyle,
        paint: Paint,
        top: Float,
    ) {
        val baseline = (top + style.rowHeight) - 14.0f
        val periodLabel = MeasurementPeriod.labelOf(row.periodTag)
        val values =
            arrayOf(
                if (periodLabel != null) {
                    periodLabel + " " + TimeUtils.formatTime(row.measuredAt)
                } else {
                    TimeUtils.formatTime(row.measuredAt)
                },
                ReportBuilder.systolicText(row),
                ReportBuilder.diastolicText(row),
                ReportBuilder.pulseText(row),
                ReportBuilder.weightText(row),
                ReportBuilder.bmiText(row),
            )
        values.forEachIndexed { index, value ->
            canvas.drawText(
                value,
                if (index == 0) COL_X[index] else (COL_X[index] + columnWidth(index)) - paint.measureText(value),
                baseline,
                paint,
            )
        }
    }

    private fun columnWidth(index: Int): Float {
        val next = index + 1
        return (if (next < COL_X.size) COL_X[next] else 1032.0f) - COL_X[index]
    }

    private fun drawFooter(
        canvas: Canvas,
        style: ReportStyle,
        top: Float,
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = COLOR_INK_WEAK
        paint.textSize = style.smallSize - 4.0f
        val lines =
            listOf(
                "本报告由「血压体重记录」App 本地生成，数据仅来自本机记录。",
                "指标解读仅供参考，不能替代医生的诊断与治疗。",
            )
        var baseline = top + paint.textSize
        for (line in lines) {
            canvas.drawText(line, PADDING, baseline, paint)
            baseline += paint.textSize + 8.0f
        }
    }

    private data class ReportStyle(
        val rowHeight: Float,
        val textSize: Float,
        val smallSize: Float,
    )

    private data class ChartSeriesDef(
        val name: String,
        val color: Int,
        val points: List<Pair<Long, Double>>,
    )

    private data class ReportValueLabel(
        val x: Float,
        val y: Float,
        val text: String,
        val width: Float,
        val seriesIndex: Int,
    )
}
