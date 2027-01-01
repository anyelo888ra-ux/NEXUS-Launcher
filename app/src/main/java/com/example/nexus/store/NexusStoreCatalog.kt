package com.example.nexus.store

import androidx.compose.runtime.Immutable
import java.net.URI

enum class StoreCategory(val label: String) {
    ALL("Todas"),
    NEXUS("NEXUS"),
    BROWSERS("Navegadores"),
    UTILITIES("Utilidades"),
    MEDIA("Multimedia"),
    PRIVACY("Privacidad")
}

@Immutable
data class StoreAppEntry(
    val id: String,
    val name: String,
    val packageName: String,
    val developer: String,
    val category: StoreCategory,
    val license: String,
    val description: String,
    val officialUrl: String,
    val sha256Note: String,
    val isNexusFirstParty: Boolean = false
)

object NexusStoreCatalog {

    const val GITHUB_RELEASES_URL = "https://github.com/anyelo888ra-ux/NEXUS-Launcher/releases"
    const val VIRTUALBOX_DOWNLOADS_URL = "https://www.virtualbox.org/wiki/Downloads"

    val curatedApps: List<StoreAppEntry> = listOf(
        StoreAppEntry(
            id = "aurora_store",
            name = "Aurora Store",
            packageName = "com.aurora.store",
            developer = "Aurora OSS",
            category = StoreCategory.UTILITIES,
            license = "GPL-3.0",
            description = "Cliente libre y alternativo para explorar e instalar apps Android sin cuenta obligatoria.",
            officialUrl = "https://auroraoss.com/downloads",
            sha256Note = "Verifica el SHA-256 publicado en auroraoss.com antes de instalar."
        ),
        StoreAppEntry(
            id = "fdroid",
            name = "F-Droid",
            packageName = "org.fdroid.fdroid",
            developer = "F-Droid Project",
            category = StoreCategory.UTILITIES,
            license = "GPL-3.0",
            description = "Catálogo comunitario de software libre y de código abierto (FOSS) para Android.",
            officialUrl = "https://f-droid.org/",
            sha256Note = "Paquetes firmados y compilados de forma reproducible por F-Droid."
        ),
        StoreAppEntry(
            id = "firefox",
            name = "Mozilla Firefox",
            packageName = "org.mozilla.firefox",
            developer = "Mozilla",
            category = StoreCategory.BROWSERS,
            license = "MPL-2.0",
            description = "Navegador rápido con extensiones, bloqueo de rastreadores y privacidad mejorada.",
            officialUrl = "https://www.mozilla.org/firefox/browsers/mobile/android/",
            sha256Note = "Descarga oficial desde mozilla.org o tu tienda instalada."
        ),
        StoreAppEntry(
            id = "vlc",
            name = "VLC for Android",
            packageName = "org.videolan.vlc",
            developer = "VideoLAN",
            category = StoreCategory.MEDIA,
            license = "GPL-2.0+",
            description = "Reproductor multimedia universal compatible con vídeo, audio, streams y subtítulos.",
            officialUrl = "https://www.videolan.org/vlc/download-android.html",
            sha256Note = "Verifica firmas oficiales en videolan.org."
        ),
        StoreAppEntry(
            id = "organic_maps",
            name = "Organic Maps",
            packageName = "app.organicmaps",
            developer = "Organic Maps",
            category = StoreCategory.UTILITIES,
            license = "Apache-2.0",
            description = "Mapas offline rápidos, navegación GPS sin anuncios y respeto total por tu privacidad.",
            officialUrl = "https://organicmaps.app/",
            sha256Note = "Basado en OpenStreetMap · fuente oficial verificada."
        ),
        StoreAppEntry(
            id = "keepassdx",
            name = "KeePassDX",
            packageName = "com.kunzisoft.keepass.free",
            developer = "Kunzisoft",
            category = StoreCategory.PRIVACY,
            license = "GPL-3.0",
            description = "Gestor de contraseñas cifradas local (.kdbx) con autocompletado y biometría.",
            officialUrl = "https://www.keepassdx.com/",
            sha256Note = "Repositorio oficial en GitHub con checksums por versión."
        ),
        StoreAppEntry(
            id = "termux",
            name = "Termux",
            packageName = "com.termux",
            developer = "Termux Team",
            category = StoreCategory.NEXUS,
            license = "GPL-3.0",
            description = "Terminal Linux y entorno de desarrollo portable para usuarios avanzados de Android.",
            officialUrl = "https://github.com/termux/termux-app/releases",
            sha256Note = "Usa únicamente releases oficiales de GitHub o F-Droid."
        ),
        StoreAppEntry(
            id = "signal",
            name = "Signal",
            packageName = "org.thoughtcrime.securesms",
            developer = "Signal Foundation",
            category = StoreCategory.PRIVACY,
            license = "GPL-3.0",
            description = "Mensajería y llamadas cifradas de extremo a extremo con APK oficial verificable.",
            officialUrl = "https://signal.org/android/apk/",
            sha256Note = "signal.org publica el SHA-256 de firma junto a cada APK."
        )
    )

    fun isTrustedStoreUrl(url: String): Boolean {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return false
        return runCatching {
            val uri = URI(trimmed)
            uri.scheme?.equals("https", ignoreCase = true) == true &&
                !uri.host.isNullOrBlank()
        }.getOrDefault(false)
    }

    fun filterApps(
        apps: List<StoreAppEntry>,
        category: StoreCategory,
        query: String
    ): List<StoreAppEntry> {
        val cleanQuery = query.trim()
        return apps.filter { entry ->
            val catOk = category == StoreCategory.ALL || entry.category == category
            val queryOk = cleanQuery.isEmpty() ||
                entry.name.contains(cleanQuery, ignoreCase = true) ||
                entry.description.contains(cleanQuery, ignoreCase = true) ||
                entry.developer.contains(cleanQuery, ignoreCase = true) ||
                entry.packageName.contains(cleanQuery, ignoreCase = true)
            catOk && queryOk
        }
    }
}
