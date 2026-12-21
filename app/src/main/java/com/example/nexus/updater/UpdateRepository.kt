package com.example.nexus.updater

import android.content.Context
import com.example.nexus.apps.ApkInstallerHelper
import com.example.nexus.core.model.UpdateChannel
import com.example.nexus.core.model.UpdateCheckState
import com.example.nexus.core.model.UpdateReleaseInfo
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.io.File
import java.util.concurrent.TimeUnit

object SemVerComparator {

    fun normalize(raw: String): String {
        return raw.trim().removePrefix("v").removePrefix("V").substringBefore("-")
    }

    /**
     * Returns > 0 if [remote] is newer than [current], 0 if equal, < 0 if older.
     */
    fun compare(current: String, remote: String): Int {
        val cParts = normalize(current).split(".").map { it.toIntOrNull() ?: 0 }
        val rParts = normalize(remote).split(".").map { it.toIntOrNull() ?: 0 }
        val maxLen = maxOf(cParts.size, rParts.size)
        for (i in 0 until maxLen) {
            val c = cParts.getOrElse(i) { 0 }
            val r = rParts.getOrElse(i) { 0 }
            if (r != c) return r.compareTo(c)
        }
        return 0
    }

    fun isNewer(current: String, remote: String): Boolean = compare(current, remote) > 0

    fun extractSha256(releaseBody: String?): String? {
        if (releaseBody.isNullOrBlank()) return null
        val regex = Regex("""\b([a-fA-F0-9]{64})\b""")
        return regex.find(releaseBody)?.groupValues?.getOrNull(1)?.lowercase()
    }

    private val allowedDownloadHosts = setOf(
        "github.com",
        "objects.githubusercontent.com",
        "github-releases.githubusercontent.com",
        "release-assets.githubusercontent.com"
    )

    fun isTrustedDownloadUrl(rawUrl: String): Boolean {
        return runCatching {
            val uri = java.net.URI(rawUrl.trim())
            uri.scheme?.equals("https", ignoreCase = true) == true &&
                uri.host?.lowercase() in allowedDownloadHosts
        }.getOrDefault(false)
    }

    fun selectReleaseForChannel(releases: List<GitHubReleaseDto>, channel: UpdateChannel): GitHubReleaseDto? {
        return releases.firstOrNull { release ->
            if (release.draft) return@firstOrNull false
            val tag = release.tagName.lowercase()
            when (channel) {
                UpdateChannel.STABLE -> !release.prerelease && !tag.contains("alpha") && !tag.contains("beta") && !tag.contains("dev") && !tag.contains("rc")
                UpdateChannel.BETA -> !tag.contains("alpha") && !tag.contains("dev") && (release.prerelease || tag.contains("beta") || tag.contains("rc"))
                UpdateChannel.DEVELOPMENT -> true
            }
        }
    }
}

class UpdateRepository(private val context: Context) {

    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val api: GitHubReleasesApi = Retrofit.Builder()
        .baseUrl("https://api.github.com/")
        .client(okHttpClient)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(GitHubReleasesApi::class.java)

    @Volatile
    private var activeCall: okhttp3.Call? = null

    fun cancelActiveDownload() {
        activeCall?.cancel()
        activeCall = null
    }

    suspend fun checkLatestRelease(
        currentVersion: String,
        postponedVersion: String,
        channel: UpdateChannel = UpdateChannel.STABLE
    ): UpdateCheckState = withContext(Dispatchers.IO) {
        try {
            val dto = if (channel == UpdateChannel.STABLE) {
                api.getLatestRelease()
            } else {
                SemVerComparator.selectReleaseForChannel(api.getReleases(), channel)
                    ?: return@withContext UpdateCheckState.UpToDate(currentVersion, System.currentTimeMillis())
            }
            val apkAsset = dto.assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
            val releaseInfo = UpdateReleaseInfo(
                tagName = dto.tagName,
                versionName = SemVerComparator.normalize(dto.tagName),
                releaseTitle = dto.name?.ifBlank { dto.tagName } ?: dto.tagName,
                publishedAt = dto.publishedAt?.take(10) ?: "—",
                changelog = dto.body?.ifBlank { "Sin notas de cambios publicadas." }
                    ?: "Sin notas de cambios publicadas.",
                apkDownloadUrl = apkAsset?.browserDownloadUrl,
                apkFileName = apkAsset?.name,
                apkSizeBytes = apkAsset?.size ?: 0L,
                expectedSha256 = SemVerComparator.extractSha256(dto.body),
                htmlUrl = dto.htmlUrl.ifBlank { "https://github.com/anyelo888ra-ux/NEXUS-Launcher/releases" }
            )

            if (SemVerComparator.isNewer(currentVersion, releaseInfo.versionName)) {
                UpdateCheckState.UpdateAvailable(
                    release = releaseInfo,
                    isPostponed = postponedVersion == releaseInfo.versionName
                )
            } else {
                UpdateCheckState.UpToDate(currentVersion, System.currentTimeMillis())
            }
        } catch (e: HttpException) {
            if (e.code() == 404) {
                UpdateCheckState.UpToDate(currentVersion, System.currentTimeMillis())
            } else {
                UpdateCheckState.Error("Error de GitHub API (HTTP ${e.code()}). Verifica la conexión o el repositorio.")
            }
        } catch (e: Exception) {
            UpdateCheckState.Error("No se pudo conectar con GitHub Releases: ${e.localizedMessage ?: "sin red"}")
        }
    }

    fun downloadAndVerifyApk(release: UpdateReleaseInfo): Flow<UpdateCheckState> = flow {
        val url = release.apkDownloadUrl
        if (url.isNullOrBlank()) {
            emit(UpdateCheckState.Error("Esta versión aún no incluye un archivo APK adjunto."))
            return@flow
        }
        if (!SemVerComparator.isTrustedDownloadUrl(url)) {
            emit(UpdateCheckState.Error("El enlace de descarga no pertenece a GitHub Releases (HTTPS) y fue bloqueado por seguridad."))
            return@flow
        }

        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        updatesDir.listFiles()?.forEach { if (it.isFile) it.delete() }
        val safeFileName = (release.apkFileName ?: "nexus-launcher-${release.versionName}.apk")
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .trimStart('.')
            .ifBlank { "nexus-launcher-update.apk" }
        val targetFile = File(updatesDir, safeFileName)
        if (!targetFile.canonicalPath.startsWith(updatesDir.canonicalPath + File.separator)) {
            emit(UpdateCheckState.Error("Nombre de archivo de actualización no válido."))
            return@flow
        }

        emit(UpdateCheckState.Downloading(release, 0, 0L))

        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "NEXUS-Launcher-Android")
            .build()

        val call = okHttpClient.newCall(request)
        activeCall = call
        val response = runCatching { call.execute() }.getOrElse {
            activeCall = null
            targetFile.delete()
            if (call.isCanceled()) {
                emit(UpdateCheckState.Idle)
            } else {
                emit(UpdateCheckState.Error("Fallo al descargar el APK: ${it.localizedMessage ?: "error de red"}"))
            }
            return@flow
        }

        var exceededLimit = false
        try {
            response.use { res ->
            if (!res.isSuccessful) {
                emit(UpdateCheckState.Error("Descarga rechazada por el servidor (HTTP ${res.code})."))
                return@flow
            }
            if (!res.request.url.isHttps) {
                emit(UpdateCheckState.Error("La redirección de descarga no usa HTTPS y fue cancelada por seguridad."))
                return@flow
            }
            val body = res.body ?: run {
                emit(UpdateCheckState.Error("Respuesta vacía al descargar el APK."))
                return@flow
            }
            val total = if (body.contentLength() > 0) body.contentLength() else release.apkSizeBytes
            var downloaded = 0L
            var lastPercent = -1

            targetFile.outputStream().use { output ->
                body.byteStream().use { input ->
                    val buffer = ByteArray(16 * 1024)
                    var read = input.read(buffer)
                    while (read >= 0) {
                        downloaded += read
                        if (downloaded > ApkInstallerHelper.MAX_APK_BYTES) {
                            exceededLimit = true
                            break
                        }
                        output.write(buffer, 0, read)
                        if (total > 0) {
                            val pct = ((downloaded * 100L) / total).toInt().coerceIn(0, 100)
                            if (pct != lastPercent) {
                                lastPercent = pct
                                emit(UpdateCheckState.Downloading(release, pct, downloaded))
                            }
                        }
                        read = input.read(buffer)
                    }
                }
            }
            }
        } finally {
            activeCall = null
        }

        if (exceededLimit) {
            targetFile.delete()
            emit(UpdateCheckState.Error("El archivo excede el tamaño máximo permitido (200 MB)."))
            return@flow
        }

        val inspection = ApkInstallerHelper.inspectApk(context, targetFile)
        if (!inspection.isValid) {
            targetFile.delete()
            emit(UpdateCheckState.Error(inspection.errorMessage ?: "APK descargado inválido."))
            return@flow
        }

        if (inspection.packageName != context.packageName) {
            targetFile.delete()
            emit(UpdateCheckState.Error("El paquete descargado (${inspection.packageName}) no coincide con NEXUS Launcher (${context.packageName})."))
            return@flow
        }

        val expected = release.expectedSha256
        val hashVerified = if (!expected.isNullOrBlank()) {
            inspection.sha256.equals(expected, ignoreCase = true)
        } else {
            false
        }

        if (!expected.isNullOrBlank() && !hashVerified) {
            targetFile.delete()
            emit(UpdateCheckState.Error("La verificación SHA-256 no coincide con la publicada en GitHub Releases. Archivo descartado por seguridad."))
            return@flow
        }

        emit(
            UpdateCheckState.ReadyToInstall(
                release = release,
                apkPath = targetFile.absolutePath,
                sha256 = inspection.sha256,
                hashVerified = hashVerified,
                verifiedPackageName = inspection.packageName,
                verifiedVersionName = inspection.versionName
            )
        )
    }.flowOn(Dispatchers.IO)
}
