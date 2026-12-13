package com.personalmonitor.healthtracker.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 数字输入过滤的边界测试。
 *
 * [NumberInput.sanitize] 是输入框的唯一守卫：它决定用户能敲进什么字符、小数点怎么归一化、
 * 长度截断发生在哪一步。下面按「非法字符 / 小数点 / 全角句号 / 长度 / 前导 0 / 空串」逐项锁住，
 * 并在注释里标出几处与直觉不符的当前行为，供主控评估。
 */
class NumberInputTest {
    @Test
    fun `长度上限为 6`() {
        assertEquals(6, NumberInput.MAX_LENGTH)
    }

    @Test
    fun `整数输入原样保留`() {
        assertEquals("120", NumberInput.sanitize("120", allowDecimal = false))
    }

    @Test
    fun `非法字符被过滤`() {
        assertEquals("12080", NumberInput.sanitize("12a0 b8-0", allowDecimal = false))
    }

    @Test
    fun `负号被过滤`() {
        assertEquals("70", NumberInput.sanitize("-70", allowDecimal = false))
    }

    @Test
    fun `中文输入被过滤`() {
        assertEquals("8050", NumberInput.sanitize("血压8050", allowDecimal = false))
    }

    @Test
    fun `整数字段遇到小数点时只保留整数部分`() {
        // issue #19：旧行为是把小数点删掉留下 "725"，120.5 变成 1205 再报越界，用户看不懂
        assertEquals("72", NumberInput.sanitize("72.5", allowDecimal = false))
    }

    @Test
    fun `整数字段的小数输入被标记拒绝`() {
        val result = NumberInput.sanitizeDetailed("120.5", allowDecimal = false)

        assertEquals("120", result.text)
        assertTrue(result.decimalRejected)
    }

    @Test
    fun `合法整数输入不会被标记拒绝`() {
        val result = NumberInput.sanitizeDetailed("120", allowDecimal = false)

        assertEquals("120", result.text)
        assertFalse(result.decimalRejected)
    }

    @Test
    fun `体重字段的一位小数原样保留且不标记拒绝`() {
        val result = NumberInput.sanitizeDetailed("70.5", allowDecimal = true)

        assertEquals("70.5", result.text)
        assertFalse(result.decimalRejected)
    }

    @Test
    fun `允许小数时保留小数点`() {
        assertEquals("72.5", NumberInput.sanitize("72.5", allowDecimal = true))
    }

    @Test
    fun `第二个小数点被丢弃`() {
        assertEquals("72.35", NumberInput.sanitize("72.3.5", allowDecimal = true))
    }

    @Test
    fun `全角句号归一化为小数点`() {
        assertEquals("72.5", NumberInput.sanitize("72。5", allowDecimal = true))
    }

    @Test
    fun `全角句号在禁止小数时也被当成小数点截断`() {
        assertEquals("72", NumberInput.sanitize("72。5", allowDecimal = false))
    }

    @Test
    fun `允许以小数点开头`() {
        assertEquals(".5", NumberInput.sanitize(".5", allowDecimal = true))
    }

    @Test
    fun `超过上限的部分被截断`() {
        assertEquals("123456", NumberInput.sanitize("123456789", allowDecimal = false))
    }

    @Test
    fun `恰好六位时完整保留`() {
        assertEquals("123456", NumberInput.sanitize("123456", allowDecimal = false))
    }

    @Test
    fun `小数点计入长度上限`() {
        // 12345.6 的第六个字符是小数点，截断后留下 "12345."：
        // toDoubleOrNull 会把它解析成 12345.0，小数部分被静默丢弃
        assertEquals("12345.", NumberInput.sanitize("12345.6", allowDecimal = true))
    }

    @Test
    fun `前导 0 不会被去掉`() {
        assertEquals("007", NumberInput.sanitize("007", allowDecimal = false))
    }

    @Test
    fun `全角数字归一化为半角`() {
        // 中文输入法下很容易打出全角数字：不归一化时 toDoubleOrNull 会失败，体重输入直接失效
        assertEquals("123", NumberInput.sanitize("１２３", allowDecimal = false))
        assertEquals("72.5", NumberInput.sanitize("７２．５", allowDecimal = true))
    }

    @Test
    fun `空串返回空串`() {
        assertEquals("", NumberInput.sanitize("", allowDecimal = true))
    }

    @Test
    fun `纯非法字符返回空串`() {
        assertEquals("", NumberInput.sanitize("abc", allowDecimal = false))
    }
}
