package com.example

import com.example.nexus.updater.SemVerComparator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NexusUnitTest {

    @Test
    fun `semver comparison detects newer remote versions`() {
        assertTrue(SemVerComparator.isNewer("1.0", "1.0.1"))
        assertTrue(SemVerComparator.isNewer("1.0.1", "v1.1.0"))
        assertTrue(SemVerComparator.isNewer("1.9.9", "2.0.0"))
        assertFalse(SemVerComparator.isNewer("1.2.0", "1.2.0"))
        assertFalse(SemVerComparator.isNewer("2.0.0", "1.9.9"))
    }

    @Test
    fun `semver normalize strips prefix and prerelease`() {
        assertEquals("1.4.2", SemVerComparator.normalize("v1.4.2-beta1"))
        assertEquals("2.0.0", SemVerComparator.normalize("V2.0.0"))
    }

    @Test
    fun `extractSha256 finds valid hash inside release notes`() {
        val sampleHash = "a1b2c3d4e5f60718293a4b5c6d7e8f90a1b2c3d4e5f60718293a4b5c6d7e8f90"
        val body = "Release v1.0.1\nSHA-256: $sampleHash  NEXUS-Launcher-v1.0.1.apk"
        assertEquals(sampleHash, SemVerComparator.extractSha256(body))
        assertNull(SemVerComparator.extractSha256("Sin hash disponible"))
    }
}
