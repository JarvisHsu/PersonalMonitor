package com.personalmonitor.healthtracker.ui.common

/**
 * 「默认测量时间」是否跟随当前时间。
 *
 * 表单里的 measuredAt 只在页面打开时取一次；用户停留几分钟再保存，记录就会落到旧时刻。
 * 规则：表单还是空的（没填数值、没手动改过时间）时跟随 now；用户一旦动过就固定下来，
 * 自动刷新绝不覆盖用户的选择。抽成纯函数，方便直接传 now 断言（issue #19 第 4 项）。
 */
fun displayedMeasurementTime(
    now: Long,
    current: Long,
    userEdited: Boolean,
): Long = if (userEdited) current else now

/** 按 [displayedMeasurementTime] 的规则刷新表单里的 measuredAt。 */
fun refreshDefaultMeasurementTime(
    form: VitalsFormState,
    now: Long,
): VitalsFormState =
    form.copy(
        measuredAt = displayedMeasurementTime(now, form.measuredAt, form.hasUserEdits),
    )
