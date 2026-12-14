package com.personalmonitor.healthtracker.data.update

import com.personalmonitor.healthtracker.domain.update.ReleaseInfo
import com.personalmonitor.healthtracker.domain.update.ReleaseParseResult
import com.personalmonitor.healthtracker.domain.update.ReleaseParser
import com.personalmonitor.healthtracker.domain.update.UpdateVersion
import java.net.HttpURLConnection
import java.net.URL

/** 一次 GET 的结果；`error` 非空表示根本没拿到响应。 */
data class UpdateHttpResponse(
    val code: Int,
    val body: String?,
    val error: String? = null,
)

/** 检查更新的网络注入点：测试里传假实现，不联网。 */
interface UpdateHttpTransport {
    fun get(
        url: String,
        headers: Map<String, String>,
    ): UpdateHttpResponse
}

/** 检查更新的结果。任何网络 / 解析失败都收敛成 [Unavailable]，不向 UI 抛异常。 */
sealed interface UpdateCheckResult {
    data class Available(
        val release: ReleaseInfo,
    ) : UpdateCheckResult

    data object UpToDate : UpdateCheckResult

    data class Unavailable(
        val reason: String,
    ) : UpdateCheckResult
}

/**
 * 检查 GitHub 最新 Release。
 *
 * 请求头只带 `User-Agent`（标识本应用），不带设备 ID、安装 ID、统计参数或任何健康数据。
 * 网络失败、超时、限流、JSON 异常统一返回
 * [UpdateCheckResult.Unavailable]，由调用方决定「静默」还是显示「暂时无法检查更新」。
 */
class UpdateChecker(
    private val transport: UpdateHttpTransport = UrlConnectionUpdateTransport(),
    private val releaseUrl: String = DEFAULT_RELEASE_URL,
) {
    fun check(
        currentVersionName: String,
        currentVersionCode: Int,
    ): UpdateCheckResult {
        val response =
            try {
                transport.get(releaseUrl, REQUEST_HEADERS)
            } catch (e: Exception) {
                return UpdateCheckResult.Unavailable(e.message ?: "网络请求失败")
            }
        if (response.error != null) {
            return UpdateCheckResult.Unavailable(response.error)
        }
        if (response.code == 403 || response.code == 429) {
            return UpdateCheckResult.Unavailable("请求过于频繁，请稍后再试")
        }
        if (response.code != 200 || response.body.isNullOrBlank()) {
            return UpdateCheckResult.Unavailable("暂时无法连接更新服务（HTTP ${response.code}）")
        }
        return when (val parsed = ReleaseParser.parse(response.body)) {
            is ReleaseParseResult.Failure -> UpdateCheckResult.Unavailable(parsed.reason)
            is ReleaseParseResult.Success -> {
                val release = parsed.info
                if (UpdateVersion.isNewer(
                        release.versionName,
                        release.versionCode,
                        currentVersionName,
                        currentVersionCode,
                    )
                ) {
                    UpdateCheckResult.Available(release)
                } else {
                    UpdateCheckResult.UpToDate
                }
            }
        }
    }

    companion object {
        const val DEFAULT_RELEASE_URL: String =
            "https://api.github.com/repos/JarvisHsu/PersonalMonitor/releases/latest"

        /** 只带 User-Agent，见类注释的隐私约束。 */
        private val REQUEST_HEADERS: Map<String, String> = mapOf("User-Agent" to "PersonalMonitor-Android")
    }
}

/** 用 JDK 自带的 HttpURLConnection，避免为一个 GET 引入网络库。 */
class UrlConnectionUpdateTransport(
    private val connectTimeoutMs: Int = 8_000,
    private val readTimeoutMs: Int = 12_000,
) : UpdateHttpTransport {
    override fun get(
        url: String,
        headers: Map<String, String>,
    ): UpdateHttpResponse {
        var connection: HttpURLConnection? = null
        return try {
            connection = URL(url).openConnection() as HttpURLConnection
            connection.requestMethod = "GET"
            connection.connectTimeout = connectTimeoutMs
            connection.readTimeout = readTimeoutMs
            connection.useCaches = false
            headers.forEach { (name, value) -> connection.setRequestProperty(name, value) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            UpdateHttpResponse(
                code = code,
                body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() },
            )
        } catch (e: Exception) {
            UpdateHttpResponse(code = -1, body = null, error = e.message ?: "网络请求失败")
        } finally {
            connection?.disconnect()
        }
    }
}
