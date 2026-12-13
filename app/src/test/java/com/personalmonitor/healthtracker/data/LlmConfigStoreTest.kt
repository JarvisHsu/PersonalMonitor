package com.personalmonitor.healthtracker.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.personalmonitor.healthtracker.domain.llm.LlmConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 大模型配置的持久化行为（SharedPreferences `llm_config`）。
 *
 * 这份配置里有 API Key，因此除了「存取往返」，还要锁住两条：不进备份、清空要彻底。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LlmConfigStoreTest {
    private lateinit var context: Context
    private lateinit var store: LlmConfigStore

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        store = LlmConfigStore(context)
        store.clear()
    }

    @Test
    fun `未配置时读到空配置`() {
        val config = store.load()

        assertEquals("", config.baseUrl)
        assertEquals("", config.apiKey)
        assertEquals("", config.model)
        assertFalse(config.isComplete)
    }

    @Test
    fun `保存后能原样读回`() {
        val config =
            LlmConfig(
                baseUrl = "https://api.deepseek.com/v1",
                apiKey = "sk-test-key-1234567890",
                model = "deepseek-chat",
            )

        store.save(config)

        assertEquals(config, store.load())
        assertTrue(store.load().isComplete)
    }

    @Test
    fun `保存时去掉首尾空白`() {
        store.save(
            LlmConfig(
                baseUrl = "  https://api.deepseek.com/v1  ",
                apiKey = "\tsk-abc \n",
                model = " deepseek-chat ",
            ),
        )

        val saved = store.load()
        assertEquals("https://api.deepseek.com/v1", saved.baseUrl)
        assertEquals("sk-abc", saved.apiKey)
        assertEquals("deepseek-chat", saved.model)
    }

    @Test
    fun `clear 会清空全部字段`() {
        store.save(LlmConfig(baseUrl = "https://x", apiKey = "k", model = "m"))
        assertTrue(store.load().isComplete)

        store.clear()

        assertEquals(LlmConfig(), store.load())
    }

    @Test
    fun `新建的 store 实例读同一份配置`() {
        store.save(LlmConfig(baseUrl = "https://x", apiKey = "k", model = "m"))

        val another = LlmConfigStore(context)

        assertEquals("https://x", another.load().baseUrl)
        assertEquals("k", another.load().apiKey)
        assertEquals("m", another.load().model)
    }

    @Test
    fun `配置不写入 Room 备份`() {
        // 反过来断言：store 只动 SharedPreferences，不该在数据库里留下痕迹
        store.save(LlmConfig(baseUrl = "https://x", apiKey = "k", model = "m"))
        val dbFile = context.getDatabasePath("health.db")

        assertFalse("未打开过数据库就不该有库文件", dbFile.exists())
    }
}
