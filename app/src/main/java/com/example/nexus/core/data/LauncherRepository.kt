package com.example.nexus.core.data

import com.example.nexus.core.model.AppCategory
import com.example.nexus.core.model.AppFolder
import com.example.nexus.core.model.DesktopItem
import com.example.nexus.core.model.DesktopItemType
import com.example.nexus.core.model.InstalledApp
import com.example.nexus.core.model.LauncherSettings
import com.example.nexus.core.model.NexusBuiltInWidgetType
import com.example.nexus.core.model.PlacedWidget
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class LauncherRepository(
    private val dao: LauncherDao,
    private val settingsStore: SettingsStore
) {
    val settings: Flow<LauncherSettings> = settingsStore.settingsFlow

    val desktopItems: Flow<List<DesktopItem>> = dao.observeDesktopItems().map { rows ->
        rows.map { it.toDomain() }
    }

    val folders: Flow<List<AppFolder>> = dao.observeFolders().map { rows ->
        rows.map { it.toDomain() }
    }

    val widgets: Flow<List<PlacedWidget>> = dao.observeWidgets().map { rows ->
        rows.map { it.toDomain() }
    }

    val appMetaMap: Flow<Map<String, AppMetaEntity>> = dao.observeAppMeta().map { list ->
        list.associateBy { it.packageName }
    }

    suspend fun updateSettings(transform: (LauncherSettings) -> LauncherSettings) {
        settingsStore.update(transform)
    }

    suspend fun resetSettings() {
        settingsStore.resetToDefaults()
    }

    suspend fun seedInitialWorkspaceIfEmpty(installedApps: List<InstalledApp>) {
        if (dao.countDesktopItems() > 0) return

        // Seed curated built-in NEXUS widgets on Page 0 & Page 1
        if (dao.countWidgets() == 0) {
            dao.insertWidget(
                PlacedWidgetEntity(
                    page = 0,
                    sortOrder = 0,
                    label = "Pulso del dispositivo",
                    spanColumns = 4,
                    heightDp = 112,
                    isBuiltIn = true,
                    builtInType = NexusBuiltInWidgetType.DEVICE_PULSE.name
                )
            )
            dao.insertWidget(
                PlacedWidgetEntity(
                    page = 1,
                    sortOrder = 0,
                    label = "Centro rápido NEXUS",
                    spanColumns = 4,
                    heightDp = 118,
                    isBuiltIn = true,
                    builtInType = NexusBuiltInWidgetType.QUICK_HUB.name
                )
            )
        }

        // Seed all integrated NEXUS apps directly on Page 0 desktop (individual icons)
        val seedItems = mutableListOf(
            DesktopItemEntity(
                page = 0, position = 0,
                type = DesktopItemType.SHORTCUT_NEXUS_STORE.name,
                label = "NEXUS Store"
            ),
            DesktopItemEntity(
                page = 0, position = 1,
                type = DesktopItemType.SHORTCUT_ECOSYSTEM.name,
                label = "Ecosistema"
            ),
            DesktopItemEntity(
                page = 0, position = 2,
                type = DesktopItemType.SHORTCUT_WALLPAPERS.name,
                label = "Wallpapers"
            ),
            DesktopItemEntity(
                page = 0, position = 3,
                type = DesktopItemType.SHORTCUT_UPDATER.name,
                label = "Updater"
            ),
            DesktopItemEntity(
                page = 0, position = 4,
                type = DesktopItemType.SHORTCUT_SETTINGS.name,
                label = "Ajustes"
            ),
            DesktopItemEntity(
                page = 0, position = 5,
                type = DesktopItemType.SHORTCUT_APPS.name,
                label = "APK & Apps"
            ),
            DesktopItemEntity(
                page = 0, position = 6,
                type = DesktopItemType.SHORTCUT_AI.name,
                label = "NEXUS AI"
            ),
            DesktopItemEntity(
                page = 0, position = 7,
                type = DesktopItemType.SHORTCUT_DESKTOP_MODE.name,
                label = "Modo PC"
            ),
            DesktopItemEntity(
                page = 0, position = 8,
                type = DesktopItemType.SHORTCUT_LOCK_SCREEN.name,
                label = "Bloquear"
            )
        )

        // Seed a helpful starter folder with real installed system/utility apps if present
        val utilityCandidates = installedApps
            .filter { it.category == AppCategory.TOOLS || it.category == AppCategory.SYSTEM }
            .take(4)

        if (utilityCandidates.size >= 2) {
            val folderId = dao.insertFolder(
                FolderEntity(
                    name = "Sistema",
                    page = 0,
                    position = 9,
                    packagesCsv = utilityCandidates.joinToString(",") { it.packageName }
                )
            )
            seedItems.add(
                DesktopItemEntity(
                    page = 0,
                    position = 9,
                    type = DesktopItemType.FOLDER.name,
                    folderId = folderId,
                    label = "Sistema"
                )
            )
        }

        // Populate Page 0 & Page 1 with real installed apps
        val remainingApps = installedApps
            .filter { app -> utilityCandidates.none { it.packageName == app.packageName } }

        remainingApps.take(3).forEachIndexed { idx, app ->
            seedItems.add(
                DesktopItemEntity(
                    page = 0,
                    position = 10 + idx,
                    type = DesktopItemType.APP.name,
                    packageName = app.packageName,
                    activityName = app.activityName,
                    label = app.label
                )
            )
        }

        remainingApps.drop(3).take(12).forEachIndexed { idx, app ->
            seedItems.add(
                DesktopItemEntity(
                    page = 1,
                    position = idx,
                    type = DesktopItemType.APP.name,
                    packageName = app.packageName,
                    activityName = app.activityName,
                    label = app.label
                )
            )
        }

        // Seed Dock with up to 4 real apps + NEXUS Settings fallback
        val dockApps = installedApps.take(4)
        dockApps.forEachIndexed { idx, app ->
            seedItems.add(
                DesktopItemEntity(
                    page = 0,
                    position = idx,
                    type = DesktopItemType.APP.name,
                    packageName = app.packageName,
                    activityName = app.activityName,
                    label = app.label,
                    isInDock = true
                )
            )
        }
        if (dockApps.size < 4) {
            seedItems.add(
                DesktopItemEntity(
                    page = 0,
                    position = dockApps.size,
                    type = DesktopItemType.SHORTCUT_SETTINGS.name,
                    label = "Settings",
                    isInDock = true
                )
            )
        }

        dao.insertDesktopItems(seedItems)
        settingsStore.update {
            it.copy(
                initialSeedDone = true,
                builtInShortcutsSyncedV2 = true,
                lockScreenShortcutSyncedV1 = true
            )
        }
    }

    /**
     * Ensures built-in NEXUS apps appear directly as individual desktop icons
     * for users upgrading from older seeded databases, without wiping their apps/folders.
     * Runs once per upgrade so users can freely remove any icon afterwards.
     */
    suspend fun syncBuiltInShortcutsV2() {
        val existing = dao.getAllDesktopItems()
        val existingTypes = existing.map { it.type }.toSet()
        val required = listOf(
            DesktopItemType.SHORTCUT_NEXUS_STORE to "NEXUS Store",
            DesktopItemType.SHORTCUT_ECOSYSTEM to "Ecosistema",
            DesktopItemType.SHORTCUT_WALLPAPERS to "Wallpapers",
            DesktopItemType.SHORTCUT_UPDATER to "Updater",
            DesktopItemType.SHORTCUT_SETTINGS to "Ajustes",
            DesktopItemType.SHORTCUT_APPS to "APK & Apps",
            DesktopItemType.SHORTCUT_AI to "NEXUS AI",
            DesktopItemType.SHORTCUT_DESKTOP_MODE to "Modo PC"
        )
        var nextPos = (existing.filter { !it.isInDock && it.page == 0 }.maxOfOrNull { it.position } ?: -1) + 1
        val toInsert = required
            .filter { (type, _) -> type.name !in existingTypes }
            .map { (type, label) ->
                DesktopItemEntity(
                    page = 0,
                    position = nextPos++,
                    type = type.name,
                    label = label
                )
            }
        if (toInsert.isNotEmpty()) {
            dao.insertDesktopItems(toInsert)
        }
        settingsStore.update { it.copy(builtInShortcutsSyncedV2 = true) }
    }

    suspend fun syncLockScreenShortcutV1() {
        val existing = dao.getAllDesktopItems()
        val hasLockShortcut = existing.any { it.type == DesktopItemType.SHORTCUT_LOCK_SCREEN.name }
        if (!hasLockShortcut) {
            val nextPos = (existing.filter { !it.isInDock && it.page == 0 }.maxOfOrNull { it.position } ?: -1) + 1
            dao.insertDesktopItem(
                DesktopItemEntity(
                    page = 0,
                    position = nextPos,
                    type = DesktopItemType.SHORTCUT_LOCK_SCREEN.name,
                    label = "Bloquear"
                )
            )
        }
        settingsStore.update { it.copy(lockScreenShortcutSyncedV1 = true) }
    }

    suspend fun addAppToHome(app: InstalledApp, page: Int, isInDock: Boolean = false): Boolean {
        val existing = dao.getAllDesktopItems().any {
            it.type == DesktopItemType.APP.name &&
                it.packageName == app.packageName &&
                it.isInDock == isInDock
        }
        if (existing) return false
        dao.insertDesktopItem(
            DesktopItemEntity(
                page = page,
                position = 99,
                type = DesktopItemType.APP.name,
                packageName = app.packageName,
                activityName = app.activityName,
                label = app.label,
                isInDock = isInDock
            )
        )
        return true
    }

    suspend fun removeDesktopItem(itemId: Long) {
        dao.deleteDesktopItem(itemId)
    }

    suspend fun moveDesktopItemToPage(item: DesktopItem, targetPage: Int) {
        dao.updateDesktopItem(item.toEntity().copy(page = targetPage))
    }

    suspend fun toggleDockMembership(item: DesktopItem) {
        dao.updateDesktopItem(item.toEntity().copy(isInDock = !item.isInDock))
    }

    suspend fun createFolder(name: String, page: Int, initialPackages: List<String>): Long {
        val folderId = dao.insertFolder(
            FolderEntity(
                name = name.trim().ifEmpty { "Carpeta" },
                page = page,
                position = 50,
                packagesCsv = initialPackages.distinct().joinToString(",")
            )
        )
        dao.insertDesktopItem(
            DesktopItemEntity(
                page = page,
                position = 50,
                type = DesktopItemType.FOLDER.name,
                folderId = folderId,
                label = name.trim().ifEmpty { "Carpeta" }
            )
        )
        return folderId
    }

    suspend fun addPackageToFolder(folderId: Long, packageName: String) {
        val current = dao.getFolderById(folderId) ?: return
        val pkgs = current.packagesCsv.split(",").filter { it.isNotBlank() }.toMutableList()
        if (!pkgs.contains(packageName)) {
            pkgs.add(packageName)
            dao.updateFolder(current.copy(packagesCsv = pkgs.joinToString(",")))
        }
    }

    suspend fun removePackageFromFolder(folderId: Long, packageName: String) {
        val current = dao.getFolderById(folderId) ?: return
        val pkgs = current.packagesCsv.split(",").filter { it.isNotBlank() && it != packageName }
        dao.updateFolder(current.copy(packagesCsv = pkgs.joinToString(",")))
    }

    suspend fun renameFolder(folderId: Long, newName: String) {
        val current = dao.getFolderById(folderId) ?: return
        val clean = newName.trim().ifEmpty { "Carpeta" }
        dao.updateFolder(current.copy(name = clean))
        dao.updateDesktopItemLabelByFolder(folderId, clean)
    }

    suspend fun pruneUninstalledPackages(installedPackages: Set<String>) {
        if (installedPackages.isEmpty()) return
        val desktopRows = dao.getAllDesktopItems()
        desktopRows
            .filter { it.type == DesktopItemType.APP.name && !it.packageName.isNullOrBlank() }
            .filter { it.packageName !in installedPackages }
            .forEach { dao.deleteDesktopItem(it.id) }

        val folders = dao.getAllFolders()
        folders.forEach { folder ->
            val currentPkgs = folder.packagesCsv.split(",").filter { it.isNotBlank() }
            val filteredPkgs = currentPkgs.filter { it in installedPackages }
            if (filteredPkgs.size != currentPkgs.size) {
                dao.updateFolder(folder.copy(packagesCsv = filteredPkgs.joinToString(",")))
            }
        }
    }

    suspend fun deleteFolder(folderId: Long) {
        dao.deleteDesktopItemsByFolder(folderId)
        dao.deleteFolder(folderId)
    }

    suspend fun insertWidget(widget: PlacedWidget): Long {
        return dao.insertWidget(widget.toEntity())
    }

    suspend fun updateWidget(widget: PlacedWidget) {
        dao.updateWidget(widget.toEntity())
    }

    suspend fun deleteWidget(id: Long) {
        dao.deleteWidget(id)
    }

    suspend fun toggleFavorite(packageName: String) {
        val existing = dao.getAppMeta(packageName) ?: AppMetaEntity(packageName)
        dao.upsertAppMeta(existing.copy(isFavorite = !existing.isFavorite))
    }

    suspend fun toggleHidden(packageName: String) {
        val existing = dao.getAppMeta(packageName) ?: AppMetaEntity(packageName)
        dao.upsertAppMeta(existing.copy(isHidden = !existing.isHidden))
    }

    suspend fun recordLaunch(packageName: String) {
        val existing = dao.getAppMeta(packageName) ?: AppMetaEntity(packageName)
        dao.upsertAppMeta(
            existing.copy(
                launchCount = existing.launchCount + 1,
                lastLaunchedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun resetWorkspace(installedApps: List<InstalledApp>) {
        dao.clearDesktopItems()
        dao.clearFolders()
        dao.clearWidgets()
        seedInitialWorkspaceIfEmpty(installedApps)
    }

    private fun DesktopItemEntity.toDomain() = DesktopItem(
        id = id,
        page = page,
        position = position,
        type = runCatching { DesktopItemType.valueOf(type) }.getOrDefault(DesktopItemType.APP),
        packageName = packageName,
        activityName = activityName,
        folderId = folderId,
        label = label,
        isInDock = isInDock
    )

    private fun DesktopItem.toEntity() = DesktopItemEntity(
        id = id,
        page = page,
        position = position,
        type = type.name,
        packageName = packageName,
        activityName = activityName,
        folderId = folderId,
        label = label,
        isInDock = isInDock
    )

    private fun FolderEntity.toDomain() = AppFolder(
        id = id,
        name = name,
        page = page,
        position = position,
        packages = packagesCsv.split(",").filter { it.isNotBlank() }
    )

    private fun PlacedWidgetEntity.toDomain() = PlacedWidget(
        id = id,
        page = page,
        sortOrder = sortOrder,
        appWidgetId = appWidgetId,
        providerPackage = providerPackage,
        providerClass = providerClass,
        label = label,
        spanColumns = spanColumns,
        heightDp = heightDp,
        isBuiltIn = isBuiltIn,
        builtInType = builtInType?.let { runCatching { NexusBuiltInWidgetType.valueOf(it) }.getOrNull() }
    )

    private fun PlacedWidget.toEntity() = PlacedWidgetEntity(
        id = id,
        page = page,
        sortOrder = sortOrder,
        appWidgetId = appWidgetId,
        providerPackage = providerPackage,
        providerClass = providerClass,
        label = label,
        spanColumns = spanColumns,
        heightDp = heightDp,
        isBuiltIn = isBuiltIn,
        builtInType = builtInType?.name
    )
}
