package com.personalmonitor.healthtracker.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.personalmonitor.healthtracker.domain.TimeUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDateTime

/**
 * 备份时间戳的持久化行为（SharedPreferences `backup_stamp`）。
 *
 * 这份时间戳决定「我的」页要不要提醒备份，所以除了存取往返，还要锁住默认值：
 * 0 是提醒逻辑里「从未备份」的判据，不能被写成别的兜底值。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackupStampStoreTest {
    private lateinit var context: Context
    private lateinit var store: BackupStampStore

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        store = BackupStampStore(context)
    }

    @Test
    fun `从未备份时读到 0`() {
        assertEquals(0L, store.load())
    }

    @Test
    fun `markBackedUp 默认记当前时间`() {
        val before = System.currentTimeMillis()

        store.markBackedUp()

        val after = System.currentTimeMillis()
        val saved = store.load()
        assertTrue("记录的时间戳应落在调用前后之间，实际 $saved", saved in before..after)
    }

    @Test
    fun `可以指定备份时间`() {
        val fixed = TimeUtils.toEpochMillis(LocalDateTime.of(2026, 6, 15, 10, 30))

        store.markBackedUp(fixed)

        assertEquals(fixed, store.load())
    }

    @Test
    fun `新建的 store 实例读同一份时间戳`() {
        val fixed = TimeUtils.toEpochMillis(LocalDateTime.of(2026, 6, 15, 10, 30))
        store.markBackedUp(fixed)

        assertEquals(fixed, BackupStampStore(context).load())
    }
}
