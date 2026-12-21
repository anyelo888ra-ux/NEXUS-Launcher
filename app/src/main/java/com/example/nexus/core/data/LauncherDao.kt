package com.example.nexus.core.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface LauncherDao {

    // Desktop items
    @Query("SELECT * FROM desktop_items ORDER BY isInDock DESC, page ASC, position ASC, id ASC")
    fun observeDesktopItems(): Flow<List<DesktopItemEntity>>

    @Query("SELECT * FROM desktop_items")
    suspend fun getAllDesktopItems(): List<DesktopItemEntity>

    @Query("SELECT COUNT(*) FROM desktop_items")
    suspend fun countDesktopItems(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDesktopItem(item: DesktopItemEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDesktopItems(items: List<DesktopItemEntity>)

    @Update
    suspend fun updateDesktopItem(item: DesktopItemEntity)

    @Query("DELETE FROM desktop_items WHERE id = :id")
    suspend fun deleteDesktopItem(id: Long)

    @Query("DELETE FROM desktop_items WHERE folderId = :folderId")
    suspend fun deleteDesktopItemsByFolder(folderId: Long)

    @Query("DELETE FROM desktop_items WHERE packageName = :packageName")
    suspend fun deleteDesktopItemsByPackage(packageName: String)

    @Query("UPDATE desktop_items SET label = :newLabel WHERE folderId = :folderId")
    suspend fun updateDesktopItemLabelByFolder(folderId: Long, newLabel: String)

    @Query("DELETE FROM desktop_items")
    suspend fun clearDesktopItems()

    // Folders
    @Query("SELECT * FROM folders ORDER BY page ASC, position ASC, id ASC")
    fun observeFolders(): Flow<List<FolderEntity>>

    @Query("SELECT * FROM folders")
    suspend fun getAllFolders(): List<FolderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFolder(folder: FolderEntity): Long

    @Update
    suspend fun updateFolder(folder: FolderEntity)

    @Query("SELECT * FROM folders WHERE id = :id LIMIT 1")
    suspend fun getFolderById(id: Long): FolderEntity?

    @Query("DELETE FROM folders WHERE id = :id")
    suspend fun deleteFolder(id: Long)

    @Query("DELETE FROM folders")
    suspend fun clearFolders()

    // Widgets
    @Query("SELECT * FROM placed_widgets ORDER BY page ASC, sortOrder ASC, id ASC")
    fun observeWidgets(): Flow<List<PlacedWidgetEntity>>

    @Query("SELECT COUNT(*) FROM placed_widgets")
    suspend fun countWidgets(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWidget(widget: PlacedWidgetEntity): Long

    @Update
    suspend fun updateWidget(widget: PlacedWidgetEntity)

    @Query("DELETE FROM placed_widgets WHERE id = :id")
    suspend fun deleteWidget(id: Long)

    @Query("DELETE FROM placed_widgets")
    suspend fun clearWidgets()

    // App Metadata
    @Query("SELECT * FROM app_meta")
    fun observeAppMeta(): Flow<List<AppMetaEntity>>

    @Query("SELECT * FROM app_meta WHERE packageName = :packageName LIMIT 1")
    suspend fun getAppMeta(packageName: String): AppMetaEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAppMeta(meta: AppMetaEntity)
}
