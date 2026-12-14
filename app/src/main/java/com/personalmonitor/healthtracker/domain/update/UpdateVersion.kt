package com.personalmonitor.healthtracker.domain.update

/**
 * 版本比较：**优先 versionCode**，缺失时退回 versionName 的语义化比对。
 *
 * 纯函数，不读 BuildConfig、不联网，方便直接单测。解析不出版本号时一律返回
 * 「不是更新」——宁可漏一次提示，也不能把旧包当新包推荐给用户。
 */
object UpdateVersion {
    /**
     * 远端版本是否比当前新。
     *
     * [remoteVersionCode] 非空时只看它：`versionCode` 是 Android 的权威版本号，
     * 发布说明里的 `versionName` 只用于展示。为空时（发布说明没写 `versionCode N`）
     * 才比较 [remoteVersionName] 与 [currentVersionName]。
     */
    fun isNewer(
        remoteVersionName: String?,
        remoteVersionCode: Int?,
        currentVersionName: String,
        currentVersionCode: Int,
    ): Boolean {
        if (remoteVersionCode != null) return remoteVersionCode > currentVersionCode
        val remote = parseVersionName(remoteVersionName) ?: return false
        val current = parseVersionName(currentVersionName) ?: return false
        return compare(remote, current) > 0
    }

    /**
     * 把 `v1.8.4` / `1.8.3-debug` / `1.8` 解析成数字段；不是版本号时返回 null。
     *
     * 只取开头连续的数字与点：debug 包的 `-debug` 后缀不会影响比较。
     */
    fun parseVersionName(name: String?): List<Int>? {
        val text = name?.trim().orEmpty()
        if (text.isEmpty()) return null
        val withoutPrefix = if (text.startsWith("v") || text.startsWith("V")) text.substring(1) else text
        if (withoutPrefix.isEmpty()) return null
        val numeric = StringBuilder()
        for (ch in withoutPrefix) {
            if (ch.isDigit() || ch == '.') {
                numeric.append(ch)
            } else {
                break
            }
        }
        val cleaned = numeric.toString().trim('.')
        if (cleaned.isEmpty()) return null
        return cleaned.split('.').map { it.toIntOrNull() ?: return null }
    }

    /** 按数字段比较，缺的段按 0 处理：`1.8` 与 `1.8.0` 相等。 */
    fun compare(
        left: List<Int>,
        right: List<Int>,
    ): Int {
        val size = maxOf(left.size, right.size)
        for (index in 0 until size) {
            val leftPart = left.getOrElse(index) { 0 }
            val rightPart = right.getOrElse(index) { 0 }
            if (leftPart != rightPart) return leftPart.compareTo(rightPart)
        }
        return 0
    }
}
