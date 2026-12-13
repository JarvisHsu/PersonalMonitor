package com.personalmonitor.healthtracker.domain.llm

import org.json.JSONArray
import org.json.JSONObject

/**
 * OpenAI 兼容接口的报文拼装与回包解析（org.json，与反编译实现一致）。
 */
object LlmWire {
    fun buildRequestBody(
        model: String,
        systemPrompt: String,
        userContent: String,
    ): String {
        val messages = JSONArray()
        messages.put(JSONObject().put("role", "system").put("content", systemPrompt))
        messages.put(JSONObject().put("role", "user").put("content", userContent))
        return JSONObject()
            .put("model", model)
            .put("messages", messages)
            .put("temperature", 0)
            .put("stream", false)
            .toString()
    }

    fun parseContent(body: String): String? {
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return null
        val choices = root.optJSONArray("choices") ?: return null
        if (choices.length() == 0) {
            return null
        }
        val first = choices.optJSONObject(0) ?: return null
        val message = first.optJSONObject("message") ?: return null
        val content = message.optString("content")
        return content.takeIf { it.isNotBlank() }
    }

    fun parseErrorMessage(body: String?): String? {
        if (body.isNullOrBlank()) {
            return null
        }
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return null
        return when (val error = root.opt("error")) {
            is JSONObject -> error.optString("message").takeIf { it.isNotBlank() }
            is String -> error.takeIf { it.isNotBlank() }
            else -> null
        }
    }
}
