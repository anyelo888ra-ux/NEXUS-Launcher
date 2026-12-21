package com.example.nexus.apps

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.nexus.core.model.LocalApkInspection
import com.example.nexus.core.model.StoreProviderInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest

/**
 * Modular provider architecture for future NEXUS OS application sources.
 * Supported providers: Google Play Store, Aurora Store, NEXUS Store (planned), Local APK Installer.
 */
interface NexusAppProvider {
    val providerId: String
    val displayName: String
    fun isAvailable(context: Context): Boolean
    fun openStore(context: Context): Result<Unit>
    fun openAppPage(context: Context, packageName: String): Result<Unit>
}

class PlayStoreProvider : NexusAppProvider {
    override val providerId = "google_play"
    override val displayName = "Google Play Store"
    private val pkg = "com.android.vending"

    override fun isAvailable(context: Context): Boolean = AppManager(context).isPackageInstalled(pkg)

    override fun openStore(context: Context): Result<Unit> = runCatching {
        val intent = context.packageManager.getLaunchIntentForPackage(pkg)
            ?: throw IllegalStateException("Google Play Store no está instalada.")
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    override fun openAppPage(context: Context, packageName: String): Result<Unit> = runCatching {
        val marketIntent = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$packageName")).apply {
            setPackage(pkg)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (marketIntent.resolveActivity(context.packageManager) != null) {
            context.startActivity(marketIntent)
        } else {
            val webIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://play.google.com/store/apps/details?id=$packageName")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(webIntent)
        }
    }
}

class AuroraStoreProvider : NexusAppProvider {
    override val providerId = "aurora_store"
    override val displayName = "Aurora Store"
    private val pkg = "com.aurora.store"

    override fun isAvailable(context: Context): Boolean = AppManager(context).isPackageInstalled(pkg)

    override fun openStore(context: Context): Result<Unit> = runCatching {
        val intent = context.packageManager.getLaunchIntentForPackage(pkg)
            ?: throw IllegalStateException("Aurora Store no está instalada.")
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    override fun openAppPage(context: Context, packageName: String): Result<Unit> = runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$packageName")).apply {
            setPackage(pkg)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (intent.resolveActivity(context.packageManager) != null) {
            context.startActivity(intent)
        } else {
            throw IllegalStateException("No se pudo abrir Aurora Store para $packageName")
        }
    }
}

class NexusStoreProvider : NexusAppProvider {
    override val providerId = "nexus_store"
    override val displayName = "NEXUS Store"

    override fun isAvailable(context: Context): Boolean = false

    override fun openStore(context: Context): Result<Unit> =
        Result.failure(UnsupportedOperationException("NEXUS Store estará disponible en una próxima versión de NEXUS OS."))

    override fun openAppPage(context: Context, packageName: String): Result<Unit> =
        Result.failure(UnsupportedOperationException("NEXUS Store aún no está en línea."))
}

object ApkInstallerHelper {

    fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(8192)
            var read = input.read(buffer)
            while (read > 0) {
                digest.update(buffer, 0, read)
                read = input.read(buffer)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    const val MAX_APK_BYTES: Long = 200L * 1024L * 1024L

    fun copyUriToInternalApk(context: Context, uri: Uri, displayName: String): File? {
        return runCatching {
            val dir = File(context.filesDir, "apks").apply { mkdirs() }
            dir.listFiles()?.forEach { if (it.isFile) it.delete() }
            val safeName = displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .trimStart('.')
                .ifBlank { "selected_package.apk" }
                .let { if (it.endsWith(".apk", ignoreCase = true)) it else "$it.apk" }
            val target = File(dir, safeName)
            val baseCanonical = dir.canonicalPath + File.separator
            if (!target.canonicalPath.startsWith(baseCanonical)) {
                return null
            }
            var totalCopied = 0L
            context.contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var read = input.read(buffer)
                    while (read >= 0) {
                        totalCopied += read
                        if (totalCopied > MAX_APK_BYTES) {
                            target.delete()
                            return null
                        }
                        output.write(buffer, 0, read)
                        read = input.read(buffer)
                    }
                }
            } ?: return null
            target
        }.getOrNull()
    }

    suspend fun inspectApk(context: Context, apkFile: File): LocalApkInspection =
        withContext(Dispatchers.IO) {
            if (!apkFile.exists() || apkFile.length() == 0L) {
                return@withContext LocalApkInspection(
                    filePath = apkFile.absolutePath,
                    fileName = apkFile.name,
                    sizeBytes = 0L,
                    sha256 = "",
                    packageName = "",
                    appLabel = "",
                    versionName = "",
                    versionCode = 0L,
                    isValid = false,
                    errorMessage = "El archivo APK no existe o está vacío."
                )
            }

            val sha256 = runCatching { computeSha256(apkFile) }.getOrDefault("")
            val pm = context.packageManager
            val pkgInfo = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageArchiveInfo(
                        apkFile.absolutePath,
                        PackageManager.PackageInfoFlags.of(0L)
                    )
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageArchiveInfo(apkFile.absolutePath, 0)
                }
            }.getOrNull()

            if (pkgInfo == null) {
                return@withContext LocalApkInspection(
                    filePath = apkFile.absolutePath,
                    fileName = apkFile.name,
                    sizeBytes = apkFile.length(),
                    sha256 = sha256,
                    packageName = "",
                    appLabel = "",
                    versionName = "",
                    versionCode = 0L,
                    isValid = false,
                    errorMessage = "El archivo seleccionado no es un paquete APK válido de Android."
                )
            }

            val appInfo = pkgInfo.applicationInfo
            val label = if (appInfo != null) {
                appInfo.sourceDir = apkFile.absolutePath
                appInfo.publicSourceDir = apkFile.absolutePath
                runCatching { pm.getApplicationLabel(appInfo).toString() }.getOrDefault(pkgInfo.packageName)
            } else pkgInfo.packageName

            val vCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pkgInfo.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                pkgInfo.versionCode.toLong()
            }

            LocalApkInspection(
                filePath = apkFile.absolutePath,
                fileName = apkFile.name,
                sizeBytes = apkFile.length(),
                sha256 = sha256,
                packageName = pkgInfo.packageName,
                appLabel = label,
                versionName = pkgInfo.versionName ?: "—",
                versionCode = vCode,
                isValid = true
            )
        }

    fun canRequestPackageInstalls(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else true
    }

    fun openInstallUnknownAppsSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
        }
    }

    /**
     * Launches the official Android system package installer with user confirmation.
     * Never attempts silent installation.
     */
    fun launchOfficialInstaller(context: Context, apkFile: File): Result<Unit> = runCatching {
        if (!canRequestPackageInstalls(context)) {
            openInstallUnknownAppsSettings(context)
            throw IllegalStateException("Autoriza la instalación desde fuentes desconocidas para continuar con el instalador oficial de Android.")
        }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun buildStoreCatalog(context: Context): List<StoreProviderInfo> {
        val play = PlayStoreProvider()
        val aurora = AuroraStoreProvider()
        return listOf(
            StoreProviderInfo(
                id = play.providerId,
                name = play.displayName,
                description = "Tienda oficial de aplicaciones Android",
                packageName = "com.android.vending",
                isInstalled = play.isAvailable(context),
                isAvailableNow = true,
                fallbackUrl = "https://play.google.com/store"
            ),
            StoreProviderInfo(
                id = aurora.providerId,
                name = aurora.displayName,
                description = "Cliente alternativo de código abierto",
                packageName = "com.aurora.store",
                isInstalled = aurora.isAvailable(context),
                isAvailableNow = true,
                fallbackUrl = "https://auroraoss.com"
            ),
            StoreProviderInfo(
                id = "nexus_store",
                name = "NEXUS Store",
                description = "Repositorio curado futuro de NEXUS OS (en preparación)",
                packageName = null,
                isInstalled = false,
                isAvailableNow = false,
                fallbackUrl = "https://github.com/anyelo888ra-ux/NEXUS-Launcher"
            ),
            StoreProviderInfo(
                id = "local_apk",
                name = "Instalador APK local",
                description = "Verifica SHA-256 e inicia el instalador oficial de Android",
                packageName = null,
                isInstalled = true,
                isAvailableNow = true,
                fallbackUrl = null
            )
        )
    }

    fun openExternalUrl(context: Context, url: String): Boolean {
        return runCatching {
            val uri = Uri.parse(url.trim())
            val scheme = uri.scheme?.lowercase()
            if (scheme != "https" && scheme != "http") return false
            val intent = Intent(Intent.ACTION_VIEW, uri)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}
