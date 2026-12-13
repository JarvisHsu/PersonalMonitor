package com.personalmonitor.healthtracker.ui.me

/** GitHub Issue 模板类型；对应仓库 .github/ISSUE_TEMPLATE 下的模板文件。 */
enum class IssueKind(
    val template: String,
) {
    BUG("bug_report.md"),
    FEATURE("feature_request.md"),
}

/** GitHub 新建 Issue 链接的纯函数构造，便于单测。 */
object IssueLinks {
    private const val NEW_ISSUE_BASE_URL = "https://github.com/JarvisHsu/PersonalMonitor/issues/new"

    fun newIssueUrl(kind: IssueKind): String = "$NEW_ISSUE_BASE_URL?template=${kind.template}"
}
