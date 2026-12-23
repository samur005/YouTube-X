package com.samur005.youtubex.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionCompareTest {
    @Test fun numericNotStringComparison() {
        assertTrue(AppVersion.isNewer("3.0.10", "3.0.9"))
        assertTrue(AppVersion.isNewer("v3.0.10", "3.0.9"))
        assertFalse(AppVersion.isNewer("3.0.9", "3.0.10"))
        assertTrue(AppVersion.isNewer("3.1", "3.0.99"))
        assertTrue(AppVersion.isNewer("10.0.0", "9.9.9"))
    }

    @Test fun equalVersionsWithDifferentLength() {
        assertEquals(0, AppVersion.parse("3.0")!!.compareTo(AppVersion.parse("3.0.0")!!))
        assertFalse(AppVersion.isNewer("3.0.0", "3.0"))
        assertFalse(AppVersion.isNewer("v3.0.0", "3.0.0"))
    }

    @Test fun patchAndMinorBumps() {
        assertTrue(AppVersion.isNewer("3.0.1", "3.0.0"))
        assertTrue(AppVersion.isNewer("4.0", "3.9.9"))
        assertFalse(AppVersion.isNewer("2.9.9", "3.0.0"))
    }

    @Test fun invalidVersionsAreNotNewer() {
        assertNull(AppVersion.parse("latest"))
        assertNull(AppVersion.parse(""))
        assertNull(AppVersion.parse(null))
        assertFalse(AppVersion.isNewer("nightly", "3.0.0"))
        assertFalse(AppVersion.isNewer("3.0.1", "unknown"))
    }

    @Test fun prereleaseSuffixIgnoredForNumber() {
        assertEquals(AppVersion.parse("3.0.1"), AppVersion.parse("v3.0.1-beta"))
    }
}
