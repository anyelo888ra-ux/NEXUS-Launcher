package com.example

import com.example.nexus.ai.NexusAiClient
import com.example.nexus.core.model.AppScreen
import com.example.nexus.core.model.LauncherSettings
import com.example.nexus.core.model.ThemeMode
import com.example.nexus.core.model.UpdateChannel
import com.example.nexus.store.NexusStoreCatalog
import com.example.nexus.store.StoreCategory
import com.example.nexus.updater.GitHubReleaseDto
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

    @Test
    fun `semver comparison handles multi-digit segments and empty inputs`() {
        assertTrue(SemVerComparator.isNewer("1.2.0", "1.10.0"))
        assertFalse(SemVerComparator.isNewer("1.10.0", "1.2.0"))
        assertTrue(SemVerComparator.isNewer("", "0.0.1"))
        assertFalse(SemVerComparator.isNewer("", ""))
        assertFalse(SemVerComparator.isNewer("v1.0.0", "1.0"))
        assertTrue(SemVerComparator.isNewer("1.0", "v1.0.0.1"))
    }

    @Test
    fun `isTrustedDownloadUrl allows only https GitHub release hosts`() {
        assertTrue(
            SemVerComparator.isTrustedDownloadUrl(
                "https://github.com/anyelo888ra-ux/NEXUS-Launcher/releases/download/v1.0.1/app.apk"
            )
        )
        assertTrue(
            SemVerComparator.isTrustedDownloadUrl(
                "https://objects.githubusercontent.com/github-production-release-asset/12345"
            )
        )
        assertTrue(
            SemVerComparator.isTrustedDownloadUrl(
                "https://release-assets.githubusercontent.com/asset.apk"
            )
        )
        assertTrue(
            SemVerComparator.isTrustedDownloadUrl(
                "https://github-releases.githubusercontent.com/asset.apk"
            )
        )
        assertFalse(
            SemVerComparator.isTrustedDownloadUrl(
                "http://github.com/anyelo888ra-ux/NEXUS-Launcher/releases/download/v1.0.1/app.apk"
            )
        )
        assertFalse(SemVerComparator.isTrustedDownloadUrl("https://evil.example.com/app.apk"))
        assertFalse(SemVerComparator.isTrustedDownloadUrl("https://github.com.evil.example/app.apk"))
        assertFalse(SemVerComparator.isTrustedDownloadUrl("file:///sdcard/app.apk"))
        assertFalse(SemVerComparator.isTrustedDownloadUrl("not a valid url"))
    }

    @Test
    fun `selectReleaseForChannel respects stable beta development and skips drafts`() {
        val releases = listOf(
            GitHubReleaseDto(tagName = "v3.0.0-dev.1", draft = true, prerelease = true),
            GitHubReleaseDto(tagName = "v2.1.0-alpha.1", prerelease = true),
            GitHubReleaseDto(tagName = "v2.0.0-beta.2", prerelease = true),
            GitHubReleaseDto(tagName = "v1.5.0-rc.1", prerelease = false),
            GitHubReleaseDto(tagName = "v1.4.0", prerelease = false)
        )

        assertEquals(
            "v1.4.0",
            SemVerComparator.selectReleaseForChannel(releases, UpdateChannel.STABLE)?.tagName
        )
        assertEquals(
            "v2.0.0-beta.2",
            SemVerComparator.selectReleaseForChannel(releases, UpdateChannel.BETA)?.tagName
        )
        assertEquals(
            "v2.1.0-alpha.1",
            SemVerComparator.selectReleaseForChannel(releases, UpdateChannel.DEVELOPMENT)?.tagName
        )
        assertNull(
            SemVerComparator.selectReleaseForChannel(
                listOf(GitHubReleaseDto(tagName = "v9.0.0", draft = true)),
                UpdateChannel.DEVELOPMENT
            )
        )
    }

    @Test
    fun `nexus ai client parses allowed actions and gives transparent local replies`() {
        assertEquals(ThemeMode.LIGHT, NexusAiClient.parseLocalAction("Activar modo claro")?.themeMode)
        assertEquals(AppScreen.UPDATE_CENTER, NexusAiClient.parseLocalAction("abrir actualizaciones")?.targetScreen)
        assertNull(NexusAiClient.parseLocalAction("pregunta general sin accion"))

        val reply = NexusAiClient.buildLocalReply("¿Qué proveedor de IA usa?", LauncherSettings())
        assertTrue(reply.badge.contains("local", ignoreCase = true))
        assertTrue(reply.text.contains("No existe un modelo propio"))
    }

    @Test
    fun `nexus store catalog enforces https urls and filters accurately`() {
        assertTrue(NexusStoreCatalog.curatedApps.isNotEmpty())
        assertTrue(NexusStoreCatalog.curatedApps.all { NexusStoreCatalog.isTrustedStoreUrl(it.officialUrl) })
        assertFalse(NexusStoreCatalog.isTrustedStoreUrl("http://example.com/app.apk"))
        assertFalse(NexusStoreCatalog.isTrustedStoreUrl("javascript:alert(1)"))

        val browsers = NexusStoreCatalog.filterApps(NexusStoreCatalog.curatedApps, StoreCategory.BROWSERS, "")
        assertTrue(browsers.any { it.packageName == "org.mozilla.firefox" })
        val vlc = NexusStoreCatalog.filterApps(NexusStoreCatalog.curatedApps, StoreCategory.ALL, "vlc")
        assertEquals(1, vlc.size)
        assertEquals(AppScreen.NEXUS_STORE, NexusAiClient.parseLocalAction("abrir tienda")?.targetScreen)
    }
}
