package com.personalmonitor.healthtracker.data.update

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import com.personalmonitor.healthtracker.domain.update.UpdateIntegrity
import java.io.File

/** APK 签名比对结果；失败时 [Mismatch.reason] 只用于日志 / 文案，不包含摘要以外的隐私信息。 */
sealed interface SignatureCheck {
    data object SameSigner : SignatureCheck

    data class Mismatch(
        val reason: String,
    ) : SignatureCheck
}

/**
 * 第二道校验：新包签名证书的 SHA-256 必须与当前已安装包一致。
 *
 * 只做「是否同一签名」判断，不校验证书链 / 有效期——自签名 APK 本来就没有可信链，
 * 用户要防的是「下载到的包被别人换成了另一个签名的包」。
 *
 * 注意：debug 包与 release 包签名不同，debug 包内的更新检查会校验失败，
 * 这是预期行为（避免把 release 包装进 debug 签名体系）。
 */
object ApkSigning {
    fun verify(
        context: Context,
        apkFile: File,
    ): SignatureCheck {
        if (!apkFile.isFile) return SignatureCheck.Mismatch("更新包不存在")
        val candidate =
            archiveSignerBytes(context, apkFile.path)
                ?: return SignatureCheck.Mismatch("无法读取更新包签名")
        val current =
            currentSignerBytes(context)
                ?: return SignatureCheck.Mismatch("无法读取当前应用签名")
        return if (UpdateIntegrity.sameSigner(current, candidate)) {
            SignatureCheck.SameSigner
        } else {
            SignatureCheck.Mismatch("更新包签名与当前应用不一致")
        }
    }

    private fun archiveSignerBytes(
        context: Context,
        apkPath: String,
    ): List<ByteArray>? {
        val info = context.packageManager.getPackageArchiveInfo(apkPath, signingFlags()) ?: return null
        return signerBytes(info)
    }

    private fun currentSignerBytes(context: Context): List<ByteArray>? =
        try {
            signerBytes(context.packageManager.getPackageInfo(context.packageName, signingFlags()))
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }

    private fun signerBytes(info: PackageInfo): List<ByteArray>? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = info.signingInfo ?: return null
            val signers =
                if (signingInfo.hasMultipleSigners()) {
                    signingInfo.apkContentsSigners
                } else {
                    signingInfo.signingCertificateHistory
                }
            return signers?.map { it.toByteArray() }
        }
        @Suppress("DEPRECATION")
        return info.signatures?.map { it.toByteArray() }
    }

    private fun signingFlags(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }
}
