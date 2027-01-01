package com.example

import android.app.Activity
import android.content.ComponentCallbacks2
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.nexus.ai.NexusAiScreen
import com.example.nexus.apps.NexusAppsScreen
import com.example.nexus.core.model.AppScreen
import com.example.nexus.core.model.LayoutProfile
import com.example.nexus.core.model.ThemeMode
import com.example.nexus.desktop.DesktopModeInfoScreen
import com.example.nexus.ecosystem.EcosystemScreen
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val currentScreen by viewModel.currentScreen.collectAsStateWithLifecycle()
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
                                        onRemoveWidget = viewModel::removeWidget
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
                                onBack = viewModel::navigateBackHome,
                                onNavigate = viewModel::navigateTo,
                                onChangeTheme = { mode: ThemeMode ->
                                    viewModel.updateSettings { it.copy(themeMode = mode) }
                                },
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

                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshDefaultLauncherStatus()
        viewModel.refreshStoreCatalog()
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
