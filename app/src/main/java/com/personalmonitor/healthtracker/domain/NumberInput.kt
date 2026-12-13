package com.personalmonitor.healthtracker.domain

object NumberInput {
    const val MAX_LENGTH = 6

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
    ): String {
        val sb = StringBuilder()
        var hasDecimal = false
        for (raw in input) {
            val c = toHalfWidth(raw)
            if (c.isDigit()) {
                sb.append(c)
            } else if (allowDecimal && c == '.' && !hasDecimal) {
                sb.append('.')
                hasDecimal = true
            }
            if (sb.length >= MAX_LENGTH) break
        }
        return sb.toString()
    }

    /** 全角数字 → 半角；「．」「。」→ 半角小数点。 */
    private fun toHalfWidth(c: Char): Char =
        when (c) {
            in '０'..'９' -> '0' + (c - '０')
            '．', '。' -> '.'
            else -> c
        }
}
