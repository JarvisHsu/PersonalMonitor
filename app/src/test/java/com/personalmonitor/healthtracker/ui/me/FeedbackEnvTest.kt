package com.personalmonitor.healthtracker.ui.me

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.util.Locale

/**
 * 反馈环境信息：固定四行、只含版本/API/机型/语言。
 *
 * 隐私红线在这里用测试钉住：任何血压、脉搏、体重样例值与档案姓名都不允许出现在
 * 自动附加的文本里，避免以后有人「顺手」把页面上的数据塞进来。
 */
class FeedbackEnvTest {
    private val env =
        FeedbackEnv.build(
            versionName = "1.8.2-debug",
            versionCode = 18,
            apiLevel = 34,
            model = "Pixel 7",
            locale = Locale.SIMPLIFIED_CHINESE,
        )

    @Test
    fun `环境信息固定四行且包含版本API机型与语言`() {
        assertEquals(
            listOf(
                "App: 1.8.2-debug (18)",
                "Android: API 34",
                "机型: Pixel 7",
                "语言: zh-CN",
            ),
            env.lines(),
        )
    }

    @Test
    fun `环境信息不包含健康数值与档案姓名`() {
        val forbidden = listOf("120/80", "120", "80", "72", "70.5", "175", "张三", "李四")
        forbidden.forEach { sample ->
            assertFalse("环境信息不应包含「$sample」", env.contains(sample))
        }
    }

    @Test
    fun `描述与环境信息之间空一行`() {
        assertEquals(
            "保存后趋势页没有新点\n\n$env",
            FeedbackEnv.withDescription("保存后趋势页没有新点", env),
        )
    }
}
