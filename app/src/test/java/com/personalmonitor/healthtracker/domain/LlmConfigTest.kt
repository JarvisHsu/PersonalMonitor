package com.personalmonitor.healthtracker.domain

import com.personalmonitor.healthtracker.domain.llm.LlmConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [LlmConfig] 的纯函数逻辑测试：配置是否齐全、接口地址补全、Key 脱敏。
 *
 * 这三处都会直接展示给用户（设置页的「已配置」状态、请求的目标地址、掩码后的 Key），
 * 出错时表现是「怎么填都连不上」或「看不出填的是哪把 Key」，所以逐条锁住。
 */
class LlmConfigTest {
    @Test
    fun `isComplete 需要地址 密钥 模型三项都非空`() {
        assertTrue(
            LlmConfig(
                baseUrl = "https://api.example.com/v1",
                apiKey = "sk-test-1234",
                model = "gpt-4o-mini",
            ).isComplete,
        )
        assertFalse(LlmConfig().isComplete)
        assertFalse(LlmConfig(baseUrl = "", apiKey = "k", model = "m").isComplete)
        assertFalse(LlmConfig(baseUrl = "https://api.example.com/v1", apiKey = "", model = "m").isComplete)
        assertFalse(LlmConfig(baseUrl = "https://api.example.com/v1", apiKey = "k", model = "").isComplete)
    }

    @Test
    fun `isComplete 把纯空白当作未填写`() {
        assertFalse(LlmConfig(baseUrl = "   ", apiKey = "k", model = "m").isComplete)
        assertFalse(LlmConfig(baseUrl = "u", apiKey = "\n", model = "m").isComplete)
        assertFalse(LlmConfig(baseUrl = "u", apiKey = "k", model = "\t").isComplete)
    }

    @Test
    fun `chatCompletionsUrl 补齐路径并容忍末尾斜杠`() {
        assertEquals(
            "https://api.example.com/v1/chat/completions",
            LlmConfig(baseUrl = "https://api.example.com/v1").chatCompletionsUrl(),
        )
        assertEquals(
            "https://api.example.com/v1/chat/completions",
            LlmConfig(baseUrl = "https://api.example.com/v1/").chatCompletionsUrl(),
        )
        assertEquals(
            "https://api.example.com/v1/chat/completions",
            LlmConfig(baseUrl = "https://api.example.com/v1//").chatCompletionsUrl(),
        )
        assertEquals(
            "https://api.example.com/chat/completions",
            LlmConfig(baseUrl = "https://api.example.com").chatCompletionsUrl(),
        )
        // 首尾空白先去掉
        assertEquals(
            "https://api.example.com/v1/chat/completions",
            LlmConfig(baseUrl = "  https://api.example.com/v1  ").chatCompletionsUrl(),
        )
    }

    @Test
    fun `chatCompletionsUrl 不会重复追加已带的路径`() {
        assertEquals(
            "https://api.example.com/v1/chat/completions",
            LlmConfig(baseUrl = "https://api.example.com/v1/chat/completions").chatCompletionsUrl(),
        )
        // 末尾斜杠会先被去掉，再判断是否已带路径
        assertEquals(
            "https://api.example.com/v1/chat/completions",
            LlmConfig(baseUrl = "https://api.example.com/v1/chat/completions/").chatCompletionsUrl(),
        )
    }

    @Test
    fun `chatCompletionsUrl 空地址返回空串`() {
        assertEquals("", LlmConfig(baseUrl = "").chatCompletionsUrl())
        assertEquals("", LlmConfig(baseUrl = "   ").chatCompletionsUrl())
        assertEquals("", LlmConfig().chatCompletionsUrl())
    }

    @Test
    fun `maskedKey 未配置时显示未填写`() {
        assertEquals("未填写", LlmConfig().maskedKey())
        assertEquals("未填写", LlmConfig(apiKey = "").maskedKey())
        assertEquals("未填写", LlmConfig(apiKey = "    ").maskedKey())
    }

    @Test
    fun `maskedKey 短 Key 全掩码，长 Key 保留首尾四位`() {
        // ≤ 8 位：整体打码，避免泄露
        assertEquals("*", LlmConfig(apiKey = "a").maskedKey())
        assertEquals("********", LlmConfig(apiKey = "abcd1234").maskedKey())
        // 9 位、13 位：中间按实际长度打码
        assertEquals("abcd*fghi", LlmConfig(apiKey = "abcdefghi").maskedKey())
        assertEquals("abcd*****jklm", LlmConfig(apiKey = "abcdefghijklm").maskedKey())
        // 中间最多 12 个星号，整体最长 20 个字符
        val masked = LlmConfig(apiKey = "0123456789abcdefghij").maskedKey()
        assertEquals("0123************ghij", masked)
        assertEquals(20, masked.length)
        // 首尾空白先去掉再计算长度
        assertEquals("********", LlmConfig(apiKey = "  abcd1234  ").maskedKey())
    }
}
