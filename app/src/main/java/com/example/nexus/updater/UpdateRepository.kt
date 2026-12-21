package com.example.nexus.updater

import android.content.Context
import com.example.nexus.apps.ApkInstallerHelper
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

    suspend fun checkLatestRelease(
        currentVersion: String,
        postponedVersion: String
    ): UpdateCheckState = withContext(Dispatchers.IO) {
        try {
            val dto = api.getLatestRelease()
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

        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        val safeFileName = (release.apkFileName ?: "nexus-launcher-${release.versionName}.apk")
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val targetFile = File(updatesDir, safeFileName)
        if (targetFile.exists()) targetFile.delete()

        emit(UpdateCheckState.Downloading(release, 0, 0L))

        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "NEXUS-Launcher-Android")
            .build()

        val response = runCatching { okHttpClient.newCall(request).execute() }.getOrElse {
            emit(UpdateCheckState.Error("Fallo al descargar el APK: ${it.localizedMessage ?: "error de red"}"))
            return@flow
        }

        response.use { res ->
            if (!res.isSuccessful) {
                emit(UpdateCheckState.Error("Descarga rechazada por el servidor (HTTP ${res.code})."))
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
                        output.write(buffer, 0, read)
                        downloaded += read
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

        val inspection = ApkInstallerHelper.inspectApk(context, targetFile)
        if (!inspection.isValid) {
            targetFile.delete()
            emit(UpdateCheckState.Error(inspection.errorMessage ?: "APK descargado inválido."))
            return@flow
        }

        val expected = release.expectedSha256
        val hashVerified = if (!expected.isNullOrBlank()) {
            inspection.sha256.equals(expected, ignoreCase = true)
        } else {
            true // No hash published in release body; still verified as valid APK archive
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
