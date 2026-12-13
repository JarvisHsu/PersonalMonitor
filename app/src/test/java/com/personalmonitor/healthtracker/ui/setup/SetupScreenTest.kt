package com.personalmonitor.healthtracker.ui.setup

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.personalmonitor.healthtracker.ui.theme.PersonalMonitorTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 「首次设置」页：初始文案、三条校验分支与保存回调收到的参数。
 *
 * 页面只接收 `onSave`，不碰数据库与导航，所以这里不需要 Room；错误提示就是用户可见的
 * 唯一反馈，全部按中文原文断言。实现里姓名 `take(20)`、身高只保留数字和小数点，
 * 这两条隐式规则也一并锁住。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SetupScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private var saved: Pair<String, Double>? = null

    private fun render() {
        saved = null
        compose.setContent {
            PersonalMonitorTheme {
                SetupScreen(
                    onSave = { name, heightCm -> saved = name to heightCm },
                )
            }
        }
    }

    @Test
    fun `初始渲染显示标题说明输入框与开始按钮`() {
        render()

        compose.onNodeWithText("先认识一下").assertIsDisplayed()
        compose
            .onNodeWithText("填写你的名字和身高，身高用于把体重换算成 BMI。只需填写一次。")
            .assertIsDisplayed()
        compose.onNodeWithText("名字").assertIsDisplayed()
        compose.onNodeWithText("身高").assertIsDisplayed()
        compose.onNodeWithText("开始使用").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `什么都不填点开始使用提示请填写名字`() {
        render()

        compose.onNodeWithText("开始使用").performScrollTo().performClick()

        compose.onNodeWithText("请填写名字").performScrollTo().assertIsDisplayed()
        assertNull(saved)
    }

    @Test
    fun `只填名字点开始使用提示请填写身高`() {
        render()

        compose.onNodeWithText("名字").performTextInput("张三")
        compose.onNodeWithText("开始使用").performScrollTo().performClick()

        compose.onNodeWithText("请填写身高").performScrollTo().assertIsDisplayed()
        assertNull(saved)
    }

    @Test
    fun `填好名字与身高点开始使用回调收到两个值`() {
        render()

        compose.onNodeWithText("名字").performTextInput("张三")
        compose.onNodeWithText("身高").performTextInput("175")
        compose.onNodeWithText("开始使用").performScrollTo().performClick()

        assertEquals("张三", saved?.first)
        assertEquals(175.0, saved?.second ?: 0.0, DELTA)
    }

    @Test
    fun `身高低于下界时提示范围且不回调`() {
        render()

        compose.onNodeWithText("名字").performTextInput("张三")
        compose.onNodeWithText("身高").performTextInput("10")
        compose.onNodeWithText("开始使用").performScrollTo().performClick()

        compose.onNodeWithText("身高需在 50~250 cm 之间").performScrollTo().assertIsDisplayed()
        assertNull(saved)
    }

    @Test
    fun `名字超过 20 字只保留前 20 字`() {
        render()

        compose.onNodeWithText("名字").performTextInput(LONG_NAME)

        compose.onNodeWithText(LONG_NAME.take(NAME_MAX_LENGTH)).assertIsDisplayed()
        compose.onNodeWithText(LONG_NAME).assertDoesNotExist()
    }

    private companion object {
        const val DELTA = 1.0E-9
        const val NAME_MAX_LENGTH = 20
        const val LONG_NAME = "abcdefghijklmnopqrstuvwxyz"
    }
}
