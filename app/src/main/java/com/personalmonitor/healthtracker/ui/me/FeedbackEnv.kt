package com.personalmonitor.healthtracker.ui.me

import android.os.Build
import com.personalmonitor.healthtracker.BuildConfig
import java.util.Locale

/**
 * 反馈弹窗自动附加的环境信息。
 *
 * 只有版本、Android API 等级、机型、语言四项，**不包含**健康数值、档案姓名、
 * 数据库内容或文件路径（仓库 AGENTS.md 的隐私红线）。[build] 是纯函数，
 * 上下文数据全部由参数传入，便于单测；[current] 只在 Android 运行时采集。
 */
object FeedbackEnv {
    fun build(
        versionName: String,
        versionCode: Int,
        apiLevel: Int,
        model: String,
        locale: Locale,
    ): String =
        buildString {
            append("App: ")
                .append(versionName)
                .append(" (")
                .append(versionCode)
                .append(")\n")
            append("Android: API ").append(apiLevel).append('\n')
            append("机型: ").append(model).append('\n')
            append("语言: ").append(locale.toLanguageTag())
        }

    /** 采集当前设备环境；机型与系统版本走 [Build]，语言走默认 [Locale]。 */
    fun current(): String =
        build(
            versionName = BuildConfig.VERSION_NAME,
            versionCode = BuildConfig.VERSION_CODE,
            apiLevel = Build.VERSION.SDK_INT,
            model = Build.MODEL.orEmpty(),
            locale = Locale.getDefault(),
        )

    /**
     * 「描述 + 空行 + 环境信息 +（可选）诊断日志」，复制与分享共用同一份文本。
     *
     * [diagnostics] 为空时不追加任何内容，保持旧格式兼容；日志里的字段由 [DiagnosticsLog]
     * 的调用点约束，不包含健康数值与个人信息。
     */
    fun withDescription(
        description: String,
        env: String,
        diagnostics: String = "",
    ): String =
        buildString {
            append(description.trimEnd())
            append("\n\n")
            append(env)
            if (diagnostics.isNotBlank()) {
                append("\n\n诊断日志：\n")
                append(diagnostics.trim())
            }
        }
}
