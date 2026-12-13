package com.personalmonitor.healthtracker.domain

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 体征量程与跨指标规则的边界测试。
 *
 * 错误文案会直接展示给用户，所以这里同时锁住「边界值本身通过」与「越界一个单位报错」，
 * 并对 [VitalsValidator.Result.Ok] / [VitalsValidator.Result.Error] 的类型与中文文案逐字断言。
 */
class VitalsValidatorTest {
    private val ok = VitalsValidator.Result.Ok

    private fun error(message: String): VitalsValidator.Result = VitalsValidator.Result.Error(message)

    private fun validate(
        systolic: Int? = null,
        diastolic: Int? = null,
        pulse: Int? = null,
        weightKg: Double? = null,
    ): VitalsValidator.Result = VitalsValidator.validate(systolic, diastolic, pulse, weightKg)

    // ---- 空输入 ----

    @Test
    fun `所有指标都为空时提示至少填写一项`() {
        assertEquals(error("至少填写一项指标"), validate())
    }

    @Test
    fun `体重为 NaN 或无穷时报错`() {
        // NaN / Infinity 与上下界比较恒为 false，不显式拦掉会被当成合法值入库
        assertEquals(error("体重需在 20~300 kg 之间"), validate(weightKg = Double.NaN))
        assertEquals(error("体重需在 20~300 kg 之间"), validate(weightKg = Double.POSITIVE_INFINITY))
        assertEquals(error("体重需在 20~300 kg 之间"), validate(weightKg = Double.NEGATIVE_INFINITY))
    }

    // ---- 高压 ----

    @Test
    fun `高压下界 60 通过`() {
        assertEquals(ok, validate(systolic = 60))
    }

    @Test
    fun `高压低于下界报错`() {
        assertEquals(error("高压需在 60~260 mmHg 之间"), validate(systolic = 59))
    }

    @Test
    fun `高压上界 260 通过`() {
        assertEquals(ok, validate(systolic = 260))
    }

    @Test
    fun `高压高于上界报错`() {
        assertEquals(error("高压需在 60~260 mmHg 之间"), validate(systolic = 261))
    }

    // ---- 低压 ----

    @Test
    fun `低压下界 30 通过`() {
        assertEquals(ok, validate(diastolic = 30))
    }

    @Test
    fun `低压低于下界报错`() {
        assertEquals(error("低压需在 30~160 mmHg 之间"), validate(diastolic = 29))
    }

    @Test
    fun `低压上界 160 通过`() {
        assertEquals(ok, validate(diastolic = 160))
    }

    @Test
    fun `低压高于上界报错`() {
        assertEquals(error("低压需在 30~160 mmHg 之间"), validate(diastolic = 161))
    }

    // ---- 脉搏 ----

    @Test
    fun `脉搏下界 30 通过`() {
        assertEquals(ok, validate(pulse = 30))
    }

    @Test
    fun `脉搏低于下界报错`() {
        assertEquals(error("脉搏需在 30~220 次/分之间"), validate(pulse = 29))
    }

    @Test
    fun `脉搏上界 220 通过`() {
        assertEquals(ok, validate(pulse = 220))
    }

    @Test
    fun `脉搏高于上界报错`() {
        assertEquals(error("脉搏需在 30~220 次/分之间"), validate(pulse = 221))
    }

    // ---- 体重 ----

    @Test
    fun `体重下界 20 通过`() {
        assertEquals(ok, validate(weightKg = 20.0))
    }

    @Test
    fun `体重低于下界报错`() {
        assertEquals(error("体重需在 20~300 kg 之间"), validate(weightKg = 19.9))
    }

    @Test
    fun `体重上界 300 通过`() {
        assertEquals(ok, validate(weightKg = 300.0))
    }

    @Test
    fun `体重高于上界报错`() {
        assertEquals(error("体重需在 20~300 kg 之间"), validate(weightKg = 300.1))
    }

    // ---- 跨指标规则 ----

    @Test
    fun `高压等于低压报错`() {
        assertEquals(error("高压必须大于低压"), validate(systolic = 120, diastolic = 120))
    }

    @Test
    fun `高压小于低压报错`() {
        assertEquals(error("高压必须大于低压"), validate(systolic = 80, diastolic = 120))
    }

    @Test
    fun `高压大于低压通过`() {
        assertEquals(ok, validate(systolic = 120, diastolic = 80))
    }

    @Test
    fun `量程错误优先于跨指标规则`() {
        // 300/250：两条都越界时先报高压量程，而不是先报高压必须大于低压
        assertEquals(error("高压需在 60~260 mmHg 之间"), validate(systolic = 300, diastolic = 250))
    }

    // ---- 组合与单项 ----

    @Test
    fun `全部取下界时通过`() {
        assertEquals(ok, validate(systolic = 60, diastolic = 30, pulse = 30, weightKg = 20.0))
    }

    @Test
    fun `全部取上界时通过`() {
        assertEquals(ok, validate(systolic = 260, diastolic = 160, pulse = 220, weightKg = 300.0))
    }

    @Test
    fun `只填高压通过`() {
        assertEquals(ok, validate(systolic = 120))
    }

    @Test
    fun `只填低压通过`() {
        assertEquals(ok, validate(diastolic = 80))
    }

    @Test
    fun `只填脉搏通过`() {
        assertEquals(ok, validate(pulse = 72))
    }

    @Test
    fun `只填体重通过`() {
        assertEquals(ok, validate(weightKg = 60.0))
    }
}
