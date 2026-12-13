package com.personalmonitor.healthtracker.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * [CsvExporter] 的文本结构测试。
 *
 * CSV 会被 Excel / 手机表格直接打开，所以 BOM、行尾、列顺序、空值占位、文件名这些
 * 「看起来无关紧要」的细节都要锁住，否则中文乱码或列错位很难被发现。
 */
class CsvExporterTest {
    @Test
    fun `首字符是 UTF-8 BOM 且表头列名与顺序固定`() {
        val csv = CsvExporter.build(report(emptyList()))

        assertTrue(csv.first() == '\uFEFF')
        assertEquals(HEADER, csv)
        assertEquals(
            listOf("日期", "时间", "时段", "高压(mmHg)", "低压(mmHg)", "脉搏(次/分)", "体重(kg)", "BMI"),
            csv.removePrefix("\uFEFF").trimEnd('\n').split(","),
        )
    }

    @Test
    fun `没有数据时只有一行表头`() {
        val csv = CsvExporter.build(report(emptyList()))

        assertEquals(1, csvLines(csv).size)
        assertEquals(HEADER, csv)
    }

    @Test
    fun `每行以 LF 结尾且不使用 CRLF`() {
        val csv =
            CsvExporter.build(
                report(
                    listOf(
                        row(measuredAt = at(8, 5)),
                        row(measuredAt = at(9, 10)),
                    ),
                ),
            )

        assertFalse(csv.contains("\r"))
        assertTrue(csv.endsWith("\n"))
        assertEquals(3, csv.count { it == '\n' })
        assertEquals(3, csvLines(csv).size)
    }

    @Test
    fun `数据列的取值与顺序`() {
        val csv =
            CsvExporter.build(
                report(
                    listOf(
                        row(
                            measuredAt = at(8, 5),
                            systolic = 128,
                            diastolic = 82,
                            pulse = 70,
                            weightKg = 70.5,
                            bmi = 22.857,
                            periodTag = "MORNING",
                        ),
                    ),
                ),
            )

        assertEquals(
            listOf("2026-01-01", "08:05", "上午", "128", "82", "70", "70.5", "22.9"),
            csvLines(csv)[1].split(","),
        )
    }

    @Test
    fun `缺失指标用空单元格占位而不是 null 文本`() {
        val csv = CsvExporter.build(report(listOf(row(measuredAt = at(8, 5), systolic = 120))))

        val cells = csvLines(csv)[1].split(",")
        assertEquals(8, cells.size)
        assertEquals(listOf("2026-01-01", "08:05", "", "120", "", "", "", ""), cells)
    }

    @Test
    fun `体重为整数时不带小数点，BMI 保留一位小数`() {
        val csv =
            CsvExporter.build(
                report(
                    listOf(
                        row(measuredAt = at(8, 5), weightKg = 70.0, bmi = 22.857),
                    ),
                ),
            )

        val cells = csvLines(csv)[1].split(",")
        assertEquals("70", cells[6])
        assertEquals("22.9", cells[7])
    }

    @Test
    fun `时段标签按枚举中文名输出，未知标签留空`() {
        val csv =
            CsvExporter.build(
                report(
                    listOf(
                        row(measuredAt = at(7, 0), periodTag = "BEFORE_SLEEP"),
                        row(measuredAt = at(8, 0), periodTag = "NOT_A_PERIOD"),
                        row(measuredAt = at(9, 0), periodTag = null),
                    ),
                ),
            )

        val labels = csvLines(csv).drop(1).map { it.split(",")[2] }
        assertEquals(listOf("睡前", "", ""), labels)
    }

    @Test
    fun `含逗号或引号的时段标签被丢弃而不是裸拼进 CSV`() {
        // periodTag 会先经 MeasurementPeriod.labelOf() 过滤，未知值直接变成空串，
        // 所以 escape() 的加引号分支通过公开 API 不可达（见回报）。
        val csv = CsvExporter.build(report(listOf(row(measuredAt = at(8, 5), periodTag = "上午,备注"))))

        val line = csvLines(csv)[1]
        assertFalse(line.contains('"'))
        val cells = line.split(",")
        assertEquals(8, cells.size)
        assertEquals("", cells[2])
    }

    @Test
    fun `fileName 拼接起止日期与导出时刻`() {
        val name =
            CsvExporter.fileName(
                startMillis = localMillis(2026, 1, 1, 12, 0),
                endMillis = localMillis(2026, 1, 31, 12, 0),
                now = localMillis(2026, 2, 1, 9, 5),
            )

        assertEquals("血压体重记录_20260101-20260131_0905.csv", name)
        assertFalse(name.contains(':'))
        assertTrue(name.endsWith(".csv"))
    }

    @Test
    fun `fileName 起止同一天时前后日期相同`() {
        val name =
            CsvExporter.fileName(
                startMillis = localMillis(2026, 1, 1, 12, 0),
                endMillis = localMillis(2026, 1, 1, 12, 0),
                now = localMillis(2026, 1, 1, 0, 0),
            )

        assertEquals("血压体重记录_20260101-20260101_0000.csv", name)
    }

    // ---- 工具 ----

    private fun report(rows: List<ReportRow>): ReportData =
        ReportData(
            name = "张三",
            heightCm = 175.0,
            startMillis = localMillis(2026, 1, 1, 0, 0),
            endMillis = localMillis(2026, 1, 31, 23, 59),
            generatedAt = localMillis(2026, 2, 1, 9, 5),
            rows = rows,
            chartRows = emptyList(),
            dayGroups = emptyList(),
            stats = emptyList(),
        )

    private fun row(
        measuredAt: Long,
        systolic: Int? = null,
        diastolic: Int? = null,
        pulse: Int? = null,
        weightKg: Double? = null,
        bmi: Double? = null,
        periodTag: String? = null,
    ): ReportRow =
        ReportRow(
            measuredAt = measuredAt,
            systolic = systolic,
            diastolic = diastolic,
            pulse = pulse,
            weightKg = weightKg,
            bmi = bmi,
            periodTag = periodTag,
        )

    /** 按 "\n" 拆行并去掉末尾空行，避免 Kotlin `lines()` 把结尾换行也算成一行。 */
    private fun csvLines(csv: String): List<String> = csv.trimEnd('\n').split("\n")

    /** 固定 2026-01-01 的某个本地时刻，避免依赖跑测机器的时区与当前时间。 */
    private fun at(
        hour: Int,
        minute: Int,
    ): Long = localMillis(2026, 1, 1, hour, minute)

    private fun localMillis(
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
        minute: Int,
    ): Long =
        LocalDateTime
            .of(year, month, day, hour, minute)
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()

    private companion object {
        const val HEADER = "\uFEFF日期,时间,时段,高压(mmHg),低压(mmHg),脉搏(次/分),体重(kg),BMI\n"
    }
}
