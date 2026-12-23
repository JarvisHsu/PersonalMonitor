package com.personalmonitor.healthtracker.ui.common

import com.personalmonitor.healthtracker.domain.TimeUtils

/**
 * 「默认测量时间」是否跟随当前时间。
 *
 * 表单里的 measuredAt 默认表示「这次测量发生的时间」：
 * - 用户手动选过时间（[timeManuallySet]）：永远保留用户选的值，跨天也不动；
 * - 表单还空着（[userEdited] = false）：就是现在，跟随 now；
 * - 用户填过数值但没手动改过时间：同一天内保留第一笔输入时看到的时间，避免边打字边跳分钟；
 *   但日期一旦不是今天（跨过 0 点、进程被回收后第二天恢复），必须回到 now，
 *   否则今天保存的记录会带着昨天的日期入库。
 */
fun displayedMeasurementTime(
    now: Long,
    current: Long,
    userEdited: Boolean,
    timeManuallySet: Boolean = false,
): Long =
    when {
        timeManuallySet -> current
        !userEdited -> now
        TimeUtils.formatDate(current) == TimeUtils.formatDate(now) -> current
        else -> now
    }

/** 按 [displayedMeasurementTime] 的规则刷新表单里的 measuredAt。 */
fun refreshDefaultMeasurementTime(
    form: VitalsFormState,
    now: Long,
): VitalsFormState =
    form.copy(
        measuredAt =
            displayedMeasurementTime(
                now = now,
                current = form.measuredAt,
                userEdited = form.hasUserEdits,
                timeManuallySet = form.timeManuallySet,
            ),
    )
