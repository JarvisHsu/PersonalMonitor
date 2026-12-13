package com.personalmonitor.healthtracker.ui.me

import org.junit.Assert.assertEquals
import org.junit.Test

/** 反馈入口的 Issue 链接构造：仓库固定、模板参数正确。 */
class IssueLinksTest {
    @Test
    fun `反馈问题链接指向 bug report 模板`() {
        assertEquals(
            "https://github.com/JarvisHsu/PersonalMonitor/issues/new?template=bug_report.md",
            IssueLinks.newIssueUrl(IssueKind.BUG),
        )
    }

    @Test
    fun `功能建议链接指向 feature request 模板`() {
        assertEquals(
            "https://github.com/JarvisHsu/PersonalMonitor/issues/new?template=feature_request.md",
            IssueLinks.newIssueUrl(IssueKind.FEATURE),
        )
    }
}
