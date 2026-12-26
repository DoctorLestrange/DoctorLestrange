package com.doctorlestrange.store.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SemVerTest {

    @Test
    fun comparesStandardAndPrefixedVersions() {
        assertTrue(SemVer.isNewer("v1.2.0", "1.1.9"))
        assertTrue(SemVer.isNewer("release-2.0", "1.9.9"))
        assertFalse(SemVer.isNewer("v1.2.0", "1.2"))
        assertFalse(SemVer.isNewer("1.1.0", "1.2.0"))
    }

    @Test
    fun comparesPrereleaseVersionsNumerically() {
        assertTrue(SemVer.isNewer("1.2.3-beta.10", "1.2.3-beta.2"))
        assertFalse(SemVer.isNewer("1.2.3-beta.2", "1.2.3-beta.10"))
        assertTrue(SemVer.isNewer("1.2.3", "1.2.3-beta.10"))
        assertFalse(SemVer.isNewer("1.2.3-alpha.1", "1.2.3"))
        assertTrue(SemVer.isNewer("1.2.3-alpha.beta", "1.2.3-alpha.1"))
    }

    @Test
    fun ignoresBuildMetadataAndRejectsOverflow() {
        assertFalse(SemVer.isNewer("1.2.3+build.99", "1.2.3+build.1"))
        assertNull(SemVer.parse("999999999999999.0.0"))
        assertEquals("1.4.2", SemVer.normalize("  v1.4.2 "))
    }

    @Test
    fun handlesBlankAndNullInputs() {
        assertFalse(SemVer.isNewer(null, "1.0.0"))
        assertFalse(SemVer.isNewer("1.0.0", ""))
        assertFalse(SemVer.isNewer("   ", "1.0.0"))
    }

    @Test
    fun prefersVersionTokenOverPrefixNumbersAndRejectsNonSemverUpdates() {
        assertEquals(SemVer.ParsedVersion(listOf(1, 2, 3)), SemVer.parse("android-2024-v1.2.3"))
        assertEquals(SemVer.ParsedVersion(listOf(1, 2, 3), "beta.1"), SemVer.parse("release-2024-1.2.3-beta.1"))
        assertTrue(SemVer.isNewer("android-2024-v1.2.3", "1.2.2"))
        assertFalse(SemVer.isNewer("nightly", "latest"))
    }
}
