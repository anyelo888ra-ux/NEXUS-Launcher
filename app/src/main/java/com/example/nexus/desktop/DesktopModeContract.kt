package com.example.nexus.desktop

import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import androidx.compose.runtime.Immutable

/**
 * Architectural contract for the future NEXUS Desktop Mode & NEXUS OS virtual workspace.
 * Kept strictly separated from the phone/tablet launcher runtime so future desktop
 * windowing, taskbars, and Android Virtualization Framework integration can evolve cleanly.
 */
@Immutable
data class DesktopWindowSpec(
    val id: String,
    val packageName: String,
    val title: String,
    val xDp: Float,
    val yDp: Float,
    val widthDp: Float,
    val heightDp: Float,
    val isFocused: Boolean = false,
    val isMinimized: Boolean = false
)

@Immutable
data class DesktopModeCapabilities(
    val androidVersionLabel: String,
    val sdkInt: Int,
    val supportsMultiWindow: Boolean,
    val supportsFreeformFeature: Boolean,
    val supportsVirtualizationFrameworkApi: Boolean,
    val supportsExternalDisplays: Boolean,
    val isLargeScreenNow: Boolean,
    val recommendation: String
)

object DesktopModeInspector {
    fun inspect(context: Context): DesktopModeCapabilities {
        val pm = context.packageManager
        val sdk = Build.VERSION.SDK_INT
        val freeform = pm.hasSystemFeature(PackageManager.FEATURE_FREEFORM_WINDOW_MANAGEMENT)
        val multiWindow = sdk >= Build.VERSION_CODES.N
        val avfApi = sdk >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE // Android 14+ AVF public milestones
        val isLarge = (context.resources.configuration.screenLayout and
            Configuration.SCREENLAYOUT_SIZE_MASK) >= Configuration.SCREENLAYOUT_SIZE_LARGE

        val recommendation = when {
            freeform && isLarge ->
                "Este dispositivo soporta ventanas libres y formato tablet. Listo para la fase inicial de barra de tareas NEXUS."
            isLarge ->
                "Pantalla amplia detectada. La interfaz de tablet ya está activa; la multiventana libre requiere habilitar opciones de desarrollador o NEXUS OS."
            else ->
                "Dispositivo móvil detectado. NEXUS Desktop Mode se activará principalmente en pantallas externas o tablets compatibles."
        }

        return DesktopModeCapabilities(
            androidVersionLabel = "Android ${Build.VERSION.RELEASE} (API $sdk)",
            sdkInt = sdk,
            supportsMultiWindow = multiWindow,
            supportsFreeformFeature = freeform,
            supportsVirtualizationFrameworkApi = avfApi,
            supportsExternalDisplays = sdk >= Build.VERSION_CODES.O,
            isLargeScreenNow = isLarge,
            recommendation = recommendation
        )
    }
}
