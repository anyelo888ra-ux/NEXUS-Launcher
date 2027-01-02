package com.example.nexus.ui

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.nexus.apps.ApkInstallerHelper
import com.example.nexus.apps.AppManager
import com.example.nexus.apps.AuroraStoreProvider
import com.example.nexus.apps.PlayStoreProvider
import com.example.nexus.core.data.LauncherDatabase
import com.example.nexus.core.data.LauncherRepository
import com.example.nexus.core.data.SettingsBackupCodec
import com.example.nexus.core.data.SettingsStore
import com.example.nexus.core.model.AppFolder
import com.example.nexus.core.model.AppScreen
import com.example.nexus.core.model.DesktopItem
import com.example.nexus.core.model.GestureAction
import com.example.nexus.core.model.InstalledApp
import com.example.nexus.core.model.LauncherSettings
import com.example.nexus.core.model.LocalApkInspection
import com.example.nexus.core.model.NexusBuiltInWidgetType
import com.example.nexus.core.model.PlacedWidget
import com.example.nexus.core.model.StoreProviderInfo
import com.example.nexus.core.model.UpdateChannel
import com.example.nexus.core.model.UpdateCheckState
import com.example.nexus.core.model.UpdateReleaseInfo
import com.example.nexus.core.model.WallpaperSourceType
import com.example.nexus.lockscreen.LockPinCodec
import com.example.nexus.updater.UpdateRepository
import com.example.nexus.wallpaper.WallpaperManagerHelper
import com.example.nexus.wallpaper.WallpaperTarget
import com.example.nexus.widgets.NexusWidgetHost
import com.example.nexus.widgets.SystemWidgetCandidate
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

class NexusViewModel(application: Application) : AndroidViewModel(application) {

    private val ctx = application.applicationContext
    private val database = LauncherDatabase.getInstance(ctx)
    private val settingsStore = SettingsStore(ctx)
    val appManager = AppManager(ctx)
    val widgetHost = NexusWidgetHost(ctx)
    private val repository = LauncherRepository(database.launcherDao(), settingsStore)
    private val updateRepository = UpdateRepository(ctx)

    private val _currentScreen = MutableStateFlow(AppScreen.HOME)
    val currentScreen: StateFlow<AppScreen> = _currentScreen.asStateFlow()

    private val _isDrawerOpen = MutableStateFlow(false)
    val isDrawerOpen: StateFlow<Boolean> = _isDrawerOpen.asStateFlow()

    private val _isDrawerSearchFocused = MutableStateFlow(false)
    val isDrawerSearchFocused: StateFlow<Boolean> = _isDrawerSearchFocused.asStateFlow()

    private val _openFolderId = MutableStateFlow<Long?>(null)
    val openFolderId: StateFlow<Long?> = _openFolderId.asStateFlow()

    private val _showWidgetPicker = MutableStateFlow(false)
    val showWidgetPicker: StateFlow<Boolean> = _showWidgetPicker.asStateFlow()

    private val _activeHomePage = MutableStateFlow(0)
    val activeHomePage: StateFlow<Int> = _activeHomePage.asStateFlow()

    private val _isLocked = MutableStateFlow(false)
    val isLocked: StateFlow<Boolean> = _isLocked.asStateFlow()

    private val _rawInstalledApps = MutableStateFlow<List<InstalledApp>>(emptyList())
    private val _appsLoading = MutableStateFlow(true)
    val appsLoading: StateFlow<Boolean> = _appsLoading.asStateFlow()

    private val _isDefaultLauncher = MutableStateFlow(false)
    val isDefaultLauncher: StateFlow<Boolean> = _isDefaultLauncher.asStateFlow()

    private val _updateState = MutableStateFlow<UpdateCheckState>(UpdateCheckState.Idle)
    val updateState: StateFlow<UpdateCheckState> = _updateState.asStateFlow()

    private val _wallpaperBitmap = MutableStateFlow<Bitmap?>(null)
    val wallpaperBitmap: StateFlow<Bitmap?> = _wallpaperBitmap.asStateFlow()

    private val _wallpaperBusy = MutableStateFlow(false)
    val wallpaperBusy: StateFlow<Boolean> = _wallpaperBusy.asStateFlow()

    private val _localApkInspection = MutableStateFlow<LocalApkInspection?>(null)
    val localApkInspection: StateFlow<LocalApkInspection?> = _localApkInspection.asStateFlow()

    private val _storeCatalog = MutableStateFlow<List<StoreProviderInfo>>(emptyList())
    val storeCatalog: StateFlow<List<StoreProviderInfo>> = _storeCatalog.asStateFlow()

    private val _systemWidgets = MutableStateFlow<List<SystemWidgetCandidate>>(emptyList())
    val systemWidgets: StateFlow<List<SystemWidgetCandidate>> = _systemWidgets.asStateFlow()

    private val _toastMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toastMessages: SharedFlow<String> = _toastMessages.asSharedFlow()

    private val _bindWidgetEvent = MutableSharedFlow<Pair<Int, Intent>>(extraBufferCapacity = 4)
    val bindWidgetEvent: SharedFlow<Pair<Int, Intent>> = _bindWidgetEvent.asSharedFlow()

    private var pendingSystemWidget: SystemWidgetCandidate? = null
    private var downloadJob: Job? = null

    val settings: StateFlow<LauncherSettings> = repository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LauncherSettings())

    val installedApps: StateFlow<List<InstalledApp>> = combine(
        _rawInstalledApps,
        repository.appMetaMap
    ) { apps, metaMap ->
        apps.map { app ->
            val meta = metaMap[app.packageName]
            app.copy(
                isFavorite = meta?.isFavorite ?: false,
                isHidden = meta?.isHidden ?: false,
                launchCount = meta?.launchCount ?: 0
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val desktopItems: StateFlow<List<DesktopItem>> = repository.desktopItems
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val folders: StateFlow<List<AppFolder>> = repository.folders
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val widgets: StateFlow<List<PlacedWidget>> = repository.widgets
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        widgetHost.startListening()
        refreshDefaultLauncherStatus()
        refreshStoreCatalog()

        viewModelScope.launch {
            val initialSettings = repository.settings.first()
            loadWallpaperPreview(initialSettings)
            loadAppsInternal(initialSettings.lowMemoryIcons, seedWorkspace = true)
            if (initialSettings.autoCheckUpdates) {
                checkForUpdates(silent = true)
            }
        }

        // React to app installs / uninstalls / updates automatically
        viewModelScope.launch {
            appManager.observePackageChanges().collect {
                val lowMem = settings.value.lowMemoryIcons
                loadAppsInternal(lowMem, seedWorkspace = false)
                refreshStoreCatalog()
            }
        }

        // Refresh wallpaper preview and icon resolution when relevant settings change
        viewModelScope.launch {
            var lastWallpaperKey = ""
            var lastLowMemory: Boolean? = null
            repository.settings.collect { s ->
                val wallpaperKey = "${s.wallpaperSource}|${s.selectedPresetId}|${s.customWallpaperPath}"
                if (wallpaperKey != lastWallpaperKey) {
                    lastWallpaperKey = wallpaperKey
                    loadWallpaperPreview(s)
                }
                if (lastLowMemory != null && lastLowMemory != s.lowMemoryIcons) {
                    appManager.clearIconCache()
                    loadAppsInternal(s.lowMemoryIcons, seedWorkspace = false)
                }
                lastLowMemory = s.lowMemoryIcons
            }
        }
    }

    override fun onCleared() {
        widgetHost.stopListening()
        super.onCleared()
    }

    private suspend fun loadAppsInternal(lowMemoryIcons: Boolean, seedWorkspace: Boolean) {
        _appsLoading.value = true
        val apps = appManager.loadInstalledApps(lowMemoryIcons)
        _rawInstalledApps.value = apps
        if (seedWorkspace) {
            repository.seedInitialWorkspaceIfEmpty(apps)
            val currentPrefs = repository.settings.first()
            if (!currentPrefs.builtInShortcutsSyncedV2) {
                repository.syncBuiltInShortcutsV2()
            }
            if (!currentPrefs.lockScreenShortcutSyncedV1) {
                repository.syncLockScreenShortcutV1()
            }
        } else if (apps.isNotEmpty()) {
            repository.pruneUninstalledPackages(apps.map { it.packageName }.toSet())
        }
        _appsLoading.value = false
    }

    fun evictMemoryCache() {
        appManager.clearIconCache()
    }

    fun reloadApps() {
        viewModelScope.launch {
            appManager.clearIconCache()
            loadAppsInternal(settings.value.lowMemoryIcons, seedWorkspace = false)
            refreshStoreCatalog()
        }
    }

    fun refreshDefaultLauncherStatus() {
        _isDefaultLauncher.value = appManager.isDefaultLauncher()
    }

    fun refreshStoreCatalog() {
        _storeCatalog.value = ApkInstallerHelper.buildStoreCatalog(ctx)
    }

    fun navigateTo(screen: AppScreen) {
        _isDrawerOpen.value = false
        _openFolderId.value = null
        _currentScreen.value = screen
    }

    fun navigateBackHome() {
        when {
            _openFolderId.value != null -> _openFolderId.value = null
            _showWidgetPicker.value -> _showWidgetPicker.value = false
            _isDrawerOpen.value -> {
                _isDrawerOpen.value = false
                _isDrawerSearchFocused.value = false
            }
            _currentScreen.value != AppScreen.HOME -> _currentScreen.value = AppScreen.HOME
        }
    }

    fun openDrawer(focusSearch: Boolean = false) {
        _isDrawerSearchFocused.value = focusSearch
        _isDrawerOpen.value = true
    }

    fun closeDrawer() {
        _isDrawerOpen.value = false
        _isDrawerSearchFocused.value = false
    }

    fun setActiveHomePage(page: Int) {
        _activeHomePage.value = page
    }

    fun openFolder(folderId: Long?) {
        _openFolderId.value = folderId
    }

    fun setWidgetPickerVisible(visible: Boolean) {
        _showWidgetPicker.value = visible
        if (visible) {
            viewModelScope.launch {
                _systemWidgets.value = widgetHost.getAvailableWidgets()
            }
        }
    }

    fun handleGesture(action: GestureAction) {
        when (action) {
            GestureAction.OPEN_DRAWER -> openDrawer(focusSearch = false)
            GestureAction.OPEN_SEARCH -> openDrawer(focusSearch = true)
            GestureAction.OPEN_SETTINGS -> navigateTo(AppScreen.SETTINGS)
            GestureAction.OPEN_APPS -> navigateTo(AppScreen.APPS_MANAGER)
            GestureAction.OPEN_WALLPAPERS -> navigateTo(AppScreen.WALLPAPER_MANAGER)
            GestureAction.OPEN_WIDGETS -> setWidgetPickerVisible(true)
            GestureAction.EXPAND_NOTIFICATIONS -> {
                if (!appManager.openSystemNotificationShade()) {
                    emitToast("Desliza desde la barra de estado para ver notificaciones.")
                }
            }
            GestureAction.DESKTOP_MENU -> Unit
            GestureAction.LOCK_SCREEN -> lockNow()
            GestureAction.NONE -> Unit
        }
    }

    fun lockNow() {
        if (!settings.value.lockScreenEnabled) {
            emitToast("Activa la pantalla de bloqueo NEXUS en Ajustes.")
            return
        }
        _isDrawerOpen.value = false
        _openFolderId.value = null
        _showWidgetPicker.value = false
        _isLocked.value = true
    }

    fun unlock() {
        _isLocked.value = false
    }

    fun setLockPin(pin: String) {
        if (pin.length != 4 || !pin.all { it.isDigit() }) {
            emitToast("El PIN debe contener exactamente 4 dígitos.")
            return
        }
        val salt = LockPinCodec.generateSalt()
        val hash = LockPinCodec.hashPin(pin, salt)
        viewModelScope.launch {
            repository.updateSettings {
                it.copy(lockScreenPinSalt = salt, lockScreenPinHash = hash)
            }
            emitToast("PIN de bloqueo NEXUS guardado.")
        }
    }

    fun clearLockPin() {
        viewModelScope.launch {
            repository.updateSettings {
                it.copy(lockScreenPinSalt = "", lockScreenPinHash = "")
            }
            emitToast("PIN de bloqueo eliminado.")
        }
    }

    fun verifyLockPin(pin: String): Boolean {
        val s = settings.value
        return LockPinCodec.verifyPin(pin, s.lockScreenPinSalt, s.lockScreenPinHash)
    }

    fun launchApp(packageName: String, activityName: String? = null) {
        val ok = appManager.launchApp(packageName, activityName)
        if (ok) {
            viewModelScope.launch { repository.recordLaunch(packageName) }
        } else {
            emitToast("No se pudo abrir esta aplicación.")
        }
    }

    fun openAppInfo(packageName: String) {
        if (!appManager.openAppInfo(packageName)) {
            emitToast("No se pudo abrir la información de la aplicación.")
        }
    }

    fun uninstallApp(packageName: String) {
        if (!appManager.requestUninstallApp(packageName)) {
            emitToast("No se pudo iniciar la desinstalación.")
        }
    }

    fun toggleFavorite(packageName: String) {
        viewModelScope.launch { repository.toggleFavorite(packageName) }
    }

    fun toggleHidden(packageName: String) {
        viewModelScope.launch { repository.toggleHidden(packageName) }
    }

    fun addAppToHome(app: InstalledApp, isInDock: Boolean = false) {
        viewModelScope.launch {
            val added = repository.addAppToHome(app, _activeHomePage.value, isInDock)
            val msg = when {
                !added && isInDock -> "${app.label} ya está en el dock."
                !added -> "${app.label} ya está en el escritorio."
                isInDock -> "${app.label} añadida al dock."
                else -> "${app.label} añadida al escritorio."
            }
            emitToast(msg)
        }
    }

    fun removeDesktopItem(itemId: Long) {
        viewModelScope.launch { repository.removeDesktopItem(itemId) }
    }

    fun moveDesktopItemToPage(item: DesktopItem, targetPage: Int) {
        val maxPages = settings.value.desktopPageCount.coerceAtLeast(1)
        val clamped = targetPage.coerceIn(0, maxPages - 1)
        viewModelScope.launch {
            repository.moveDesktopItemToPage(item, clamped)
            emitToast("Movido a página ${clamped + 1}.")
        }
    }

    fun toggleDockMembership(item: DesktopItem) {
        viewModelScope.launch {
            repository.toggleDockMembership(item)
        }
    }

    fun createFolderWithApp(folderName: String, initialPackage: String) {
        viewModelScope.launch {
            repository.createFolder(folderName, _activeHomePage.value, listOf(initialPackage))
            emitToast("Carpeta '$folderName' creada.")
        }
    }

    fun addAppToFolder(folderId: Long, packageName: String) {
        viewModelScope.launch {
            repository.addPackageToFolder(folderId, packageName)
            emitToast("App añadida a la carpeta.")
        }
    }

    fun removeAppFromFolder(folderId: Long, packageName: String) {
        viewModelScope.launch {
            repository.removePackageFromFolder(folderId, packageName)
        }
    }

    fun renameFolder(folderId: Long, newName: String) {
        viewModelScope.launch { repository.renameFolder(folderId, newName) }
    }

    fun deleteFolder(folderId: Long) {
        viewModelScope.launch {
            _openFolderId.value = null
            repository.deleteFolder(folderId)
        }
    }

    // Widgets
    fun addBuiltInWidget(type: NexusBuiltInWidgetType) {
        viewModelScope.launch {
            val defaultHeight = when (type) {
                NexusBuiltInWidgetType.CLOCK_WEATHER_STATUS -> 112
                NexusBuiltInWidgetType.DEVICE_PULSE -> 116
                NexusBuiltInWidgetType.QUICK_HUB -> 120
            }
            repository.insertWidget(
                PlacedWidget(
                    page = _activeHomePage.value,
                    sortOrder = widgets.value.size,
                    label = type.label,
                    spanColumns = 4,
                    heightDp = defaultHeight,
                    isBuiltIn = true,
                    builtInType = type
                )
            )
            _showWidgetPicker.value = false
            emitToast("Widget '${type.label}' añadido.")
        }
    }

    fun requestAddSystemWidget(candidate: SystemWidgetCandidate) {
        val appWidgetId = widgetHost.allocateAppWidgetId()
        if (widgetHost.bindWidgetIfAllowed(appWidgetId, candidate.providerInfo)) {
            persistBoundSystemWidget(appWidgetId, candidate)
        } else {
            pendingSystemWidget = candidate
            val bindIntent = widgetHost.createBindWidgetIntent(appWidgetId, candidate.providerInfo)
            _bindWidgetEvent.tryEmit(appWidgetId to bindIntent)
        }
    }

    fun onSystemWidgetBindResult(appWidgetId: Int, granted: Boolean) {
        val candidate = pendingSystemWidget
        pendingSystemWidget = null
        if (granted && candidate != null) {
            persistBoundSystemWidget(appWidgetId, candidate)
        } else {
            widgetHost.deleteAppWidgetId(appWidgetId)
            emitToast("No se concedió permiso para añadir este widget.")
        }
    }

    private fun persistBoundSystemWidget(appWidgetId: Int, candidate: SystemWidgetCandidate) {
        viewModelScope.launch {
            val clampedHeight = candidate.minHeightDp.coerceIn(100, 320)
            repository.insertWidget(
                PlacedWidget(
                    page = _activeHomePage.value,
                    sortOrder = widgets.value.size,
                    appWidgetId = appWidgetId,
                    providerPackage = candidate.packageName,
                    providerClass = candidate.providerInfo.provider.className,
                    label = candidate.label,
                    spanColumns = 4,
                    heightDp = clampedHeight,
                    isBuiltIn = false
                )
            )
            _showWidgetPicker.value = false
            emitToast("Widget '${candidate.label}' vinculado.")
        }
    }

    fun resizeWidgetHeight(widget: PlacedWidget, deltaDp: Int) {
        val updated = (widget.heightDp + deltaDp).coerceIn(88, 360)
        viewModelScope.launch {
            repository.updateWidget(widget.copy(heightDp = updated))
        }
    }

    fun moveWidgetToNextPage(widget: PlacedWidget) {
        val maxPages = settings.value.desktopPageCount.coerceAtLeast(1)
        val next = (widget.page + 1) % maxPages
        viewModelScope.launch {
            repository.updateWidget(widget.copy(page = next))
            emitToast("Widget movido a página ${next + 1}.")
        }
    }

    fun removeWidget(widget: PlacedWidget) {
        viewModelScope.launch {
            if (!widget.isBuiltIn && widget.appWidgetId >= 0) {
                widgetHost.deleteAppWidgetId(widget.appWidgetId)
            }
            repository.deleteWidget(widget.id)
            emitToast("Widget eliminado.")
        }
    }

    // Settings
    fun updateSettings(transform: (LauncherSettings) -> LauncherSettings) {
        viewModelScope.launch {
            repository.updateSettings(transform)
        }
    }

    fun resetSettingsAndLayout() {
        viewModelScope.launch {
            repository.resetSettings()
            repository.resetWorkspace(_rawInstalledApps.value)
            emitToast("Ajustes y escritorio restaurados.")
        }
    }

    // Wallpapers
    private suspend fun loadWallpaperPreview(s: LauncherSettings) {
        val path = if (s.wallpaperSource == WallpaperSourceType.CUSTOM_IMAGE) s.customWallpaperPath else null
        _wallpaperBitmap.value = WallpaperManagerHelper.loadBitmapForPreview(
            context = ctx,
            customPath = path,
            presetId = s.selectedPresetId
        )
    }

    fun selectPresetWallpaper(presetId: String) {
        viewModelScope.launch {
            repository.updateSettings {
                it.copy(
                    wallpaperSource = WallpaperSourceType.PRESET,
                    selectedPresetId = presetId,
                    wallpaperZoom = 1f,
                    wallpaperOffsetX = 0f,
                    wallpaperOffsetY = 0f
                )
            }
        }
    }

    fun importCustomWallpaper(uri: Uri) {
        viewModelScope.launch {
            _wallpaperBusy.value = true
            val savedPath = WallpaperManagerHelper.saveCustomWallpaperFromUri(ctx, uri)
            if (savedPath != null) {
                repository.updateSettings {
                    it.copy(
                        wallpaperSource = WallpaperSourceType.CUSTOM_IMAGE,
                        customWallpaperPath = savedPath,
                        wallpaperZoom = 1f,
                        wallpaperOffsetX = 0f,
                        wallpaperOffsetY = 0f
                    )
                }
                emitToast("Imagen cargada en vista previa.")
            } else {
                emitToast("No se pudo leer la imagen seleccionada.")
            }
            _wallpaperBusy.value = false
        }
    }

    fun applyCurrentWallpaperToSystem(target: WallpaperTarget) {
        viewModelScope.launch {
            _wallpaperBusy.value = true
            val s = settings.value
            val path = if (s.wallpaperSource == WallpaperSourceType.CUSTOM_IMAGE) s.customWallpaperPath else null
            val bmp = WallpaperManagerHelper.loadBitmapForPreview(ctx, path, s.selectedPresetId, maxDimension = 1920)
            if (bmp == null) {
                emitToast("No se pudo preparar la imagen del fondo.")
            } else {
                val res = WallpaperManagerHelper.applySystemWallpaper(ctx, bmp, target)
                if (res.isSuccess) {
                    emitToast("Fondo aplicado en: ${target.label}.")
                } else {
                    emitToast("Error al aplicar fondo en el sistema: ${res.exceptionOrNull()?.localizedMessage ?: ""}")
                }
            }
            _wallpaperBusy.value = false
        }
    }

    fun restoreDefaultWallpaper() {
        viewModelScope.launch {
            _wallpaperBusy.value = true
            WallpaperManagerHelper.restoreSystemDefaultWallpaper(ctx)
            repository.updateSettings {
                it.copy(
                    wallpaperSource = WallpaperSourceType.PRESET,
                    selectedPresetId = "nexus_aurora",
                    customWallpaperPath = "",
                    wallpaperZoom = 1f,
                    wallpaperOffsetX = 0f,
                    wallpaperOffsetY = 0f
                )
            }
            emitToast("Fondo predeterminado NEXUS restaurado.")
            _wallpaperBusy.value = false
        }
    }

    // Stores & Local APK Installer
    fun openStoreProvider(provider: StoreProviderInfo) {
        if (provider.id == "nexus_store") {
            navigateTo(AppScreen.NEXUS_STORE)
            return
        }
        val result = when (provider.id) {
            "google_play" -> PlayStoreProvider().openStore(ctx)
            "aurora_store" -> AuroraStoreProvider().openStore(ctx)
            else -> Result.success(Unit)
        }
        result.onFailure {
            val fallback = provider.fallbackUrl
            if (fallback != null) {
                emitToast("${provider.name} no disponible. Abriendo alternativa web…")
                if (!ApkInstallerHelper.openExternalUrl(ctx, fallback)) {
                    emitToast("No se pudo abrir la fuente alternativa.")
                }
            } else {
                emitToast(it.localizedMessage ?: "Tienda no disponible.")
            }
        }
    }

    fun inspectSelectedApkUri(uri: Uri, displayName: String) {
        viewModelScope.launch {
            val copied = ApkInstallerHelper.copyUriToInternalApk(ctx, uri, displayName)
            if (copied == null) {
                emitToast("No se pudo leer el archivo APK seleccionado.")
                return@launch
            }
            _localApkInspection.value = ApkInstallerHelper.inspectApk(ctx, copied)
        }
    }

    fun clearLocalApkInspection() {
        _localApkInspection.value = null
    }

    fun installInspectedApk(filePath: String) {
        val file = File(filePath)
        val res = ApkInstallerHelper.launchOfficialInstaller(ctx, file)
        res.onFailure {
            emitToast(it.localizedMessage ?: "Autoriza la instalación en Ajustes de Android.")
        }
    }

    // GitHub Releases Update Center
    fun checkForUpdates(silent: Boolean = false) {
        viewModelScope.launch {
            if (!silent) _updateState.value = UpdateCheckState.Checking
            val s = settings.value
            val result = updateRepository.checkLatestRelease(
                currentVersion = BuildConfig.VERSION_NAME,
                postponedVersion = s.postponedUpdateVersion,
                channel = s.updateChannel
            )
            repository.updateSettings { it.copy(lastUpdateCheckEpochMs = System.currentTimeMillis()) }
            if (silent && result is UpdateCheckState.Error) {
                _updateState.value = UpdateCheckState.Idle
            } else {
                _updateState.value = result
            }
        }
    }

    fun setUpdateChannel(channel: UpdateChannel) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(updateChannel = channel) }
            emitToast("Canal cambiado a ${channel.label}.")
            checkForUpdates(silent = false)
        }
    }

    fun downloadUpdate(release: UpdateReleaseInfo) {
        downloadJob?.cancel()
        downloadJob = viewModelScope.launch {
            updateRepository.downloadAndVerifyApk(release).collect { state ->
                _updateState.value = state
            }
        }
    }

    fun cancelUpdateDownload() {
        updateRepository.cancelActiveDownload()
        downloadJob?.cancel()
        downloadJob = null
        _updateState.value = UpdateCheckState.Idle
        emitToast("Descarga cancelada.")
    }

    fun exportSettingsJson(): String = SettingsBackupCodec.encode(settings.value)

    fun importSettingsJson(rawJson: String) {
        val result = SettingsBackupCodec.decode(rawJson, settings.value)
        result.onSuccess { restored ->
            viewModelScope.launch {
                repository.updateSettings { restored }
                emitToast("Configuración restaurada desde copia de seguridad.")
            }
        }.onFailure {
            emitToast("Archivo de copia de seguridad inválido: ${it.localizedMessage ?: ""}")
        }
    }

    fun postponeUpdate(versionName: String) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(postponedUpdateVersion = versionName) }
            val current = _updateState.value
            if (current is UpdateCheckState.UpdateAvailable) {
                _updateState.value = current.copy(isPostponed = true)
            }
            emitToast("Actualización v$versionName pospuesta.")
        }
    }

    fun openReleasePage(url: String) {
        if (!ApkInstallerHelper.openExternalUrl(ctx, url)) {
            emitToast("No se pudo abrir el enlace de GitHub Releases.")
        }
    }

    fun emitToast(message: String) {
        _toastMessages.tryEmit(message)
    }
}
