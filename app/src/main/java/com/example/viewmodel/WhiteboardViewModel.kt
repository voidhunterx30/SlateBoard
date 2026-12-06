package com.example.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.BoardRepository
import com.example.data.LoadedBoard
import com.example.data.SettingsStore
import com.example.data.SlateDatabase
import com.example.engine.HitTestUtils
import com.example.media.ImportResult
import com.example.media.ImportedSlideItem
import com.example.media.SlideExporter
import com.example.media.SlideImporter
import com.example.model.ActivePopover
import com.example.model.ActiveSheet
import com.example.model.BoardSummary
import com.example.model.CanvasSurface
import com.example.model.DrawingTool
import com.example.model.EraserMode
import com.example.model.GridPattern
import com.example.model.ImageOverlay
import com.example.model.ImportProgress
import com.example.model.InkStroke
import com.example.model.SelectedObject
import com.example.model.ShapeElement
import com.example.model.ShapeType
import com.example.model.SlideContent
import com.example.model.SlideSnapshot
import com.example.model.StudioSettings
import com.example.model.TextElement
import com.example.model.ToolBrushConfig
import com.example.ui.theme.QuickColorsForDarkBoard
import com.example.ui.theme.QuickColorsForLightBoard
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class TextDialogState(
    val editingId: String? = null,
    val stageX: Float = 960f,
    val stageY: Float = 540f,
    val initialText: String = "",
    val fontSize: Float = 46f,
    val colorArgb: Long = 0xFF111827,
    val bold: Boolean = false,
    val mono: Boolean = false
)

data class WhiteboardUiState(
    val isLoading: Boolean = true,
    val boardId: String = "",
    val boardTitle: String = "Live Session 1",
    val defaultSurface: CanvasSurface = CanvasSurface.PURE_PAPER,
    val defaultGrid: GridPattern = GridPattern.DOTS,
    val slides: List<SlideContent> = emptyList(),
    val activeSlideIndex: Int = 0,
    val boards: List<BoardSummary> = emptyList(),

    // Tools & brush state
    val activeTool: DrawingTool = DrawingTool.FOUNTAIN_PEN,
    val lastPenTool: DrawingTool = DrawingTool.FOUNTAIN_PEN,
    val eraserMode: EraserMode = EraserMode.STROKE,
    val eraserRadius: Float = 26f,
    val activeShapeType: ShapeType = ShapeType.ARROW,
    val shapeFilled: Boolean = false,
    val brushConfigs: Map<DrawingTool, ToolBrushConfig> = defaultBrushConfigs(),

    // Viewport & Selection
    val zoomScale: Float = 1f,
    val zoomResetToken: Int = 0,
    val selectedObject: SelectedObject? = null,

    // Chrome & overlays
    val activePopover: ActivePopover = ActivePopover.NONE,
    val activeSheet: ActiveSheet = ActiveSheet.NONE,
    val focusMode: Boolean = false,
    val textDialog: TextDialogState? = null,
    val importProgress: ImportProgress? = null,

    // Undo / Redo availability for active slide
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,

    // Live class stopwatch
    val timerRunning: Boolean = false,
    val timerElapsedSeconds: Long = 0L,

    // Persisted studio preferences
    val settings: StudioSettings = StudioSettings()
) {
    val activeSlide: SlideContent?
        get() = slides.getOrNull(activeSlideIndex)

    val effectiveSurface: CanvasSurface
        get() = activeSlide?.effectiveSurface(defaultSurface) ?: defaultSurface

    val effectiveGrid: GridPattern
        get() = activeSlide?.effectiveGrid(defaultGrid) ?: defaultGrid

    val activeBrush: ToolBrushConfig
        get() = brushConfigs[activeTool]
            ?: brushConfigs[lastPenTool]
            ?: ToolBrushConfig(0xFF111827, 6f, 1f)

    val activeColorArgb: Long
        get() = when (activeTool) {
            DrawingTool.ERASER, DrawingTool.SELECT -> brushConfigs[lastPenTool]?.colorArgb ?: 0xFF111827
            else -> activeBrush.colorArgb
        }

    val quickPalette: List<Long>
        get() = if (effectiveSurface.isDark) QuickColorsForDarkBoard else QuickColorsForLightBoard

    companion object {
        fun defaultBrushConfigs(): Map<DrawingTool, ToolBrushConfig> = mapOf(
            DrawingTool.FOUNTAIN_PEN to ToolBrushConfig(0xFF111827, 6.5f, 1f),
            DrawingTool.BALLPOINT_PEN to ToolBrushConfig(0xFF111827, 4.5f, 1f),
            DrawingTool.CHALK_PEN to ToolBrushConfig(0xFF2563EB, 10f, 0.95f),
            DrawingTool.HIGHLIGHTER to ToolBrushConfig(0xFFFDE047, 36f, 0.95f),
            DrawingTool.SHAPE to ToolBrushConfig(0xFF2563EB, 5.5f, 1f),
            DrawingTool.TEXT to ToolBrushConfig(0xFF111827, 46f, 1f),
            DrawingTool.LASER to ToolBrushConfig(0xFFFF3B30, 14f, 1f),
        )
    }
}

sealed class WhiteboardEvent {
    data class Snackbar(val message: String) : WhiteboardEvent()
    data class ShareIntent(val intent: Intent) : WhiteboardEvent()
}

class WhiteboardViewModel(application: Application) : AndroidViewModel(application) {

    private val database = SlateDatabase.getInstance(application)
    private val repository = BoardRepository(application, database.boardDao())
    private val settingsStore = SettingsStore(application)
    private val importer = SlideImporter(application)
    private val exporter = SlideExporter(application)

    private val _uiState = MutableStateFlow(WhiteboardUiState())
    val uiState: StateFlow<WhiteboardUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<WhiteboardEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<WhiteboardEvent> = _events.asSharedFlow()

    private val undoStacks = mutableMapOf<String, ArrayDeque<SlideSnapshot>>()
    private val redoStacks = mutableMapOf<String, ArrayDeque<SlideSnapshot>>()
    private val maxHistoryPerSlide = 60

    private var saveSlideJob: Job? = null
    private var timerJob: Job? = null
    private var eraseSessionCaptured = false

    init {
        viewModelScope.launch {
            settingsStore.settingsFlow.collect { settings ->
                _uiState.update { it.copy(settings = settings) }
            }
        }
        viewModelScope.launch {
            repository.observeBoards().collect { list ->
                _uiState.update { it.copy(boards = list) }
            }
        }
        viewModelScope.launch {
            val lastId = settingsStore.getLastBoardId()
            var loaded = repository.loadOrCreateInitialBoard(lastId)
            val needsLightMigration = settingsStore.consumeNeedsLightDefaultMigration()
            if (needsLightMigration &&
                loaded.defaultSurface == CanvasSurface.STUDIO_CHALK &&
                loaded.slides.size == 1 &&
                loaded.slides[0].isEmpty &&
                loaded.slides[0].surfaceOverride == null
            ) {
                repository.updateBoardStyle(loaded.id, CanvasSurface.PURE_PAPER, loaded.defaultGrid)
                loaded = loaded.copy(defaultSurface = CanvasSurface.PURE_PAPER)
            }
            applyLoadedBoard(loaded)
        }
    }

    private fun applyLoadedBoard(loaded: LoadedBoard) {
        undoStacks.clear()
        redoStacks.clear()
        val activeSurface = loaded.slides.getOrNull(loaded.activeSlideIndex)
            ?.effectiveSurface(loaded.defaultSurface)
            ?: loaded.defaultSurface

        _uiState.update { prev ->
            val adjustedConfigs = adaptPenColorForSurface(prev.brushConfigs, activeSurface)
            prev.copy(
                isLoading = false,
                boardId = loaded.id,
                boardTitle = loaded.title,
                defaultSurface = loaded.defaultSurface,
                defaultGrid = loaded.defaultGrid,
                slides = loaded.slides,
                activeSlideIndex = loaded.activeSlideIndex.coerceIn(0, loaded.slides.lastIndex.coerceAtLeast(0)),
                brushConfigs = adjustedConfigs,
                selectedObject = null,
                canUndo = false,
                canRedo = false,
                zoomResetToken = prev.zoomResetToken + 1
            )
        }
        viewModelScope.launch { settingsStore.setLastBoardId(loaded.id) }
    }

    private fun adaptPenColorForSurface(
        configs: Map<DrawingTool, ToolBrushConfig>,
        surface: CanvasSurface
    ): Map<DrawingTool, ToolBrushConfig> {
        val next = configs.toMutableMap()
        listOf(DrawingTool.FOUNTAIN_PEN, DrawingTool.BALLPOINT_PEN, DrawingTool.TEXT).forEach { tool ->
            val cfg = next[tool] ?: return@forEach
            if (!surface.isDark && (cfg.colorArgb == 0xFFF8FAFC || cfg.colorArgb == 0xFFFFFFFF)) {
                next[tool] = cfg.copy(colorArgb = 0xFF111827)
            } else if (surface.isDark && (cfg.colorArgb == 0xFF111827 || cfg.colorArgb == 0xFF09090B)) {
                next[tool] = cfg.copy(colorArgb = 0xFFF8FAFC)
            }
        }
        return next
    }

    // ---- Tool & Color Selection ----

    fun selectTool(tool: DrawingTool) {
        _uiState.update { state ->
            val alreadyActive = state.activeTool == tool ||
                (tool.isPenFamily() && state.activeTool.isPenFamily() && tool == state.lastPenTool)
            val popover = if (alreadyActive) {
                togglePopoverForTool(state.activePopover, tool)
            } else {
                ActivePopover.NONE
            }
            val nextLastPen = if (tool.isPenFamily()) tool else state.lastPenTool
            state.copy(
                activeTool = tool,
                lastPenTool = nextLastPen,
                activePopover = popover,
                selectedObject = if (tool == DrawingTool.SELECT) state.selectedObject else null
            )
        }
    }

    fun selectPenSubtype(penTool: DrawingTool) {
        if (!penTool.isPenFamily()) return
        _uiState.update { state ->
            state.copy(activeTool = penTool, lastPenTool = penTool)
        }
    }

    private fun togglePopoverForTool(current: ActivePopover, tool: DrawingTool): ActivePopover {
        val target = when {
            tool.isPenFamily() -> ActivePopover.PEN_SETTINGS
            tool == DrawingTool.HIGHLIGHTER -> ActivePopover.HIGHLIGHTER_SETTINGS
            tool == DrawingTool.ERASER -> ActivePopover.ERASER_SETTINGS
            tool == DrawingTool.SHAPE -> ActivePopover.SHAPE_SETTINGS
            tool == DrawingTool.LASER -> ActivePopover.LASER_SETTINGS
            else -> ActivePopover.NONE
        }
        return if (current == target) ActivePopover.NONE else target
    }

    fun togglePopover(popover: ActivePopover) {
        _uiState.update { state ->
            state.copy(
                activePopover = if (state.activePopover == popover) ActivePopover.NONE else popover,
                activeSheet = ActiveSheet.NONE
            )
        }
    }

    fun dismissPopovers() {
        _uiState.update { it.copy(activePopover = ActivePopover.NONE) }
    }

    fun openSheet(sheet: ActiveSheet) {
        _uiState.update { state ->
            state.copy(
                activeSheet = if (state.activeSheet == sheet) ActiveSheet.NONE else sheet,
                activePopover = ActivePopover.NONE
            )
        }
    }

    fun dismissSheet() {
        _uiState.update { it.copy(activeSheet = ActiveSheet.NONE) }
    }

    fun toggleFocusMode() {
        _uiState.update { state ->
            state.copy(
                focusMode = !state.focusMode,
                activePopover = ActivePopover.NONE,
                activeSheet = ActiveSheet.NONE,
                selectedObject = null
            )
        }
    }

    fun setActiveColor(colorArgb: Long) {
        _uiState.update { state ->
            val targetTool = when (state.activeTool) {
                DrawingTool.ERASER, DrawingTool.SELECT -> state.lastPenTool
                else -> state.activeTool
            }
            val updated = state.brushConfigs.toMutableMap()
            val prev = updated[targetTool] ?: ToolBrushConfig(colorArgb, 6f, 1f)
            updated[targetTool] = prev.copy(colorArgb = colorArgb)
            // Keep sibling fountain/ballpoint pen color synced for effortless switching
            if (targetTool == DrawingTool.FOUNTAIN_PEN || targetTool == DrawingTool.BALLPOINT_PEN) {
                updated[DrawingTool.FOUNTAIN_PEN] =
                    (updated[DrawingTool.FOUNTAIN_PEN] ?: prev).copy(colorArgb = colorArgb)
                updated[DrawingTool.BALLPOINT_PEN] =
                    (updated[DrawingTool.BALLPOINT_PEN] ?: prev).copy(colorArgb = colorArgb)
            }
            val nextTool = if (state.activeTool == DrawingTool.ERASER || state.activeTool == DrawingTool.SELECT) {
                state.lastPenTool
            } else {
                state.activeTool
            }
            state.copy(brushConfigs = updated, activeTool = nextTool)
        }
    }

    fun setActiveWidth(width: Float) {
        _uiState.update { state ->
            val tool = state.activeTool
            if (tool == DrawingTool.ERASER) {
                state.copy(eraserRadius = width.coerceIn(10f, 80f))
            } else {
                val target = if (tool == DrawingTool.SELECT) state.lastPenTool else tool
                val updated = state.brushConfigs.toMutableMap()
                val prev = updated[target] ?: ToolBrushConfig(0xFFF8FAFC, width, 1f)
                updated[target] = prev.copy(width = width)
                state.copy(brushConfigs = updated)
            }
        }
    }

    fun setActiveAlpha(alpha: Float) {
        _uiState.update { state ->
            val target = when (state.activeTool) {
                DrawingTool.ERASER, DrawingTool.SELECT -> state.lastPenTool
                else -> state.activeTool
            }
            val updated = state.brushConfigs.toMutableMap()
            val prev = updated[target] ?: ToolBrushConfig(0xFFF8FAFC, 6f, 1f)
            updated[target] = prev.copy(alpha = alpha.coerceIn(0.12f, 1f))
            state.copy(brushConfigs = updated)
        }
    }

    fun pinColorToSaved(colorArgb: Long) {
        viewModelScope.launch {
            settingsStore.updateSettings { s ->
                val list = listOf(colorArgb) + s.savedColors.filterNot { it == colorArgb }
                s.copy(savedColors = list.take(12))
            }
        }
    }

    fun setEraserMode(mode: EraserMode) {
        _uiState.update { it.copy(eraserMode = mode, activeTool = DrawingTool.ERASER) }
    }

    fun setShapeType(type: ShapeType) {
        _uiState.update { it.copy(activeShapeType = type, activeTool = DrawingTool.SHAPE) }
    }

    fun toggleShapeFilled() {
        _uiState.update { it.copy(shapeFilled = !it.shapeFilled) }
    }

    // ---- Surface & Grid ----

    fun setSlideSurface(surface: CanvasSurface, applyToAll: Boolean = false) {
        val state = _uiState.value
        val active = state.activeSlide ?: return
        val adjustedConfigs = adaptPenColorForSurface(state.brushConfigs, surface)

        if (applyToAll) {
            val updatedSlides = state.slides.map { it.copy(surfaceOverride = null, revision = it.revision + 1) }
            _uiState.update {
                it.copy(
                    defaultSurface = surface,
                    slides = updatedSlides,
                    brushConfigs = adjustedConfigs
                )
            }
            viewModelScope.launch {
                repository.updateBoardStyle(state.boardId, surface, state.defaultGrid)
                repository.saveAllSlides(state.boardId, updatedSlides)
            }
        } else {
            val updated = active.copy(surfaceOverride = surface, revision = active.revision + 1)
            replaceActiveSlide(updated, recordHistory = false, persistImmediately = true)
            _uiState.update { it.copy(brushConfigs = adjustedConfigs) }
        }
    }

    fun setSlideGrid(grid: GridPattern, applyToAll: Boolean = false) {
        val state = _uiState.value
        val active = state.activeSlide ?: return
        if (applyToAll) {
            val updatedSlides = state.slides.map { it.copy(gridOverride = null, revision = it.revision + 1) }
            _uiState.update { it.copy(defaultGrid = grid, slides = updatedSlides) }
            viewModelScope.launch {
                repository.updateBoardStyle(state.boardId, state.defaultSurface, grid)
                repository.saveAllSlides(state.boardId, updatedSlides)
            }
        } else {
            val updated = active.copy(gridOverride = grid, revision = active.revision + 1)
            replaceActiveSlide(updated, recordHistory = false, persistImmediately = true)
        }
    }

    // ---- Drawing Mutations & Undo/Redo ----

    private fun pushUndoSnapshot(slide: SlideContent) {
        val stack = undoStacks.getOrPut(slide.id) { ArrayDeque() }
        stack.addLast(SlideSnapshot.from(slide))
        while (stack.size > maxHistoryPerSlide) stack.removeFirst()
        redoStacks[slide.id]?.clear()
    }

    private fun syncUndoFlags(slideId: String?) {
        val canU = slideId != null && (undoStacks[slideId]?.isNotEmpty() == true)
        val canR = slideId != null && (redoStacks[slideId]?.isNotEmpty() == true)
        _uiState.update { it.copy(canUndo = canU, canRedo = canR) }
    }

    private fun replaceActiveSlide(
        updated: SlideContent,
        recordHistory: Boolean,
        persistImmediately: Boolean = false
    ) {
        val state = _uiState.value
        val idx = state.activeSlideIndex
        val current = state.slides.getOrNull(idx) ?: return
        if (recordHistory) {
            pushUndoSnapshot(current)
        }
        val nextSlides = state.slides.toMutableList()
        nextSlides[idx] = updated
        _uiState.update {
            it.copy(
                slides = nextSlides,
                canUndo = undoStacks[updated.id]?.isNotEmpty() == true,
                canRedo = redoStacks[updated.id]?.isNotEmpty() == true
            )
        }
        scheduleSlideSave(updated, immediate = persistImmediately)
    }

    private fun scheduleSlideSave(slide: SlideContent, immediate: Boolean) {
        saveSlideJob?.cancel()
        saveSlideJob = viewModelScope.launch {
            if (!immediate) delay(380L)
            repository.saveSlide(slide)
        }
    }

    fun commitStroke(stroke: InkStroke) {
        val active = _uiState.value.activeSlide ?: return
        if (stroke.points.isEmpty()) return
        val updated = active.copy(
            strokes = active.strokes + stroke,
            revision = active.revision + 1
        )
        replaceActiveSlide(updated, recordHistory = true)
    }

    fun commitShape(shape: ShapeElement) {
        val active = _uiState.value.activeSlide ?: return
        val updated = active.copy(
            shapes = active.shapes + shape,
            revision = active.revision + 1
        )
        replaceActiveSlide(updated, recordHistory = true)
    }

    fun beginEraseSession() {
        eraseSessionCaptured = false
    }

    fun eraseAt(stageX: Float, stageY: Float, radius: Float = _uiState.value.eraserRadius) {
        val state = _uiState.value
        val active = state.activeSlide ?: return

        var changed = false
        val nextStrokes = if (state.eraserMode == EraserMode.STROKE) {
            active.strokes.filterNot { stroke ->
                val hit = HitTestUtils.hitTestStroke(stroke, stageX, stageY, radius)
                if (hit) changed = true
                hit
            }
        } else {
            val built = ArrayList<InkStroke>(active.strokes.size)
            for (stroke in active.strokes) {
                val (hit, pieces) = HitTestUtils.precisionEraseStroke(stroke, stageX, stageY, radius)
                if (hit) changed = true
                built.addAll(pieces)
            }
            built
        }

        val nextShapes = active.shapes.filterNot { shape ->
            val hit = HitTestUtils.hitTestShape(shape, stageX, stageY, radius)
            if (hit) changed = true
            hit
        }

        if (!changed) return

        if (!eraseSessionCaptured) {
            pushUndoSnapshot(active)
            eraseSessionCaptured = true
        }
        val updated = active.copy(
            strokes = nextStrokes,
            shapes = nextShapes,
            revision = active.revision + 1
        )
        replaceActiveSlide(updated, recordHistory = false)
    }

    fun endEraseSession() {
        eraseSessionCaptured = false
    }

    fun clearInkOnActiveSlide() {
        val active = _uiState.value.activeSlide ?: return
        if (active.strokes.isEmpty() && active.shapes.isEmpty() && active.texts.isEmpty()) return
        val updated = active.copy(
            strokes = emptyList(),
            shapes = emptyList(),
            texts = emptyList(),
            revision = active.revision + 1
        )
        replaceActiveSlide(updated, recordHistory = true, persistImmediately = true)
        _uiState.update { it.copy(activePopover = ActivePopover.NONE, selectedObject = null) }
        emitSnackbar("Slide ink cleared")
    }

    fun undo() {
        val state = _uiState.value
        val active = state.activeSlide ?: return
        val undoStack = undoStacks[active.id] ?: return
        if (undoStack.isEmpty()) return
        val prev = undoStack.removeLast()
        redoStacks.getOrPut(active.id) { ArrayDeque() }.addLast(SlideSnapshot.from(active))
        val restored = active.copy(
            strokes = prev.strokes,
            shapes = prev.shapes,
            texts = prev.texts,
            images = prev.images,
            revision = active.revision + 1
        )
        replaceActiveSlide(restored, recordHistory = false, persistImmediately = true)
        _uiState.update { it.copy(selectedObject = null) }
    }

    fun redo() {
        val state = _uiState.value
        val active = state.activeSlide ?: return
        val redoStack = redoStacks[active.id] ?: return
        if (redoStack.isEmpty()) return
        val next = redoStack.removeLast()
        undoStacks.getOrPut(active.id) { ArrayDeque() }.addLast(SlideSnapshot.from(active))
        val restored = active.copy(
            strokes = next.strokes,
            shapes = next.shapes,
            texts = next.texts,
            images = next.images,
            revision = active.revision + 1
        )
        replaceActiveSlide(restored, recordHistory = false, persistImmediately = true)
        _uiState.update { it.copy(selectedObject = null) }
    }

    // ---- Text Labels & Floating Image Manipulation ----

    fun openNewTextDialog(stageX: Float, stageY: Float) {
        val state = _uiState.value
        val cfg = state.brushConfigs[DrawingTool.TEXT] ?: ToolBrushConfig(state.activeColorArgb, 46f, 1f)
        _uiState.update {
            it.copy(
                activePopover = ActivePopover.NONE,
                textDialog = TextDialogState(
                    editingId = null,
                    stageX = stageX.coerceIn(40f, 1720f),
                    stageY = stageY.coerceIn(40f, 960f),
                    fontSize = cfg.width.coerceIn(24f, 96f),
                    colorArgb = cfg.colorArgb
                )
            )
        }
    }

    fun openEditTextDialog(textId: String) {
        val active = _uiState.value.activeSlide ?: return
        val target = active.texts.firstOrNull { it.id == textId } ?: return
        _uiState.update {
            it.copy(
                textDialog = TextDialogState(
                    editingId = target.id,
                    stageX = target.x,
                    stageY = target.y,
                    initialText = target.text,
                    fontSize = target.fontSize,
                    colorArgb = target.colorArgb,
                    bold = target.bold,
                    mono = target.mono
                )
            )
        }
    }

    fun dismissTextDialog() {
        _uiState.update { it.copy(textDialog = null) }
    }

    fun saveTextElement(
        text: String,
        fontSize: Float,
        colorArgb: Long,
        bold: Boolean,
        mono: Boolean
    ) {
        val dialog = _uiState.value.textDialog ?: return
        val active = _uiState.value.activeSlide ?: return
        val cleaned = text.trimEnd()
        val nextTexts = if (dialog.editingId != null) {
            if (cleaned.isBlank()) {
                active.texts.filterNot { it.id == dialog.editingId }
            } else {
                active.texts.map {
                    if (it.id == dialog.editingId) {
                        it.copy(text = cleaned, fontSize = fontSize, colorArgb = colorArgb, bold = bold, mono = mono)
                    } else it
                }
            }
        } else {
            if (cleaned.isBlank()) active.texts
            else active.texts + TextElement(
                text = cleaned,
                x = dialog.stageX,
                y = dialog.stageY,
                fontSize = fontSize,
                colorArgb = colorArgb,
                bold = bold,
                mono = mono
            )
        }
        val updatedConfigs = _uiState.value.brushConfigs.toMutableMap()
        updatedConfigs[DrawingTool.TEXT] = ToolBrushConfig(colorArgb, fontSize, 1f)
        _uiState.update { it.copy(textDialog = null, brushConfigs = updatedConfigs) }
        replaceActiveSlide(active.copy(texts = nextTexts, revision = active.revision + 1), recordHistory = true)
    }

    fun selectObject(selected: SelectedObject?) {
        _uiState.update { it.copy(selectedObject = selected) }
    }

    fun beginObjectTransform() {
        val active = _uiState.value.activeSlide ?: return
        pushUndoSnapshot(active)
    }

    fun updateImageOverlayLive(overlay: ImageOverlay) {
        val active = _uiState.value.activeSlide ?: return
        val next = active.images.map { if (it.id == overlay.id) overlay else it }
        replaceActiveSlide(active.copy(images = next, revision = active.revision + 1), recordHistory = false)
    }

    fun updateTextPositionLive(textId: String, newX: Float, newY: Float) {
        val active = _uiState.value.activeSlide ?: return
        val next = active.texts.map { if (it.id == textId) it.copy(x = newX, y = newY) else it }
        replaceActiveSlide(active.copy(texts = next, revision = active.revision + 1), recordHistory = false)
    }

    fun updateShapeLive(shape: ShapeElement) {
        val active = _uiState.value.activeSlide ?: return
        val next = active.shapes.map { if (it.id == shape.id) shape else it }
        replaceActiveSlide(active.copy(shapes = next, revision = active.revision + 1), recordHistory = false)
    }

    fun toggleLockSelectedImage() {
        val sel = _uiState.value.selectedObject as? SelectedObject.Image ?: return
        val active = _uiState.value.activeSlide ?: return
        val next = active.images.map { if (it.id == sel.id) it.copy(locked = !it.locked) else it }
        replaceActiveSlide(active.copy(images = next, revision = active.revision + 1), recordHistory = true)
    }

    fun duplicateSelectedObject() {
        val sel = _uiState.value.selectedObject ?: return
        val active = _uiState.value.activeSlide ?: return
        when (sel) {
            is SelectedObject.Image -> {
                val src = active.images.firstOrNull { it.id == sel.id } ?: return
                val copy = src.copy(
                    id = UUID.randomUUID().toString(),
                    centerX = src.centerX + 42f,
                    centerY = src.centerY + 42f,
                    locked = false
                )
                replaceActiveSlide(active.copy(images = active.images + copy, revision = active.revision + 1), recordHistory = true)
                _uiState.update { it.copy(selectedObject = SelectedObject.Image(copy.id)) }
            }

            is SelectedObject.Text -> {
                val src = active.texts.firstOrNull { it.id == sel.id } ?: return
                val copy = src.copy(
                    id = UUID.randomUUID().toString(),
                    x = src.x + 36f,
                    y = src.y + 44f
                )
                replaceActiveSlide(active.copy(texts = active.texts + copy, revision = active.revision + 1), recordHistory = true)
                _uiState.update { it.copy(selectedObject = SelectedObject.Text(copy.id)) }
            }

            is SelectedObject.Shape -> {
                val src = active.shapes.firstOrNull { it.id == sel.id } ?: return
                val copy = src.copy(
                    id = UUID.randomUUID().toString(),
                    startX = src.startX + 40f,
                    startY = src.startY + 40f,
                    endX = src.endX + 40f,
                    endY = src.endY + 40f
                )
                replaceActiveSlide(active.copy(shapes = active.shapes + copy, revision = active.revision + 1), recordHistory = true)
                _uiState.update { it.copy(selectedObject = SelectedObject.Shape(copy.id)) }
            }
        }
    }

    fun deleteSelectedObject() {
        val sel = _uiState.value.selectedObject ?: return
        val active = _uiState.value.activeSlide ?: return
        val updated = when (sel) {
            is SelectedObject.Image -> active.copy(images = active.images.filterNot { it.id == sel.id })
            is SelectedObject.Text -> active.copy(texts = active.texts.filterNot { it.id == sel.id })
            is SelectedObject.Shape -> active.copy(shapes = active.shapes.filterNot { it.id == sel.id })
        }.copy(revision = active.revision + 1)
        _uiState.update { it.copy(selectedObject = null) }
        replaceActiveSlide(updated, recordHistory = true, persistImmediately = true)
    }

    // ---- Viewport ----

    fun onZoomChanged(scale: Float) {
        _uiState.update { it.copy(zoomScale = scale) }
    }

    fun requestResetZoom() {
        _uiState.update { it.copy(zoomResetToken = it.zoomResetToken + 1, zoomScale = 1f) }
    }

    // ---- Slide Management ----

    fun goToSlide(index: Int) {
        val state = _uiState.value
        val target = index.coerceIn(0, state.slides.lastIndex.coerceAtLeast(0))
        if (target == state.activeSlideIndex) return
        val slide = state.slides[target]
        val surface = slide.effectiveSurface(state.defaultSurface)
        _uiState.update {
            it.copy(
                activeSlideIndex = target,
                selectedObject = null,
                activePopover = ActivePopover.NONE,
                brushConfigs = adaptPenColorForSurface(it.brushConfigs, surface),
                zoomResetToken = it.zoomResetToken + 1
            )
        }
        syncUndoFlags(slide.id)
        viewModelScope.launch { repository.updateActiveSlideIndex(state.boardId, target) }
    }

    fun nextSlide() = goToSlide(_uiState.value.activeSlideIndex + 1)
    fun prevSlide() = goToSlide(_uiState.value.activeSlideIndex - 1)

    fun addBlankSlide(insertAfterActive: Boolean = true) {
        val state = _uiState.value
        val insertIdx = if (insertAfterActive) (state.activeSlideIndex + 1).coerceAtMost(state.slides.size) else state.slides.size
        val newSlide = SlideContent(
            boardId = state.boardId,
            orderIndex = insertIdx,
            title = "Slide ${state.slides.size + 1}"
        )
        val updated = state.slides.toMutableList().apply { add(insertIdx, newSlide) }
            .mapIndexed { idx, s -> s.copy(orderIndex = idx) }
        _uiState.update {
            it.copy(
                slides = updated,
                activeSlideIndex = insertIdx,
                selectedObject = null,
                zoomResetToken = it.zoomResetToken + 1
            )
        }
        syncUndoFlags(newSlide.id)
        viewModelScope.launch {
            repository.saveAllSlides(state.boardId, updated)
            repository.updateActiveSlideIndex(state.boardId, insertIdx)
        }
    }

    fun duplicateSlide(index: Int) {
        val state = _uiState.value
        val src = state.slides.getOrNull(index) ?: return
        val copy = src.copy(
            id = UUID.randomUUID().toString(),
            title = if (src.title.isNotBlank()) "${src.title} (Copy)" else "",
            revision = 0L
        )
        val insertIdx = index + 1
        val updated = state.slides.toMutableList().apply { add(insertIdx, copy) }
            .mapIndexed { idx, s -> s.copy(orderIndex = idx) }
        _uiState.update {
            it.copy(slides = updated, activeSlideIndex = insertIdx, selectedObject = null)
        }
        syncUndoFlags(copy.id)
        viewModelScope.launch {
            repository.saveAllSlides(state.boardId, updated)
            repository.updateActiveSlideIndex(state.boardId, insertIdx)
        }
    }

    fun moveSlide(fromIndex: Int, toIndex: Int) {
        val state = _uiState.value
        if (fromIndex !in state.slides.indices || toIndex !in state.slides.indices || fromIndex == toIndex) return
        val list = state.slides.toMutableList()
        val moved = list.removeAt(fromIndex)
        list.add(toIndex, moved)
        val reindexed = list.mapIndexed { idx, s -> s.copy(orderIndex = idx) }
        val newActive = when (state.activeSlideIndex) {
            fromIndex -> toIndex
            in (minOf(fromIndex, toIndex)..maxOf(fromIndex, toIndex)) ->
                if (fromIndex < toIndex) state.activeSlideIndex - 1 else state.activeSlideIndex + 1
            else -> state.activeSlideIndex
        }
        _uiState.update { it.copy(slides = reindexed, activeSlideIndex = newActive) }
        viewModelScope.launch {
            repository.saveAllSlides(state.boardId, reindexed)
            repository.updateActiveSlideIndex(state.boardId, newActive)
        }
    }

    fun clearInkOnSlide(index: Int) {
        val state = _uiState.value
        val target = state.slides.getOrNull(index) ?: return
        pushUndoSnapshot(target)
        val cleared = target.copy(
            strokes = emptyList(),
            shapes = emptyList(),
            texts = emptyList(),
            revision = target.revision + 1
        )
        val list = state.slides.toMutableList().apply { set(index, cleared) }
        _uiState.update { it.copy(slides = list) }
        syncUndoFlags(state.activeSlide?.id)
        viewModelScope.launch { repository.saveSlide(cleared) }
        emitSnackbar("Cleared ink on Slide ${index + 1}")
    }

    fun deleteSlide(index: Int) {
        val state = _uiState.value
        if (state.slides.size <= 1) {
            clearInkOnSlide(0)
            return
        }
        val list = state.slides.toMutableList()
        val removed = list.removeAt(index)
        undoStacks.remove(removed.id)
        redoStacks.remove(removed.id)
        val reindexed = list.mapIndexed { idx, s -> s.copy(orderIndex = idx) }
        val nextActive = state.activeSlideIndex.coerceAtMost(reindexed.lastIndex)
        _uiState.update {
            it.copy(slides = reindexed, activeSlideIndex = nextActive, selectedObject = null)
        }
        syncUndoFlags(reindexed.getOrNull(nextActive)?.id)
        viewModelScope.launch {
            repository.saveAllSlides(state.boardId, reindexed)
            repository.updateActiveSlideIndex(state.boardId, nextActive)
        }
    }

    // ---- PPTX, PDF, Image Import ----

    fun importDocumentUri(uri: Uri) {
        val state = _uiState.value
        val dir = repository.boardMediaDir(state.boardId)
        _uiState.update {
            it.copy(
                activeSheet = ActiveSheet.NONE,
                importProgress = ImportProgress("Reading presentation…", 0, 0)
            )
        }
        viewModelScope.launch {
            val result = importer.importDocument(uri, dir) { label, cur, tot ->
                _uiState.update { it.copy(importProgress = ImportProgress(label, cur, tot)) }
            }
            _uiState.update { it.copy(importProgress = null) }
            when (result) {
                is ImportResult.Slides -> appendImportedSlides(result.items)
                is ImportResult.LegacyPptUnsupported -> emitSnackbar(
                    "Legacy .ppt binary files need conversion. Export as .pptx or .pdf and import here."
                )

                is ImportResult.Error -> emitSnackbar(result.message)
            }
        }
    }

    fun importImagesAsSlides(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val state = _uiState.value
        val dir = repository.boardMediaDir(state.boardId)
        _uiState.update {
            it.copy(
                activeSheet = ActiveSheet.NONE,
                importProgress = ImportProgress("Importing images…", 0, uris.size)
            )
        }
        viewModelScope.launch {
            val items = importer.importImagesAsSlides(uris, dir) { label, cur, tot ->
                _uiState.update { it.copy(importProgress = ImportProgress(label, cur, tot)) }
            }
            _uiState.update { it.copy(importProgress = null) }
            if (items.isNotEmpty()) appendImportedSlides(items)
            else emitSnackbar("Could not import the selected images.")
        }
    }

    fun importImageAsOverlay(uri: Uri) {
        val state = _uiState.value
        val active = state.activeSlide ?: return
        val dir = repository.boardMediaDir(state.boardId)
        _uiState.update {
            it.copy(
                activeSheet = ActiveSheet.NONE,
                importProgress = ImportProgress("Placing image…", 1, 1)
            )
        }
        viewModelScope.launch {
            val overlay = importer.importImageAsOverlay(uri, dir)
            _uiState.update { it.copy(importProgress = null) }
            if (overlay != null) {
                val updated = active.copy(
                    images = active.images + overlay,
                    revision = active.revision + 1
                )
                replaceActiveSlide(updated, recordHistory = true, persistImmediately = true)
                _uiState.update {
                    it.copy(
                        activeTool = DrawingTool.SELECT,
                        selectedObject = SelectedObject.Image(overlay.id)
                    )
                }
                emitSnackbar("Image placed — drag corners to resize or rotate")
            } else {
                emitSnackbar("Could not decode the selected image.")
            }
        }
    }

    fun loadSampleLessonDeck() {
        val state = _uiState.value
        val dir = repository.boardMediaDir(state.boardId)
        _uiState.update {
            it.copy(
                activeSheet = ActiveSheet.NONE,
                importProgress = ImportProgress("Preparing sample slides…", 1, 4)
            )
        }
        viewModelScope.launch {
            val items = importer.generateSampleSlides(dir)
            _uiState.update { it.copy(importProgress = null) }
            appendImportedSlides(items)
        }
    }

    private suspend fun appendImportedSlides(items: List<ImportedSlideItem>) {
        val state = _uiState.value
        val replaceSingleEmpty = state.slides.size == 1 && state.slides[0].isEmpty
        val newSlides = items.mapIndexed { idx, item ->
            SlideContent(
                boardId = state.boardId,
                orderIndex = idx,
                title = item.title,
                backgroundImagePath = item.filePath,
                gridOverride = GridPattern.BLANK
            )
        }
        val combined: List<SlideContent>
        val jumpIndex: Int
        if (replaceSingleEmpty) {
            combined = newSlides
            jumpIndex = 0
        } else {
            val insertAt = (state.activeSlideIndex + 1).coerceAtMost(state.slides.size)
            combined = state.slides.toMutableList().apply { addAll(insertAt, newSlides) }
                .mapIndexed { idx, s -> s.copy(orderIndex = idx) }
            jumpIndex = insertAt
        }
        _uiState.update {
            it.copy(
                slides = combined,
                activeSlideIndex = jumpIndex,
                selectedObject = null,
                zoomResetToken = it.zoomResetToken + 1
            )
        }
        syncUndoFlags(combined[jumpIndex].id)
        repository.saveAllSlides(state.boardId, combined)
        repository.updateActiveSlideIndex(state.boardId, jumpIndex)
        val label = if (items.size == 1) "1 slide imported" else "${items.size} slides imported"
        emitSnackbar(label)
    }

    // ---- Export & Share ----

    fun exportCurrentSlidePng(share: Boolean) {
        val state = _uiState.value
        val slide = state.activeSlide ?: return
        _uiState.update {
            it.copy(
                activeSheet = ActiveSheet.NONE,
                importProgress = ImportProgress("Exporting PNG…", 1, 1)
            )
        }
        viewModelScope.launch {
            val result = if (share) {
                exporter.createShareablePngUri(
                    state.boardTitle, state.activeSlideIndex, slide,
                    state.defaultSurface, state.defaultGrid,
                    state.settings.pressureSensitivity, state.settings.curveSmoothing
                )
            } else {
                exporter.exportSlidePngToGallery(
                    state.boardTitle, state.activeSlideIndex, slide,
                    state.defaultSurface, state.defaultGrid,
                    state.settings.pressureSensitivity, state.settings.curveSmoothing
                )
            }
            _uiState.update { it.copy(importProgress = null) }
            result.onSuccess { uri ->
                if (share) {
                    _events.tryEmit(
                        WhiteboardEvent.ShareIntent(
                            exporter.buildShareIntent(uri, "image/png", "${state.boardTitle} – Slide ${state.activeSlideIndex + 1}")
                        )
                    )
                } else {
                    emitSnackbar("Saved PNG to Pictures/SlateBoard")
                }
            }.onFailure { err ->
                emitSnackbar(err.localizedMessage ?: "Export failed")
            }
        }
    }

    fun exportDeckPdf(share: Boolean) {
        val state = _uiState.value
        if (state.slides.isEmpty()) return
        _uiState.update {
            it.copy(
                activeSheet = ActiveSheet.NONE,
                importProgress = ImportProgress("Building PDF…", 0, state.slides.size)
            )
        }
        viewModelScope.launch {
            val result = exporter.exportDeckPdf(
                boardTitle = state.boardTitle,
                slides = state.slides,
                defaultSurface = state.defaultSurface,
                defaultGrid = state.defaultGrid,
                pressureEnabled = state.settings.pressureSensitivity,
                smoothingEnabled = state.settings.curveSmoothing,
                saveToDocuments = !share
            ) { cur, tot ->
                _uiState.update { it.copy(importProgress = ImportProgress("Rendering PDF page $cur of $tot", cur, tot)) }
            }
            _uiState.update { it.copy(importProgress = null) }
            result.onSuccess { uri ->
                if (share) {
                    _events.tryEmit(
                        WhiteboardEvent.ShareIntent(
                            exporter.buildShareIntent(uri, "application/pdf", "${state.boardTitle}.pdf")
                        )
                    )
                } else {
                    emitSnackbar("Saved PDF to Documents/SlateBoard")
                }
            }.onFailure { err ->
                emitSnackbar(err.localizedMessage ?: "PDF export failed")
            }
        }
    }

    // ---- Boards Library CRUD ----

    fun switchBoard(boardId: String) {
        if (boardId == _uiState.value.boardId) {
            dismissSheet()
            return
        }
        viewModelScope.launch {
            val loaded = repository.loadBoard(boardId) ?: return@launch
            applyLoadedBoard(loaded)
            dismissSheet()
        }
    }

    fun createNewBoard(title: String, surface: CanvasSurface, grid: GridPattern) {
        viewModelScope.launch {
            val loaded = repository.createBoard(title, surface, grid)
            applyLoadedBoard(loaded)
            dismissSheet()
            emitSnackbar("Created \"${loaded.title}\"")
        }
    }

    fun renameBoard(boardId: String, newTitle: String) {
        val cleaned = newTitle.trim().ifEmpty { return }
        viewModelScope.launch {
            repository.renameBoard(boardId, cleaned)
            if (boardId == _uiState.value.boardId) {
                _uiState.update { it.copy(boardTitle = cleaned) }
            }
        }
    }

    fun duplicateBoard(boardId: String) {
        viewModelScope.launch {
            val dup = repository.duplicateBoard(boardId) ?: return@launch
            applyLoadedBoard(dup)
            dismissSheet()
            emitSnackbar("Duplicated board")
        }
    }

    fun deleteBoard(boardId: String) {
        viewModelScope.launch {
            repository.deleteBoard(boardId)
            if (boardId == _uiState.value.boardId) {
                val fallback = repository.loadOrCreateInitialBoard(null)
                applyLoadedBoard(fallback)
            }
            emitSnackbar("Board deleted")
        }
    }

    // ---- Studio Settings & Live Class Timer ----

    fun togglePalmRejection() = updateSetting { it.copy(palmRejection = !it.palmRejection) }
    fun togglePressureSensitivity() = updateSetting { it.copy(pressureSensitivity = !it.pressureSensitivity) }
    fun toggleCurveSmoothing() = updateSetting { it.copy(curveSmoothing = !it.curveSmoothing) }
    fun toggleHoverCursor() = updateSetting { it.copy(hoverCursor = !it.hoverCursor) }
    fun toggleKeepScreenOn() = updateSetting { it.copy(keepScreenOn = !it.keepScreenOn) }
    fun toggleShowTimer() = updateSetting { it.copy(showTimer = !it.showTimer) }
    fun toggleStageFrame() = updateSetting { it.copy(showStageFrame = !it.showStageFrame) }

    private fun updateSetting(transform: (StudioSettings) -> StudioSettings) {
        viewModelScope.launch { settingsStore.updateSettings(transform) }
    }

    fun toggleTimerRunning() {
        val next = !_uiState.value.timerRunning
        _uiState.update { it.copy(timerRunning = next) }
        timerJob?.cancel()
        if (next) {
            timerJob = viewModelScope.launch {
                while (true) {
                    delay(1000L)
                    _uiState.update { it.copy(timerElapsedSeconds = it.timerElapsedSeconds + 1L) }
                }
            }
        }
    }

    fun resetTimer() {
        timerJob?.cancel()
        _uiState.update { it.copy(timerRunning = false, timerElapsedSeconds = 0L) }
    }

    private fun emitSnackbar(message: String) {
        _events.tryEmit(WhiteboardEvent.Snackbar(message))
    }

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
        saveSlideJob?.cancel()
    }
}
