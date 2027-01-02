package com.example

import android.Manifest
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.nexus.ai.NexusAiScreen
import com.example.nexus.ai.NexusVoiceController
import com.example.nexus.ai.configureAppCheck
import com.example.nexus.apps.NexusAppsScreen
import com.example.nexus.core.model.AppScreen
import com.example.nexus.core.model.LayoutProfile
import com.example.nexus.core.model.ThemeMode
import com.example.nexus.desktop.DesktopModeInfoScreen
import com.example.nexus.ecosystem.EcosystemScreen
import com.example.nexus.lockscreen.NexusLockScreen
import com.example.nexus.lockscreen.launchLockScreenDestination
import com.example.nexus.store.NexusStoreScreen
import com.example.nexus.ui.NexusViewModel
import com.example.nexus.ui.drawer.AppDrawerOverlay
import com.example.nexus.ui.home.HomeScreen
import com.example.nexus.ui.settings.NexusSettingsScreen
import com.example.nexus.updater.UpdateCenterScreen
import com.example.nexus.wallpaper.WallpaperScreen
import com.example.nexus.widgets.WidgetPickerSheet
import com.example.ui.theme.NexusLauncherTheme

class MainActivity : ComponentActivity() {

    private val viewModel: NexusViewModel by viewModels()
    private var screenOffReceiver: BroadcastReceiver? = null
    private var wakeWordController: NexusVoiceController? = null
    private val isActivityResumed = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before any UI or Firebase calls.
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                    val s = viewModel.settings.value
                    if (s.lockScreenEnabled && s.lockScreenOnWake) {
                        viewModel.lockNow()
                    }
                }
            }
        }
        screenOffReceiver = receiver
        ContextCompat.registerReceiver(
            this,
            receiver,
            IntentFilter(Intent.ACTION_SCREEN_OFF),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val currentScreen by viewModel.currentScreen.collectAsStateWithLifecycle()
            val isLocked by viewModel.isLocked.collectAsStateWithLifecycle()
            val installedApps by viewModel.installedApps.collectAsStateWithLifecycle()
            val desktopItems by viewModel.desktopItems.collectAsStateWithLifecycle()
            val folders by viewModel.folders.collectAsStateWithLifecycle()
            val widgets by viewModel.widgets.collectAsStateWithLifecycle()
            val isDrawerOpen by viewModel.isDrawerOpen.collectAsStateWithLifecycle()
            val isDrawerSearchFocused by viewModel.isDrawerSearchFocused.collectAsStateWithLifecycle()
            val openFolderId by viewModel.openFolderId.collectAsStateWithLifecycle()
            val showWidgetPicker by viewModel.showWidgetPicker.collectAsStateWithLifecycle()
            val systemWidgets by viewModel.systemWidgets.collectAsStateWithLifecycle()
            val isDefaultLauncher by viewModel.isDefaultLauncher.collectAsStateWithLifecycle()
            val updateState by viewModel.updateState.collectAsStateWithLifecycle()
            val wallpaperBitmap by viewModel.wallpaperBitmap.collectAsStateWithLifecycle()
            val wallpaperBusy by viewModel.wallpaperBusy.collectAsStateWithLifecycle()
            val localApkInspection by viewModel.localApkInspection.collectAsStateWithLifecycle()
            val storeCatalog by viewModel.storeCatalog.collectAsStateWithLifecycle()

            val snackbarHostState = remember { SnackbarHostState() }
            var pendingBindWidgetId by rememberSaveable { mutableIntStateOf(-1) }
            var pendingAutoStartLive by rememberSaveable { mutableStateOf(false) }
            var pendingVoicePrompt by rememberSaveable { mutableStateOf("") }
            val resumed by isActivityResumed

            DisposableEffect(Unit) {
                val hotword = NexusVoiceController(
                    context = this@MainActivity,
                    onWakeWordDetected = { trailing ->
                        pendingVoicePrompt = trailing
                        pendingAutoStartLive = true
                        viewModel.navigateTo(AppScreen.AI_ASSISTANT)
                        viewModel.emitToast("NEXUS.AI Live activado por voz")
                    }
                )
                wakeWordController = hotword
                onDispose {
                    hotword.destroy()
                    if (wakeWordController === hotword) wakeWordController = null
                }
            }

            LaunchedEffect(settings.heyNexusEnabled, currentScreen, isLocked, resumed) {
                val hasMic = ContextCompat.checkSelfPermission(
                    this@MainActivity,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                val shouldArm = settings.heyNexusEnabled &&
                    hasMic &&
                    resumed &&
                    !isLocked &&
                    currentScreen != AppScreen.AI_ASSISTANT
                if (shouldArm) {
                    wakeWordController?.startWakeWordLoop()
                } else {
                    wakeWordController?.stopWakeWordLoop()
                }
            }

            val defaultLauncherResult = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.StartActivityForResult()
            ) {
                viewModel.refreshDefaultLauncherStatus()
            }

            val bindWidgetLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.StartActivityForResult()
            ) { result ->
                val granted = result.resultCode == Activity.RESULT_OK
                if (pendingBindWidgetId >= 0) {
                    viewModel.onSystemWidgetBindResult(pendingBindWidgetId, granted)
                    pendingBindWidgetId = -1
                }
            }

            LaunchedEffect(Unit) {
                viewModel.toastMessages.collect { msg ->
                    snackbarHostState.showSnackbar(msg)
                }
            }

            LaunchedEffect(Unit) {
                viewModel.bindWidgetEvent.collect { (widgetId, intent) ->
                    pendingBindWidgetId = widgetId
                    runCatching { bindWidgetLauncher.launch(intent) }
                        .onFailure {
                            viewModel.onSystemWidgetBindResult(widgetId, false)
                            pendingBindWidgetId = -1
                        }
                }
            }

            NexusLauncherTheme(
                themeMode = settings.themeMode,
                accentPreset = settings.accentPreset,
                dynamicColor = settings.dynamicColor
            ) {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val isTablet = when (settings.layoutProfile) {
                        LayoutProfile.AUTO -> maxWidth >= 600.dp
                        LayoutProfile.TABLET -> true
                        LayoutProfile.PHONE -> false
                    }

                    Crossfade(
                        targetState = currentScreen,
                        label = "nexus_screen_transition"
                    ) { screen ->
                        when (screen) {
                            AppScreen.HOME -> {
                                Box(modifier = Modifier.fillMaxSize()) {
                                    HomeScreen(
                                        settings = settings,
                                        installedApps = installedApps,
                                        desktopItems = desktopItems,
                                        folders = folders,
                                        widgets = widgets,
                                        widgetHost = viewModel.widgetHost,
                                        wallpaperBitmap = wallpaperBitmap,
                                        updateState = updateState,
                                        openFolderId = openFolderId,
                                        onPageChanged = viewModel::setActiveHomePage,
                                        onGesture = viewModel::handleGesture,
                                        onOpenDrawer = viewModel::openDrawer,
                                        onNavigate = viewModel::navigateTo,
                                        onLaunchApp = viewModel::launchApp,
                                        onOpenAppInfo = viewModel::openAppInfo,
                                        onOpenWidgetPicker = { viewModel.setWidgetPickerVisible(true) },
                                        onRemoveDesktopItem = viewModel::removeDesktopItem,
                                        onMoveDesktopItemToPage = viewModel::moveDesktopItemToPage,
                                        onToggleDockMembership = viewModel::toggleDockMembership,
                                        onOpenFolder = viewModel::openFolder,
                                        onRemoveAppFromFolder = viewModel::removeAppFromFolder,
                                        onRenameFolder = viewModel::renameFolder,
                                        onDeleteFolder = viewModel::deleteFolder,
                                        onResizeWidgetHeight = viewModel::resizeWidgetHeight,
                                        onMoveWidgetPage = viewModel::moveWidgetToNextPage,
                                        onRemoveWidget = viewModel::removeWidget,
                                        onLockScreen = viewModel::lockNow
                                    )

                                    AppDrawerOverlay(
                                        visible = isDrawerOpen,
                                        apps = installedApps,
                                        folders = folders,
                                        settings = settings,
                                        isTablet = isTablet,
                                        focusSearch = isDrawerSearchFocused,
                                        onClose = viewModel::closeDrawer,
                                        onLaunchApp = { app ->
                                            viewModel.closeDrawer()
                                            viewModel.launchApp(app.packageName, app.activityName)
                                        },
                                        onAddToHome = { app -> viewModel.addAppToHome(app, isInDock = false) },
                                        onAddToDock = { app -> viewModel.addAppToHome(app, isInDock = true) },
                                        onToggleFavorite = viewModel::toggleFavorite,
                                        onToggleHidden = viewModel::toggleHidden,
                                        onOpenInfo = viewModel::openAppInfo,
                                        onUninstall = viewModel::uninstallApp,
                                        onCreateFolderWithApp = viewModel::createFolderWithApp,
                                        onAddAppToFolder = viewModel::addAppToFolder,
                                        onChangeSort = { order ->
                                            viewModel.updateSettings { it.copy(drawerSortOrder = order) }
                                        }
                                    )

                                    if (showWidgetPicker) {
                                        WidgetPickerSheet(
                                            systemWidgets = systemWidgets,
                                            onAddBuiltIn = viewModel::addBuiltInWidget,
                                            onAddSystemWidget = viewModel::requestAddSystemWidget,
                                            onDismiss = { viewModel.setWidgetPickerVisible(false) }
                                        )
                                    }
                                }
                            }

                            AppScreen.SETTINGS -> NexusSettingsScreen(
                                settings = settings,
                                isDefaultLauncher = isDefaultLauncher,
                                installedAppsCount = installedApps.size,
                                onBack = viewModel::navigateBackHome,
                                onUpdateSettings = viewModel::updateSettings,
                                onRequestDefaultLauncher = {
                                    val intent = viewModel.appManager.createDefaultLauncherRequestIntent()
                                    runCatching { defaultLauncherResult.launch(intent) }
                                        .onFailure { viewModel.emitToast("Abre Ajustes > Apps > App de inicio para seleccionar NEXUS.") }
                                },
                                onNavigate = viewModel::navigateTo,
                                onExportSettingsJson = viewModel::exportSettingsJson,
                                onImportSettingsJson = viewModel::importSettingsJson,
                                onSetLockPin = viewModel::setLockPin,
                                onClearLockPin = viewModel::clearLockPin,
                                onTestLockScreen = viewModel::lockNow,
                                onResetAll = viewModel::resetSettingsAndLayout
                            )

                            AppScreen.APPS_MANAGER -> NexusAppsScreen(
                                installedApps = installedApps,
                                stores = storeCatalog,
                                localApkInspection = localApkInspection,
                                onBack = viewModel::navigateBackHome,
                                onRefresh = viewModel::reloadApps,
                                onLaunchApp = { app -> viewModel.launchApp(app.packageName, app.activityName) },
                                onOpenInfo = viewModel::openAppInfo,
                                onUninstall = viewModel::uninstallApp,
                                onOpenStore = viewModel::openStoreProvider,
                                onOpenUpdater = { viewModel.navigateTo(AppScreen.UPDATE_CENTER) },
                                onSelectApkUri = viewModel::inspectSelectedApkUri,
                                onConfirmInstallApk = viewModel::installInspectedApk,
                                onClearApkInspection = viewModel::clearLocalApkInspection
                            )

                            AppScreen.WALLPAPER_MANAGER -> WallpaperScreen(
                                settings = settings,
                                wallpaperBitmap = wallpaperBitmap,
                                busy = wallpaperBusy,
                                onBack = viewModel::navigateBackHome,
                                onSelectPreset = viewModel::selectPresetWallpaper,
                                onPickCustomUri = viewModel::importCustomWallpaper,
                                onUpdateCrop = { zoom, ox, oy ->
                                    viewModel.updateSettings {
                                        it.copy(
                                            wallpaperZoom = zoom,
                                            wallpaperOffsetX = ox,
                                            wallpaperOffsetY = oy
                                        )
                                    }
                                },
                                onApplySystem = viewModel::applyCurrentWallpaperToSystem,
                                onRestoreDefault = viewModel::restoreDefaultWallpaper
                            )

                            AppScreen.UPDATE_CENTER -> UpdateCenterScreen(
                                updateState = updateState,
                                lastCheckEpochMs = settings.lastUpdateCheckEpochMs,
                                currentChannel = settings.updateChannel,
                                onChangeChannel = viewModel::setUpdateChannel,
                                onBack = viewModel::navigateBackHome,
                                onCheckNow = { viewModel.checkForUpdates(silent = false) },
                                onDownload = viewModel::downloadUpdate,
                                onCancelDownload = viewModel::cancelUpdateDownload,
                                onInstallApk = viewModel::installInspectedApk,
                                onPostpone = viewModel::postponeUpdate,
                                onOpenGitHub = viewModel::openReleasePage
                            )

                            AppScreen.DESKTOP_MODE_INFO -> DesktopModeInfoScreen(
                                onBack = viewModel::navigateBackHome
                            )

                            AppScreen.ECOSYSTEM -> EcosystemScreen(
                                settings = settings,
                                onBack = viewModel::navigateBackHome,
                                onNavigate = viewModel::navigateTo,
                                onOpenExternal = viewModel::openReleasePage
                            )

                            AppScreen.AI_ASSISTANT -> NexusAiScreen(
                                settings = settings,
                                installedApps = installedApps,
                                autoStartLive = pendingAutoStartLive,
                                initialVoicePrompt = pendingVoicePrompt,
                                onConsumeAutoStart = {
                                    pendingAutoStartLive = false
                                    pendingVoicePrompt = ""
                                },
                                onBack = viewModel::navigateBackHome,
                                onNavigate = viewModel::navigateTo,
                                onChangeTheme = { mode: ThemeMode ->
                                    viewModel.updateSettings { it.copy(themeMode = mode) }
                                },
                                onLockScreen = viewModel::lockNow,
                                onUpdateSettings = viewModel::updateSettings
                            )

                            AppScreen.NEXUS_STORE -> NexusStoreScreen(
                                installedApps = installedApps,
                                stores = storeCatalog,
                                updateState = updateState,
                                localApkInspection = localApkInspection,
                                onBack = viewModel::navigateBackHome,
                                onRefresh = {
                                    viewModel.reloadApps()
                                    viewModel.checkForUpdates(silent = false)
                                },
                                onLaunchApp = { app -> viewModel.launchApp(app.packageName, app.activityName) },
                                onOpenExternalUrl = viewModel::openReleasePage,
                                onOpenStoreProvider = viewModel::openStoreProvider,
                                onOpenUpdater = { viewModel.navigateTo(AppScreen.UPDATE_CENTER) },
                                onOpenAiOptional = { viewModel.navigateTo(AppScreen.AI_ASSISTANT) },
                                onSelectApkUri = viewModel::inspectSelectedApkUri,
                                onConfirmInstallApk = viewModel::installInspectedApk,
                                onClearApkInspection = viewModel::clearLocalApkInspection
                            )
                        }
                    }

                    BackHandler(enabled = isLocked) {
                        // Mantener bloqueada la pantalla hasta desbloquear explícitamente
                    }

                    AnimatedVisibility(
                        visible = isLocked,
                        enter = fadeIn(tween(240)) + slideInVertically(tween(280)) { -it / 10 },
                        exit = fadeOut(tween(220)) + slideOutVertically(tween(260)) { -it / 6 }
                    ) {
                        NexusLockScreen(
                            settings = settings,
                            wallpaperBitmap = wallpaperBitmap,
                            onUnlock = viewModel::unlock,
                            onUnlockToDestination = { dest ->
                                viewModel.unlock()
                                launchLockScreenDestination(
                                    context = this@MainActivity,
                                    destination = dest,
                                    onNavigate = viewModel::navigateTo,
                                    onToast = viewModel::emitToast
                                )
                            },
                            onVerifyPin = viewModel::verifyLockPin
                        )
                    }

                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.hasExtra("FIREBASE_APPCHECK_DEBUG_TOKEN")) {
            configureAppCheck(this, intent)
        }
    }

    override fun onResume() {
        super.onResume()
        isActivityResumed.value = true
        viewModel.refreshDefaultLauncherStatus()
        viewModel.refreshStoreCatalog()
    }

    override fun onPause() {
        isActivityResumed.value = false
        wakeWordController?.stopWakeWordLoop()
        super.onPause()
    }

    override fun onDestroy() {
        wakeWordController?.destroy()
        wakeWordController = null
        screenOffReceiver?.let { runCatching { unregisterReceiver(it) } }
        screenOffReceiver = null
        super.onDestroy()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND ||
            level == ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN
        ) {
            viewModel.evictMemoryCache()
        }
    }
}
