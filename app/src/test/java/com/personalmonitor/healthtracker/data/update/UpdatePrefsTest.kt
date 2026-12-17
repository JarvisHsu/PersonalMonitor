package com.personalmonitor.healthtracker.data.update

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.personalmonitor.healthtracker.domain.update.DataBaseline
import com.personalmonitor.healthtracker.domain.update.ReleaseInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** SharedPreferences 状态：基线 / 已发现版本 / 检查时间，往返不能丢字段。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UpdatePrefsTest {
    private lateinit var context: Context
    private lateinit var prefs: UpdatePrefs

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        prefs = UpdatePrefs(context)
    }

    @Test
    fun `基线往返且可清除`() {
        assertNull(prefs.baseline())
        val baseline =
            DataBaseline(
                recordCount = 12,
                earliestMeasuredAt = 1_000L,
                latestMeasuredAt = 2_000L,
                systolicCount = 12,
                diastolicCount = 11,
                pulseCount = 10,
                weightCount = 9,
                capturedAt = 3_000L,
                appVersionName = "1.8.3",
                appVersionCode = 19,
            )

        prefs.saveBaseline(baseline)

        assertEquals(baseline, prefs.baseline())
        prefs.clearBaseline()
        assertNull(prefs.baseline())
    }

    @Test
    fun `已发现版本往返且可清除`() {
        val release =
            ReleaseInfo(
                versionName = "1.8.4",
                versionCode = 20,
                sha256 = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
                downloadUrl = "https://example.com/app.apk",
                sizeBytes = 1024L,
                notes = "修复",
            )

        prefs.saveAvailable(release)

        assertEquals(release, prefs.availableRelease())
        prefs.clearAvailable()
        assertNull(prefs.availableRelease())
    }

    @Test
    fun `检查时间用于每日节流`() {
        assertTrue(prefs.isAutoCheckDue(now = NOW))
        prefs.markChecked(NOW)
        assertFalse(prefs.isAutoCheckDue(now = NOW + 1_000L))
        assertTrue(prefs.isAutoCheckDue(now = NOW + 24L * 60 * 60 * 1000))
    }

    @Test
    fun `备份路径往返且可清除`() {
        val path = "Download/PersonalMonitor/auto-backup-1.8.3-20261214-083000.json"
        prefs.saveBackupPath(path)

        assertEquals(path, prefs.backupPath())
        prefs.clearBackupPath()
        assertNull(prefs.backupPath())
    }

    private companion object {
        const val NOW = 1_700_000_000_000L
    }
}
