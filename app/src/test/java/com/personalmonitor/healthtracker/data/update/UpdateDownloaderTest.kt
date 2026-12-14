package com.personalmonitor.healthtracker.data.update

import com.personalmonitor.healthtracker.domain.update.ReleaseInfo
import com.personalmonitor.healthtracker.domain.update.UpdateIntegrity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException

/** 下载 + SHA-256 校验：不匹配必须删文件，任何失败都不能留下可安装的包。 */
class UpdateDownloaderTest {
    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun `下载成功且摘要一致时留下完整文件`() {
        val bytes = "fake-apk-content".toByteArray(Charsets.UTF_8)
        val progress = mutableListOf<Float>()
        val target = target()
        val downloader = UpdateDownloader(source = { okDownload(bytes) })

        val result = downloader.download(releaseFor(bytes), target) { progress.add(it) }

        assertTrue(result is DownloadResult.Success)
        assertEquals(target, (result as DownloadResult.Success).file)
        assertEquals("fake-apk-content", target.readText())
        assertFalse(File(target.path + ".part").exists())
        assertEquals(1f, progress.last(), 0f)
    }

    @Test
    fun `摘要不一致时拒绝并删除文件`() {
        val bytes = "tampered-apk".toByteArray(Charsets.UTF_8)
        val target = target()

        val result =
            UpdateDownloader(source = { okDownload(bytes) })
                .download(releaseFor("original-apk".toByteArray(Charsets.UTF_8)), target)

        assertTrue(result is DownloadResult.Failure)
        assertEquals("更新包校验失败", (result as DownloadResult.Failure).message)
        assertFalse(target.exists())
        assertFalse(File(target.path + ".part").exists())
    }

    @Test
    fun `大小与发布信息不一致时拒绝`() {
        val bytes = "short".toByteArray(Charsets.UTF_8)
        val release = releaseFor(bytes).copy(sizeBytes = 999)
        val target = target()

        val result = UpdateDownloader(source = { okDownload(bytes) }).download(release, target)

        assertTrue(result is DownloadResult.Failure)
        assertFalse(target.exists())
    }

    @Test
    fun `HTTP 非 200 时失败且不创建文件`() {
        val target = target()
        val downloader =
            UpdateDownloader(
                source = {
                    ApkDownloadConnection(
                        code = 500,
                        contentLength = 0,
                        stream = ByteArrayInputStream(ByteArray(0)),
                    )
                },
            )

        val result = downloader.download(releaseFor(ByteArray(0)), target)

        assertTrue(result is DownloadResult.Failure)
        assertFalse(target.exists())
    }

    @Test
    fun `下载中断时删除半截文件`() {
        val bytes = ByteArray(1024) { it.toByte() }
        val failingStream =
            object : ByteArrayInputStream(bytes) {
                override fun read(
                    buffer: ByteArray,
                    offset: Int,
                    length: Int,
                ): Int = throw IOException("connection reset")
            }
        val target = target()

        val result =
            UpdateDownloader(source = { ApkDownloadConnection(200, bytes.size.toLong(), failingStream) })
                .download(releaseFor(bytes), target)

        assertTrue(result is DownloadResult.Failure)
        assertFalse(target.exists())
        assertFalse(File(target.path + ".part").exists())
    }

    private fun target(): File = File(temp.root, "update/app-update.apk")

    private fun releaseFor(bytes: ByteArray): ReleaseInfo =
        ReleaseInfo(
            versionName = "1.8.4",
            versionCode = 20,
            sha256 = UpdateIntegrity.sha256Hex(bytes),
            downloadUrl = "https://example.com/app.apk",
            sizeBytes = bytes.size.toLong(),
            notes = "",
        )

    private fun okDownload(bytes: ByteArray): ApkDownloadConnection =
        ApkDownloadConnection(
            code = 200,
            contentLength = bytes.size.toLong(),
            stream = ByteArrayInputStream(bytes),
        )
}
