package com.example.nexus.wallpaper

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import com.example.R
import com.example.nexus.core.model.WallpaperPreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

enum class WallpaperTarget(val label: String) {
    HOME("Escritorio"),
    LOCK("Pantalla de bloqueo"),
    BOTH("Ambos")
}

object WallpaperManagerHelper {

    val bundledPresets: List<WallpaperPreset> = listOf(
        WallpaperPreset(
            id = "nexus_aurora",
            title = "NEXUS Aurora",
            subtitle = "Obsidiana con ondas cian y turquesa",
            drawableRes = R.drawable.img_wallpaper_nexus_aurora,
            recommendedDark = true
        ),
        WallpaperPreset(
            id = "orbital_dusk",
            title = "Orbital Dusk",
            subtitle = "Horizonte minimalista en crepúsculo índigo",
            drawableRes = R.drawable.img_wallpaper_orbital_dusk,
            recommendedDark = true
        ),
        WallpaperPreset(
            id = "grid_horizon",
            title = "Grid Horizon",
            subtitle = "Topografía vectorial sobre grafito mate",
            drawableRes = R.drawable.img_wallpaper_grid_horizon,
            recommendedDark = true
        ),
        WallpaperPreset(
            id = "prism_light",
            title = "Prism Light",
            subtitle = "Capas de cristal perlado para tema claro",
            drawableRes = R.drawable.img_wallpaper_prism_light,
            recommendedDark = false
        )
    )

    fun presetById(id: String): WallpaperPreset {
        return bundledPresets.firstOrNull { it.id == id } ?: bundledPresets.first()
    }

    suspend fun saveCustomWallpaperFromUri(context: Context, uri: Uri): String? =
        withContext(Dispatchers.IO) {
            runCatching {
                val dir = File(context.filesDir, "wallpapers").apply { mkdirs() }
                val targetFile = File(dir, "custom_wallpaper_${System.currentTimeMillis()}.jpg")
                // Remove old custom wallpaper files to save storage
                dir.listFiles()?.forEach { if (it.isFile) it.delete() }
                context.contentResolver.openInputStream(uri)?.use { input ->
                    targetFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                } ?: return@withContext null
                targetFile.absolutePath
            }.getOrNull()
        }

    suspend fun loadBitmapForPreview(
        context: Context,
        customPath: String?,
        presetId: String,
        maxDimension: Int = 1280
    ): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            if (!customPath.isNullOrBlank() && File(customPath).exists()) {
                BitmapFactory.decodeFile(customPath, options)
                options.inSampleSize = calculateInSampleSize(options, maxDimension, maxDimension)
                options.inJustDecodeBounds = false
                BitmapFactory.decodeFile(customPath, options)
            } else {
                val res = presetById(presetId).drawableRes
                BitmapFactory.decodeResource(context.resources, res, options)
                options.inSampleSize = calculateInSampleSize(options, maxDimension, maxDimension)
                options.inJustDecodeBounds = false
                BitmapFactory.decodeResource(context.resources, res, options)
            }
        }.getOrNull()
    }

    suspend fun applySystemWallpaper(
        context: Context,
        bitmap: Bitmap,
        target: WallpaperTarget
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val wm = WallpaperManager.getInstance(context)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                val flag = when (target) {
                    WallpaperTarget.HOME -> WallpaperManager.FLAG_SYSTEM
                    WallpaperTarget.LOCK -> WallpaperManager.FLAG_LOCK
                    WallpaperTarget.BOTH -> WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK
                }
                wm.setBitmap(bitmap, null, true, flag)
            } else {
                wm.setBitmap(bitmap)
            }
            Unit
        }
    }

    suspend fun restoreSystemDefaultWallpaper(context: Context): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                WallpaperManager.getInstance(context).clear()
            }
        }

    private fun calculateInSampleSize(
        options: BitmapFactory.Options,
        reqWidth: Int,
        reqHeight: Int
    ): Int {
        val (height, width) = options.outHeight to options.outWidth
        var inSampleSize = 1
        if (height > reqHeight || width > reqWidth) {
            val halfHeight = height / 2
            val halfWidth = width / 2
            while (halfHeight / inSampleSize >= reqHeight && halfWidth / inSampleSize >= reqWidth) {
                inSampleSize *= 2
            }
        }
        return inSampleSize
    }
}
