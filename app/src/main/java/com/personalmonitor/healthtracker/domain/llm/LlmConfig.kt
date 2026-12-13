package com.personalmonitor.healthtracker.domain.llm

/**
 * 大模型连接配置。默认全部为空，由用户在「大模型辅助配置」里填写。
 */
data class LlmConfig(
    val baseUrl: String = "",
    val apiKey: String = "",
    val model: String = "",
) {
    val isComplete: Boolean
        get() = baseUrl.isNotBlank() && apiKey.isNotBlank() && model.isNotBlank()

    /** 兼容 OpenAI 协议：baseUrl 可以带也可以不带 `/chat/completions`。 */
    fun chatCompletionsUrl(): String {
        val base = baseUrl.trim().trimEnd('/')
        if (base.isEmpty()) return ""
        return if (base.endsWith("/chat/completions")) base else "$base/chat/completions"
    }

    /** 界面上展示用的脱敏 key。 */
    fun maskedKey(): String {
        val key = apiKey.trim()
        if (key.isEmpty()) return "未填写"
        if (key.length <= 8) return "*".repeat(key.length)
        return key.take(4) + "*".repeat((key.length - 8).coerceAtMost(12)) + key.takeLast(4)
    }
}
