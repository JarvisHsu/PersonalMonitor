package com.personalmonitor.healthtracker.data.diagnostics

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** 全局入口：init 记录 APP_START 环境信息，未初始化时写入安全空转。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DiagnosticsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @After
    fun tearDown() {
        Diagnostics.resetForTest()
        File(context.filesDir, "diagnostics.log").delete()
    }

    @Test
    fun `init 记录启动环境且 event 追加事件`() {
        Diagnostics.resetForTest()
        File(context.filesDir, "diagnostics.log").delete()

        Diagnostics.init(context)
        Diagnostics.event("RECORD_SAVE", "savedAt" to "2026-12-23 08:35", "daysAgo" to 0)

        val text = Diagnostics.text()
        assertTrue(text.contains("APP_START version="))
        assertTrue(text.contains("api="))
        assertTrue(text.contains("tz="))
        assertTrue(text.contains("RECORD_SAVE savedAt=2026-12-23 08:35 daysAgo=0"))
    }

    @Test
    fun `未初始化时 event 不抛异常且 text 为空`() {
        Diagnostics.resetForTest()

        Diagnostics.event("RECORD_SAVE", "savedAt" to "x")

        assertTrue(Diagnostics.text().isEmpty())
    }
}
