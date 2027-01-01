package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.nexus.apps.ApkInstallerHelper
import com.example.nexus.core.data.LauncherDatabase
import com.example.nexus.core.data.LauncherRepository
import com.example.nexus.core.data.SettingsBackupCodec
import com.example.nexus.core.data.SettingsStore
import com.example.nexus.core.model.AccentPreset
import com.example.nexus.core.model.AnimationSpeed
import com.example.nexus.core.model.AppCategory
import com.example.nexus.core.model.DesktopItemType
import com.example.nexus.core.model.IconPackStyle
import com.example.nexus.core.model.InstalledApp
import com.example.nexus.core.model.LauncherSettings
import com.example.nexus.core.model.UpdateChannel
import com.example.nexus.desktop.DesktopModeInspector
import com.example.nexus.wallpaper.WallpaperManagerHelper
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
// Robolectric 4.16.1 provides a stable SDK 35 runtime; compile/target SDK remain unchanged.
@Config(sdk = [35])
class ExampleRobolectricTest {

    @Test
    fun `app name matches NEXUS Launcher`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("NEXUS Launcher", appName)
    }

    @Test
    fun `bundled wallpaper presets are configured`() {
        assertTrue(WallpaperManagerHelper.bundledPresets.size >= 4)
        assertEquals("nexus_aurora", WallpaperManagerHelper.presetById("unknown").id)
    }

    @Test
    fun `desktop mode inspector returns valid device capability snapshot`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val caps = DesktopModeInspector.inspect(context)
        assertTrue(caps.androidVersionLabel.contains("Android"))
        assertTrue(caps.recommendation.isNotBlank())
    }

    @Test
    fun `apk helper computes sha256 and rejects invalid or empty files`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val emptyFile = File(context.cacheDir, "empty_test.apk").apply { writeBytes(ByteArray(0)) }
        val invalidFile = File(context.cacheDir, "invalid_test.apk").apply {
            writeText("not-a-valid-apk-archive")
        }
        try {
            val emptyResult = ApkInstallerHelper.inspectApk(context, emptyFile)
            assertFalse(emptyResult.isValid)

            val expectedSha = "2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824"
            val helloFile = File(context.cacheDir, "hello_test.apk").apply { writeText("hello") }
            try {
                assertEquals(expectedSha, ApkInstallerHelper.computeSha256(helloFile))
            } finally {
                helloFile.delete()
            }

            val invalidResult = ApkInstallerHelper.inspectApk(context, invalidFile)
            assertFalse(invalidResult.isValid)
            assertTrue(invalidResult.sha256.length == 64)
        } finally {
            emptyFile.delete()
            invalidFile.delete()
        }
    }

    @Test
    fun `repository seeds workspace prevents duplicates syncs folder rename and prunes uninstalled apps`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, LauncherDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = db.launcherDao()
            val repo = LauncherRepository(dao, SettingsStore(context))
            val appKeep = InstalledApp(
                packageName = "com.test.keep",
                activityName = "com.test.keep.Main",
                label = "Keep",
                versionName = "1.0",
                versionCode = 1L,
                installTime = 100L,
                updateTime = 100L,
                isSystemApp = false,
                category = AppCategory.TOOLS
            )
            val appGone = appKeep.copy(
                packageName = "com.test.gone",
                activityName = "com.test.gone.Main",
                label = "Gone"
            )
            val appExtra = appKeep.copy(
                packageName = "com.test.extra",
                activityName = "com.test.extra.Main",
                label = "Extra",
                category = AppCategory.PRODUCTIVITY
            )

            repo.seedInitialWorkspaceIfEmpty(listOf(appKeep, appGone))
            val seededTypes = repo.desktopItems.first().map { it.type }.toSet()
            assertTrue(DesktopItemType.SHORTCUT_NEXUS_STORE in seededTypes)
            assertTrue(DesktopItemType.SHORTCUT_ECOSYSTEM in seededTypes)
            assertTrue(DesktopItemType.SHORTCUT_WALLPAPERS in seededTypes)
            assertTrue(DesktopItemType.SHORTCUT_UPDATER in seededTypes)
            assertTrue(DesktopItemType.SHORTCUT_SETTINGS in seededTypes)
            assertTrue(DesktopItemType.SHORTCUT_APPS in seededTypes)
            assertTrue(DesktopItemType.SHORTCUT_AI in seededTypes)
            assertTrue(DesktopItemType.SHORTCUT_DESKTOP_MODE in seededTypes)
            assertTrue(repo.widgets.first().isNotEmpty())

            // Re-running syncBuiltInShortcutsV2 must not duplicate existing built-in icons
            val countBeforeSync = repo.desktopItems.first().size
            repo.syncBuiltInShortcutsV2()
            assertEquals(countBeforeSync, repo.desktopItems.first().size)

            // Prevent duplicate desktop entry, allow adding to dock separately
            assertTrue(repo.addAppToHome(appExtra, page = 0, isInDock = false))
            assertFalse(repo.addAppToHome(appExtra, page = 0, isInDock = false))
            assertTrue(repo.addAppToHome(appExtra, page = 0, isInDock = true))
            assertFalse(repo.addAppToHome(appExtra, page = 0, isInDock = true))

            // Folder creation + rename syncs desktop item label
            val folderId = repo.createFolder("Viejo", page = 0, listOf(appKeep.packageName, appGone.packageName))
            repo.renameFolder(folderId, "Nuevo Nombre")
            val renamedFolder = repo.folders.first().first { it.id == folderId }
            val folderDesktopItem = repo.desktopItems.first().first {
                it.type == DesktopItemType.FOLDER && it.folderId == folderId
            }
            assertEquals("Nuevo Nombre", renamedFolder.name)
            assertEquals("Nuevo Nombre", folderDesktopItem.label)

            // Prune removes uninstalled app from desktop and folders
            repo.pruneUninstalledPackages(setOf(appKeep.packageName, appExtra.packageName))
            assertTrue(repo.desktopItems.first().none { it.packageName == appGone.packageName })
            val prunedFolder = repo.folders.first().first { it.id == folderId }
            assertEquals(listOf(appKeep.packageName), prunedFolder.packages)
        } finally {
            db.close()
        }
    }

    @Test
    fun `settings backup codec round-trips values and rejects invalid payloads`() {
        val original = LauncherSettings(
            accentPreset = AccentPreset.ICE_MINT,
            iconPackStyle = IconPackStyle.NEON_OUTLINE,
            animationSpeed = AnimationSpeed.FAST,
            updateChannel = UpdateChannel.BETA,
            phoneColumns = 5,
            tabletColumns = 7,
            nexusSearchBaseUrl = "http://192.168.1.50:8787",
            nexusAiBaseUrl = "http://192.168.1.50:8790",
            aiSaveHistory = false,
            nexusDesktopHost = "192.168.1.50",
            browserHomeUrl = "https://example.org",
            browserHttpsOnly = true,
            privacySaveSearchHistory = false,
            securityBlockHttpLinks = true,
            autoBackupReminder = true
        )

        val encoded = SettingsBackupCodec.encode(original)
        val decoded = SettingsBackupCodec.decode(encoded).getOrThrow()

        assertEquals(AccentPreset.ICE_MINT, decoded.accentPreset)
        assertEquals(IconPackStyle.NEON_OUTLINE, decoded.iconPackStyle)
        assertEquals(AnimationSpeed.FAST, decoded.animationSpeed)
        assertEquals(UpdateChannel.BETA, decoded.updateChannel)
        assertEquals(5, decoded.phoneColumns)
        assertEquals(7, decoded.tabletColumns)
        assertEquals("http://192.168.1.50:8787", decoded.nexusSearchBaseUrl)
        assertEquals("http://192.168.1.50:8790", decoded.nexusAiBaseUrl)
        assertFalse(decoded.aiSaveHistory)
        assertEquals("192.168.1.50", decoded.nexusDesktopHost)
        assertEquals("https://example.org", decoded.browserHomeUrl)
        assertTrue(decoded.browserHttpsOnly)
        assertFalse(decoded.privacySaveSearchHistory)
        assertTrue(decoded.securityBlockHttpLinks)
        assertTrue(decoded.autoBackupReminder)

        assertTrue(SettingsBackupCodec.decode("not-json").isFailure)
        assertTrue(SettingsBackupCodec.decode("{\"backupVersion\":1}").isFailure)
    }
}
