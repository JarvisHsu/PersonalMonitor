package com.jarvisxxu.healthtracker.domain

object VitalsValidator {
    const val SYSTOLIC_MIN = 60
    const val SYSTOLIC_MAX = 260
    const val DIASTOLIC_MIN = 30
    const val DIASTOLIC_MAX = 160
    const val PULSE_MIN = 30
    const val PULSE_MAX = 220
    const val WEIGHT_MIN = 20.0
    const val WEIGHT_MAX = 300.0

    sealed interface Result {
        data object Ok : Result

        data class Error(
            val message: String,
        ) : Result
    }

    fun validate(
        systolic: Int?,
        diastolic: Int?,
        pulse: Int?,
        weightKg: Double?,
    ): Result {
        if (systolic == null && diastolic == null && pulse == null && weightKg == null) {
            return Result.Error("至少填写一项指标")
        }
        if (systolic != null && (systolic < SYSTOLIC_MIN || systolic > SYSTOLIC_MAX)) {
            return Result.Error("高压需在 60~260 mmHg 之间")
        }
        if (diastolic != null && (diastolic < DIASTOLIC_MIN || diastolic > DIASTOLIC_MAX)) {
            return Result.Error("低压需在 30~160 mmHg 之间")
        }
        if (pulse != null && (pulse < PULSE_MIN || pulse > PULSE_MAX)) {
            return Result.Error("脉搏需在 30~220 次/分之间")
        }
        if (weightKg != null && (weightKg < WEIGHT_MIN || weightKg > WEIGHT_MAX)) {
            return Result.Error("体重需在 20~300 kg 之间")
        }
        if (systolic != null && diastolic != null && systolic <= diastolic) {
            return Result.Error("高压必须大于低压")
        }
        return Result.Ok
    }
}
