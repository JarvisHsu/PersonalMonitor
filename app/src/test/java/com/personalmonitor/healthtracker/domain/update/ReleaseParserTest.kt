package com.personalmonitor.healthtracker.domain.update

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Release JSON 解析：只认「有 SHA-256、有 APK、HTTPS 下载地址」的发布，
 * 缺任何一项都拒绝，避免在没有校验信息的情况下把包推给用户。
 */
class ReleaseParserTest {
    @Test
    fun `完整发布信息可解析`() {
        val result = ReleaseParser.parse(releaseJson())

        assertTrue(result is ReleaseParseResult.Success)
        val info = (result as ReleaseParseResult.Success).info
        assertEquals("1.8.4", info.versionName)
        assertEquals(20, info.versionCode)
        assertEquals(FAKE_SHA, info.sha256)
        assertEquals("https://github.com/JarvisHsu/PersonalMonitor/releases/download/v1.8.4/app.apk", info.downloadUrl)
        assertEquals(12_345L, info.sizeBytes)
        assertTrue(info.notes.contains("本次更新"))
    }

    @Test
    fun `发布说明没写 versionCode 时返回 null`() {
        val result = ReleaseParser.parse(releaseJson(body = "SHA-256：$FAKE_SHA\n- 修复若干问题"))

        val info = (result as ReleaseParseResult.Success).info
        assertNull(info.versionCode)
    }

    @Test
    fun `SHA-256 标签后的大写摘要被归一为小写`() {
        val result = ReleaseParser.parse(releaseJson(body = "SHA-256：${FAKE_SHA.uppercase()}"))

        assertEquals(FAKE_SHA, (result as ReleaseParseResult.Success).info.sha256)
    }

    @Test
    fun `没有标签但唯一的 64 位十六进制也认作摘要`() {
        assertEquals(FAKE_SHA, ReleaseParser.extractSha256("文件摘要 $FAKE_SHA"))
    }

    @Test
    fun `多个无标签摘要无法判断哪个才是否拒绝`() {
        val other = "f".repeat(64)
        assertNull(ReleaseParser.extractSha256("$FAKE_SHA 与 $other"))
    }

    @Test
    fun `缺少 SHA-256 时解析失败`() {
        val result = ReleaseParser.parse(releaseJson(sha = null))

        assertTrue(result is ReleaseParseResult.Failure)
        assertTrue((result as ReleaseParseResult.Failure).reason.contains("SHA-256"))
    }

    @Test
    fun `没有 APK 资产时解析失败`() {
        val result = ReleaseParser.parse(releaseJson(apkAsset = false))

        assertTrue(result is ReleaseParseResult.Failure)
        assertTrue((result as ReleaseParseResult.Failure).reason.contains("APK"))
    }

    @Test
    fun `非 HTTPS 下载地址被拒绝`() {
        val result = ReleaseParser.parse(releaseJson(downloadUrl = "http://example.com/app.apk"))

        assertTrue(result is ReleaseParseResult.Failure)
    }

    @Test
    fun `GitHub 限流错误 JSON 解析失败`() {
        val result = ReleaseParser.parse("""{"message":"API rate limit exceeded"}""")

        assertTrue(result is ReleaseParseResult.Failure)
        assertTrue((result as ReleaseParseResult.Failure).reason.contains("rate limit"))
    }

    private fun releaseJson(
        body: String = "版本 v1.8.4\nversionCode 20\nSHA-256：$FAKE_SHA\n本次更新：修复若干问题",
        sha: String? = FAKE_SHA,
        apkAsset: Boolean = true,
        downloadUrl: String = "https://github.com/JarvisHsu/PersonalMonitor/releases/download/v1.8.4/app.apk",
    ): String {
        val effectiveBody = if (sha == null) body.replace("SHA-256：$FAKE_SHA", "未公布摘要") else body
        val assets = JSONArray()
        if (apkAsset) {
            assets.put(
                JSONObject()
                    .put("name", "PersonalMonitor-v1.8.4.apk")
                    .put("size", 12_345L)
                    .put("browser_download_url", downloadUrl),
            )
        }
        return JSONObject()
            .put("tag_name", "v1.8.4")
            .put("body", effectiveBody)
            .put("assets", assets)
            .toString()
    }

    private companion object {
        const val FAKE_SHA = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"
    }
}
