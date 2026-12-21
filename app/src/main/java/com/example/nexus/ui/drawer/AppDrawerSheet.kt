package com.example.nexus.ui.drawer

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.AddToHomeScreen
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Dock
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SortByAlpha
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import com.example.nexus.core.model.AppCategory
import com.example.nexus.core.model.AppFolder
import com.example.nexus.core.model.DrawerSortOrder
import com.example.nexus.core.model.InstalledApp
import com.example.nexus.core.model.LauncherSettings
import com.example.nexus.ui.components.AppIconTile

@Composable
fun AppDrawerOverlay(
    visible: Boolean,
    apps: List<InstalledApp>,
    folders: List<AppFolder>,
    settings: LauncherSettings,
    isTablet: Boolean,
    focusSearch: Boolean = false,
    onClose: () -> Unit,
    onLaunchApp: (InstalledApp) -> Unit,
    onAddToHome: (InstalledApp) -> Unit,
    onAddToDock: (InstalledApp) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onToggleHidden: (String) -> Unit,
    onOpenInfo: (String) -> Unit,
    onUninstall: (String) -> Unit,
    onCreateFolderWithApp: (String, String) -> Unit,
    onAddAppToFolder: (Long, String) -> Unit,
    onChangeSort: (DrawerSortOrder) -> Unit
) {
    if (visible) {
        BackHandler { onClose() }
    }

    AnimatedVisibility(
        visible = visible,
        enter = if (settings.reducedAnimations) fadeIn() else slideInVertically { it / 2 } + fadeIn(),
        exit = if (settings.reducedAnimations) fadeOut() else slideOutVertically { it / 2 } + fadeOut()
    ) {
        var searchQuery by remember { mutableStateOf("") }
        var selectedCategory by remember { mutableStateOf(AppCategory.ALL) }
        var showHiddenVault by remember { mutableStateOf(false) }
        var sortMenuExpanded by remember { mutableStateOf(false) }
        var selectedAppMenu by remember { mutableStateOf<InstalledApp?>(null) }
        var folderDialogApp by remember { mutableStateOf<InstalledApp?>(null) }
        var newFolderName by remember { mutableStateOf("") }
        val searchFocusRequester = remember { FocusRequester() }

        LaunchedEffect(visible, focusSearch) {
            if (visible && focusSearch) {
                delay(120L)
                runCatching { searchFocusRequester.requestFocus() }
            }
        }

        val hiddenCount = remember(apps) {
            apps.count { it.isHidden }
        }

        val favoriteApps = remember(apps) {
            apps.filter { it.isFavorite && !it.isHidden }
        }

        val filteredApps = remember(apps, searchQuery, selectedCategory, showHiddenVault, settings.drawerSortOrder) {
            apps.filter { app ->
                val visibilityOk = if (showHiddenVault) app.isHidden else !app.isHidden
                val queryOk = searchQuery.isBlank() ||
                    app.label.contains(searchQuery, ignoreCase = true) ||
                    app.packageName.contains(searchQuery, ignoreCase = true)
                val categoryOk = when (selectedCategory) {
                    AppCategory.ALL -> true
                    AppCategory.FAVORITES -> app.isFavorite
                    else -> app.category == selectedCategory
                }
                visibilityOk && queryOk && categoryOk
            }.let { list ->
                when (settings.drawerSortOrder) {
                    DrawerSortOrder.ALPHABETICAL -> list.sortedBy { it.label.lowercase() }
                    DrawerSortOrder.RECENT_INSTALL -> list.sortedByDescending { it.installTime }
                    DrawerSortOrder.MOST_USED -> list.sortedWith(
                        compareByDescending<InstalledApp> { it.launchCount }.thenBy { it.label.lowercase() }
                    )
                }
            }
        }

        val columns = if (isTablet) (settings.tabletColumns + 1).coerceIn(5, 8) else settings.phoneColumns.coerceIn(4, 5)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background.copy(alpha = if (settings.lightweightMode) 0.98f else 0.91f))
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (showHiddenVault) "Bóveda oculta" else "Aplicaciones",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = if (showHiddenVault) {
                                "${filteredApps.size} ocultas en bóveda local"
                            } else {
                                val hiddenSuffix = if (hiddenCount > 0) " · $hiddenCount ocultas" else ""
                                "${filteredApps.size} visibles$hiddenSuffix · ${settings.drawerSortOrder.label}"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Box {
                        IconButton(
                            onClick = { sortMenuExpanded = true },
                            modifier = Modifier.testTag("drawer_sort_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SortByAlpha,
                                contentDescription = "Ordenar aplicaciones",
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        DropdownMenu(
                            expanded = sortMenuExpanded,
                            onDismissRequest = { sortMenuExpanded = false }
                        ) {
                            DrawerSortOrder.entries.forEach { order ->
                                DropdownMenuItem(
                                    text = { Text(order.label) },
                                    onClick = {
                                        onChangeSort(order)
                                        sortMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = { showHiddenVault = !showHiddenVault },
                        modifier = Modifier.testTag("drawer_hidden_toggle")
                    ) {
                        Icon(
                            imageVector = if (showHiddenVault) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                            contentDescription = "Mostrar u ocultar bóveda privada",
                            tint = if (showHiddenVault) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("drawer_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Cerrar cajón",
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                }

                // Search bar
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Buscar por nombre o paquete…") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Limpiar búsqueda")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .focusRequester(searchFocusRequester)
                        .testTag("drawer_search_input")
                )

                // Categories
                if (settings.showDrawerCategories && !showHiddenVault) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        items(AppCategory.entries) { category ->
                            FilterChip(
                                selected = selectedCategory == category,
                                onClick = { selectedCategory = category },
                                label = { Text(category.label) }
                            )
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.height(10.dp))
                }

                // Favorites strip
                if (settings.showFavoritesStrip && favoriteApps.isNotEmpty() && searchQuery.isBlank() && selectedCategory == AppCategory.ALL && !showHiddenVault) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.7f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.Star,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Favoritas",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(favoriteApps, key = { "fav_${it.packageName}" }) { app ->
                                    AppIconTile(
                                        label = app.label,
                                        iconBitmap = app.iconBitmap,
                                        iconSize = (settings.iconSizeDp - 4).coerceAtLeast(44).dp,
                                        iconShapePreset = settings.iconShape,
                                        showLabel = true,
                                        labelSizeSp = settings.labelSizeSp,
                                        lightweightMode = settings.lightweightMode,
                                        textColor = MaterialTheme.colorScheme.onSurface,
                                        iconPackStyle = settings.iconPackStyle,
                                        onClick = { onLaunchApp(app) },
                                        onLongClick = { selectedAppMenu = app }
                                    )
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                }

                // App grid
                if (filteredApps.isEmpty()) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp)
                    ) {
                        Icon(
                            imageVector = if (showHiddenVault) Icons.Rounded.Lock else Icons.Rounded.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = if (showHiddenVault)
                                "No tienes aplicaciones ocultas.\nMantén pulsada una app en el cajón para ocultarla."
                            else
                                "No se encontraron aplicaciones para este filtro.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(columns),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(filteredApps, key = { it.componentKey }) { app ->
                            AppIconTile(
                                label = app.label,
                                iconBitmap = app.iconBitmap,
                                iconSize = settings.iconSizeDp.dp,
                                iconShapePreset = settings.iconShape,
                                showLabel = settings.showAppLabels,
                                labelSizeSp = settings.labelSizeSp,
                                lightweightMode = settings.lightweightMode,
                                textColor = MaterialTheme.colorScheme.onBackground,
                                badgeDot = app.isFavorite,
                                iconPackStyle = settings.iconPackStyle,
                                onClick = { onLaunchApp(app) },
                                onLongClick = { selectedAppMenu = app }
                            )
                        }
                    }
                }
            }
        }

        // Long-press app action dialog
        selectedAppMenu?.let { app ->
            AlertDialog(
                onDismissRequest = { selectedAppMenu = null },
                title = { Text(app.label, style = MaterialTheme.typography.titleLarge) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "${app.packageName} · v${app.versionName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                        ActionRow(Icons.AutoMirrored.Rounded.AddToHomeScreen, "Añadir al escritorio") {
                            onAddToHome(app); selectedAppMenu = null
                        }
                        ActionRow(Icons.Rounded.Dock, "Fijar en el dock") {
                            onAddToDock(app); selectedAppMenu = null
                        }
                        ActionRow(Icons.Rounded.CreateNewFolder, "Guardar en carpeta…") {
                            folderDialogApp = app; newFolderName = app.category.label; selectedAppMenu = null
                        }
                        ActionRow(
                            if (app.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                            if (app.isFavorite) "Quitar de favoritas" else "Marcar como favorita"
                        ) {
                            onToggleFavorite(app.packageName); selectedAppMenu = null
                        }
                        ActionRow(
                            if (app.isHidden) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                            if (app.isHidden) "Mostrar en el cajón" else "Ocultar en bóveda local"
                        ) {
                            onToggleHidden(app.packageName); selectedAppMenu = null
                        }
                        ActionRow(Icons.Rounded.Info, "Información de la aplicación") {
                            onOpenInfo(app.packageName); selectedAppMenu = null
                        }
                        if (!app.isSystemApp) {
                            ActionRow(Icons.Rounded.DeleteOutline, "Desinstalar", MaterialTheme.colorScheme.error) {
                                onUninstall(app.packageName); selectedAppMenu = null
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { selectedAppMenu = null }) {
                        Text("Cerrar")
                    }
                }
            )
        }

        // Add to folder dialog
        folderDialogApp?.let { app ->
            AlertDialog(
                onDismissRequest = { folderDialogApp = null },
                title = { Text("Organizar ${app.label}") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (folders.isNotEmpty()) {
                            Text("Carpetas existentes:", style = MaterialTheme.typography.labelLarge)
                            folders.forEach { folder ->
                                TextButton(
                                    onClick = {
                                        onAddAppToFolder(folder.id, app.packageName)
                                        folderDialogApp = null
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Añadir a '${folder.name}'", modifier = Modifier.fillMaxWidth())
                                }
                            }
                        }
                        OutlinedTextField(
                            value = newFolderName,
                            onValueChange = { newFolderName = it },
                            label = { Text("Crear nueva carpeta") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            onCreateFolderWithApp(newFolderName.ifBlank { "Carpeta" }, app.packageName)
                            folderDialogApp = null
                        }
                    ) {
                        Text("Crear carpeta")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { folderDialogApp = null }) {
                        Text("Cancelar")
                    }
                }
            )
        }
    }
}

@Composable
private fun ActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit
) {
    TextButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(12.dp))
            Text(label, color = tint, style = MaterialTheme.typography.bodyLarge)
        }
    }
}
