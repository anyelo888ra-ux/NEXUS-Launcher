package com.example.nexus.wallpaper

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.nexus.core.model.LauncherSettings
import com.example.nexus.core.model.WallpaperSourceType

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WallpaperScreen(
    settings: LauncherSettings,
    wallpaperBitmap: android.graphics.Bitmap?,
    busy: Boolean,
    onBack: () -> Unit,
    onSelectPreset: (String) -> Unit,
    onPickCustomUri: (Uri) -> Unit,
    onUpdateCrop: (zoom: Float, offsetX: Float, offsetY: Float) -> Unit,
    onApplySystem: (WallpaperTarget) -> Unit,
    onRestoreDefault: () -> Unit
) {
    BackHandler { onBack() }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onPickCustomUri(uri)
    }

    val presets = remember { WallpaperManagerHelper.bundledPresets }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Wallpaper Manager") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("wallpaper_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver")
                    }
                },
                actions = {
                    IconButton(onClick = onRestoreDefault, enabled = !busy) {
                        Icon(Icons.Rounded.Restore, contentDescription = "Restaurar predeterminado")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 760.dp)
                    .padding(16.dp)
            ) {
                // Live preview card
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp)
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        val bmp = remember(wallpaperBitmap) { wallpaperBitmap?.asImageBitmap() }
                        if (bmp != null) {
                            Image(
                                bitmap = bmp,
                                contentDescription = "Vista previa del fondo",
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
                        }
                        // Mock clock overlay for realistic composition preview
                        Column(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(20.dp)
                        ) {
                            Text(
                                text = "10:24",
                                style = MaterialTheme.typography.displayMedium,
                                color = Color.White
                            )
                            Text(
                                text = "Vista previa en escritorio",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                        }

                        if (busy) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = 0.4f))
                            ) {
                                CircularProgressIndicator()
                            }
                        }
                    }
                }

                // Crop & position sliders
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Text("Ajuste y encuadre", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Zoom: ${"%.2f".format(settings.wallpaperZoom)}x",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Slider(
                            value = settings.wallpaperZoom,
                            onValueChange = { onUpdateCrop(it, settings.wallpaperOffsetX, settings.wallpaperOffsetY) },
                            valueRange = 1.0f..2.0f
                        )
                        Text(
                            "Desplazamiento horizontal / vertical",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Slider(
                                value = settings.wallpaperOffsetX,
                                onValueChange = { onUpdateCrop(settings.wallpaperZoom, it, settings.wallpaperOffsetY) },
                                valueRange = -140f..140f,
                                modifier = Modifier.weight(1f)
                            )
                            Slider(
                                value = settings.wallpaperOffsetY,
                                onValueChange = { onUpdateCrop(settings.wallpaperZoom, settings.wallpaperOffsetX, it) },
                                valueRange = -140f..140f,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Gallery picker button (Zero-permission Android Photo Picker)
                OutlinedButton(
                    onClick = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pick_gallery_wallpaper_button")
                ) {
                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Elegir imagen de la galería")
                }

                // Apply buttons
                Text("Aplicar al sistema Android", style = MaterialTheme.typography.titleMedium)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        onClick = { onApplySystem(WallpaperTarget.HOME) },
                        enabled = !busy,
                        modifier = Modifier.weight(1f)
                    ) { Text("Inicio") }
                    OutlinedButton(
                        onClick = { onApplySystem(WallpaperTarget.LOCK) },
                        enabled = !busy,
                        modifier = Modifier.weight(1f)
                    ) { Text("Bloqueo") }
                    OutlinedButton(
                        onClick = { onApplySystem(WallpaperTarget.BOTH) },
                        enabled = !busy,
                        modifier = Modifier.weight(1f)
                    ) { Text("Ambos") }
                }

                // Bundled collection
                Text("Colección incluida NEXUS", style = MaterialTheme.typography.titleMedium)
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    items(presets, key = { it.id }) { preset ->
                        val selected = settings.wallpaperSource == WallpaperSourceType.PRESET &&
                            settings.selectedPresetId == preset.id
                        Column(
                            modifier = Modifier
                                .width(136.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .clickable { onSelectPreset(preset.id) }
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(0.62f)
                                    .clip(RoundedCornerShape(18.dp))
                            ) {
                                Image(
                                    painter = painterResource(id = preset.drawableRes),
                                    contentDescription = preset.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                if (selected) {
                                    Surface(
                                        shape = RoundedCornerShape(18.dp),
                                        color = Color.Transparent,
                                        border = BorderStroke(3.dp, MaterialTheme.colorScheme.primary),
                                        modifier = Modifier.fillMaxSize()
                                    ) {}
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = "Seleccionado",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(8.dp)
                                            .size(22.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(preset.title, style = MaterialTheme.typography.labelLarge)
                            Text(
                                preset.subtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}
