package com.example.ui

import android.app.Activity
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.model.ActivePopover
import com.example.model.ActiveSheet
import com.example.model.DrawingTool
import com.example.ui.canvas.WhiteboardCanvas
import com.example.ui.components.BoardsLibrarySheet
import com.example.ui.components.BusyProgressDialog
import com.example.ui.components.ColorStudioPopover
import com.example.ui.components.EraserSettingsPopover
import com.example.ui.components.ExportSheet
import com.example.ui.components.FloatingBottomDock
import com.example.ui.components.FloatingTopBar
import com.example.ui.components.HighlighterSettingsPopover
import com.example.ui.components.ImportStudioSheet
import com.example.ui.components.LaserSettingsPopover
import com.example.ui.components.PenSettingsPopover
import com.example.ui.components.SettingsSheet
import com.example.ui.components.ShapeSettingsPopover
import com.example.ui.components.SlideTraySheet
import com.example.ui.components.SurfaceAndGridPopover
import com.example.ui.components.TextElementEditorDialog
import com.example.ui.theme.LocalChromeColors
import com.example.ui.theme.SlateBoardTheme
import com.example.viewmodel.WhiteboardEvent
import com.example.viewmodel.WhiteboardViewModel

@Composable
fun WhiteboardScreen(
    viewModel: WhiteboardViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    val darkChrome = state.effectiveSurface.isDark

    // Keep screen awake during live YouTube class screen shares
    DisposableEffect(state.settings.keepScreenOn, context) {
        val window = (context as? Activity)?.window
        if (state.settings.keepScreenOn) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    // Match system status & nav bar icon contrast cleanly to active canvas surface
    LaunchedEffect(darkChrome, context) {
        val window = (context as? Activity)?.window ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.isAppearanceLightStatusBars = !darkChrome
        controller.isAppearanceLightNavigationBars = !darkChrome
    }

    // One-shot snackbars & Android share intents
    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is WhiteboardEvent.Snackbar -> snackbarHostState.showSnackbar(event.message)
                is WhiteboardEvent.ShareIntent -> runCatching { context.startActivity(event.intent) }
            }
        }
    }

    // Zero-permission native document & photo pickers (Google Play compliant)
    val documentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importDocumentUri(uri)
    }

    val multiImageSlidesPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 40)
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.importImagesAsSlides(uris)
    }

    val singleOverlayImagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.importImageAsOverlay(uri)
    }

    // Back gesture gracefully dismisses active popovers, sheets, text dialog, or focus mode
    BackHandler(
        enabled = state.activePopover != ActivePopover.NONE ||
            state.activeSheet != ActiveSheet.NONE ||
            state.textDialog != null ||
            state.focusMode ||
            state.selectedObject != null
    ) {
        when {
            state.textDialog != null -> viewModel.dismissTextDialog()
            state.activePopover != ActivePopover.NONE -> viewModel.dismissPopovers()
            state.activeSheet != ActiveSheet.NONE -> viewModel.dismissSheet()
            state.selectedObject != null -> viewModel.selectObject(null)
            state.focusMode -> viewModel.toggleFocusMode()
        }
    }

    SlateBoardTheme(darkChrome = darkChrome) {
        val chrome = LocalChromeColors.current

        BoxWithConstraints(
            modifier = modifier
                .fillMaxSize()
                .background(Color(state.effectiveSurface.outerSurroundArgb))
                .focusable()
                .onKeyEvent { keyEvent ->
                    if (keyEvent.type == KeyEventType.KeyDown) {
                        when (keyEvent.key) {
                            Key.DirectionRight, Key.PageDown -> {
                                viewModel.nextSlide()
                                true
                            }

                            Key.DirectionLeft, Key.PageUp -> {
                                viewModel.prevSlide()
                                true
                            }

                            else -> false
                        }
                    } else false
                }
        ) {
            val isCompact = maxWidth < 600.dp
            val isExpanded = maxWidth >= 840.dp

            val activeSlide = state.activeSlide
            if (state.isLoading || activeSlide == null) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            } else {
                // Full-bleed edge-to-edge low-latency stylus canvas
                WhiteboardCanvas(
                    slide = activeSlide,
                    defaultSurface = state.defaultSurface,
                    defaultGrid = state.defaultGrid,
                    activeTool = state.activeTool,
                    activeBrush = state.activeBrush,
                    eraserRadius = state.eraserRadius,
                    activeShapeType = state.activeShapeType,
                    shapeFilled = state.shapeFilled,
                    settings = state.settings,
                    selectedObject = state.selectedObject,
                    zoomResetToken = state.zoomResetToken,
                    onDismissPopovers = viewModel::dismissPopovers,
                    onCommitStroke = viewModel::commitStroke,
                    onCommitShape = viewModel::commitShape,
                    onBeginErase = viewModel::beginEraseSession,
                    onEraseAt = viewModel::eraseAt,
                    onEndErase = viewModel::endEraseSession,
                    onTapAddText = viewModel::openNewTextDialog,
                    onEditText = viewModel::openEditTextDialog,
                    onSelectObject = viewModel::selectObject,
                    onBeginObjectTransform = viewModel::beginObjectTransform,
                    onUpdateImageOverlay = viewModel::updateImageOverlayLive,
                    onUpdateTextPosition = viewModel::updateTextPositionLive,
                    onUpdateShape = viewModel::updateShapeLive,
                    onToggleLockImage = viewModel::toggleLockSelectedImage,
                    onDuplicateSelected = viewModel::duplicateSelectedObject,
                    onDeleteSelected = viewModel::deleteSelectedObject,
                    onZoomChanged = viewModel::onZoomChanged,
                    modifier = Modifier.fillMaxSize()
                )

                // Top minimalist floating bar (collapses cleanly in Live Focus Mode)
                AnimatedVisibility(
                    visible = !state.focusMode,
                    enter = fadeIn() + slideInVertically { -it / 2 },
                    exit = fadeOut() + slideOutVertically { -it / 2 },
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                ) {
                    FloatingTopBar(
                        boardTitle = state.boardTitle,
                        isCompact = isCompact,
                        isExpanded = isExpanded,
                        canUndo = state.canUndo,
                        canRedo = state.canRedo,
                        palmRejection = state.settings.palmRejection,
                        zoomScale = state.zoomScale,
                        showTimer = state.settings.showTimer,
                        timerRunning = state.timerRunning,
                        timerSeconds = state.timerElapsedSeconds,
                        onOpenBoards = { viewModel.openSheet(ActiveSheet.BOARDS) },
                        onUndo = viewModel::undo,
                        onRedo = viewModel::redo,
                        onTogglePalmRejection = viewModel::togglePalmRejection,
                        onResetZoom = viewModel::requestResetZoom,
                        onToggleTimer = viewModel::toggleTimerRunning,
                        onResetTimer = viewModel::resetTimer,
                        onOpenBackground = { viewModel.togglePopover(ActivePopover.SURFACE_GRID) },
                        onOpenImport = { viewModel.openSheet(ActiveSheet.IMPORT) },
                        onOpenExport = { viewModel.openSheet(ActiveSheet.EXPORT) },
                        onOpenSettings = { viewModel.openSheet(ActiveSheet.SETTINGS) },
                        onToggleFocusMode = viewModel::toggleFocusMode
                    )
                }

                // Surface & Grid popover anchored cleanly below top-right controls
                AnimatedVisibility(
                    visible = !state.focusMode && state.activePopover == ActivePopover.SURFACE_GRID,
                    enter = fadeIn() + scaleIn(initialScale = 0.94f, animationSpec = spring(stiffness = Spring.StiffnessMedium)),
                    exit = fadeOut() + scaleOut(targetScale = 0.94f),
                    modifier = Modifier
                        .align(if (isCompact) Alignment.TopCenter else Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(top = 68.dp, start = 16.dp, end = 16.dp)
                ) {
                    SurfaceAndGridPopover(
                        currentSurface = state.effectiveSurface,
                        currentGrid = state.effectiveGrid,
                        onSelectSurface = viewModel::setSlideSurface,
                        onSelectGrid = viewModel::setSlideGrid
                    )
                }

                // Bottom-dock tool & color studio popovers anchored cleanly right above the round-icon dock
                AnimatedVisibility(
                    visible = !state.focusMode &&
                        state.activePopover != ActivePopover.NONE &&
                        state.activePopover != ActivePopover.SURFACE_GRID,
                    enter = fadeIn() + scaleIn(initialScale = 0.93f, animationSpec = spring(stiffness = Spring.StiffnessMedium)),
                    exit = fadeOut() + scaleOut(targetScale = 0.93f),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 86.dp, start = 14.dp, end = 14.dp)
                ) {
                    when (state.activePopover) {
                        ActivePopover.PEN_SETTINGS -> PenSettingsPopover(
                            activePen = state.lastPenTool,
                            strokeWidth = state.brushConfigs[state.lastPenTool]?.width ?: 6.5f,
                            alpha = state.brushConfigs[state.lastPenTool]?.alpha ?: 1f,
                            colorArgb = state.brushConfigs[state.lastPenTool]?.colorArgb ?: state.activeColorArgb,
                            onSelectPenSubtype = viewModel::selectPenSubtype,
                            onChangeWidth = viewModel::setActiveWidth,
                            onChangeAlpha = viewModel::setActiveAlpha
                        )

                        ActivePopover.HIGHLIGHTER_SETTINGS -> HighlighterSettingsPopover(
                            width = state.brushConfigs[DrawingTool.HIGHLIGHTER]?.width ?: 36f,
                            colorArgb = state.brushConfigs[DrawingTool.HIGHLIGHTER]?.colorArgb ?: 0xFFFDE047,
                            alpha = state.brushConfigs[DrawingTool.HIGHLIGHTER]?.alpha ?: 0.95f,
                            onSelectColor = viewModel::setActiveColor,
                            onChangeWidth = viewModel::setActiveWidth,
                            onChangeAlpha = viewModel::setActiveAlpha
                        )

                        ActivePopover.ERASER_SETTINGS -> EraserSettingsPopover(
                            mode = state.eraserMode,
                            radius = state.eraserRadius,
                            onSelectMode = viewModel::setEraserMode,
                            onChangeRadius = viewModel::setActiveWidth,
                            onClearSlideInk = viewModel::clearInkOnActiveSlide
                        )

                        ActivePopover.SHAPE_SETTINGS -> ShapeSettingsPopover(
                            activeShape = state.activeShapeType,
                            filled = state.shapeFilled,
                            strokeWidth = state.brushConfigs[DrawingTool.SHAPE]?.width ?: 5.5f,
                            colorArgb = state.brushConfigs[DrawingTool.SHAPE]?.colorArgb ?: state.activeColorArgb,
                            onSelectShape = viewModel::setShapeType,
                            onToggleFilled = viewModel::toggleShapeFilled,
                            onChangeWidth = viewModel::setActiveWidth
                        )

                        ActivePopover.LASER_SETTINGS -> LaserSettingsPopover(
                            colorArgb = state.brushConfigs[DrawingTool.LASER]?.colorArgb ?: 0xFFFF3B30,
                            size = state.brushConfigs[DrawingTool.LASER]?.width ?: 14f,
                            onSelectColor = viewModel::setActiveColor,
                            onChangeSize = viewModel::setActiveWidth
                        )

                        ActivePopover.COLOR_STUDIO -> ColorStudioPopover(
                            currentColorArgb = state.activeColorArgb,
                            currentAlpha = state.activeBrush.alpha,
                            savedColors = state.settings.savedColors,
                            onSelectColor = viewModel::setActiveColor,
                            onChangeAlpha = viewModel::setActiveAlpha,
                            onPinColor = viewModel::pinColorToSaved
                        )

                        else -> Unit
                    }
                }

                // Bottom hero round-icon floating dock (respects system gesture / 3-button nav bar!)
                AnimatedVisibility(
                    visible = !state.focusMode,
                    enter = fadeIn() + slideInVertically { it / 2 },
                    exit = fadeOut() + slideOutVertically { it / 2 },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                ) {
                    FloatingBottomDock(
                        activeTool = state.activeTool,
                        lastPenTool = state.lastPenTool,
                        activeColorArgb = state.activeColorArgb,
                        activeStrokeWidth = if (state.activeTool == DrawingTool.ERASER) {
                            state.eraserRadius
                        } else {
                            state.activeBrush.width
                        },
                        quickColors = state.quickPalette,
                        slideIndex = state.activeSlideIndex,
                        slideCount = state.slides.size,
                        isCompact = isCompact,
                        isExpanded = isExpanded,
                        onSelectTool = viewModel::selectTool,
                        onSelectColor = viewModel::setActiveColor,
                        onOpenColorStudio = { viewModel.togglePopover(ActivePopover.COLOR_STUDIO) },
                        onOpenStrokeSettings = {
                            val pop = when (state.activeTool) {
                                DrawingTool.HIGHLIGHTER -> ActivePopover.HIGHLIGHTER_SETTINGS
                                DrawingTool.ERASER -> ActivePopover.ERASER_SETTINGS
                                DrawingTool.SHAPE -> ActivePopover.SHAPE_SETTINGS
                                DrawingTool.LASER -> ActivePopover.LASER_SETTINGS
                                else -> ActivePopover.PEN_SETTINGS
                            }
                            viewModel.togglePopover(pop)
                        },
                        onOpenImport = { viewModel.openSheet(ActiveSheet.IMPORT) },
                        onPrevSlide = viewModel::prevSlide,
                        onNextSlide = viewModel::nextSlide,
                        onOpenSlideTray = { viewModel.openSheet(ActiveSheet.SLIDE_TRAY) },
                        onAddSlide = { viewModel.addBlankSlide(insertAfterActive = true) }
                    )
                }

                // Ultra-subtle corner restore pill in Clean Live Broadcast Mode
                AnimatedVisibility(
                    visible = state.focusMode,
                    enter = fadeIn() + scaleIn(),
                    exit = fadeOut() + scaleOut(),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(14.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(48.dp)
                            .shadow(8.dp, CircleShape)
                            .clip(CircleShape)
                            .background(chrome.pillBackground.copy(alpha = 0.72f))
                            .border(1.dp, chrome.dockBorder, CircleShape)
                            .clickable(onClick = viewModel::toggleFocusMode)
                            .testTag("restore_chrome_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Visibility,
                            contentDescription = stringResource(R.string.cd_show_tools),
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                // Floating Snackbar Host (positioned neatly above bottom dock)
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = if (state.focusMode) 20.dp else 84.dp, start = 20.dp, end = 20.dp)
                ) { data ->
                    Snackbar(
                        snackbarData = data,
                        shape = RoundedCornerShape(18.dp),
                        containerColor = MaterialTheme.colorScheme.inverseSurface,
                        contentColor = MaterialTheme.colorScheme.inverseOnSurface
                    )
                }

                // Modal Sheets
                when (state.activeSheet) {
                    ActiveSheet.SLIDE_TRAY -> SlideTraySheet(
                        slides = state.slides,
                        activeIndex = state.activeSlideIndex,
                        defaultSurface = state.defaultSurface,
                        defaultGrid = state.defaultGrid,
                        onDismiss = viewModel::dismissSheet,
                        onSelectSlide = viewModel::goToSlide,
                        onAddBlankSlide = { viewModel.addBlankSlide(insertAfterActive = true) },
                        onOpenImport = { viewModel.openSheet(ActiveSheet.IMPORT) },
                        onDuplicateSlide = viewModel::duplicateSlide,
                        onClearSlideInk = viewModel::clearInkOnSlide,
                        onMoveSlide = viewModel::moveSlide,
                        onDeleteSlide = viewModel::deleteSlide
                    )

                    ActiveSheet.BOARDS -> BoardsLibrarySheet(
                        boards = state.boards,
                        activeBoardId = state.boardId,
                        onDismiss = viewModel::dismissSheet,
                        onSelectBoard = viewModel::switchBoard,
                        onCreateBoard = viewModel::createNewBoard,
                        onRenameBoard = viewModel::renameBoard,
                        onDuplicateBoard = viewModel::duplicateBoard,
                        onDeleteBoard = viewModel::deleteBoard
                    )

                    ActiveSheet.IMPORT -> ImportStudioSheet(
                        onDismiss = viewModel::dismissSheet,
                        onPickPptxOrPdf = {
                            documentPicker.launch(
                                arrayOf(
                                    "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                                    "application/vnd.ms-powerpoint",
                                    "application/pdf",
                                    "image/*"
                                )
                            )
                        },
                        onPickImagesAsSlides = {
                            multiImageSlidesPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onPickImageOverlay = {
                            singleOverlayImagePicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onLoadSampleDeck = viewModel::loadSampleLessonDeck
                    )

                    ActiveSheet.EXPORT -> ExportSheet(
                        slideCount = state.slides.size,
                        activeSlideNumber = state.activeSlideIndex + 1,
                        onDismiss = viewModel::dismissSheet,
                        onSavePng = { viewModel.exportCurrentSlidePng(share = false) },
                        onSharePng = { viewModel.exportCurrentSlidePng(share = true) },
                        onSavePdf = { viewModel.exportDeckPdf(share = false) },
                        onSharePdf = { viewModel.exportDeckPdf(share = true) }
                    )

                    ActiveSheet.SETTINGS -> SettingsSheet(
                        settings = state.settings,
                        showExportShortcut = isCompact,
                        onDismiss = viewModel::dismissSheet,
                        onTogglePalm = viewModel::togglePalmRejection,
                        onTogglePressure = viewModel::togglePressureSensitivity,
                        onToggleSmoothing = viewModel::toggleCurveSmoothing,
                        onToggleHover = viewModel::toggleHoverCursor,
                        onToggleKeepAwake = viewModel::toggleKeepScreenOn,
                        onToggleTimer = viewModel::toggleShowTimer,
                        onToggleStageFrame = viewModel::toggleStageFrame,
                        onOpenExport = { viewModel.openSheet(ActiveSheet.EXPORT) }
                    )

                    ActiveSheet.NONE -> Unit
                }

                // Text / Equation label editor dialog
                state.textDialog?.let { dlg ->
                    TextElementEditorDialog(
                        state = dlg,
                        quickColors = state.quickPalette,
                        onDismiss = viewModel::dismissTextDialog,
                        onConfirm = viewModel::saveTextElement
                    )
                }

                // Import / Export progress dialog
                state.importProgress?.let { prog ->
                    BusyProgressDialog(progress = prog)
                }
            }
        }
    }
}
