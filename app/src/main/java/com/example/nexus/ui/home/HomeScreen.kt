package com.example.nexus.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Dock
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Height
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.nexus.core.model.AppFolder
import com.example.nexus.core.model.AppScreen
import com.example.nexus.core.model.DesktopItem
import com.example.nexus.core.model.DesktopItemType
import com.example.nexus.core.model.DockPosition
import com.example.nexus.core.model.DockStyle
import com.example.nexus.core.model.GestureAction
import com.example.nexus.core.model.InstalledApp
import com.example.nexus.core.model.LauncherSettings
import com.example.nexus.core.model.LayoutProfile
import com.example.nexus.core.model.PlacedWidget
import com.example.nexus.core.model.UpdateCheckState
import com.example.nexus.core.model.WallpaperSourceType
import com.example.nexus.ui.components.AppIconTile
import com.example.nexus.ui.components.FolderTile
import com.example.nexus.ui.components.NexusBuiltInWidgetCard
import com.example.nexus.ui.components.NexusClockHeader
import com.example.nexus.ui.components.NexusShortcutTile
import com.example.nexus.wallpaper.WallpaperManagerHelper
import com.example.nexus.widgets.NexusWidgetHost

@Composable
fun HomeScreen(
    settings: LauncherSettings,
    installedApps: List<InstalledApp>,
    desktopItems: List<DesktopItem>,
    folders: List<AppFolder>,
    widgets: List<PlacedWidget>,
    widgetHost: NexusWidgetHost,
    wallpaperBitmap: android.graphics.Bitmap?,
    updateState: UpdateCheckState,
    openFolderId: Long?,
    onPageChanged: (Int) -> Unit,
    onGesture: (GestureAction) -> Unit,
    onOpenDrawer: (Boolean) -> Unit,
    onNavigate: (AppScreen) -> Unit,
    onLaunchApp: (String, String?) -> Unit,
    onOpenAppInfo: (String) -> Unit,
    onOpenWidgetPicker: () -> Unit,
    onRemoveDesktopItem: (Long) -> Unit,
    onMoveDesktopItemToPage: (DesktopItem, Int) -> Unit,
    onToggleDockMembership: (DesktopItem) -> Unit,
    onOpenFolder: (Long?) -> Unit,
    onRemoveAppFromFolder: (Long, String) -> Unit,
    onRenameFolder: (Long, String) -> Unit,
    onDeleteFolder: (Long) -> Unit,
    onResizeWidgetHeight: (PlacedWidget, Int) -> Unit,
    onMoveWidgetPage: (PlacedWidget) -> Unit,
    onRemoveWidget: (PlacedWidget) -> Unit,
    onLockScreen: () -> Unit = {}
) {
    val appsByPackage = remember(installedApps) { installedApps.associateBy { it.packageName } }
    val foldersById = remember(folders) { folders.associateBy { it.id } }
    val dockItems = remember(desktopItems, settings.dockMaxApps) {
        desktopItems.filter { it.isInDock }.take(settings.dockMaxApps)
    }
    val pageCount = settings.desktopPageCount.coerceIn(1, 5)
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { pageCount })
    val scope = rememberCoroutineScope()

    LaunchedEffect(pageCount) {
        if (pagerState.currentPage >= pageCount) {
            pagerState.scrollToPage((pageCount - 1).coerceAtLeast(0))
        }
    }

    LaunchedEffect(pagerState.currentPage) {
        onPageChanged(pagerState.currentPage)
    }

    BackHandler(enabled = pagerState.currentPage > 0) {
        scope.launch { pagerState.animateScrollToPage(0) }
    }

    var contextItem by remember { mutableStateOf<DesktopItem?>(null) }
    var contextWidget by remember { mutableStateOf<PlacedWidget?>(null) }
    var renamingFolder by remember { mutableStateOf<AppFolder?>(null) }
    var folderNameInput by remember { mutableStateOf("") }
    var verticalDragAccum by remember { mutableFloatStateOf(0f) }
    var showDesktopQuickMenu by remember { mutableStateOf(false) }

    val availableUpdate = (updateState as? UpdateCheckState.UpdateAvailable)?.takeIf { !it.isPostponed }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(settings.doubleTapAction, settings.longPressAction) {
                detectTapGestures(
                    onDoubleTap = { onGesture(settings.doubleTapAction) },
                    onLongPress = {
                        if (settings.longPressAction == GestureAction.DESKTOP_MENU) {
                            showDesktopQuickMenu = true
                        } else {
                            onGesture(settings.longPressAction)
                        }
                    }
                )
            }
            .pointerInput(settings.swipeUpAction, settings.swipeDownAction) {
                detectVerticalDragGestures(
                    onDragStart = { verticalDragAccum = 0f },
                    onVerticalDrag = { _, dragAmount -> verticalDragAccum += dragAmount },
                    onDragEnd = {
                        if (verticalDragAccum < -95f) onGesture(settings.swipeUpAction)
                        else if (verticalDragAccum > 95f) onGesture(settings.swipeDownAction)
                        verticalDragAccum = 0f
                    }
                )
            }
    ) {
        val isTablet = when (settings.layoutProfile) {
            LayoutProfile.AUTO -> maxWidth >= 600.dp
            LayoutProfile.TABLET -> true
            LayoutProfile.PHONE -> false
        }
        val columns = if (isTablet) settings.tabletColumns else settings.phoneColumns
        val iconSize = (if (isTablet) settings.iconSizeDp + 4 else settings.iconSizeDp).dp
        val preset = remember(settings.selectedPresetId) {
            WallpaperManagerHelper.presetById(settings.selectedPresetId)
        }
        val wallpaperTextColor = if (
            settings.wallpaperSource == WallpaperSourceType.PRESET && !preset.recommendedDark
        ) Color(0xFF0F172A) else Color.White

        // Wallpaper layer
        Box(modifier = Modifier.fillMaxSize()) {
            val bmp = remember(wallpaperBitmap) { wallpaperBitmap?.asImageBitmap() }
            if (bmp != null) {
                Image(
                    bitmap = bmp,
                    contentDescription = "Fondo de pantalla NEXUS",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = settings.wallpaperZoom.coerceIn(1f, 2.2f)
                            scaleY = settings.wallpaperZoom.coerceIn(1f, 2.2f)
                            translationX = settings.wallpaperOffsetX
                            translationY = settings.wallpaperOffsetY
                        }
                )
            } else {
                Image(
                    painter = painterResource(id = preset.drawableRes),
                    contentDescription = "Fondo de pantalla NEXUS",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Subtle adaptive scrim for crisp text readability over bright or busy wallpapers
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = if (wallpaperTextColor == Color.White) 0.28f else 0.04f),
                                Color.Transparent,
                                Color.Black.copy(alpha = if (wallpaperTextColor == Color.White) 0.42f else 0.12f)
                            )
                        )
                    )
            )
        }

        // Main Workspace Foreground
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = if (isTablet) 28.dp else 14.dp)
        ) {
            // Top bar: Update pill (if available) + quick Settings/Widgets buttons
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 2.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.Black.copy(alpha = 0.28f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(50))
                        .clickable { onNavigate(AppScreen.DESKTOP_MODE_INFO) }
                        .testTag("home_status_pill")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isTablet) "NEXUS Tablet · ${installedApps.size} apps" else "NEXUS · ${installedApps.size} apps",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    AnimatedVisibility(visible = availableUpdate != null) {
                        availableUpdate?.let { upd ->
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                                modifier = Modifier
                                    .padding(end = 6.dp)
                                    .clickable { onNavigate(AppScreen.UPDATE_CENTER) }
                                    .testTag("home_update_badge")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.SystemUpdate,
                                        contentDescription = "Actualización disponible",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "v${upd.release.versionName}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                        }
                    }

                    IconButton(
                        onClick = { onNavigate(AppScreen.NEXUS_STORE) },
                        modifier = Modifier.testTag("home_store_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Storefront,
                            contentDescription = "Abrir NEXUS Store",
                            tint = wallpaperTextColor
                        )
                    }
                    IconButton(
                        onClick = onOpenWidgetPicker,
                        modifier = Modifier.testTag("home_widgets_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Widgets,
                            contentDescription = "Añadir widget",
                            tint = wallpaperTextColor
                        )
                    }
                    if (settings.lockScreenEnabled) {
                        IconButton(
                            onClick = onLockScreen,
                            modifier = Modifier.testTag("home_lock_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = "Bloquear pantalla (NEXUS Lock)",
                                tint = wallpaperTextColor
                            )
                        }
                    }
                    IconButton(
                        onClick = { onNavigate(AppScreen.SETTINGS) },
                        modifier = Modifier.testTag("home_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Abrir NEXUS Settings",
                            tint = wallpaperTextColor
                        )
                    }
                }
            }

            // Clock + Search bar header
            if (isTablet) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                ) {
                    NexusClockHeader(
                        style = settings.clockStyle,
                        use24Hour = settings.use24HourClock,
                        showDate = settings.showDate,
                        onClockClick = { onNavigate(AppScreen.SETTINGS) }
                    )
                    if (settings.showSearchBar) {
                        SearchPill(
                            surfaceAlpha = settings.surfaceTransparency,
                            onClick = { onOpenDrawer(true) },
                            modifier = Modifier.widthIn(min = 240.dp, max = 380.dp)
                        )
                    }
                }
            } else {
                NexusClockHeader(
                    style = settings.clockStyle,
                    use24Hour = settings.use24HourClock,
                    showDate = settings.showDate,
                    onClockClick = { onNavigate(AppScreen.SETTINGS) },
                    modifier = Modifier.padding(vertical = 6.dp)
                )
                if (settings.showSearchBar) {
                    SearchPill(
                        surfaceAlpha = settings.surfaceTransparency,
                        onClick = { onOpenDrawer(true) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp)
                    )
                }
            }

            // Multi-page Pager Workspace
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) { page ->
                val pageWidgets = remember(widgets, page) { widgets.filter { it.page == page } }
                val pageItems = remember(desktopItems, page) {
                    desktopItems.filter { !it.isInDock && it.page == page }
                }

                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(top = 6.dp, bottom = 12.dp)
                ) {
                    // Widgets section
                    pageWidgets.forEach { widget ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .pointerInput(widget.id) {
                                    detectTapGestures(onLongPress = { contextWidget = widget })
                                }
                        ) {
                            if (widget.isBuiltIn && widget.builtInType != null) {
                                NexusBuiltInWidgetCard(
                                    type = widget.builtInType,
                                    surfaceAlpha = settings.surfaceTransparency,
                                    use24Hour = settings.use24HourClock,
                                    showDate = settings.showDate,
                                    lightweightMode = settings.lightweightMode,
                                    onOpenApps = { onNavigate(AppScreen.APPS_MANAGER) },
                                    onOpenSettings = { onNavigate(AppScreen.SETTINGS) },
                                    onOpenWallpapers = { onNavigate(AppScreen.WALLPAPER_MANAGER) },
                                    onOpenUpdater = { onNavigate(AppScreen.UPDATE_CENTER) },
                                    onOpenStore = { onNavigate(AppScreen.NEXUS_STORE) }
                                )
                            } else if (widget.appWidgetId >= 0) {
                                Surface(
                                    shape = RoundedCornerShape(22.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.55f),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(widget.heightDp.dp)
                                ) {
                                    AndroidView(
                                        factory = {
                                            widgetHost.createHostView(widget.appWidgetId)
                                                ?: android.widget.TextView(it).apply {
                                                    text = widget.label
                                                    setTextColor(android.graphics.Color.WHITE)
                                                    gravity = android.view.Gravity.CENTER
                                                }
                                        },
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(4.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Adaptive App / Folder / Shortcut Grid
                    val rows = remember(pageItems, columns) {
                        pageItems.chunked(columns.coerceAtLeast(3))
                    }
                    if (rows.isEmpty() && pageWidgets.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 24.dp)
                                .clickable { onOpenDrawer(false) }
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(32.dp)
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Página ${page + 1} lista",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Abre el cajón de apps o añade widgets para personalizar esta página.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        rows.forEach { rowItems ->
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(settings.gridSpacingDp.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                rowItems.forEach { item ->
                                    Box(
                                        contentAlignment = Alignment.TopCenter,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        DesktopItemRenderer(
                                            item = item,
                                            appsByPackage = appsByPackage,
                                            foldersById = foldersById,
                                            iconSize = iconSize,
                                            settings = settings,
                                            textColor = wallpaperTextColor,
                                            hasUpdateBadge = availableUpdate != null && item.type == DesktopItemType.SHORTCUT_UPDATER,
                                            onClick = {
                                                when (item.type) {
                                                    DesktopItemType.APP -> item.packageName?.let {
                                                        onLaunchApp(it, item.activityName)
                                                    }
                                                    DesktopItemType.FOLDER -> item.folderId?.let(onOpenFolder)
                                                    DesktopItemType.SHORTCUT_SETTINGS -> onNavigate(AppScreen.SETTINGS)
                                                    DesktopItemType.SHORTCUT_APPS -> onNavigate(AppScreen.APPS_MANAGER)
                                                    DesktopItemType.SHORTCUT_WALLPAPERS -> onNavigate(AppScreen.WALLPAPER_MANAGER)
                                                    DesktopItemType.SHORTCUT_UPDATER -> onNavigate(AppScreen.UPDATE_CENTER)
                                                    DesktopItemType.SHORTCUT_DESKTOP_MODE -> onNavigate(AppScreen.DESKTOP_MODE_INFO)
                                                    DesktopItemType.SHORTCUT_ECOSYSTEM -> onNavigate(AppScreen.ECOSYSTEM)
                                                    DesktopItemType.SHORTCUT_NEXUS_STORE -> onNavigate(AppScreen.NEXUS_STORE)
                                                    DesktopItemType.SHORTCUT_AI -> onNavigate(AppScreen.AI_ASSISTANT)
                                                    DesktopItemType.SHORTCUT_LOCK_SCREEN -> onLockScreen()
                                                }
                                            },
                                            onLongClick = { contextItem = item }
                                        )
                                    }
                                }
                                repeat(columns - rowItems.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }

            // Page indicators + subtle drawer handle
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenDrawer(false) }
                    .padding(vertical = 6.dp)
                    .testTag("home_drawer_handle")
            ) {
                if (pageCount > 1) {
                    repeat(pageCount) { idx ->
                        val active = pagerState.currentPage == idx
                        val dotWidth by animateDpAsState(
                            targetValue = if (active) 22.dp else 6.dp,
                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                            label = "pager_dot_width"
                        )
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 4.dp)
                                .height(6.dp)
                                .width(dotWidth)
                                .clip(CircleShape)
                                .background(
                                    if (active) MaterialTheme.colorScheme.primary
                                    else Color.White.copy(alpha = 0.42f)
                                )
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                }
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowUp,
                    contentDescription = "Abrir cajón de aplicaciones",
                    tint = Color.White.copy(alpha = 0.72f),
                    modifier = Modifier.size(18.dp)
                )
            }

            // Floating Dock
            if (settings.showDock) {
                val dockBackground = when (settings.dockStyle) {
                    DockStyle.FLOATING_GLASS -> MaterialTheme.colorScheme.surfaceContainer.copy(alpha = settings.dockOpacity)
                    DockStyle.PILL_SOLID -> MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)
                    DockStyle.MINIMAL_CLEAR -> Color.Transparent
                }
                val dockBorder = if (settings.dockStyle == DockStyle.MINIMAL_CLEAR) null
                else BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(30.dp),
                        color = dockBackground,
                        border = dockBorder,
                        modifier = if (isTablet && settings.dockPosition == DockPosition.CENTERED_WIDE) {
                            Modifier.widthIn(min = 380.dp, max = 640.dp)
                        } else {
                            Modifier.fillMaxWidth()
                        }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            dockItems.forEach { item ->
                                DesktopItemRenderer(
                                    item = item,
                                    appsByPackage = appsByPackage,
                                    foldersById = foldersById,
                                    iconSize = settings.dockIconSizeDp.dp,
                                    settings = settings.copy(showAppLabels = false),
                                    textColor = wallpaperTextColor,
                                    hasUpdateBadge = false,
                                    onClick = {
                                        when (item.type) {
                                            DesktopItemType.APP -> item.packageName?.let {
                                                onLaunchApp(it, item.activityName)
                                            }
                                            DesktopItemType.FOLDER -> item.folderId?.let(onOpenFolder)
                                            DesktopItemType.SHORTCUT_SETTINGS -> onNavigate(AppScreen.SETTINGS)
                                            DesktopItemType.SHORTCUT_APPS -> onNavigate(AppScreen.APPS_MANAGER)
                                            DesktopItemType.SHORTCUT_WALLPAPERS -> onNavigate(AppScreen.WALLPAPER_MANAGER)
                                            DesktopItemType.SHORTCUT_UPDATER -> onNavigate(AppScreen.UPDATE_CENTER)
                                            DesktopItemType.SHORTCUT_DESKTOP_MODE -> onNavigate(AppScreen.DESKTOP_MODE_INFO)
                                            DesktopItemType.SHORTCUT_ECOSYSTEM -> onNavigate(AppScreen.ECOSYSTEM)
                                            DesktopItemType.SHORTCUT_NEXUS_STORE -> onNavigate(AppScreen.NEXUS_STORE)
                                            DesktopItemType.SHORTCUT_AI -> onNavigate(AppScreen.AI_ASSISTANT)
                                            DesktopItemType.SHORTCUT_LOCK_SCREEN -> onLockScreen()
                                        }
                                    },
                                    onLongClick = { contextItem = item }
                                )
                            }

                            // Persistent App Drawer anchor button
                            NexusShortcutTile(
                                type = DesktopItemType.SHORTCUT_APPS,
                                label = "Apps",
                                iconSize = settings.dockIconSizeDp.dp,
                                iconShapePreset = settings.iconShape,
                                showLabel = false,
                                labelSizeSp = settings.labelSizeSp,
                                onClick = { onOpenDrawer(false) },
                                modifier = Modifier.testTag("dock_drawer_button")
                            )
                        }
                    }
                }
            }
        }
    }

    // Folder popup modal
    openFolderId?.let { fId ->
        val folder = foldersById[fId]
        if (folder != null) {
            val folderApps = folder.packages.mapNotNull { appsByPackage[it] }
            AlertDialog(
                onDismissRequest = { onOpenFolder(null) },
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(folder.name, style = MaterialTheme.typography.headlineSmall)
                        IconButton(
                            onClick = {
                                renamingFolder = folder
                                folderNameInput = folder.name
                            }
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Renombrar carpeta")
                        }
                    }
                },
                text = {
                    if (folderApps.isEmpty()) {
                        Text("Esta carpeta está vacía. Añade apps desde el cajón.")
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.height(220.dp)
                        ) {
                            items(folderApps, key = { it.packageName }) { app ->
                                AppIconTile(
                                    label = app.label,
                                    iconBitmap = app.iconBitmap,
                                    iconSize = 52.dp,
                                    iconShapePreset = settings.iconShape,
                                    showLabel = true,
                                    labelSizeSp = 11,
                                    lightweightMode = settings.lightweightMode,
                                    textColor = MaterialTheme.colorScheme.onSurface,
                                    iconPackStyle = settings.iconPackStyle,
                                    onClick = {
                                        onOpenFolder(null)
                                        onLaunchApp(app.packageName, app.activityName)
                                    },
                                    onLongClick = { onRemoveAppFromFolder(folder.id, app.packageName) }
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { onOpenFolder(null) }) { Text("Cerrar") }
                },
                dismissButton = {
                    TextButton(onClick = { onDeleteFolder(folder.id) }) {
                        Text("Eliminar carpeta", color = MaterialTheme.colorScheme.error)
                    }
                }
            )
        }
    }

    // Rename folder dialog
    renamingFolder?.let { folder ->
        AlertDialog(
            onDismissRequest = { renamingFolder = null },
            title = { Text("Renombrar carpeta") },
            text = {
                OutlinedTextField(
                    value = folderNameInput,
                    onValueChange = { folderNameInput = it },
                    label = { Text("Nombre") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRenameFolder(folder.id, folderNameInput)
                        renamingFolder = null
                    }
                ) { Text("Guardar") }
            },
            dismissButton = {
                TextButton(onClick = { renamingFolder = null }) { Text("Cancelar") }
            }
        )
    }

    // Desktop item long-press menu
    contextItem?.let { item ->
        AlertDialog(
            onDismissRequest = { contextItem = null },
            title = { Text(item.label.ifBlank { "Elemento" }) },
            text = {
                Column {
                    if (item.type == DesktopItemType.APP && item.packageName != null) {
                        DialogAction(Icons.Rounded.Info, "Información de la app") {
                            onOpenAppInfo(item.packageName); contextItem = null
                        }
                    }
                    DialogAction(
                        Icons.Rounded.Dock,
                        if (item.isInDock) "Mover al escritorio" else "Fijar en el dock"
                    ) {
                        onToggleDockMembership(item); contextItem = null
                    }
                    if (!item.isInDock && pageCount > 1) {
                        val nextPage = (item.page + 1) % pageCount
                        DialogAction(Icons.AutoMirrored.Rounded.DriveFileMove, "Mover a página ${nextPage + 1}") {
                            onMoveDesktopItemToPage(item, nextPage); contextItem = null
                        }
                    }
                    DialogAction(Icons.Rounded.DeleteOutline, "Quitar del escritorio", MaterialTheme.colorScheme.error) {
                        onRemoveDesktopItem(item.id); contextItem = null
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { contextItem = null }) { Text("Cerrar") }
            }
        )
    }

    // Widget long-press menu
    contextWidget?.let { widget ->
        AlertDialog(
            onDismissRequest = { contextWidget = null },
            title = { Text("Widget: ${widget.label}") },
            text = {
                Column {
                    DialogAction(Icons.Rounded.Height, "Aumentar altura (+32dp)") {
                        onResizeWidgetHeight(widget, 32); contextWidget = null
                    }
                    DialogAction(Icons.Rounded.Remove, "Reducir altura (-32dp)") {
                        onResizeWidgetHeight(widget, -32); contextWidget = null
                    }
                    if (pageCount > 1) {
                        DialogAction(Icons.AutoMirrored.Rounded.DriveFileMove, "Mover a siguiente página") {
                            onMoveWidgetPage(widget); contextWidget = null
                        }
                    }
                    DialogAction(Icons.Rounded.DeleteOutline, "Eliminar widget", MaterialTheme.colorScheme.error) {
                        onRemoveWidget(widget); contextWidget = null
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { contextWidget = null }) { Text("Cerrar") }
            }
        )
    }

    // Empty desktop long-press menu
    if (showDesktopQuickMenu) {
        AlertDialog(
            onDismissRequest = { showDesktopQuickMenu = false },
            title = { Text("NEXUS Escritorio") },
            text = {
                Column {
                    DialogAction(Icons.Rounded.Wallpaper, "Cambiar wallpaper") {
                        showDesktopQuickMenu = false; onNavigate(AppScreen.WALLPAPER_MANAGER)
                    }
                    DialogAction(Icons.Rounded.Widgets, "Añadir widget") {
                        showDesktopQuickMenu = false; onOpenWidgetPicker()
                    }
                    DialogAction(Icons.Rounded.Apps, "Abrir cajón de apps") {
                        showDesktopQuickMenu = false; onOpenDrawer(false)
                    }
                    DialogAction(Icons.Rounded.Storefront, "NEXUS Store (Catálogo y APK)") {
                        showDesktopQuickMenu = false; onNavigate(AppScreen.NEXUS_STORE)
                    }
                    DialogAction(Icons.Rounded.Hub, "NEXUS Ecosystem (Search & Browser)") {
                        showDesktopQuickMenu = false; onNavigate(AppScreen.ECOSYSTEM)
                    }
                    DialogAction(Icons.Rounded.AutoAwesome, "NEXUS AI (opcional)") {
                        showDesktopQuickMenu = false; onNavigate(AppScreen.AI_ASSISTANT)
                    }
                    if (settings.lockScreenEnabled) {
                        DialogAction(Icons.Rounded.Lock, "Bloquear pantalla (NEXUS Lock)") {
                            showDesktopQuickMenu = false; onLockScreen()
                        }
                    }
                    DialogAction(Icons.Rounded.Settings, "NEXUS Settings") {
                        showDesktopQuickMenu = false; onNavigate(AppScreen.SETTINGS)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDesktopQuickMenu = false }) { Text("Cerrar") }
            }
        )
    }
}

@Composable
private fun DesktopItemRenderer(
    item: DesktopItem,
    appsByPackage: Map<String, InstalledApp>,
    foldersById: Map<Long, AppFolder>,
    iconSize: androidx.compose.ui.unit.Dp,
    settings: LauncherSettings,
    textColor: Color,
    hasUpdateBadge: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    when (item.type) {
        DesktopItemType.APP -> {
            val app = item.packageName?.let { appsByPackage[it] }
            AppIconTile(
                label = app?.label ?: item.label,
                iconBitmap = app?.iconBitmap,
                iconSize = iconSize,
                iconShapePreset = settings.iconShape,
                showLabel = settings.showAppLabels,
                labelSizeSp = settings.labelSizeSp,
                lightweightMode = settings.lightweightMode,
                textColor = textColor,
                iconPackStyle = settings.iconPackStyle,
                onClick = onClick,
                onLongClick = onLongClick
            )
        }
        DesktopItemType.FOLDER -> {
            val folder = item.folderId?.let { foldersById[it] }
            if (folder != null) {
                FolderTile(
                    folder = folder,
                    appsByPackage = appsByPackage,
                    iconSize = iconSize,
                    iconShapePreset = settings.iconShape,
                    showLabel = settings.showAppLabels,
                    labelSizeSp = settings.labelSizeSp,
                    textColor = textColor,
                    onClick = onClick,
                    onLongClick = onLongClick
                )
            }
        }
        else -> {
            NexusShortcutTile(
                type = item.type,
                label = item.label,
                iconSize = iconSize,
                iconShapePreset = settings.iconShape,
                showLabel = settings.showAppLabels,
                labelSizeSp = settings.labelSizeSp,
                textColor = textColor,
                showBadge = hasUpdateBadge,
                onClick = onClick,
                onLongClick = onLongClick
            )
        }
    }
}

@Composable
private fun SearchPill(
    surfaceAlpha: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = surfaceAlpha.coerceIn(0.45f, 0.92f)),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .testTag("home_search_pill")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = "Buscar aplicaciones",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = "Buscar aplicaciones en NEXUS…",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = Icons.Rounded.Apps,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun DialogAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit
) {
    TextButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(12.dp))
            Text(label, color = tint, style = MaterialTheme.typography.bodyLarge)
        }
    }
}
