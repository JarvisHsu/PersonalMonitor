package com.personalmonitor.healthtracker.domain.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 版本比较：versionCode 优先、缺失时语义化、解析失败一律「不是更新」。 */
class UpdateVersionTest {
    @Test
    fun `版本号更大时是更新`() {
        assertTrue(UpdateVersion.isNewer("1.8.4", null, "1.8.3", 19))
    }

    @Test
    fun `版本号相同时不是更新`() {
        assertFalse(UpdateVersion.isNewer("1.8.3", null, "1.8.3", 19))
    }

    @Test
    fun `版本号更小时不是更新`() {
        assertFalse(UpdateVersion.isNewer("1.7.9", null, "1.8.3", 19))
    }

    @Test
    fun `versionCode 优先于 versionName`() {
        assertTrue(UpdateVersion.isNewer("1.0.0", 20, "1.8.3", 19))
    }

    @Test
    fun `versionCode 相同则不再看更新的 versionName`() {
        assertFalse(UpdateVersion.isNewer("2.0.0", 19, "1.8.3", 19))
    }

    @Test
    fun `缺失 versionCode 时退回语义化比较`() {
        assertTrue(UpdateVersion.isNewer("v1.8.4", null, "1.8.3", 19))
        assertFalse(UpdateVersion.isNewer("v1.8.2", null, "1.8.3", 19))
    }

    @Test
    fun `debug 后缀不影响版本比较`() {
        assertFalse(UpdateVersion.isNewer("1.8.3", null, "1.8.3-debug", 19))
        assertTrue(UpdateVersion.isNewer("1.8.4", null, "1.8.3-debug", 19))
    }

    @Test
    fun `缺段版本号按零补齐`() {
        assertEquals(0, UpdateVersion.compare(listOf(1, 8), listOf(1, 8, 0)))
        assertFalse(UpdateVersion.isNewer("1.8", null, "1.8.0", 19))
    }

    @Test
    fun `无法解析的版本号不当作更新`() {
        assertNull(UpdateVersion.parseVersionName("latest"))
        assertFalse(UpdateVersion.isNewer("latest", null, "1.8.3", 19))
        assertFalse(UpdateVersion.isNewer(null, null, "1.8.3", 19))
        assertFalse(UpdateVersion.isNewer("1.8.4", null, "unknown", 19))
    }
}
