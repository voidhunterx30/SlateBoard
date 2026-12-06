package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.DoNotTouch
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalChromeColors
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun FloatingTopBar(
    boardTitle: String,
    isCompact: Boolean,
    isExpanded: Boolean,
    canUndo: Boolean,
    canRedo: Boolean,
    palmRejection: Boolean,
    zoomScale: Float,
    showTimer: Boolean,
    timerRunning: Boolean,
    timerSeconds: Long,
    onOpenBoards: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onTogglePalmRejection: () -> Unit,
    onResetZoom: () -> Unit,
    onToggleTimer: () -> Unit,
    onResetTimer: () -> Unit,
    onOpenBackground: () -> Unit,
    onOpenImport: () -> Unit,
    onOpenExport: () -> Unit,
    onOpenSettings: () -> Unit,
    onToggleFocusMode: () -> Unit,
    modifier: Modifier = Modifier
) {
    val chrome = LocalChromeColors.current
    val pillShape = RoundedCornerShape(28.dp)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = if (isCompact) 10.dp else 18.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left capsule: Boards Library button + Title (plus Undo/Redo inline on compact/medium)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .height(48.dp)
                    .shadow(8.dp, pillShape, ambientColor = Color.Black.copy(alpha = 0.25f))
                    .clip(pillShape)
                    .background(chrome.pillBackground)
                    .border(1.dp, chrome.dockBorder, pillShape)
                    .clickable(onClick = onOpenBoards)
                    .padding(horizontal = if (isCompact) 12.dp else 14.dp)
                    .testTag("boards_library_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.FolderOpen,
                    contentDescription = stringResource(R.string.cd_open_boards),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                if (!isCompact) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = boardTitle,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = if (isExpanded) 210.dp else 130.dp)
                    )
                }
            }

            // Crisp Undo / Redo pill
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .height(48.dp)
                    .shadow(8.dp, pillShape, ambientColor = Color.Black.copy(alpha = 0.25f))
                    .clip(pillShape)
                    .background(chrome.pillBackground)
                    .border(1.dp, chrome.dockBorder, pillShape)
                    .padding(horizontal = 4.dp)
            ) {
                TopIconCircle(
                    icon = Icons.AutoMirrored.Rounded.Undo,
                    contentDescription = stringResource(R.string.cd_undo),
                    enabled = canUndo,
                    onClick = onUndo,
                    tag = "undo_button"
                )
                TopIconCircle(
                    icon = Icons.AutoMirrored.Rounded.Redo,
                    contentDescription = stringResource(R.string.cd_redo),
                    enabled = canRedo,
                    onClick = onRedo,
                    tag = "redo_button"
                )
            }
        }

        // Optional Center Capsule: Live Class Stopwatch + Zoom indicator (on medium/expanded or when zoomed)
        if (!isCompact && (showTimer || kotlin.math.abs(zoomScale - 1f) > 0.03f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .height(42.dp)
                    .shadow(6.dp, pillShape)
                    .clip(pillShape)
                    .background(chrome.pillBackground)
                    .border(1.dp, chrome.dockBorder, pillShape)
                    .padding(horizontal = 10.dp)
            ) {
                if (showTimer) {
                    val dotColor = if (timerRunning) Color(0xFFFF4D4F) else MaterialTheme.colorScheme.onSurfaceVariant
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                    Text(
                        text = formatTimer(timerSeconds),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .clickable(onClick = onToggleTimer)
                            .padding(horizontal = 4.dp)
                    )
                    Icon(
                        imageVector = if (timerRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(R.string.cd_live_timer),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onToggleTimer)
                    )
                    if (timerSeconds > 0L) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Reset timer",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .size(16.dp)
                                .clip(CircleShape)
                                .clickable(onClick = onResetTimer)
                        )
                    }
                }
                if (showTimer && kotlin.math.abs(zoomScale - 1f) > 0.03f) {
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(18.dp)
                            .background(chrome.divider)
                    )
                }
                if (kotlin.math.abs(zoomScale - 1f) > 0.03f) {
                    Text(
                        text = "${(zoomScale * 100f).roundToInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onResetZoom)
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                            .testTag("reset_zoom_badge")
                    )
                }
            }
        }

        // Right capsule: Palm Rejection, Surface/Grid, Import, Export, Settings, Clean Focus Mode
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .height(48.dp)
                .shadow(8.dp, pillShape, ambientColor = Color.Black.copy(alpha = 0.25f))
                .clip(pillShape)
                .background(chrome.pillBackground)
                .border(1.dp, chrome.dockBorder, pillShape)
                .padding(horizontal = 4.dp)
        ) {
            // Zoom reset compact pill on phones when zoomed
            if (isCompact && kotlin.math.abs(zoomScale - 1f) > 0.04f) {
                Text(
                    text = "${(zoomScale * 100f).roundToInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(onClick = onResetZoom)
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                        .testTag("reset_zoom_badge")
                )
            }

            // Stylus-only palm rejection toggle
            TopIconCircle(
                icon = Icons.Rounded.DoNotTouch,
                contentDescription = stringResource(R.string.cd_palm_rejection),
                active = palmRejection,
                activeTint = MaterialTheme.colorScheme.secondary,
                onClick = onTogglePalmRejection,
                tag = "palm_rejection_button"
            )

            // Surface & Grid picker
            TopIconCircle(
                icon = Icons.Outlined.GridView,
                contentDescription = stringResource(R.string.cd_board_background),
                onClick = onOpenBackground,
                tag = "background_grid_button"
            )

            // Dedicated labeled Import pill on large tablets
            if (isExpanded) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .padding(horizontal = 3.dp)
                        .height(36.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                        .clickable(onClick = onOpenImport)
                        .padding(horizontal = 12.dp)
                        .testTag("top_import_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.FileUpload,
                        contentDescription = stringResource(R.string.cd_import_media),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "Import",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            // Export / Share
            if (!isCompact) {
                TopIconCircle(
                    icon = Icons.Outlined.IosShare,
                    contentDescription = stringResource(R.string.cd_export_share),
                    onClick = onOpenExport,
                    tag = "export_button"
                )
            }

            // Settings (also houses Export shortcut on very narrow phones)
            TopIconCircle(
                icon = Icons.Outlined.Settings,
                contentDescription = stringResource(R.string.cd_settings),
                onClick = onOpenSettings,
                tag = "settings_button"
            )

            // Focus / Clean Live Broadcast Mode (hides all chrome for clean screen share)
            TopIconCircle(
                icon = Icons.Rounded.VisibilityOff,
                contentDescription = stringResource(R.string.cd_focus_mode),
                onClick = onToggleFocusMode,
                tag = "focus_mode_button"
            )
        }
    }
}

@Composable
private fun TopIconCircle(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean = true,
    active: Boolean = false,
    activeTint: Color = MaterialTheme.colorScheme.primary,
    tag: String = "",
    onClick: () -> Unit
) {
    val bg by animateColorAsState(
        targetValue = if (active) activeTint.copy(alpha = 0.18f) else Color.Transparent,
        label = "top_icon_bg"
    )
    val tint by animateColorAsState(
        targetValue = if (active) activeTint else MaterialTheme.colorScheme.onSurface,
        label = "top_icon_tint"
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(bg)
            .alpha(if (enabled) 1f else 0.32f)
            .clickable(enabled = enabled, onClick = onClick)
            .then(if (tag.isNotEmpty()) Modifier.testTag(tag) else Modifier)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(20.dp)
        )
    }
}

private fun formatTimer(totalSec: Long): String {
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) {
        String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.US, "%02d:%02d", m, s)
    }
}
