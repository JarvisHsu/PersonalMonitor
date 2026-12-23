package com.personalmonitor.healthtracker.data.diagnostics

import com.personalmonitor.healthtracker.domain.TimeUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.LocalDateTime

/** 诊断日志落盘：格式、环形上限、重启恢复、字段清洗与清空。 */
class DiagnosticsLogTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val fixedNow = TimeUtils.toEpochMillis(LocalDateTime.of(2026, 12, 23, 8, 35, 0))

    private fun newLog(
        file: File,
        maxEntries: Int = DiagnosticsLog.DEFAULT_MAX_ENTRIES,
    ): DiagnosticsLog = DiagnosticsLog(file, maxEntries = maxEntries, clock = { fixedNow })

    @Test
    fun `事件按时间与键值格式落盘并在重新加载后保留`() {
        val file = File(temp.root, "diagnostics.log")
        val log = newLog(file)

        log.event(
            "RECORD_SAVE",
            "savedAt" to "2026-12-23 08:35",
            "daysAgo" to 0,
            "manual" to false,
            "missing" to null,
        )

        val expected = "2026-12-23 08:35:00 RECORD_SAVE savedAt=2026-12-23 08:35 daysAgo=0 manual=false missing=-"
        assertEquals(listOf(expected), log.snapshot())
        assertEquals(listOf(expected), newLog(file).snapshot())
    }

    @Test
    fun `超过上限时丢弃最旧条目且重启后仍只保留最近几条`() {
        val file = File(temp.root, "diagnostics.log")
        val log = newLog(file, maxEntries = 3)

        for (i in 1..5) {
            log.event("EVENT_$i", "index" to i)
        }

        val snapshot = log.snapshot()
        assertEquals(3, snapshot.size)
        assertTrue(snapshot.first().contains("EVENT_3"))
        assertTrue(snapshot.last().contains("EVENT_5"))
        assertEquals(snapshot, newLog(file, maxEntries = 3).snapshot())
    }

    @Test
    fun `字段值里的换行被压平且超长值被截断`() {
        val file = File(temp.root, "diagnostics.log")
        val log = newLog(file)

        log.event("NOTE", "text" to "第一行\n第二行\r\n第三行", "long" to "x".repeat(500))

        val line = log.snapshot().single()
        assertFalse(line.contains('\n'))
        assertTrue(line.contains("text=第一行 第二行  第三行"))
        val longValue = line.substringAfter("long=")
        assertEquals(DiagnosticsLog.MAX_VALUE_CHARS, longValue.length)
    }

    @Test
    fun `clear 同时清空内存与磁盘文件`() {
        val file = File(temp.root, "diagnostics.log")
        val log = newLog(file)
        log.event("A", "k" to "v")
        assertTrue(file.length() > 0)

        log.clear()

        assertTrue(log.snapshot().isEmpty())
        assertTrue(newLog(file).snapshot().isEmpty())
    }
}
