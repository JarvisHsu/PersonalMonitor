package com.personalmonitor.healthtracker.ui

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.personalmonitor.healthtracker.data.HealthDatabase
import com.personalmonitor.healthtracker.data.HealthRepository
import com.personalmonitor.healthtracker.ui.theme.PersonalMonitorTheme
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 「应用能起来」的冒烟测试：在 JVM（Robolectric）里用一个内存数据库真实渲染 Compose 树。
 *
 * 覆盖的是最早期的那条路径——没有档案时先落到首次设置页；这条路径同时用到
 * Room、Flow、produceState、主题和根导航，任何一环断掉这里都会红。
 *
 * 说明：数据库的查询/事务执行器都用「当前线程直接执行」，让 Flow 的首次发射变成同步的，
 * 否则 Robolectric 下要等后台线程，断言容易变成 flaky。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppRootSmokeTest {
    @get:Rule
    val compose = createComposeRule()

    private lateinit var database: HealthDatabase
    private lateinit var repository: HealthRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database =
            Room
                .inMemoryDatabaseBuilder(context, HealthDatabase::class.java)
                .setQueryExecutor { it.run() }
                .setTransactionExecutor { it.run() }
                .allowMainThreadQueries()
                .build()
        repository = HealthRepository(database.profileDao(), database.vitalsRecordDao())
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `没有档案时进入首次设置页`() {
        compose.setContent {
            PersonalMonitorTheme {
                AppRoot(repository)
            }
        }

        compose.waitUntil(TIMEOUT_MILLIS) {
            compose.onAllNodesWithText("先认识一下").fetchSemanticsNodes().isNotEmpty()
        }

        compose.onNodeWithText("先认识一下").assertIsDisplayed()
    }

    private companion object {
        const val TIMEOUT_MILLIS = 10_000L
    }
}
