package com.samur005.youtubex.update

import java.io.File
import java.security.MessageDigest

/** Сведения об APK или установленном приложении, нужные для проверки. */
data class PackageFacts(
    val packageName: String,
    val versionCode: Long,
    val versionName: String?,
    /** SHA-256 сертификатов подписи (текущих), в нижнем регистре hex. */
    val signerSha256: Set<String>
)

sealed class VerifyResult {
    object Ok : VerifyResult()
    data class Refused(val reason: Reason, val message: String) : VerifyResult()

    enum class Reason {
        NOT_HTTPS, DIGEST_MISMATCH, NOT_AN_APK, WRONG_PACKAGE, VERSION_NOT_HIGHER, SIGNATURE_MISMATCH, DEBUG_BUILD
    }
}

/** Чистая логика проверок перед установкой (без Android API), покрыта unit-тестами. */
object ApkVerifier {
    const val EXPECTED_PACKAGE = "com.samur005.youtubex"

    fun sha256Hex(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { String.format("%02x", it) }
    }

    fun checkHttps(urls: List<String>): VerifyResult.Refused? {
        val bad = urls.firstOrNull { !it.startsWith("https://", ignoreCase = true) }
        return if (bad != null) {
            VerifyResult.Refused(VerifyResult.Reason.NOT_HTTPS, "Загрузка разрешена только по HTTPS")
        } else null
    }

    fun checkDigest(actualSha256: String, expectedSha256: String?): VerifyResult.Refused? {
        if (expectedSha256.isNullOrBlank()) return null // GitHub не отдал digest — проверяем подпись и пакет
        return if (!actualSha256.equals(expectedSha256.trim().lowercase(), ignoreCase = true)) {
            VerifyResult.Refused(VerifyResult.Reason.DIGEST_MISMATCH, "Контрольная сумма SHA-256 скачанного файла не совпадает с суммой из GitHub")
        } else null
    }

    fun checkPackage(
        apk: PackageFacts?,
        installed: PackageFacts,
        installedIsDebuggable: Boolean
    ): VerifyResult.Refused? {
        if (apk == null) {
            return VerifyResult.Refused(VerifyResult.Reason.NOT_AN_APK, "Скачанный файл не является корректным APK")
        }
        if (apk.packageName != EXPECTED_PACKAGE || installed.packageName != EXPECTED_PACKAGE) {
            return VerifyResult.Refused(VerifyResult.Reason.WRONG_PACKAGE, "Имя пакета в APK (${apk.packageName}) не совпадает с $EXPECTED_PACKAGE")
        }
        if (apk.versionCode <= installed.versionCode) {
            return VerifyResult.Refused(
                VerifyResult.Reason.VERSION_NOT_HIGHER,
                "Версия в APK (${apk.versionCode}) не новее установленной (${installed.versionCode})"
            )
        }
        if (apk.signerSha256.isEmpty() || installed.signerSha256.isEmpty() ||
            apk.signerSha256.intersect(installed.signerSha256).isEmpty()
        ) {
            return if (installedIsDebuggable) {
                VerifyResult.Refused(
                    VerifyResult.Reason.DEBUG_BUILD,
                    "Это отладочная (debug) сборка: она подписана другим ключом, поэтому обновить её поверх релизом нельзя. Установите релизную версию вручную."
                )
            } else {
                VerifyResult.Refused(VerifyResult.Reason.SIGNATURE_MISMATCH, "Подпись APK не совпадает с подписью установленного приложения")
            }
        }
        return null
    }
}
