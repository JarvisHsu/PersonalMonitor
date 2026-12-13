package com.personalmonitor.healthtracker.domain

import com.personalmonitor.healthtracker.domain.llm.LlmWire
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * [LlmWire] 的请求体拼装与回包解析测试。
 *
 * 这里对应的是「OpenAI 兼容」这条弱契约：请求字段少一个、错误信息少一层，
 * 用户看到的就是「接口返回结构不符合预期」这种无法排查的提示。
 */
class LlmWireTest {
    @Test
    fun `buildRequestBody 只包含协议必需字段`() {
        val body = LlmWire.buildRequestBody(model = "gpt-4o-mini", systemPrompt = "系统提示", userContent = "用户文本")
        val root = JSONObject(body)

        assertEquals("gpt-4o-mini", root.getString("model"))
        assertEquals(0, root.getInt("temperature"))
        assertFalse(root.getBoolean("stream"))
        assertEquals(4, root.length())
        assertFalse(root.has("max_tokens"))

        val messages = root.getJSONArray("messages")
        assertEquals(2, messages.length())
        assertEquals("system", messages.getJSONObject(0).getString("role"))
        assertEquals("系统提示", messages.getJSONObject(0).getString("content"))
        assertEquals("user", messages.getJSONObject(1).getString("role"))
        assertEquals("用户文本", messages.getJSONObject(1).getString("content"))
    }

    @Test
    fun `buildRequestBody 对引号 换行 反斜杠做 JSON 转义`() {
        val userContent = "第一行\n\"带引号\" \\ 反斜杠"
        val root = JSONObject(LlmWire.buildRequestBody(model = "m", systemPrompt = "s", userContent = userContent))

        assertEquals(userContent, root.getJSONArray("messages").getJSONObject(1).getString("content"))
    }

    @Test
    fun `parseContent 提取 choices 首条的 message content`() {
        val body =
            """
            {"id":"chatcmpl-1","choices":[{"index":0,"message":{"role":"assistant",
             "content":"{\"records\":[]}"},"finish_reason":"stop"}]}
            """.trimIndent()

        assertEquals("""{"records":[]}""", LlmWire.parseContent(body))

        val twoChoices = """{"choices":[{"message":{"content":"first"}},{"message":{"content":"second"}}]}"""
        assertEquals("first", LlmWire.parseContent(twoChoices))

        // 内容原样返回，不 trim
        assertEquals("  hi  ", LlmWire.parseContent("""{"choices":[{"message":{"content":"  hi  "}}]}"""))
    }

    @Test
    fun `parseContent 结构不符时返回 null`() {
        assertNull(LlmWire.parseContent("not json"))
        assertNull(LlmWire.parseContent("[]"))
        assertNull(LlmWire.parseContent("{}"))
        assertNull(LlmWire.parseContent("""{"choices":[]}"""))
        assertNull(LlmWire.parseContent("""{"choices":{}}"""))
        assertNull(LlmWire.parseContent("""{"choices":[{}]}"""))
        assertNull(LlmWire.parseContent("""{"choices":[{"message":{}}]}"""))
        assertNull(LlmWire.parseContent("""{"choices":[{"message":{"content":null}}]}"""))
        assertNull(LlmWire.parseContent("""{"choices":[{"message":{"content":"   "}}]}"""))
        assertNull(LlmWire.parseContent(""))
    }

    @Test
    fun `parseErrorMessage 提取对象或字符串形式的错误信息`() {
        val objectError = """{"error":{"message":"Incorrect API key provided","type":"invalid_request_error"}}"""
        assertEquals("Incorrect API key provided", LlmWire.parseErrorMessage(objectError))
        assertEquals("quota exceeded", LlmWire.parseErrorMessage("""{"error":"quota exceeded"}"""))
        assertNull(LlmWire.parseErrorMessage("""{"error":{}}"""))
        assertNull(LlmWire.parseErrorMessage("""{"error":{"message":"   "}}"""))
        assertNull(LlmWire.parseErrorMessage("""{"error":null}"""))
        assertNull(LlmWire.parseErrorMessage("""{"message":"没有 error 字段"}"""))
        assertNull(LlmWire.parseErrorMessage("not json"))
        assertNull(LlmWire.parseErrorMessage(null))
        assertNull(LlmWire.parseErrorMessage(""))
        assertNull(LlmWire.parseErrorMessage("   "))
    }
}
