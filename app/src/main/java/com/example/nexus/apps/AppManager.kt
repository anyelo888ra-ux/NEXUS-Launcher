package com.example.nexus.apps

import android.app.role.RoleManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.LruCache
import androidx.core.content.ContextCompat
import com.example.nexus.core.model.AppCategory
import com.example.nexus.core.model.InstalledApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext

class AppManager(private val context: Context) {

    private val packageManager: PackageManager = context.packageManager

    // Memory-conscious icon cache (max ~60-96 bitmaps depending on RAM budget)
    private val iconCache = object : LruCache<String, Bitmap>(128) {}

    fun clearIconCache() {
        iconCache.evictAll()
    }

    suspend fun loadInstalledApps(lowMemoryMode: Boolean = false): List<InstalledApp> =
        withContext(Dispatchers.IO) {
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val resolvedList: List<ResolveInfo> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.queryIntentActivities(
                    intent,
                    PackageManager.ResolveInfoFlags.of(0L)
                )
            } else {
                @Suppress("DEPRECATION")
                packageManager.queryIntentActivities(intent, 0)
            }

            val iconPx = if (lowMemoryMode) 96 else 144
            val selfPackage = context.packageName

            resolvedList
                .filter { it.activityInfo != null && it.activityInfo.packageName != selfPackage }
                .distinctBy { it.activityInfo.packageName }
                .mapNotNull { info ->
                    runCatching {
                        val pkgName = info.activityInfo.packageName
                        val actName = info.activityInfo.name
                        val label = info.loadLabel(packageManager)?.toString()?.trim().orEmpty()
                            .ifEmpty { pkgName }
                        val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            packageManager.getPackageInfo(pkgName, PackageManager.PackageInfoFlags.of(0L))
                        } else {
                            @Suppress("DEPRECATION")
                            packageManager.getPackageInfo(pkgName, 0)
                        }
                        val appInfo = pkgInfo.applicationInfo
                        val isSystem = appInfo != null &&
                            ((appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 ||
                                (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0)
                        val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                            pkgInfo.longVersionCode
                        } else {
                            @Suppress("DEPRECATION")
                            pkgInfo.versionCode.toLong()
                        }

                        val icon = getCachedOrLoadIcon(pkgName, info, iconPx)

                        InstalledApp(
                            packageName = pkgName,
                            activityName = actName,
                            label = label,
                            versionName = pkgInfo.versionName ?: "—",
                            versionCode = versionCode,
                            installTime = pkgInfo.firstInstallTime,
                            updateTime = pkgInfo.lastUpdateTime,
                            isSystemApp = isSystem,
                            category = classifyApp(pkgName, label, appInfo, isSystem),
                            iconBitmap = icon
                        )
                    }.getOrNull()
                }
                .sortedBy { it.label.lowercase() }
        }

    private fun getCachedOrLoadIcon(pkgName: String, resolveInfo: ResolveInfo, sizePx: Int): Bitmap? {
        iconCache.get(pkgName)?.let { return it }
        return runCatching {
            val drawable = resolveInfo.loadIcon(packageManager)
            val bitmap = drawableToBitmap(drawable, sizePx)
            iconCache.put(pkgName, bitmap)
            bitmap
        }.getOrNull()
    }

    private fun drawableToBitmap(drawable: Drawable, targetSize: Int): Bitmap {
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            val src = drawable.bitmap
            return if (src.width > targetSize || src.height > targetSize) {
                Bitmap.createScaledBitmap(src, targetSize, targetSize, true)
            } else src
        }
        val bitmap = Bitmap.createBitmap(targetSize, targetSize, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bitmap
    }

    private fun classifyApp(
        pkgName: String,
        label: String,
        appInfo: ApplicationInfo?,
        isSystem: Boolean
    ): AppCategory {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && appInfo != null) {
            when (appInfo.category) {
                ApplicationInfo.CATEGORY_SOCIAL -> return AppCategory.COMMUNICATION
                ApplicationInfo.CATEGORY_PRODUCTIVITY -> return AppCategory.PRODUCTIVITY
                ApplicationInfo.CATEGORY_AUDIO,
                ApplicationInfo.CATEGORY_VIDEO,
                ApplicationInfo.CATEGORY_IMAGE,
                ApplicationInfo.CATEGORY_GAME -> return AppCategory.MEDIA
                ApplicationInfo.CATEGORY_MAPS,
                ApplicationInfo.CATEGORY_NEWS -> return AppCategory.TOOLS
            }
        }
        val hay = "${pkgName.lowercase()} ${label.lowercase()}"
        return when {
            listOf("phone", "dialer", "mms", "sms", "message", "mail", "gmail", "whatsapp", "telegram", "chat", "signal", "contacts", "teléfono", "mensajes", "contactos").any { hay.contains(it) } ->
                AppCategory.COMMUNICATION
            listOf("camera", "gallery", "photo", "music", "spotify", "youtube", "video", "netflix", "audio", "podcast", "cámara", "galería", "fotos", "música").any { hay.contains(it) } ->
                AppCategory.MEDIA
            listOf("docs", "sheet", "note", "calendar", "drive", "keep", "office", "notion", "todo", "pdf", "calendario", "notas").any { hay.contains(it) } ->
                AppCategory.PRODUCTIVITY
            listOf("calc", "clock", "alarm", "browser", "chrome", "firefox", "maps", "file", "explorer", "compass", "weather", "store", "vending", "aurora", "reloj", "archivos", "calculadora", "navegador").any { hay.contains(it) } ->
                AppCategory.TOOLS
            isSystem || listOf("settings", "ajustes", "config", "android.").any { hay.contains(it) } ->
                AppCategory.SYSTEM
            else -> AppCategory.OTHER
        }
    }

    fun observePackageChanges(): Flow<String> = callbackFlow {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                val pkg = intent?.data?.schemeSpecificPart ?: return
                iconCache.remove(pkg)
                trySend(pkg)
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            filter,
            ContextCompat.RECEIVER_EXPORTED
        )
        awaitClose {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    fun launchApp(packageName: String, activityName: String? = null): Boolean {
        return runCatching {
            val intent = if (!activityName.isNullOrBlank()) {
                Intent(Intent.ACTION_MAIN).apply {
                    addCategory(Intent.CATEGORY_LAUNCHER)
                    component = ComponentName(packageName, activityName)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                }
            } else {
                packageManager.getLaunchIntentForPackage(packageName)?.apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                }
            }
            if (intent != null) {
                context.startActivity(intent)
                true
            } else false
        }.getOrDefault(false)
    }

    fun openAppInfo(packageName: String): Boolean {
        return runCatching {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun requestUninstallApp(packageName: String): Boolean {
        return runCatching {
            val intent = Intent(Intent.ACTION_DELETE).apply {
                data = Uri.fromParts("package", packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun isDefaultLauncher(): Boolean {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val resolveInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.resolveActivity(
                intent,
                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong())
            )
        } else {
            @Suppress("DEPRECATION")
            packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        }
        return resolveInfo?.activityInfo?.packageName == context.packageName
    }

    fun createDefaultLauncherRequestIntent(): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = context.getSystemService(RoleManager::class.java)
            if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_HOME)) {
                roleManager.createRequestRoleIntent(RoleManager.ROLE_HOME)
            } else {
                Intent(Settings.ACTION_HOME_SETTINGS)
            }
        } else {
            Intent(Settings.ACTION_HOME_SETTINGS)
        }
    }

    fun openSystemNotificationShade(): Boolean {
        return runCatching {
            val service = context.getSystemService("statusbar")
            val statusBarManager = Class.forName("android.app.StatusBarManager")
            val expand = statusBarManager.getMethod("expandNotificationsPanel")
            expand.invoke(service)
            true
        }.getOrDefault(false)
    }

    fun isPackageInstalled(packageName: String): Boolean {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                packageManager.getPackageInfo(packageName, 0)
            }
            true
        }.getOrDefault(false)
    }
}
