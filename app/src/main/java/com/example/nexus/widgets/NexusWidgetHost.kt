package com.example.nexus.widgets

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Immutable

@Immutable
data class SystemWidgetCandidate(
    val providerInfo: AppWidgetProviderInfo,
    val label: String,
    val packageName: String,
    val minWidthDp: Int,
    val minHeightDp: Int,
    val canResize: Boolean
)

class NexusWidgetHost(private val context: Context) {

    companion object {
        const val APPWIDGET_HOST_ID = 0x4E455855 // "NEXU"
    }

    val appWidgetManager: AppWidgetManager = AppWidgetManager.getInstance(context)
    val appWidgetHost: AppWidgetHost = AppWidgetHost(context, APPWIDGET_HOST_ID)

    fun startListening() {
        runCatching { appWidgetHost.startListening() }
    }

    fun stopListening() {
        runCatching { appWidgetHost.stopListening() }
    }

    fun allocateAppWidgetId(): Int = appWidgetHost.allocateAppWidgetId()

    fun deleteAppWidgetId(appWidgetId: Int) {
        if (appWidgetId >= 0) {
            runCatching { appWidgetHost.deleteAppWidgetId(appWidgetId) }
        }
    }

    fun bindWidgetIfAllowed(appWidgetId: Int, providerInfo: AppWidgetProviderInfo): Boolean {
        return runCatching {
            appWidgetManager.bindAppWidgetIdIfAllowed(appWidgetId, providerInfo.provider)
        }.getOrDefault(false)
    }

    fun createBindWidgetIntent(appWidgetId: Int, providerInfo: AppWidgetProviderInfo): Intent {
        return Intent(AppWidgetManager.ACTION_APPWIDGET_BIND).apply {
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, providerInfo.provider)
        }
    }

    fun createHostView(appWidgetId: Int): AppWidgetHostView? {
        return runCatching {
            val info = appWidgetManager.getAppWidgetInfo(appWidgetId) ?: return null
            appWidgetHost.createView(context, appWidgetId, info).apply {
                setAppWidget(appWidgetId, info)
            }
        }.getOrNull()
    }

    fun getAvailableWidgets(): List<SystemWidgetCandidate> {
        val pm = context.packageManager
        return runCatching {
            appWidgetManager.installedProviders.mapNotNull { info ->
                val label = runCatching { info.loadLabel(pm) }.getOrNull().orEmpty()
                    .ifBlank { info.provider.shortClassName.substringAfterLast('.') }
                val canResize = info.resizeMode != AppWidgetProviderInfo.RESIZE_NONE
                SystemWidgetCandidate(
                    providerInfo = info,
                    label = label,
                    packageName = info.provider.packageName,
                    minWidthDp = info.minWidth,
                    minHeightDp = info.minHeight,
                    canResize = canResize
                )
            }.sortedBy { it.label.lowercase() }
        }.getOrDefault(emptyList())
    }
}
