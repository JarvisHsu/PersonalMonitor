package com.personalmonitor.healthtracker.domain.update

import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest

/**
 * 更新包的两道完整性校验：SHA-256 文本摘要、APK 签名证书摘要。
 *
 * 全部是纯函数（签名证书由调用方从 PackageManager 取字节），测试用构造的字节 / 摘要
 * 即可覆盖「一致放行、不一致拒绝」，不需要真的签一个 APK。
 */
object UpdateIntegrity {
    private const val SHA_256_HEX_LENGTH = 64
    private val SHA_256_PATTERN = Regex("^[0-9a-fA-F]{64}$")
    private const val HEX_CHARS = "0123456789abcdef"

    fun isSha256Hex(value: String): Boolean = SHA_256_PATTERN.matches(value.trim())

    fun sha256Hex(bytes: ByteArray): String = toHex(MessageDigest.getInstance("SHA-256").digest(bytes))

    fun sha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return toHex(digest.digest())
    }

    fun toHex(bytes: ByteArray): String =
        buildString(bytes.size * 2) {
            bytes.forEach { byte ->
                val value = byte.toInt() and 0xFF
                append(HEX_CHARS[value ushr 4])
                append(HEX_CHARS[value and 0x0F])
            }
        }

    /** 期望摘要必须是 64 位十六进制，实际摘要不区分大小写。 */
    fun sameDigest(
        expected: String,
        actual: String,
    ): Boolean =
        expected.trim().length == SHA_256_HEX_LENGTH &&
            isSha256Hex(expected) &&
            expected.trim().equals(actual.trim(), ignoreCase = true)

    /** 把签名证书的原始字节转成 SHA-256 摘要（升序，便于比较顺序无关）。 */
    fun certificateDigests(certificates: List<ByteArray>): List<String> =
        certificates
            .filter { it.isNotEmpty() }
            .map { sha256Hex(it) }
            .sorted()

    /**
     * 新包与当前包是否同一签名。
     *
     * 集合必须完全一致且非空：缺签名信息（`signingInfo == null`）按「不一致」处理，
     * 不能因为读不到就放行。
     */
    fun sameSigner(
        currentCertificates: List<ByteArray>,
        candidateCertificates: List<ByteArray>,
    ): Boolean {
        val current = certificateDigests(currentCertificates)
        return current.isNotEmpty() && current == certificateDigests(candidateCertificates)
    }

    fun fingerprint(certificates: List<ByteArray>): String? = certificateDigests(certificates).firstOrNull()
}
