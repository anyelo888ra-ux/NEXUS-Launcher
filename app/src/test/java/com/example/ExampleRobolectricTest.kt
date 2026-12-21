package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.nexus.desktop.DesktopModeInspector
import com.example.nexus.wallpaper.WallpaperManagerHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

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
}
