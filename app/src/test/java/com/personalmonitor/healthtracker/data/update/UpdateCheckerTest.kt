package com.personalmonitor.healthtracker.data.update

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 检查更新：网络异常、限流、坏 JSON 全部收敛成 Unavailable，**不向 UI 抛异常**。
 * 用假 transport，不联网。
 */
class UpdateCheckerTest {
    @Test
    fun `有新版本时返回 Available`() {
        val checker = checker(response = { ok(releaseJson("v1.8.4")) })

        val result = checker.check(currentVersionName = "1.8.3", currentVersionCode = 19)

        assertTrue(result is UpdateCheckResult.Available)
        assertEquals("1.8.4", (result as UpdateCheckResult.Available).release.versionName)
    }

    @Test
    fun `版本相同返回 UpToDate`() {
        val json = releaseJson("v1.8.3", body = "versionCode 19\nSHA-256：$FAKE_SHA")
        val result = checker(response = { ok(json) }).check("1.8.3", 19)

        assertEquals(UpdateCheckResult.UpToDate, result)
    }

    @Test
    fun `发布说明里的 versionCode 优先决定是否更新`() {
        val body = "versionCode 25\nSHA-256：$FAKE_SHA"
        val result =
            checker(response = { ok(releaseJson("v1.0.0", body = body)) })
                .check(currentVersionName = "1.8.3", currentVersionCode = 19)

        assertTrue(result is UpdateCheckResult.Available)
    }

    @Test
    fun `HTTP 403 限流返回 Unavailable`() {
        val result = checker(response = { UpdateHttpResponse(403, """{"message":"rate limit"}""") }).check("1.8.3", 19)

        assertTrue(result is UpdateCheckResult.Unavailable)
    }

    @Test
    fun `网络异常返回 Unavailable 且不抛出`() {
        val result =
            checker(response = { throw java.io.IOException("timeout") })
                .check("1.8.3", 19)

        assertTrue(result is UpdateCheckResult.Unavailable)
        assertTrue((result as UpdateCheckResult.Unavailable).reason.contains("timeout"))
    }

    @Test
    fun `响应不是 JSON 时返回 Unavailable`() {
        val result = checker(response = { ok("not-json") }).check("1.8.3", 19)

        assertTrue(result is UpdateCheckResult.Unavailable)
    }

    @Test
    fun `发布说明缺少摘要时返回 Unavailable`() {
        val json = releaseJson("v1.8.4", body = "versionCode 20\n没有摘要")
        val result = checker(response = { ok(json) }).check("1.8.3", 19)

        assertTrue(result is UpdateCheckResult.Unavailable)
    }

    @Test
    fun `请求头只带 User-Agent`() {
        var captured: Map<String, String>? = null
        val json = releaseJson("v1.8.4")
        val checker =
            UpdateChecker(
                transport =
                    object : UpdateHttpTransport {
                        override fun get(
                            url: String,
                            headers: Map<String, String>,
                        ): UpdateHttpResponse {
                            captured = headers
                            return ok(json)
                        }
                    },
            )

        checker.check(currentVersionName = "1.8.3", currentVersionCode = 19)

        assertEquals(setOf("User-Agent"), captured?.keys)
        assertEquals("PersonalMonitor-Android", captured?.get("User-Agent"))
    }

    private fun checker(response: () -> UpdateHttpResponse): UpdateChecker =
        UpdateChecker(
            transport =
                object : UpdateHttpTransport {
                    override fun get(
                        url: String,
                        headers: Map<String, String>,
                    ): UpdateHttpResponse = response()
                },
        )

    private fun ok(json: String): UpdateHttpResponse = UpdateHttpResponse(code = 200, body = json)

    private fun releaseJson(
        tag: String,
        body: String = "versionCode 20\nSHA-256：$FAKE_SHA",
    ): String {
        val asset =
            JSONObject()
                .put("name", "PersonalMonitor-$tag.apk")
                .put("size", 10L)
                .put(
                    "browser_download_url",
                    "https://github.com/JarvisHsu/PersonalMonitor/releases/download/$tag/app.apk",
                )
        return JSONObject()
            .put("tag_name", tag)
            .put("body", body)
            .put("assets", JSONArray().put(asset))
            .toString()
    }

    private companion object {
        const val FAKE_SHA = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"
    }
}
