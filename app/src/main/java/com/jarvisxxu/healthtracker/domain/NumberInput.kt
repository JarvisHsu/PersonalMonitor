package com.jarvisxxu.healthtracker.domain

object NumberInput {
    const val MAX_LENGTH = 6

    fun sanitize(
        input: String,
        allowDecimal: Boolean,
    ): String {
        val sb = StringBuilder()
        var hasDecimal = false
        for (c in input) {
            if (c.isDigit()) {
                sb.append(c)
            } else if (allowDecimal && (c == '.' || c == '。') && !hasDecimal) {
                sb.append('.')
                hasDecimal = true
            }
            if (sb.length >= MAX_LENGTH) break
        }
        return sb.toString()
    }
}
