package com.samur005.youtubex.update

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import java.io.File
import java.security.MessageDigest

/** Читает имя пакета, versionCode и сертификаты подписи APK-файла и установленного приложения. */
class AndroidApkInspector(private val context: Context) {

    private val pm: PackageManager get() = context.packageManager

    @Suppress("DEPRECATION")
    private fun flags(): Int =
        if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES

    fun installed(): PackageFacts {
        val pi = pm.getPackageInfo(context.packageName, flags())
        return facts(pi)
    }

    fun installedIsDebuggable(): Boolean =
        (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0

    fun archive(file: File): PackageFacts? {
        val pi = try {
            pm.getPackageArchiveInfo(file.absolutePath, flags())
        } catch (t: Throwable) {
            null
        } ?: return null
        return facts(pi)
    }

    @Suppress("DEPRECATION")
    private fun facts(pi: PackageInfo): PackageFacts {
        val signers: List<ByteArray> = if (Build.VERSION.SDK_INT >= 28) {
            val si = pi.signingInfo
            when {
                si == null -> emptyList()
                si.hasMultipleSigners() -> si.apkContentsSigners.orEmpty().map { it.toByteArray() }
                else -> si.signingCertificateHistory.orEmpty().map { it.toByteArray() }
            }
        } else {
            pi.signatures.orEmpty().map { it.toByteArray() }
        }
        val vc = if (Build.VERSION.SDK_INT >= 28) pi.longVersionCode else pi.versionCode.toLong()
        return PackageFacts(
            packageName = pi.packageName ?: "",
            versionCode = vc,
            versionName = pi.versionName,
            signerSha256 = signers.map { sha(it) }.toSet()
        )
    }

    private fun sha(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { String.format("%02x", it) }
}
