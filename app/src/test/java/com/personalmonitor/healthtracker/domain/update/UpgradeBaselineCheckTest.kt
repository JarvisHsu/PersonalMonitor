package com.personalmonitor.healthtracker.domain.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 升级后基线比对：条数不得减少、历史区间端点不得变化、空库必须报警。 */
class UpgradeBaselineCheckTest {
    @Test
    fun `条数增加时通过`() {
        val baseline = baseline(count = 10)
        val current = baseline.copy(recordCount = 12)

        assertEquals(BaselineCheck.Healthy, UpgradeBaselineCheck.compare(baseline, current))
    }

    @Test
    fun `条数与区间都不变时通过`() {
        assertEquals(BaselineCheck.Healthy, UpgradeBaselineCheck.compare(baseline(count = 10), baseline(count = 10)))
    }

    @Test
    fun `条数减少时报警`() {
        val current = baseline(count = 10).copy(recordCount = 9)

        assertEquals(listOf(BaselineIssue.RECORD_COUNT_DECREASED), issuesOf(compare(current)))
    }

    @Test
    fun `最早测量时间变化时报警`() {
        val current = baseline(count = 10).copy(earliestMeasuredAt = EARLIEST + DAY)

        assertEquals(listOf(BaselineIssue.TIME_RANGE_CHANGED), issuesOf(compare(current)))
    }

    @Test
    fun `最晚测量时间变化时报警`() {
        val current = baseline(count = 10).copy(latestMeasuredAt = LATEST + DAY)

        assertEquals(listOf(BaselineIssue.TIME_RANGE_CHANGED), issuesOf(compare(current)))
    }

    @Test
    fun `某指标非空条数减少时报警`() {
        val current = baseline(count = 10).copy(pulseCount = 8)

        assertEquals(listOf(BaselineIssue.METRIC_COUNT_DECREASED), issuesOf(compare(current)))
    }

    @Test
    fun `空基线不打扰用户`() {
        val empty = baseline(count = 0).copy(earliestMeasuredAt = null, latestMeasuredAt = null)

        assertEquals(BaselineCheck.Healthy, UpgradeBaselineCheck.compare(empty, empty.copy(recordCount = 0)))
    }

    @Test
    fun `基线存在但当前库为空时必须报警而不是静默`() {
        val emptyDb = baseline(count = 0).copy(earliestMeasuredAt = null, latestMeasuredAt = null)
        val result = UpgradeBaselineCheck.compare(baseline(count = 10), emptyDb)

        val issues = issuesOf(result)
        assertTrue(issues.contains(BaselineIssue.RECORD_COUNT_DECREASED))
        assertTrue(issues.contains(BaselineIssue.TIME_RANGE_CHANGED))
        assertTrue(issues.contains(BaselineIssue.METRIC_COUNT_DECREASED))
    }

    @Test
    fun `报警文案包含升级前后条数与区间`() {
        val baseline = baseline(count = 10)
        val current = baseline(count = 9)
        val text =
            UpgradeBaselineCheck.describe(
                baseline,
                current,
                listOf(BaselineIssue.RECORD_COUNT_DECREASED, BaselineIssue.TIME_RANGE_CHANGED),
            )

        assertTrue(text.contains("升级前 10 条"))
        assertTrue(text.contains("现在 9 条"))
        assertTrue(text.contains("历史区间"))
    }

    @Test
    fun `基线编解码可往返且保留空区间`() {
        val baseline =
            DataBaseline(
                recordCount = 7,
                earliestMeasuredAt = EARLIEST,
                latestMeasuredAt = LATEST,
                systolicCount = 7,
                diastolicCount = 7,
                pulseCount = 6,
                weightCount = 5,
                capturedAt = 123L,
                appVersionName = "1.8.3",
                appVersionCode = 19,
            )

        assertEquals(baseline, BaselineCodec.decode(BaselineCodec.encode(baseline)))

        val empty = baseline.copy(recordCount = 0, earliestMeasuredAt = null, latestMeasuredAt = null)
        assertEquals(empty, BaselineCodec.decode(BaselineCodec.encode(empty)))
    }

    private fun compare(current: DataBaseline): BaselineCheck =
        UpgradeBaselineCheck.compare(baseline(count = 10), current)

    private fun issuesOf(check: BaselineCheck): List<BaselineIssue> =
        if (check is BaselineCheck.Anomaly) check.issues else emptyList()

    private fun baseline(count: Int): DataBaseline =
        DataBaseline(
            recordCount = count,
            earliestMeasuredAt = EARLIEST,
            latestMeasuredAt = LATEST,
            systolicCount = count,
            diastolicCount = count,
            pulseCount = count,
            weightCount = count,
            capturedAt = NOW,
            appVersionName = "1.8.3",
            appVersionCode = 19,
        )

    private companion object {
        const val DAY = 24L * 60 * 60 * 1000
        const val NOW = 1_700_000_000_000L
        const val EARLIEST = NOW - 30 * DAY
        const val LATEST = NOW - DAY
    }
}
