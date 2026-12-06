package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesomeMotion
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.R
import com.example.model.BoardSummary
import com.example.model.CanvasSurface
import com.example.model.GridPattern
import com.example.model.ImportProgress
import com.example.model.QuickMathSymbols
import com.example.model.StudioSettings
import com.example.ui.theme.JetBrainsMono
import com.example.viewmodel.TextDialogState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

// ---- 1. Boards Library Sheet ----

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BoardsLibrarySheet(
    boards: List<BoardSummary>,
    activeBoardId: String,
    onDismiss: () -> Unit,
    onSelectBoard: (String) -> Unit,
    onCreateBoard: (String, CanvasSurface, GridPattern) -> Unit,
    onRenameBoard: (String, String) -> Unit,
    onDuplicateBoard: (String) -> Unit,
    onDeleteBoard: (String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showCreateDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<BoardSummary?>(null) }
    var deleteTarget by remember { mutableStateOf<BoardSummary?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 16.dp)
                .testTag("boards_library_sheet")
        ) {
            // Studio hero header banner
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(126.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_studio_banner_1796577065127),
                    contentDescription = "SlateBoard studio banner",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    Color(0xD90E1418),
                                    Color(0x990E1418),
                                    Color(0x330E1418)
                                )
                            )
                        )
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp)
                ) {
                    Column {
                        Text(
                            text = "SLATEBOARD STUDIO",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF38BDF8)
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.boards_title),
                            style = MaterialTheme.typography.headlineSmall,
                            color = Color.White
                        )
                        Text(
                            text = "${boards.size} saved ${if (boards.size == 1) "session" else "sessions"} • Auto-saved locally",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.72f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { showCreateDialog = true },
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.testTag("create_board_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.boards_new))
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.36f))
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.action_close), tint = Color.White)
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 400.dp)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(boards, key = { it.id }) { board ->
                    BoardListRow(
                        board = board,
                        isActive = board.id == activeBoardId,
                        onOpen = { onSelectBoard(board.id) },
                        onRename = { renameTarget = board },
                        onDuplicate = { onDuplicateBoard(board.id) },
                        onDelete = { deleteTarget = board }
                    )
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateBoardDialog(
            suggestedTitle = "Live Session ${boards.size + 1}",
            onDismiss = { showCreateDialog = false },
            onCreate = { title, surf, grid ->
                showCreateDialog = false
                onCreateBoard(title, surf, grid)
            }
        )
    }

    renameTarget?.let { target ->
        var text by remember(target.id) { mutableStateOf(target.title) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text(stringResource(R.string.boards_rename)) },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(48) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    onRenameBoard(target.id, text)
                    renameTarget = null
                }) { Text(stringResource(R.string.action_save)) }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(stringResource(R.string.boards_delete)) },
            text = { Text("Delete \"${target.title}\" and all ${target.slideCount} slides?") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        onDeleteBoard(target.id)
                        deleteTarget = null
                    }
                ) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }
}

@Composable
private fun BoardListRow(
    board: BoardSummary,
    isActive: Boolean,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    val formatter = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(
                if (isActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            )
            .border(
                width = if (isActive) 1.5.dp else 1.dp,
                color = if (isActive) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(18.dp)
            )
            .clickable(onClick = onOpen)
            .padding(12.dp)
    ) {
        // Mini surface preview badge
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .width(64.dp)
                .height(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(board.defaultSurface.colorArgb))
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
        ) {
            if (isActive) {
                Icon(
                    Icons.Rounded.Check,
                    contentDescription = "Active board",
                    tint = if (board.defaultSurface.isDark) Color(0xFF38BDF8) else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Spacer(Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = board.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${board.slideCount} ${if (board.slideCount == 1) "slide" else "slides"} • ${formatter.format(Date(board.updatedAt))}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Box {
            IconButton(onClick = { menuOpen = true }) {
                Icon(Icons.Rounded.MoreVert, contentDescription = "Board options")
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.boards_rename)) },
                    leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                    onClick = { menuOpen = false; onRename() }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.boards_duplicate)) },
                    leadingIcon = { Icon(Icons.Rounded.ContentCopy, null) },
                    onClick = { menuOpen = false; onDuplicate() }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.boards_delete), color = MaterialTheme.colorScheme.error) },
                    leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null, tint = MaterialTheme.colorScheme.error) },
                    onClick = { menuOpen = false; onDelete() }
                )
            }
        }
    }
}

@Composable
private fun CreateBoardDialog(
    suggestedTitle: String,
    onDismiss: () -> Unit,
    onCreate: (String, CanvasSurface, GridPattern) -> Unit
) {
    var title by remember { mutableStateOf(suggestedTitle) }
    var surface by remember { mutableStateOf(CanvasSurface.STUDIO_CHALK) }
    var grid by remember { mutableStateOf(GridPattern.DOTS) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.boards_new)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(48) },
                    label = { Text("Board name") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Default Surface", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    CanvasSurface.entries.forEach { s ->
                        val sel = s == surface
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color(s.colorArgb))
                                .border(
                                    if (sel) 2.8.dp else 1.dp,
                                    if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                    CircleShape
                                )
                                .clickable { surface = s }
                        )
                    }
                }
                Text("Default Pattern", style = MaterialTheme.typography.labelMedium)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    GridPattern.entries.forEach { g ->
                        val sel = g == grid
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (sel) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                                    else MaterialTheme.colorScheme.surfaceVariant
                                )
                                .clickable { grid = g }
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = g.name.lowercase().replaceFirstChar { it.uppercase() },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onCreate(title, surface, grid) }) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}

// ---- 2. Import Studio Sheet ----

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportStudioSheet(
    onDismiss: () -> Unit,
    onPickPptxOrPdf: () -> Unit,
    onPickImagesAsSlides: () -> Unit,
    onPickImageOverlay: () -> Unit,
    onLoadSampleDeck: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .testTag("import_studio_sheet")
        ) {
            Text(stringResource(R.string.import_title), style = MaterialTheme.typography.headlineSmall)
            Text(
                stringResource(R.string.import_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))

            SheetActionTile(
                icon = Icons.Outlined.Description,
                accent = MaterialTheme.colorScheme.primary,
                title = stringResource(R.string.import_pptx_pdf_title),
                subtitle = stringResource(R.string.import_pptx_pdf_desc),
                tag = "import_pptx_pdf_tile",
                onClick = onPickPptxOrPdf
            )
            SheetActionTile(
                icon = Icons.Outlined.PhotoLibrary,
                accent = Color(0xFF00B4D8),
                title = stringResource(R.string.import_png_slides_title),
                subtitle = stringResource(R.string.import_png_slides_desc),
                tag = "import_images_slides_tile",
                onClick = onPickImagesAsSlides
            )
            SheetActionTile(
                icon = Icons.Outlined.Image,
                accent = Color(0xFF10B981),
                title = stringResource(R.string.import_png_overlay_title),
                subtitle = stringResource(R.string.import_png_overlay_desc),
                tag = "import_image_overlay_tile",
                onClick = onPickImageOverlay
            )
            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            SheetActionTile(
                icon = Icons.Outlined.School,
                accent = Color(0xFFF59E0B),
                title = stringResource(R.string.import_sample_deck_title),
                subtitle = stringResource(R.string.import_sample_deck_desc),
                tag = "import_sample_deck_tile",
                onClick = onLoadSampleDeck
            )
        }
    }
}

// ---- 3. Export & Share Sheet ----

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportSheet(
    slideCount: Int,
    activeSlideNumber: Int,
    onDismiss: () -> Unit,
    onSavePng: () -> Unit,
    onSharePng: () -> Unit,
    onSavePdf: () -> Unit,
    onSharePdf: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .testTag("export_sheet")
        ) {
            Text(stringResource(R.string.export_title), style = MaterialTheme.typography.headlineSmall)
            Text(
                stringResource(R.string.export_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))

            SheetActionTile(
                icon = Icons.Outlined.SaveAlt,
                accent = MaterialTheme.colorScheme.primary,
                title = "Save Slide $activeSlideNumber as PNG",
                subtitle = stringResource(R.string.export_current_png_desc),
                tag = "export_save_png",
                onClick = onSavePng
            )
            SheetActionTile(
                icon = Icons.Outlined.IosShare,
                accent = Color(0xFF00B4D8),
                title = "Share Slide $activeSlideNumber (PNG)",
                subtitle = "Send annotated slide directly to apps",
                tag = "export_share_png",
                onClick = onSharePng
            )
            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            SheetActionTile(
                icon = Icons.Outlined.PictureAsPdf,
                accent = Color(0xFFFF5E5B),
                title = "Save Full Deck PDF ($slideCount ${if (slideCount == 1) "page" else "pages"})",
                subtitle = stringResource(R.string.export_deck_pdf_desc),
                tag = "export_save_pdf",
                onClick = onSavePdf
            )
            SheetActionTile(
                icon = Icons.Outlined.AutoAwesomeMotion,
                accent = Color(0xFF8B5CF6),
                title = stringResource(R.string.export_share_pdf),
                subtitle = "Share complete lecture notes with students",
                tag = "export_share_pdf",
                onClick = onSharePdf
            )
        }
    }
}

// ---- 4. Studio & Stylus Settings Sheet ----

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    settings: StudioSettings,
    showExportShortcut: Boolean,
    onDismiss: () -> Unit,
    onTogglePalm: () -> Unit,
    onTogglePressure: () -> Unit,
    onToggleSmoothing: () -> Unit,
    onToggleHover: () -> Unit,
    onToggleKeepAwake: () -> Unit,
    onToggleTimer: () -> Unit,
    onToggleStageFrame: () -> Unit,
    onOpenExport: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .testTag("settings_sheet")
        ) {
            Text(stringResource(R.string.settings_title), style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(14.dp))

            if (showExportShortcut) {
                FilledTonalButton(
                    onClick = onOpenExport,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .padding(bottom = 8.dp)
                ) {
                    Icon(Icons.Outlined.IosShare, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Export / Share Annotated Slides")
                }
                Spacer(Modifier.height(6.dp))
            }

            SettingToggleRow(
                title = stringResource(R.string.setting_palm_rejection),
                subtitle = stringResource(R.string.setting_palm_rejection_desc),
                checked = settings.palmRejection,
                onCheckedChange = { onTogglePalm() }
            )
            SettingToggleRow(
                title = stringResource(R.string.setting_pressure),
                subtitle = stringResource(R.string.setting_pressure_desc),
                checked = settings.pressureSensitivity,
                onCheckedChange = { onTogglePressure() }
            )
            SettingToggleRow(
                title = stringResource(R.string.setting_smoothing),
                subtitle = stringResource(R.string.setting_smoothing_desc),
                checked = settings.curveSmoothing,
                onCheckedChange = { onToggleSmoothing() }
            )
            SettingToggleRow(
                title = stringResource(R.string.setting_hover_cursor),
                subtitle = stringResource(R.string.setting_hover_cursor_desc),
                checked = settings.hoverCursor,
                onCheckedChange = { onToggleHover() }
            )
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            SettingToggleRow(
                title = stringResource(R.string.setting_stage_frame),
                subtitle = stringResource(R.string.setting_stage_frame_desc),
                checked = settings.showStageFrame,
                onCheckedChange = { onToggleStageFrame() }
            )
            SettingToggleRow(
                title = stringResource(R.string.setting_keep_screen_on),
                subtitle = stringResource(R.string.setting_keep_screen_on_desc),
                checked = settings.keepScreenOn,
                onCheckedChange = { onToggleKeepAwake() }
            )
            SettingToggleRow(
                title = stringResource(R.string.setting_show_timer),
                subtitle = stringResource(R.string.setting_show_timer_desc),
                checked = settings.showTimer,
                onCheckedChange = { onToggleTimer() }
            )

            Spacer(Modifier.height(8.dp))
            Text(
                text = "Pro tip: Hold your stylus side button (or flip an EMR pen) to erase instantly. Use two fingers anytime to pinch-zoom & pan.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 10.dp)
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SheetActionTile(
    icon: ImageVector,
    accent: Color,
    title: String,
    subtitle: String,
    tag: String,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
            .clickable(onClick = onClick)
            .padding(14.dp)
            .testTag(tag)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.16f))
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// ---- 5. Text / Formula Label Dialog with Quick Math Symbol Strip ----

@Composable
fun TextElementEditorDialog(
    state: TextDialogState,
    quickColors: List<Long>,
    onDismiss: () -> Unit,
    onConfirm: (text: String, fontSize: Float, colorArgb: Long, bold: Boolean, mono: Boolean) -> Unit
) {
    var text by remember(state) { mutableStateOf(state.initialText) }
    var fontSize by remember(state) { mutableFloatStateOf(state.fontSize) }
    var colorArgb by remember(state) { mutableLongStateOf(state.colorArgb) }
    var bold by remember(state) { mutableStateOf(state.bold) }
    var mono by remember(state) { mutableStateOf(state.mono) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("text_editor_dialog")
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(20.dp)
            ) {
                Text(stringResource(R.string.text_editor_title), style = MaterialTheme.typography.titleLarge)

                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = { Text(stringResource(R.string.text_editor_hint)) },
                    minLines = 2,
                    maxLines = 5,
                    shape = RoundedCornerShape(16.dp),
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        fontFamily = if (mono) JetBrainsMono else MaterialTheme.typography.bodyLarge.fontFamily,
                        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("text_editor_input")
                )

                // Quick Math & Science Symbol insertion bar
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    QuickMathSymbols.forEach { sym ->
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .clickable { text += sym }
                        ) {
                            Text(
                                text = sym,
                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                // Colors + Bold/Mono toggles
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState())
                    ) {
                        quickColors.forEach { c ->
                            ColorDotSwatch(
                                colorArgb = c,
                                selected = colorArgb == c,
                                sizeDp = 24,
                                onClick = { colorArgb = c }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StyleToggleChip(Icons.Rounded.FormatBold, "Bold", bold) { bold = !bold }
                        StyleToggleChip(Icons.Rounded.Code, "Monospace", mono) { mono = !mono }
                    }
                }

                LabeledSlider(
                    label = "Font Size",
                    valueLabel = "${fontSize.roundToInt()} pt",
                    value = fontSize,
                    range = 22f..104f,
                    onValueChange = { fontSize = it }
                )

                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (state.editingId != null) {
                        TextButton(
                            onClick = { onConfirm("", fontSize, colorArgb, bold, mono) },
                            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                        ) {
                            Text(stringResource(R.string.action_delete))
                        }
                        Spacer(Modifier.weight(1f))
                    }
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { onConfirm(text, fontSize, colorArgb, bold, mono) },
                        modifier = Modifier.testTag("text_editor_done")
                    ) {
                        Text(stringResource(R.string.action_done))
                    }
                }
            }
        }
    }
}

@Composable
private fun StyleToggleChip(
    icon: ImageVector,
    description: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                else MaterialTheme.colorScheme.surfaceVariant
            )
            .clickable(onClick = onClick)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(18.dp)
        )
    }
}

// ---- 6. Import / Export Progress Modal ----

@Composable
fun BusyProgressDialog(progress: ImportProgress) {
    Dialog(onDismissRequest = {}) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 10.dp
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp)
            ) {
                Text(progress.label, style = MaterialTheme.typography.titleMedium)
                if (progress.total > 0) {
                    LinearProgressIndicator(
                        progress = { (progress.current.toFloat() / progress.total.toFloat()).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape)
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape)
                    )
                }
            }
        }
    }
}
