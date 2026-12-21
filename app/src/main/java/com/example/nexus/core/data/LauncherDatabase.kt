package com.example.nexus.core.data

import android.content.Context
import androidx.room.Database
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Room
import androidx.room.RoomDatabase

@Entity(tableName = "desktop_items")
data class DesktopItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val page: Int = 0,
    val position: Int = 0,
    val type: String = "APP",
    val packageName: String? = null,
    val activityName: String? = null,
    val folderId: Long? = null,
    val label: String = "",
    val isInDock: Boolean = false
)

@Entity(tableName = "folders")
data class FolderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val page: Int = 0,
    val position: Int = 0,
    val packagesCsv: String = ""
)

@Entity(tableName = "placed_widgets")
data class PlacedWidgetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val page: Int = 0,
    val sortOrder: Int = 0,
    val appWidgetId: Int = -1,
    val providerPackage: String = "",
    val providerClass: String = "",
    val label: String = "",
    val spanColumns: Int = 4,
    val heightDp: Int = 140,
    val isBuiltIn: Boolean = false,
    val builtInType: String? = null
)

@Entity(tableName = "app_meta")
data class AppMetaEntity(
    @PrimaryKey val packageName: String,
    val isFavorite: Boolean = false,
    val isHidden: Boolean = false,
    val customCategory: String? = null,
    val launchCount: Int = 0,
    val lastLaunchedAt: Long = 0L
)

@Database(
    entities = [
        DesktopItemEntity::class,
        FolderEntity::class,
        PlacedWidgetEntity::class,
        AppMetaEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class LauncherDatabase : RoomDatabase() {
    abstract fun launcherDao(): LauncherDao

    companion object {
        @Volatile
        private var INSTANCE: LauncherDatabase? = null

        fun getInstance(context: Context): LauncherDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    LauncherDatabase::class.java,
                    "nexus_launcher.db"
                ).fallbackToDestructiveMigration(true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
