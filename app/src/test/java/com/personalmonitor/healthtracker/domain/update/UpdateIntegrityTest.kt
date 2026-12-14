package com.personalmonitor.healthtracker.domain.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * 双校验的纯函数部分：发布说明里的 SHA-256、PackageManager 取到的签名证书摘要。
 * 数据全是构造的；真正签 APK 的行为由真机验证覆盖。
 */
class UpdateIntegrityTest {
    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun `SHA-256 与标准测试向量一致`() {
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            UpdateIntegrity.sha256Hex("abc".toByteArray(Charsets.UTF_8)),
        )
    }

    @Test
    fun `摘要一致时放行且不区分大小写`() {
        assertTrue(UpdateIntegrity.sameDigest(EXPECTED, EXPECTED.uppercase()))
        assertTrue(UpdateIntegrity.sameDigest("  $EXPECTED  ", EXPECTED))
    }

    @Test
    fun `摘要不一致时拒绝`() {
        assertFalse(UpdateIntegrity.sameDigest(EXPECTED, OTHER))
    }

    @Test
    fun `期望值不是 64 位十六进制时拒绝`() {
        assertFalse(UpdateIntegrity.sameDigest("", ""))
        assertFalse(UpdateIntegrity.sameDigest("not-a-hash", EXPECTED))
        assertFalse(UpdateIntegrity.sameDigest(EXPECTED.dropLast(1), EXPECTED.dropLast(1)))
    }

    @Test
    fun `文件摘要与字节摘要一致`() {
        val file = temp.newFile("app-update.apk").apply { writeText("fake-apk-bytes") }

        assertEquals(
            UpdateIntegrity.sha256Hex("fake-apk-bytes".toByteArray(Charsets.UTF_8)),
            UpdateIntegrity.sha256Hex(file),
        )
    }

    @Test
    fun `同一签名证书通过`() {
        val certificate = "fake-certificate-a".toByteArray(Charsets.UTF_8)

        assertTrue(UpdateIntegrity.sameSigner(listOf(certificate), listOf(certificate.copyOf())))
    }

    @Test
    fun `不同签名证书拒绝`() {
        val current = "fake-certificate-a".toByteArray(Charsets.UTF_8)
        val candidate = "fake-certificate-b".toByteArray(Charsets.UTF_8)

        assertFalse(UpdateIntegrity.sameSigner(listOf(current), listOf(candidate)))
        assertNotEquals(UpdateIntegrity.fingerprint(listOf(current)), UpdateIntegrity.fingerprint(listOf(candidate)))
    }

    @Test
    fun `空证书信息按不同签名处理`() {
        val certificate = "fake-certificate-a".toByteArray(Charsets.UTF_8)

        assertFalse(UpdateIntegrity.sameSigner(emptyList(), emptyList()))
        assertFalse(UpdateIntegrity.sameSigner(listOf(certificate), emptyList()))
    }

    private companion object {
        const val EXPECTED = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"
        const val OTHER = "fedcba9876543210fedcba9876543210fedcba9876543210fedcba9876543210"
    }
}
