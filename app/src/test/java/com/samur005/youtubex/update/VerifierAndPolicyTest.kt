package com.samur005.youtubex.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class VerifierAndPolicyTest {
    @get:Rule val tmp = TemporaryFolder()

    private val releaseCert = "9be0b12c171991f393042692a5ad3fc669d9d92e312b635644c52efad46a2ded"
    private val debugCert = "1111111111111111111111111111111111111111111111111111111111111111"
    private val installed = PackageFacts("com.samur005.youtubex", 301 - 1, "3.0.0", setOf(releaseCert))

    @Test fun digestMismatchRefused() {
        val f = tmp.newFile("a.apk").apply { writeBytes(ByteArray(1000) { it.toByte() }) }
        val actual = ApkVerifier.sha256Hex(f)
        assertNull(ApkVerifier.checkDigest(actual, actual.uppercase()))
        assertNull(ApkVerifier.checkDigest(actual, null))
        val r = ApkVerifier.checkDigest(actual, "0".repeat(64))
        assertEquals(VerifyResult.Reason.DIGEST_MISMATCH, r!!.reason)
    }

    @Test fun knownFileSha256() {
        val f = tmp.newFile("b.bin").apply { writeText("abc") }
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", ApkVerifier.sha256Hex(f))
    }

    @Test fun httpRefused() {
        assertNull(ApkVerifier.checkHttps(listOf("https://github.com/x", "https://release-assets.githubusercontent.com/y")))
        assertEquals(VerifyResult.Reason.NOT_HTTPS, ApkVerifier.checkHttps(listOf("https://github.com/x", "http://evil/y"))!!.reason)
    }

    @Test fun goodApkAccepted() {
        val apk = PackageFacts("com.samur005.youtubex", 301, "3.0.1", setOf(releaseCert))
        assertNull(ApkVerifier.checkPackage(apk, installed, installedIsDebuggable = false))
    }

    @Test fun signatureMismatchRefused() {
        val apk = PackageFacts("com.samur005.youtubex", 301, "3.0.1", setOf(debugCert))
        assertEquals(VerifyResult.Reason.SIGNATURE_MISMATCH, ApkVerifier.checkPackage(apk, installed, false)!!.reason)
    }

    @Test fun debugBuildExplained() {
        val debugInstalled = PackageFacts("com.samur005.youtubex", 300, "3.0.0", setOf(debugCert))
        val apk = PackageFacts("com.samur005.youtubex", 301, "3.0.1", setOf(releaseCert))
        val r = ApkVerifier.checkPackage(apk, debugInstalled, installedIsDebuggable = true)!!
        assertEquals(VerifyResult.Reason.DEBUG_BUILD, r.reason)
        assertTrue(r.message.contains("debug"))
    }

    @Test fun wrongPackageNotApkAndNotHigherRefused() {
        assertEquals(VerifyResult.Reason.WRONG_PACKAGE,
            ApkVerifier.checkPackage(PackageFacts("com.other.app", 999, "9", setOf(releaseCert)), installed, false)!!.reason)
        assertEquals(VerifyResult.Reason.NOT_AN_APK, ApkVerifier.checkPackage(null, installed, false)!!.reason)
        assertEquals(VerifyResult.Reason.VERSION_NOT_HIGHER,
            ApkVerifier.checkPackage(PackageFacts("com.samur005.youtubex", 300, "3.0.0", setOf(releaseCert)), installed, false)!!.reason)
        assertEquals(VerifyResult.Reason.VERSION_NOT_HIGHER,
            ApkVerifier.checkPackage(PackageFacts("com.samur005.youtubex", 200, "2.0.0", setOf(releaseCert)), installed, false)!!.reason)
    }

    @Test fun skipVersion() {
        val v301 = AppVersion.parse("3.0.1")!!
        val v302 = AppVersion.parse("3.0.2")!!
        // пропущена 3.0.1: фоновая проверка её не предлагает
        assertFalse(UpdatePolicy.shouldOffer(v301, "3.0.0", "3.0.1", "", 0, 1000, manual = false))
        // но ручная проверка показывает
        assertTrue(UpdatePolicy.shouldOffer(v301, "3.0.0", "3.0.1", "", 0, 1000, manual = true))
        // более новая версия предлагается
        assertTrue(UpdatePolicy.shouldOffer(v302, "3.0.0", "3.0.1", "", 0, 1000, manual = false))
        // не новее установленной — никогда
        assertFalse(UpdatePolicy.shouldOffer(v301, "3.0.1", "", "", 0, 1000, manual = true))
    }

    @Test fun postponeForADay() {
        val v = AppVersion.parse("3.0.1")!!
        assertFalse(UpdatePolicy.shouldOffer(v, "3.0.0", "", "3.0.1", 5000, 1000, manual = false))
        assertTrue(UpdatePolicy.shouldOffer(v, "3.0.0", "", "3.0.1", 5000, 6000, manual = false))
        assertTrue(UpdatePolicy.shouldOffer(v, "3.0.0", "", "3.0.1", 5000, 1000, manual = true))
    }

    @Test fun checkDue() {
        val day = UpdatePolicy.CHECK_INTERVAL_MS
        assertTrue(UpdatePolicy.isCheckDue(0, false, 100))
        assertFalse(UpdatePolicy.isCheckDue(1000, false, 1000 + day - 1))
        assertTrue(UpdatePolicy.isCheckDue(1000, false, 1000 + day))
        assertTrue(UpdatePolicy.isCheckDue(1000, true, 1000 + UpdatePolicy.RETRY_AFTER_FAILURE_MS))
    }
}
