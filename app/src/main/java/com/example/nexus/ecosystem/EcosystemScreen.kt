package com.example.nexus.ecosystem

import android.annotation.SuppressLint
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.nexus.core.model.AppScreen
import com.example.nexus.core.model.LauncherSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class EcosystemSearchResult(
    val title: String,
    val url: String,
    val domain: String,
    val snippet: String,
    val source: String
)

private data class VerifiedVmImageSummary(
    val name: String,
    val version: String,
    val arch: String,
    val sizeMb: Int,
    val ramMinMb: Int,
    val checksumStatus: String,
    val officialPage: String
)

private val verifiedAndroidImages = listOf(
    VerifiedVmImageSummary("Android-x86 9.0-r2 (Pie)", "9", "x86_64", 966, 2048, "SHA-1 oficial verificado", "https://www.android-x86.org/releases/releasenote-9-0-r2.html"),
    VerifiedVmImageSummary("Android-x86 9.0-r2 (Pie) 32-bit", "9", "x86", 761, 1536, "SHA-1 oficial verificado", "https://www.android-x86.org/releases/releasenote-9-0-r2.html"),
    VerifiedVmImageSummary("Bliss OS 12 (Android 10)", "10", "x86_64", 1350, 3072, "Verificar hash en SourceForge", "https://blissos.org/"),
    VerifiedVmImageSummary("Bliss OS 14.10 (Android 11)", "11", "x86_64", 1800, 4096, "Verificar hash en SourceForge", "https://blissos.org/")
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EcosystemScreen(
    settings: LauncherSettings,
    onBack: () -> Unit,
    onNavigate: (AppScreen) -> Unit,
    onOpenExternal: (String) -> Unit
) {
    BackHandler { onBack() }
    var selectedTab by remember { mutableIntStateOf(0) }
    var browserUrl by remember { mutableStateOf(settings.browserHomeUrl.ifBlank { "https://www.android-x86.org/" }) }
    val searchHistory = remember { mutableStateListOf<String>() }
    val bookmarks = remember {
        mutableStateListOf(
            "https://www.android-x86.org/",
            "https://blissos.org/",
            "https://github.com/anyelo888ra-ux/NEXUS-Launcher"
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("NEXUS Ecosystem") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("ecosystem_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 860.dp)
            ) {
                PrimaryTabRow(selectedTabIndex = selectedTab) {
                    Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Ecosistema") })
                    Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("NEXUS Search") })
                    Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("NEXUS Browser") })
                }

                when (selectedTab) {
                    0 -> EcosystemOverviewTab(settings, onNavigate, onOpenExternal)
                    1 -> NexusSearchTab(
                        settings = settings,
                        history = searchHistory,
                        onOpenResult = { url ->
                            browserUrl = url
                            selectedTab = 2
                        }
                    )
                    2 -> NexusBrowserTab(
                        initialUrl = browserUrl,
                        httpsOnly = settings.browserHttpsOnly,
                        bookmarks = bookmarks,
                        onToggleBookmark = { url ->
                            if (bookmarks.contains(url)) bookmarks.remove(url) else bookmarks.add(url)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun EcosystemOverviewTab(
    settings: LauncherSettings,
    onNavigate: (AppScreen) -> Unit,
    onOpenExternal: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var healthStatus by remember { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(false) }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Computer, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("NEXUS Desktop (Windows 10/11)", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        "Administrador de máquinas virtuales Android (Android-x86 / Bliss OS vía Oracle VirtualBox) y conexión con NEXUS Search Backend.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        "Backend Search configurado: ${settings.nexusSearchBaseUrl}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            enabled = !checking,
                            onClick = {
                                scope.launch {
                                    checking = true
                                    healthStatus = checkSearchBackendHealth(settings.nexusSearchBaseUrl)
                                    checking = false
                                }
                            }
                        ) {
                            Text(if (checking) "Comprobando…" else "Probar conexión")
                        }
                        OutlinedButton(onClick = { onNavigate(AppScreen.DESKTOP_MODE_INFO) }) {
                            Text("Diagnóstico")
                        }
                    }
                    healthStatus?.let { status ->
                        Text(status, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }

        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onNavigate(AppScreen.UPDATE_CENTER) }
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(16.dp)) {
                    Icon(Icons.Rounded.SystemUpdate, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Actualizaciones multicanal", style = MaterialTheme.typography.titleMedium)
                        Text("Canal activo: ${settings.updateChannel.label} · GitHub Releases", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null)
                }
            }
        }

        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onNavigate(AppScreen.AI_ASSISTANT) }
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(16.dp)) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("NEXUS AI Core", style = MaterialTheme.typography.titleMedium)
                        Text("Asistente local y adaptador seguro (${settings.nexusAiBaseUrl})", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null)
                }
            }
        }

        item {
            Text("Imágenes Android verificadas (NEXUS Desktop)", style = MaterialTheme.typography.titleMedium)
        }

        items(verifiedAndroidImages, key = { "${it.version}_${it.arch}" }) { img ->
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(14.dp)) {
                    Icon(
                        imageVector = if (img.checksumStatus.contains("verificado")) Icons.Rounded.VerifiedUser else Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(img.name, style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Android ${img.version} · ${img.arch} · ~${img.sizeMb} MB · RAM mín ${img.ramMinMb} MB",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(img.checksumStatus, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                    }
                    IconButton(onClick = { onOpenExternal(img.officialPage) }) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "Fuente oficial")
                    }
                }
            }
        }
    }
}

@Composable
private fun NexusSearchTab(
    settings: LauncherSettings,
    history: MutableList<String>,
    onOpenResult: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var searchType by remember { mutableStateOf("web") }
    var loading by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf("Índice propio SQLite FTS5 en crecimiento con respaldo público transparente (Wikipedia). No afirma indexar toda Internet.") }
    var results by remember { mutableStateOf<List<EcosystemSearchResult>>(emptyList()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    fun executeSearch() {
        val clean = query.trim()
        if (clean.isEmpty()) return
        if (settings.privacySaveSearchHistory && !history.contains(clean)) {
            history.add(0, clean)
            if (history.size > 15) history.removeAt(history.lastIndex)
        }
        scope.launch {
            loading = true
            errorMsg = null
            val (found, usedNotice, err) = runHybridSearch(settings.nexusSearchBaseUrl, clean, searchType)
            results = found
            notice = usedNotice
            errorMsg = err
            loading = false
        }
    }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Buscar en NEXUS Search…") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    Button(onClick = { executeSearch() }, modifier = Modifier.padding(end = 6.dp)) {
                        Text("Ir")
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("nexus_search_input")
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("web" to "Web", "images" to "Imágenes", "news" to "Noticias").forEach { (key, label) ->
                    FilterChip(
                        selected = searchType == key,
                        onClick = {
                            searchType = key
                            if (query.isNotBlank()) executeSearch()
                        },
                        label = { Text(label) }
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(notice, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        if (loading) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(16.dp)) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp))
                    Spacer(modifier = Modifier.width(12.dp))
                    Text("Consultando fuentes…")
                }
            }
        }

        errorMsg?.let { err ->
            item {
                Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(14.dp)) {
                        Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(err, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }

        items(results) { item ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenResult(item.url) }
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(14.dp)) {
                    Text(item.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    Text("${item.domain} · ${item.source}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(item.snippet, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun NexusBrowserTab(
    initialUrl: String,
    httpsOnly: Boolean,
    bookmarks: List<String>,
    onToggleBookmark: (String) -> Unit
) {
    var addressInput by remember(initialUrl) { mutableStateOf(initialUrl) }
    var activeUrl by remember(initialUrl) { mutableStateOf(initialUrl) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var warningBanner by remember { mutableStateOf<String?>(null) }
    var textZoom by remember { mutableFloatStateOf(100f) }

    fun navigateTo(raw: String) {
        val clean = raw.trim()
        val lower = clean.lowercase()
        if (lower.startsWith("javascript:") || lower.startsWith("vbscript:") || lower.startsWith("data:text/html")) {
            warningBanner = "Esquema inseguro bloqueado."
            return
        }
        val normalized = when {
            lower.startsWith("https://") -> clean
            lower.startsWith("http://") && httpsOnly && !lower.contains("127.0.0.1") && !lower.contains("localhost") -> {
                warningBanner = "Actualizado a HTTPS para mayor seguridad."
                clean.replaceFirst(Regex("^http://", RegexOption.IGNORE_CASE), "https://")
            }
            lower.startsWith("http://") -> clean
            !clean.contains(" ") && clean.contains(".") -> "https://$clean"
            else -> "https://es.wikipedia.org/wiki/Special:Search?search=${URLEncoder.encode(clean, "UTF-8")}"
        }
        activeUrl = normalized
        addressInput = normalized
        webViewRef?.loadUrl(normalized)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            IconButton(onClick = { if (webViewRef?.canGoBack() == true) webViewRef?.goBack() }) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Atrás")
            }
            OutlinedTextField(
                value = addressInput,
                onValueChange = { addressInput = it },
                singleLine = true,
                shape = RoundedCornerShape(20.dp),
                placeholder = { Text("https://…") },
                trailingIcon = {
                    IconButton(onClick = { navigateTo(addressInput) }) {
                        Icon(Icons.Rounded.Public, contentDescription = "Ir")
                    }
                },
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { onToggleBookmark(activeUrl) }) {
                val saved = bookmarks.contains(activeUrl)
                Icon(
                    imageVector = if (saved) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                    contentDescription = "Marcador",
                    tint = if (saved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = { webViewRef?.reload() }) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Recargar")
            }
        }

        warningBanner?.let { msg ->
            Surface(
                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.5f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Text(msg, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(8.dp))
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 2.dp)
        ) {
            FilterChip(selected = false, onClick = {
                textZoom = (textZoom - 10f).coerceAtLeast(70f)
                webViewRef?.settings?.textZoom = textZoom.toInt()
            }, label = { Text("A-") })
            FilterChip(selected = false, onClick = {
                textZoom = (textZoom + 10f).coerceAtMost(150f)
                webViewRef?.settings?.textZoom = textZoom.toInt()
            }, label = { Text("A+") })
            bookmarks.take(2).forEach { bm ->
                FilterChip(
                    selected = activeUrl == bm,
                    onClick = { navigateTo(bm) },
                    label = { Text(bm.removePrefix("https://").substringBefore("/"), maxLines = 1) }
                )
            }
        }

        AndroidView(
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                            val scheme = request?.url?.scheme?.lowercase() ?: ""
                            if (scheme != "https" && scheme != "http") {
                                warningBanner = "Enlace con esquema bloqueado por seguridad."
                                return true
                            }
                            addressInput = request?.url?.toString().orEmpty()
                            activeUrl = addressInput
                            return false
                        }
                    }
                    loadUrl(activeUrl)
                    webViewRef = this
                }
            },
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        )
    }
}

private suspend fun checkSearchBackendHealth(baseUrl: String): String = withContext(Dispatchers.IO) {
    runCatching {
        val clean = baseUrl.trim().trimEnd('/')
        if (!clean.startsWith("http://") && !clean.startsWith("https://")) {
            return@withContext "URL inválida. Usa http:// o https://."
        }
        val conn = (URL("$clean/api/health").openConnection() as HttpURLConnection).apply {
            connectTimeout = 3500
            readTimeout = 3500
            requestMethod = "GET"
        }
        conn.inputStream.bufferedReader().use { it.readText() }
        if (conn.responseCode == 200) "Conectado con NEXUS Search Backend ($clean)."
        else "Respuesta HTTP ${conn.responseCode}."
    }.getOrElse {
        "Backend local no accesible ahora. NEXUS Search usará el modo híbrido Wikipedia mientras tanto."
    }
}

private suspend fun runHybridSearch(
    baseUrl: String,
    query: String,
    searchType: String
): Triple<List<EcosystemSearchResult>, String, String?> = withContext(Dispatchers.IO) {
    val encoded = URLEncoder.encode(query, "UTF-8")
    // 1. Intentar backend propio NEXUS Search si está activo
    runCatching {
        val clean = baseUrl.trim().trimEnd('/')
        val conn = (URL("$clean/api/search?q=$encoded&type=$searchType&limit=10").openConnection() as HttpURLConnection).apply {
            connectTimeout = 2500
            readTimeout = 4000
        }
        if (conn.responseCode == 200) {
            val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val arr = json.optJSONArray("results")
            val list = buildList {
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        add(
                            EcosystemSearchResult(
                                title = o.optString("title"),
                                url = o.optString("url"),
                                domain = o.optString("domain"),
                                snippet = o.optString("snippet"),
                                source = o.optString("source", "local_index")
                            )
                        )
                    }
                }
            }
            return@withContext Triple(list, json.optString("coverageNotice", "Resultados de NEXUS Search Backend."), null)
        }
    }

    // 2. Respaldo híbrido transparente (Wikipedia ES API)
    runCatching {
        val url = "https://es.wikipedia.org/w/api.php?action=query&format=json&list=search&srsearch=$encoded&srlimit=8&utf8=1"
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 5000
            readTimeout = 5000
            setRequestProperty("User-Agent", "NEXUS-Launcher-Android/1.0")
        }
        val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
        val arr = json.optJSONObject("query")?.optJSONArray("search")
        val list = buildList {
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val title = o.optString("title")
                    val snippet = o.optString("snippet")
                        .replace(Regex("<[^>]*>"), "")
                    add(
                        EcosystemSearchResult(
                            title = title,
                            url = "https://es.wikipedia.org/wiki/${URLEncoder.encode(title.replace(" ", "_"), "UTF-8")}",
                            domain = "es.wikipedia.org",
                            snippet = snippet,
                            source = "external_wikipedia"
                        )
                    )
                }
            }
        }
        Triple(
            list,
            "Mostrando resultados públicos de respaldo (Wikipedia API) porque el backend local NEXUS Search no está en línea.",
            null
        )
    }.getOrElse {
        Triple(emptyList(), "Sin conexión con el buscador.", "No se pudo consultar ni el backend local ni Wikipedia API.")
    }
}
