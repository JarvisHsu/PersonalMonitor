package com.personalmonitor.healthtracker.data.update

import com.personalmonitor.healthtracker.domain.update.ReleaseInfo
import com.personalmonitor.healthtracker.domain.update.UpdateIntegrity
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** 下载源：生产用 HttpURLConnection，测试用 ByteArrayInputStream。 */
fun interface ApkDownloadSource {
    fun open(url: String): ApkDownloadConnection
}

data class ApkDownloadConnection(
    val code: Int,
    val contentLength: Long,
    val stream: InputStream?,
)

sealed interface DownloadResult {
    data class Success(
        val file: File,
    ) : DownloadResult

    data class Failure(
        val message: String,
    ) : DownloadResult
}

/**
 * 下载 APK 到缓存目录，边写边算 SHA-256。
 *
 * 校验失败（摘要不一致 / 大小不符 / 连接中断）都会删除临时文件，**不留下可安装的包**；
 * 成功时先写 `.part` 再改名，避免半截文件被当成完整 APK。
 */
class UpdateDownloader(
    private val source: ApkDownloadSource = UrlConnectionApkDownloadSource(),
) {
    fun download(
        release: ReleaseInfo,
        target: File,
        onProgress: (Float) -> Unit = {},
    ): DownloadResult {
        val parent = target.parentFile ?: return DownloadResult.Failure("缓存目录不可用")
        if (!parent.exists() && !parent.mkdirs()) {
            return DownloadResult.Failure("无法创建缓存目录")
        }
        val part = File(parent, target.name + ".part")
        deleteQuietly(part)
        deleteQuietly(target)
        val digest = MessageDigest.getInstance("SHA-256")
        var downloaded = 0L
        try {
            val connection = source.open(release.downloadUrl)
            if (connection.code != 200 || connection.stream == null) {
                return DownloadResult.Failure("下载失败（HTTP ${connection.code}）")
            }
            connection.stream.use { input ->
                FileOutputStream(part).use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        downloaded += read
                        val total = if (connection.contentLength > 0) connection.contentLength else release.sizeBytes
                        if (total > 0) onProgress((downloaded.toFloat() / total).coerceIn(0f, 1f))
                    }
                    output.fd.sync()
                }
            }
            if (release.sizeBytes > 0 && downloaded != release.sizeBytes) {
                deleteQuietly(part)
                return DownloadResult.Failure("更新包大小与发布信息不一致")
            }
            val actual = UpdateIntegrity.toHex(digest.digest())
            if (!UpdateIntegrity.sameDigest(release.sha256, actual)) {
                deleteQuietly(part)
                return DownloadResult.Failure("更新包校验失败")
            }
            if (!part.renameTo(target)) {
                deleteQuietly(part)
                return DownloadResult.Failure("无法保存更新包")
            }
            onProgress(1f)
            return DownloadResult.Success(target)
        } catch (e: Exception) {
            deleteQuietly(part)
            return DownloadResult.Failure(e.message ?: "下载失败")
        }
    }

    private fun deleteQuietly(file: File) {
        runCatching { file.delete() }
    }
}

class UrlConnectionApkDownloadSource(
    private val connectTimeoutMs: Int = 10_000,
    private val readTimeoutMs: Int = 30_000,
    private val userAgent: String = "PersonalMonitor-Android",
) : ApkDownloadSource {
    override fun open(url: String): ApkDownloadConnection {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.requestMethod = "GET"
        connection.connectTimeout = connectTimeoutMs
        connection.readTimeout = readTimeoutMs
        connection.useCaches = false
        connection.setRequestProperty("User-Agent", userAgent)
        val code = connection.responseCode
        val stream = if (code in 200..299) connection.inputStream else connection.errorStream
        return ApkDownloadConnection(code, connection.contentLengthLong, stream)
    }
}
