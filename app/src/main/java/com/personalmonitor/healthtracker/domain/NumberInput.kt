package com.personalmonitor.healthtracker.domain

object NumberInput {
    const val MAX_LENGTH = 6

    /**
     * 一次输入净化后的结果。
     *
     * [decimalRejected] 为 true 表示这是血压/脉搏这类整数字段，但用户输入里带了小数点：
     * 小数点及其后的小数部分被整个丢掉（`120.5` → `120`，而不是把数字拼成 `1205`），
     * 调用方据此给出「高压仅支持整数」这类一次性提示。
     */
    data class Sanitized(
        val text: String,
        val decimalRejected: Boolean = false,
    )

    /**
     * 把输入框里的文本净化成可解析的数字串。
     *
     * 除了过滤非法字符，还会把全角数字与全角小数点归一化成半角：
     * 中文输入法下很容易打出 `１２３`、`１．５`，不归一化的话
     * `toDoubleOrNull()` 会失败，用户只看到「请检查输入」却不知道为什么。
     */
    fun sanitize(
        input: String,
        allowDecimal: Boolean,
    ): String = sanitizeDetailed(input, allowDecimal).text

    fun sanitizeDetailed(
        input: String,
        allowDecimal: Boolean,
    ): Sanitized {
        val sb = StringBuilder()
        var hasDecimal = false
        for (raw in input) {
            val c = toHalfWidth(raw)
            if (c.isDigit()) {
                sb.append(c)
            } else if (c == '.') {
                if (!allowDecimal) {
                    // 整数字段：小数点后的小数部分直接丢弃，避免 120.5 被拼成 1205。
                    return Sanitized(sb.toString(), decimalRejected = true)
                }
                if (!hasDecimal) {
                    sb.append('.')
                    hasDecimal = true
                }
            }
            if (sb.length >= MAX_LENGTH) break
        }
        return Sanitized(sb.toString())
    }

    /** 全角数字 → 半角；「．」「。」→ 半角小数点。 */
    private fun toHalfWidth(c: Char): Char =
        when (c) {
            in '０'..'９' -> '0' + (c - '０')
            '．', '。' -> '.'
            else -> c
        }
}
