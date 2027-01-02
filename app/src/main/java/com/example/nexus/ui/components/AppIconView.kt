package com.example.nexus.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.nexus.core.model.AppFolder
import com.example.nexus.core.model.DesktopItemType
import com.example.nexus.core.model.IconPackStyle
import com.example.nexus.core.model.IconShapePreset
import com.example.nexus.core.model.InstalledApp

fun iconShapeFor(preset: IconShapePreset): Shape = when (preset) {
    IconShapePreset.SQUIRCLE -> RoundedCornerShape(percent = 30)
    IconShapePreset.CIRCLE -> CircleShape
    IconShapePreset.ROUNDED_SQUARE -> RoundedCornerShape(12.dp)
    IconShapePreset.HEX_BADGE -> RoundedCornerShape(topStart = 20.dp, bottomEnd = 20.dp, topEnd = 8.dp, bottomStart = 8.dp)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppIconTile(
    label: String,
    iconBitmap: android.graphics.Bitmap?,
    iconSize: Dp,
    iconShapePreset: IconShapePreset,
    showLabel: Boolean,
    labelSizeSp: Int,
    lightweightMode: Boolean,
    textColor: Color = Color.White,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    badgeDot: Boolean = false,
    iconPackStyle: IconPackStyle = IconPackStyle.SYSTEM
) {
    val shape = remember(iconShapePreset) { iconShapeFor(iconShapePreset) }
    val imageBitmap = remember(iconBitmap) { iconBitmap?.asImageBitmap() }
    val colorFilter = remember(iconPackStyle) {
        if (iconPackStyle == IconPackStyle.NEXUS_MONO) {
            ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0.12f) })
        } else null
    }
    val borderColor = when (iconPackStyle) {
        IconPackStyle.NEON_OUTLINE -> MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
        IconPackStyle.DARK_GLASS -> Color.White.copy(alpha = 0.24f)
        IconPackStyle.NEXUS_MONO -> MaterialTheme.colorScheme.outline
        IconPackStyle.SYSTEM -> Color.Transparent
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .widthIn(min = 56.dp)
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(vertical = 6.dp, horizontal = 4.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(iconSize)
                .then(
                    if (!lightweightMode) Modifier.shadow(6.dp, shape, ambientColor = Color.Black.copy(alpha = 0.35f))
                    else Modifier
                )
                .clip(shape)
                .background(
                    if (iconPackStyle == IconPackStyle.DARK_GLASS) Color(0xFF0E1626).copy(alpha = 0.88f)
                    else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f)
                )
                .then(
                    if (iconPackStyle != IconPackStyle.SYSTEM) Modifier.border(1.5.dp, borderColor, shape)
                    else Modifier
                )
        ) {
            if (imageBitmap != null) {
                Image(
                    bitmap = imageBitmap,
                    contentDescription = label,
                    contentScale = ContentScale.Crop,
                    colorFilter = colorFilter,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Text(
                    text = label.take(2).uppercase(),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )
            }
            if (badgeDot) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                )
            }
        }
        if (showLabel) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = label,
                color = textColor,
                fontSize = labelSizeSp.sp,
                lineHeight = (labelSizeSp + 3).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.labelMedium
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NexusShortcutTile(
    type: DesktopItemType,
    label: String,
    iconSize: Dp,
    iconShapePreset: IconShapePreset,
    showLabel: Boolean,
    labelSizeSp: Int,
    textColor: Color = Color.White,
    showBadge: Boolean = false,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val shape = remember(iconShapePreset) { iconShapeFor(iconShapePreset) }
    val (icon, gradientColors) = when (type) {
        DesktopItemType.SHORTCUT_APPS -> Icons.Rounded.Apps to listOf(Color(0xFF0EA5E9), Color(0xFF2563EB))
        DesktopItemType.SHORTCUT_SETTINGS -> Icons.Rounded.Settings to listOf(Color(0xFF334155), Color(0xFF1E293B))
        DesktopItemType.SHORTCUT_WALLPAPERS -> Icons.Rounded.Wallpaper to listOf(Color(0xFF14B8A6), Color(0xFF0F766E))
        DesktopItemType.SHORTCUT_UPDATER -> Icons.Rounded.SystemUpdate to listOf(Color(0xFF6366F1), Color(0xFF4338CA))
        DesktopItemType.SHORTCUT_DESKTOP_MODE -> Icons.Rounded.DesktopWindows to listOf(Color(0xFF8B5CF6), Color(0xFF0EA5E9))
        DesktopItemType.SHORTCUT_ECOSYSTEM -> Icons.Rounded.Hub to listOf(Color(0xFF0EA5E9), Color(0xFF34D399))
        DesktopItemType.SHORTCUT_NEXUS_STORE -> Icons.Rounded.Storefront to listOf(Color(0xFF06B6D4), Color(0xFF10B981))
        DesktopItemType.SHORTCUT_AI -> Icons.Rounded.AutoAwesome to listOf(Color(0xFF7C3AED), Color(0xFFEC4899))
        DesktopItemType.SHORTCUT_LOCK_SCREEN -> Icons.Rounded.Lock to listOf(Color(0xFF0EA5E9), Color(0xFF6366F1))
        else -> Icons.Rounded.Apps to listOf(Color(0xFF0EA5E9), Color(0xFF14B8A6))
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .widthIn(min = 56.dp)
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(vertical = 6.dp, horizontal = 4.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(iconSize)
                .clip(shape)
                .background(Brush.linearGradient(gradientColors))
                .border(1.dp, Color.White.copy(alpha = 0.22f), shape)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = Color.White,
                modifier = Modifier.size(iconSize * 0.5f)
            )
            if (showBadge) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(5.dp)
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFFBBF24))
                        .border(1.dp, Color(0xFF090D16), CircleShape)
                )
            }
        }
        if (showLabel) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = label,
                color = textColor,
                fontSize = labelSizeSp.sp,
                lineHeight = (labelSizeSp + 3).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.labelMedium
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FolderTile(
    folder: AppFolder,
    appsByPackage: Map<String, InstalledApp>,
    iconSize: Dp,
    iconShapePreset: IconShapePreset,
    showLabel: Boolean,
    labelSizeSp: Int,
    textColor: Color = Color.White,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val shape = remember(iconShapePreset) { iconShapeFor(iconShapePreset) }
    val previewApps = remember(folder.packages, appsByPackage) {
        folder.packages.mapNotNull { appsByPackage[it] }.take(4)
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .widthIn(min = 56.dp)
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(vertical = 6.dp, horizontal = 4.dp)
    ) {
        Surface(
            shape = shape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f),
            border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
            modifier = Modifier.size(iconSize)
        ) {
            if (previewApps.isEmpty()) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Folder,
                        contentDescription = folder.name,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(iconSize * 0.5f)
                    )
                }
            } else {
                Column(
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(7.dp)
                ) {
                    for (row in 0..1) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            for (col in 0..1) {
                                val index = row * 2 + col
                                val app = previewApps.getOrNull(index)
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .aspectRatio(1f)
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(Color.White.copy(alpha = if (app != null) 0.1f else 0.04f))
                                ) {
                                    val bmp = app?.iconBitmap?.asImageBitmap()
                                    if (bmp != null) {
                                        Image(
                                            bitmap = bmp,
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        if (showLabel) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = folder.name,
                color = textColor,
                fontSize = labelSizeSp.sp,
                lineHeight = (labelSizeSp + 3).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.labelMedium
            )
        }
    }
}
