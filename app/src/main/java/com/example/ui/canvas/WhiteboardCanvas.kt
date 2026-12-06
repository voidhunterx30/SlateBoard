package com.example.ui.canvas

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.engine.HitTestUtils
import com.example.engine.StrokeRenderer
import com.example.media.BitmapMemoryCache
import com.example.model.CanvasSurface
import com.example.model.DrawingTool
import com.example.model.GridPattern
import com.example.model.ImageOverlay
import com.example.model.InkStroke
import com.example.model.LaserPoint
import com.example.model.SelectedObject
import com.example.model.ShapeElement
import com.example.model.ShapeType
import com.example.model.SlideContent
import com.example.model.StageSpec
import com.example.model.StrokePoint
import com.example.model.StudioSettings
import com.example.model.ToolBrushConfig
import com.example.ui.theme.LocalChromeColors
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private enum class DragHandleMode {
    NONE,
    MOVE_IMAGE,
    SCALE_IMAGE,
    ROTATE_IMAGE,
    MOVE_TEXT,
    MOVE_SHAPE,
    PAN_CANVAS
}

private const val LASER_LIFETIME_MS = 1150L

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun WhiteboardCanvas(
    slide: SlideContent,
    defaultSurface: CanvasSurface,
    defaultGrid: GridPattern,
    activeTool: DrawingTool,
    activeBrush: ToolBrushConfig,
    eraserRadius: Float,
    activeShapeType: ShapeType,
    shapeFilled: Boolean,
    settings: StudioSettings,
    selectedObject: SelectedObject?,
    zoomResetToken: Int,
    onDismissPopovers: () -> Unit,
    onCommitStroke: (InkStroke) -> Unit,
    onCommitShape: (ShapeElement) -> Unit,
    onBeginErase: () -> Unit,
    onEraseAt: (Float, Float, Float) -> Unit,
    onEndErase: () -> Unit,
    onTapAddText: (Float, Float) -> Unit,
    onEditText: (String) -> Unit,
    onSelectObject: (SelectedObject?) -> Unit,
    onBeginObjectTransform: () -> Unit,
    onUpdateImageOverlay: (ImageOverlay) -> Unit,
    onUpdateTextPosition: (String, Float, Float) -> Unit,
    onUpdateShape: (ShapeElement) -> Unit,
    onToggleLockImage: () -> Unit,
    onDuplicateSelected: () -> Unit,
    onDeleteSelected: () -> Unit,
    onZoomChanged: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val chrome = LocalChromeColors.current
    val surface = slide.effectiveSurface(defaultSurface)
    val grid = slide.effectiveGrid(defaultGrid)

    val sansTypeface = remember {
        runCatching { ResourcesCompat.getFont(context, R.font.plus_jakarta_sans) }.getOrNull()
    }
    val monoTypeface = remember {
        runCatching { ResourcesCompat.getFont(context, R.font.jetbrains_mono) }.getOrNull()
    }

    // Track async bitmap loads for imported slide background & floating PNG overlays
    var bitmapVersion by remember { mutableIntStateOf(0) }
    val referencedPaths = remember(slide.backgroundImagePath, slide.images) {
        buildList {
            slide.backgroundImagePath?.let { add(it) }
            slide.images.forEach { add(it.filePath) }
        }
    }
    LaunchedEffect(referencedPaths) {
        var loadedAny = false
        for (path in referencedPaths) {
            if (BitmapMemoryCache.get(path, 1920) == null) {
                if (BitmapMemoryCache.load(path, 1920) != null) {
                    loadedAny = true
                }
            }
        }
        if (loadedAny) bitmapVersion++
    }

    // Reusable 1920x1080 offscreen committed-ink layer cache for near-zero latency 120Hz writing
    val committedBitmap = remember {
        Bitmap.createBitmap(StageSpec.EXPORT_WIDTH, StageSpec.EXPORT_HEIGHT, Bitmap.Config.ARGB_8888)
    }
    val committedCanvas = remember(committedBitmap) { AndroidCanvas(committedBitmap) }
    DisposableEffect(Unit) {
        onDispose {
            if (!committedBitmap.isRecycled) committedBitmap.recycle()
        }
    }

    // Incremental vs full cache tracker
    var cachedSlideId by remember { mutableStateOf("") }
    var cachedRevision by remember { mutableLongStateOf(-1L) }
    var cachedStrokeCount by remember { mutableIntStateOf(0) }
    var cachedShapeCount by remember { mutableIntStateOf(0) }
    var cachedTextCount by remember { mutableIntStateOf(0) }
    var cachedImageCount by remember { mutableIntStateOf(0) }
    var cachedPressure by remember { mutableStateOf(settings.pressureSensitivity) }
    var cachedSmoothing by remember { mutableStateOf(settings.curveSmoothing) }
    var cachedBitmapVersion by remember { mutableIntStateOf(-1) }
    var hasOutOfBoundsElements by remember { mutableStateOf(false) }

    // Rebuild or incrementally append to offscreen committed bitmap
    remember(
        slide.id,
        slide.revision,
        bitmapVersion,
        settings.pressureSensitivity,
        settings.curveSmoothing
    ) {
        val canIncrementSingleStroke = cachedSlideId == slide.id &&
            cachedBitmapVersion == bitmapVersion &&
            cachedPressure == settings.pressureSensitivity &&
            cachedSmoothing == settings.curveSmoothing &&
            slide.strokes.size == cachedStrokeCount + 1 &&
            slide.shapes.size == cachedShapeCount &&
            slide.texts.size == cachedTextCount &&
            slide.images.size == cachedImageCount &&
            slide.strokes.lastOrNull()?.tool != DrawingTool.HIGHLIGHTER &&
            slide.texts.isEmpty()

        val canIncrementSingleShape = cachedSlideId == slide.id &&
            cachedBitmapVersion == bitmapVersion &&
            cachedPressure == settings.pressureSensitivity &&
            cachedSmoothing == settings.curveSmoothing &&
            slide.shapes.size == cachedShapeCount + 1 &&
            slide.strokes.size == cachedStrokeCount &&
            slide.texts.size == cachedTextCount &&
            slide.images.size == cachedImageCount &&
            slide.texts.isEmpty()

        if (canIncrementSingleStroke) {
            val last = slide.strokes.last()
            StrokeRenderer.drawStroke(
                committedCanvas,
                last,
                settings.pressureSensitivity,
                settings.curveSmoothing
            )
            if (isStrokeOutsideStage(last)) hasOutOfBoundsElements = true
        } else if (canIncrementSingleShape) {
            val last = slide.shapes.last()
            StrokeRenderer.drawShape(committedCanvas, last)
            if (isShapeOutsideStage(last)) hasOutOfBoundsElements = true
        } else {
            committedCanvas.drawColor(AndroidColor.TRANSPARENT, PorterDuff.Mode.CLEAR)
            StrokeRenderer.renderSlideComposite(
                canvas = committedCanvas,
                slide = slide,
                defaultSurface = defaultSurface,
                defaultGrid = defaultGrid,
                bitmapProvider = { path -> BitmapMemoryCache.get(path, 1920) },
                pressureEnabled = settings.pressureSensitivity,
                smoothingEnabled = settings.curveSmoothing,
                sansTypeface = sansTypeface,
                monoTypeface = monoTypeface,
                drawBackground = false
            )
            hasOutOfBoundsElements = slide.strokes.any { isStrokeOutsideStage(it) } ||
                slide.shapes.any { isShapeOutsideStage(it) }
        }

        cachedSlideId = slide.id
        cachedRevision = slide.revision
        cachedStrokeCount = slide.strokes.size
        cachedShapeCount = slide.shapes.size
        cachedTextCount = slide.texts.size
        cachedImageCount = slide.images.size
        cachedPressure = settings.pressureSensitivity
        cachedSmoothing = settings.curveSmoothing
        cachedBitmapVersion = bitmapVersion
        true
    }

    // Active low-latency in-progress stroke / shape / eraser ring / laser trail
    val activeStrokePoints = remember { mutableListOf<StrokePoint>() }
    var activeStrokeMeta by remember { mutableStateOf<InkStroke?>(null) }
    var activeStrokeTick by remember { mutableIntStateOf(0) }
    var activeShapePreview by remember { mutableStateOf<ShapeElement?>(null) }
    var eraserCursorStage by remember { mutableStateOf<Offset?>(null) }
    var hoverCursorStage by remember { mutableStateOf<Offset?>(null) }
    var liveRotationLabel by remember { mutableStateOf<String?>(null) }

    // Laser trail state (zero idle animation cost!)
    val laserPoints = remember { mutableListOf<LaserPoint>() }
    var laserColorArgb by remember { mutableLongStateOf(0xFFFF3B30) }
    var laserSize by remember { mutableFloatStateOf(14f) }
    var laserActive by remember { mutableStateOf(false) }
    var laserFrameTick by remember { mutableLongStateOf(0L) }

    LaunchedEffect(laserActive) {
        if (!laserActive) return@LaunchedEffect
        while (laserActive) {
            val now = withFrameMillis { it }
            val cutoff = System.currentTimeMillis() - LASER_LIFETIME_MS
            laserPoints.removeAll { it.timestampMs < cutoff }
            laserFrameTick = now
            if (laserPoints.isEmpty()) {
                laserActive = false
            }
        }
    }

    // Latest-value holders so pointerInput never restarts mid-stroke!
    val latestSlide by rememberUpdatedState(slide)
    val latestTool by rememberUpdatedState(activeTool)
    val latestBrush by rememberUpdatedState(activeBrush)
    val latestEraserRadius by rememberUpdatedState(eraserRadius)
    val latestShapeType by rememberUpdatedState(activeShapeType)
    val latestShapeFilled by rememberUpdatedState(shapeFilled)
    val latestSettings by rememberUpdatedState(settings)
    val latestSelected by rememberUpdatedState(selectedObject)
    val latestOnDismissPopovers by rememberUpdatedState(onDismissPopovers)
    val latestOnCommitStroke by rememberUpdatedState(onCommitStroke)
    val latestOnCommitShape by rememberUpdatedState(onCommitShape)
    val latestOnBeginErase by rememberUpdatedState(onBeginErase)
    val latestOnEraseAt by rememberUpdatedState(onEraseAt)
    val latestOnEndErase by rememberUpdatedState(onEndErase)
    val latestOnTapAddText by rememberUpdatedState(onTapAddText)
    val latestOnEditText by rememberUpdatedState(onEditText)
    val latestOnSelectObject by rememberUpdatedState(onSelectObject)
    val latestOnBeginObjectTransform by rememberUpdatedState(onBeginObjectTransform)
    val latestOnUpdateImage by rememberUpdatedState(onUpdateImageOverlay)
    val latestOnUpdateTextPos by rememberUpdatedState(onUpdateTextPosition)
    val latestOnUpdateShape by rememberUpdatedState(onUpdateShape)
    val latestOnZoomChanged by rememberUpdatedState(onZoomChanged)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color(surface.outerSurroundArgb))
    ) {
        val viewW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val viewH = constraints.maxHeight.toFloat().coerceAtLeast(1f)

        // Base fit-to-screen scale so the 1920x1080 stage fits cleanly edge-to-edge on tablets & phones
        val fitScale = remember(viewW, viewH, slide.backgroundImagePath, settings.showStageFrame) {
            val padFactor = if (viewW > viewH) 0.96f else 0.98f
            min(viewW / StageSpec.WIDTH, viewH / StageSpec.HEIGHT) * padFactor
        }

        // User zoom relative to fitScale (1.0f = fitted 100%)
        var userZoom by remember { mutableFloatStateOf(1f) }
        var panX by remember { mutableFloatStateOf(0f) }
        var panY by remember { mutableFloatStateOf(0f) }

        LaunchedEffect(zoomResetToken) {
            userZoom = 1f
            panX = 0f
            panY = 0f
            latestOnZoomChanged(1f)
        }

        val currentScale = fitScale * userZoom
        val stageOriginX = (viewW - StageSpec.WIDTH * currentScale) * 0.5f + panX
        val stageOriginY = (viewH - StageSpec.HEIGHT * currentScale) * 0.5f + panY

        val latestScale by rememberUpdatedState(currentScale)
        val latestOriginX by rememberUpdatedState(stageOriginX)
        val latestOriginY by rememberUpdatedState(stageOriginY)
        val latestFitScale by rememberUpdatedState(fitScale)

        fun screenToStage(pos: Offset): Offset = Offset(
            x = (pos.x - latestOriginX) / latestScale,
            y = (pos.y - latestOriginY) / latestScale
        )

        fun stageToScreen(x: Float, y: Float): Offset = Offset(
            x = x * currentScale + stageOriginX,
            y = y * currentScale + stageOriginY
        )

        // Hover ring tracker (stylus / mouse hover without touching screen)
        val hoverModifier = Modifier.pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull() ?: continue
                    val isStylusOrMouse = change.type == PointerType.Stylus ||
                        change.type == PointerType.Eraser ||
                        change.type == PointerType.Mouse
                    if (!isStylusOrMouse) continue
                    when (event.type) {
                        PointerEventType.Enter, PointerEventType.Move -> {
                            if (!change.pressed && latestSettings.hoverCursor) {
                                hoverCursorStage = screenToStage(change.position)
                            } else {
                                hoverCursorStage = null
                            }
                        }

                        PointerEventType.Exit -> hoverCursorStage = null
                        else -> Unit
                    }
                }
            }
        }

        // Main low-latency stylus/touch gesture loop with batched historical sample ingestion
        val drawModifier = Modifier.pointerInput(Unit) {
            awaitEachGesture {
                val firstDown = awaitFirstDown(requireUnconsumed = false)
                hoverCursorStage = null
                latestOnDismissPopovers()

                val isHardwareEraser = firstDown.type == PointerType.Eraser
                val isStylus = firstDown.type == PointerType.Stylus || isHardwareEraser
                val isBarrelErase = isStylus && currentEvent.buttons.isSecondaryPressed
                val palmBlocksTouch = latestSettings.palmRejection && !isStylus

                val startStage = screenToStage(firstDown.position)
                val initialTool = when {
                    isHardwareEraser || isBarrelErase -> DrawingTool.ERASER
                    palmBlocksTouch -> DrawingTool.SELECT
                    else -> latestTool
                }

                val gestureStartTime = System.currentTimeMillis()
                var multiTouchActive = false
                var prevCentroid = firstDown.position
                var prevSpan = 0f

                // Mode-specific local state
                var isDrawingStroke = false
                var isDrawingShape = false
                var isErasing = false
                var isLaser = false
                var dragMode = DragHandleMode.NONE
                var activeImageStart: ImageOverlay? = null
                var activeTextStartPos: Offset? = null
                var activeTextId: String? = null
                var activeShapeStart: ShapeElement? = null
                var dragStartStage = startStage
                var lastTapWasEdit = false
                var totalMovePx = 0f

                // Decide action on first down
                when {
                    palmBlocksTouch -> {
                        dragMode = DragHandleMode.PAN_CANVAS
                    }

                    initialTool == DrawingTool.ERASER -> {
                        isErasing = true
                        latestOnBeginErase()
                        eraserCursorStage = startStage
                        latestOnEraseAt(startStage.x, startStage.y, latestEraserRadius)
                        firstDown.consume()
                    }

                    initialTool == DrawingTool.LASER -> {
                        isLaser = true
                        laserColorArgb = latestBrush.colorArgb
                        laserSize = latestBrush.width
                        laserPoints.add(LaserPoint(startStage.x, startStage.y, System.currentTimeMillis()))
                        laserActive = true
                        firstDown.consume()
                    }

                    initialTool == DrawingTool.TEXT -> {
                        // Tapping an existing text edits it; tapping blank opens new text box
                        val hitText = latestSlide.texts.lastOrNull {
                            HitTestUtils.hitTestText(it, startStage.x, startStage.y)
                        }
                        if (hitText != null) {
                            latestOnEditText(hitText.id)
                        } else {
                            latestOnTapAddText(startStage.x, startStage.y)
                        }
                        firstDown.consume()
                        lastTapWasEdit = true
                    }

                    initialTool == DrawingTool.SHAPE -> {
                        isDrawingShape = true
                        activeShapePreview = ShapeElement(
                            type = latestShapeType,
                            startX = startStage.x,
                            startY = startStage.y,
                            endX = startStage.x,
                            endY = startStage.y,
                            colorArgb = latestBrush.colorArgb,
                            strokeWidth = latestBrush.width,
                            alpha = latestBrush.alpha,
                            filled = latestShapeFilled
                        )
                        firstDown.consume()
                    }

                    initialTool == DrawingTool.SELECT -> {
                        val hitRadius = 34f / userZoom.coerceAtLeast(0.5f)
                        val selImg = (latestSelected as? SelectedObject.Image)?.let { sel ->
                            latestSlide.images.firstOrNull { it.id == sel.id }
                        }
                        if (selImg != null && !selImg.locked) {
                            val (lx, ly) = HitTestUtils.toImageLocal(selImg, startStage.x, startStage.y)
                            val hw = selImg.width * 0.5f
                            val hh = selImg.height * 0.5f
                            val rotHandleY = -hh - 54f / userZoom.coerceAtLeast(0.6f)
                            when {
                                hypot(lx - hw, ly - hh) <= hitRadius * 1.4f -> {
                                    dragMode = DragHandleMode.SCALE_IMAGE
                                    activeImageStart = selImg
                                    latestOnBeginObjectTransform()
                                }

                                hypot(lx, ly - rotHandleY) <= hitRadius * 1.4f -> {
                                    dragMode = DragHandleMode.ROTATE_IMAGE
                                    activeImageStart = selImg
                                    latestOnBeginObjectTransform()
                                }
                            }
                        }

                        if (dragMode == DragHandleMode.NONE) {
                            val hitText = latestSlide.texts.lastOrNull {
                                HitTestUtils.hitTestText(it, startStage.x, startStage.y, pad = 20f)
                            }
                            val hitImg = latestSlide.images.lastOrNull {
                                HitTestUtils.hitTestImage(it, startStage.x, startStage.y, pad = 12f)
                            }
                            val hitShape = latestSlide.shapes.lastOrNull {
                                HitTestUtils.hitTestShape(it, startStage.x, startStage.y, radius = 22f)
                            }
                            when {
                                hitText != null -> {
                                    latestOnSelectObject(SelectedObject.Text(hitText.id))
                                    dragMode = DragHandleMode.MOVE_TEXT
                                    activeTextId = hitText.id
                                    activeTextStartPos = Offset(hitText.x, hitText.y)
                                    latestOnBeginObjectTransform()
                                }

                                hitImg != null -> {
                                    latestOnSelectObject(SelectedObject.Image(hitImg.id))
                                    if (!hitImg.locked) {
                                        dragMode = DragHandleMode.MOVE_IMAGE
                                        activeImageStart = hitImg
                                        latestOnBeginObjectTransform()
                                    } else {
                                        dragMode = DragHandleMode.PAN_CANVAS
                                    }
                                }

                                hitShape != null -> {
                                    latestOnSelectObject(SelectedObject.Shape(hitShape.id))
                                    dragMode = DragHandleMode.MOVE_SHAPE
                                    activeShapeStart = hitShape
                                    latestOnBeginObjectTransform()
                                }

                                else -> {
                                    latestOnSelectObject(null)
                                    dragMode = DragHandleMode.PAN_CANVAS
                                }
                            }
                        }
                        dragStartStage = startStage
                        firstDown.consume()
                    }

                    else -> {
                        // Smooth Pen / Ballpoint / Chalk / Highlighter
                        isDrawingStroke = true
                        activeStrokePoints.clear()
                        val initialP = normalizedPressure(firstDown.pressure, isStylus)
                        activeStrokePoints.add(StrokePoint(startStage.x, startStage.y, initialP))
                        activeStrokeMeta = InkStroke(
                            points = activeStrokePoints,
                            colorArgb = latestBrush.colorArgb,
                            baseWidth = latestBrush.width,
                            alpha = latestBrush.alpha,
                            tool = initialTool
                        )
                        activeStrokeTick++
                        firstDown.consume()
                    }
                }

                // Track all pointers until lifted
                if (!lastTapWasEdit) {
                    var lastSampleStage = startStage
                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) break

                        // Seamless 2-finger pinch-zoom & pan anytime (even while using pen/eraser!)
                        if (pressed.size >= 2) {
                            if (!multiTouchActive) {
                                multiTouchActive = true
                                // Cancel accidental initial micro-stroke when placing second finger down
                                val quickSecondFinger = System.currentTimeMillis() - gestureStartTime < 280L ||
                                    activeStrokePoints.size < 10
                                if (isDrawingStroke) {
                                    if (!quickSecondFinger && activeStrokePoints.size >= 2) {
                                        activeStrokeMeta?.let { meta ->
                                            latestOnCommitStroke(meta.copy(points = activeStrokePoints.toList()))
                                        }
                                    }
                                    activeStrokePoints.clear()
                                    activeStrokeMeta = null
                                    activeStrokeTick++
                                    isDrawingStroke = false
                                }
                                if (isDrawingShape) {
                                    activeShapePreview = null
                                    isDrawingShape = false
                                }
                                if (isErasing) {
                                    eraserCursorStage = null
                                    latestOnEndErase()
                                    isErasing = false
                                }
                                isLaser = false
                                dragMode = DragHandleMode.NONE
                                prevCentroid = computeCentroid(pressed)
                                prevSpan = computeSpan(pressed, prevCentroid)
                            } else {
                                val centroid = computeCentroid(pressed)
                                val span = computeSpan(pressed, centroid)
                                val deltaPan = centroid - prevCentroid
                                val zoomFactor = if (prevSpan > 12f && span > 12f) span / prevSpan else 1f
                                val oldZoom = userZoom
                                val newZoom = (oldZoom * zoomFactor).coerceIn(StageSpec.MIN_ZOOM, StageSpec.MAX_ZOOM)
                                val actualRatio = newZoom / oldZoom

                                // Zoom anchored accurately around the midpoint between the two fingers
                                val viewCenterX = viewW * 0.5f
                                val viewCenterY = viewH * 0.5f
                                val relX = centroid.x - viewCenterX
                                val relY = centroid.y - viewCenterY
                                panX = (panX - relX) * actualRatio + relX + deltaPan.x
                                panY = (panY - relY) * actualRatio + relY + deltaPan.y
                                userZoom = newZoom
                                latestOnZoomChanged(newZoom)

                                prevCentroid = centroid
                                prevSpan = span
                            }
                            pressed.forEach { it.consume() }
                            continue
                        }

                        if (multiTouchActive) {
                            // One finger still lifting after pinch
                            pressed.forEach { it.consume() }
                            continue
                        }

                        val change = pressed.first()
                        totalMovePx += (change.position - change.previousPosition).getDistance()
                        val currStage = screenToStage(change.position)

                        when {
                            isDrawingStroke -> {
                                // Ingest every sub-frame batched hardware stylus sample for silky curves!
                                val hist = change.historical
                                for (h in hist) {
                                    val hs = screenToStage(h.position)
                                    val dist = hypot(hs.x - lastSampleStage.x, hs.y - lastSampleStage.y)
                                    if (dist >= 1.3f) {
                                        val p = normalizedPressure(change.pressure, isStylus)
                                        activeStrokePoints.add(StrokePoint(hs.x, hs.y, p))
                                        lastSampleStage = hs
                                    }
                                }
                                val dist = hypot(currStage.x - lastSampleStage.x, currStage.y - lastSampleStage.y)
                                if (dist >= 1.3f) {
                                    val p = normalizedPressure(change.pressure, isStylus)
                                    activeStrokePoints.add(StrokePoint(currStage.x, currStage.y, p))
                                    lastSampleStage = currStage
                                }
                                activeStrokeTick++
                                change.consume()
                            }

                            isDrawingShape -> {
                                activeShapePreview = activeShapePreview?.copy(
                                    endX = currStage.x,
                                    endY = currStage.y
                                )
                                change.consume()
                            }

                            isErasing -> {
                                for (h in change.historical) {
                                    val hs = screenToStage(h.position)
                                    latestOnEraseAt(hs.x, hs.y, latestEraserRadius)
                                }
                                eraserCursorStage = currStage
                                latestOnEraseAt(currStage.x, currStage.y, latestEraserRadius)
                                change.consume()
                            }

                            isLaser -> {
                                val nowMs = System.currentTimeMillis()
                                for (h in change.historical) {
                                    val hs = screenToStage(h.position)
                                    laserPoints.add(LaserPoint(hs.x, hs.y, nowMs))
                                }
                                laserPoints.add(LaserPoint(currStage.x, currStage.y, nowMs))
                                laserActive = true
                                laserFrameTick++
                                change.consume()
                            }

                            dragMode == DragHandleMode.PAN_CANVAS -> {
                                val delta = change.position - change.previousPosition
                                panX += delta.x
                                panY += delta.y
                                change.consume()
                            }

                            dragMode == DragHandleMode.MOVE_IMAGE -> {
                                val startImg = activeImageStart
                                if (startImg != null) {
                                    val dx = currStage.x - dragStartStage.x
                                    val dy = currStage.y - dragStartStage.y
                                    latestOnUpdateImage(
                                        startImg.copy(
                                            centerX = startImg.centerX + dx,
                                            centerY = startImg.centerY + dy
                                        )
                                    )
                                }
                                change.consume()
                            }

                            dragMode == DragHandleMode.SCALE_IMAGE -> {
                                val startImg = activeImageStart
                                if (startImg != null) {
                                    val d0 = hypot(
                                        dragStartStage.x - startImg.centerX,
                                        dragStartStage.y - startImg.centerY
                                    ).coerceAtLeast(24f)
                                    val d1 = hypot(
                                        currStage.x - startImg.centerX,
                                        currStage.y - startImg.centerY
                                    ).coerceAtLeast(24f)
                                    val ratio = (d1 / d0).coerceIn(0.18f, 5f)
                                    val newW = (startImg.width * ratio).coerceIn(80f, 2600f)
                                    val aspect = startImg.height / startImg.width.coerceAtLeast(1f)
                                    latestOnUpdateImage(startImg.copy(width = newW, height = newW * aspect))
                                }
                                change.consume()
                            }

                            dragMode == DragHandleMode.ROTATE_IMAGE -> {
                                val startImg = activeImageStart
                                if (startImg != null) {
                                    val a0 = atan2(
                                        dragStartStage.y - startImg.centerY,
                                        dragStartStage.x - startImg.centerX
                                    )
                                    val a1 = atan2(
                                        currStage.y - startImg.centerY,
                                        currStage.x - startImg.centerX
                                    )
                                    var deg = startImg.rotationDeg + Math.toDegrees((a1 - a0).toDouble()).toFloat()
                                    // Gentle 45-degree magnetic snap within 3 degrees
                                    val nearest45 = (deg / 45f).roundToInt() * 45f
                                    if (kotlin.math.abs(deg - nearest45) < 3f) deg = nearest45
                                    liveRotationLabel = "${deg.roundToInt()}°"
                                    latestOnUpdateImage(startImg.copy(rotationDeg = deg))
                                }
                                change.consume()
                            }

                            dragMode == DragHandleMode.MOVE_TEXT -> {
                                val id = activeTextId
                                val startPos = activeTextStartPos
                                if (id != null && startPos != null) {
                                    latestOnUpdateTextPos(
                                        id,
                                        startPos.x + (currStage.x - dragStartStage.x),
                                        startPos.y + (currStage.y - dragStartStage.y)
                                    )
                                }
                                change.consume()
                            }

                            dragMode == DragHandleMode.MOVE_SHAPE -> {
                                val startSh = activeShapeStart
                                if (startSh != null) {
                                    val dx = currStage.x - dragStartStage.x
                                    val dy = currStage.y - dragStartStage.y
                                    latestOnUpdateShape(
                                        startSh.copy(
                                            startX = startSh.startX + dx,
                                            startY = startSh.startY + dy,
                                            endX = startSh.endX + dx,
                                            endY = startSh.endY + dy
                                        )
                                    )
                                }
                                change.consume()
                            }
                        }
                    }
                }

                // Finalize gesture cleanly
                if (isDrawingStroke && activeStrokePoints.isNotEmpty()) {
                    activeStrokeMeta?.let { meta ->
                        latestOnCommitStroke(meta.copy(points = activeStrokePoints.toList()))
                    }
                    activeStrokePoints.clear()
                    activeStrokeMeta = null
                    activeStrokeTick++
                }
                if (isDrawingShape) {
                    activeShapePreview?.let { sh ->
                        if (hypot(sh.endX - sh.startX, sh.endY - sh.startY) >= 8f) {
                            latestOnCommitShape(sh)
                        }
                    }
                    activeShapePreview = null
                }
                if (isErasing) {
                    eraserCursorStage = null
                    latestOnEndErase()
                }
                liveRotationLabel = null
            }
        }

        // Core hardware-accelerated Canvas
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .testTag("whiteboard_canvas")
                .then(hoverModifier)
                .then(drawModifier)
        ) {
            // Observe invalidation ticks
            val _strokeTick = activeStrokeTick
            val _laserTick = laserFrameTick
            val _bmpVer = bitmapVersion
            val _rev = slide.revision

            drawIntoCanvas { composeCanvas ->
                val nc = composeCanvas.nativeCanvas
                nc.save()
                nc.translate(stageOriginX, stageOriginY)
                nc.scale(currentScale, currentScale)

                val stageRect = RectF(0f, 0f, StageSpec.WIDTH, StageSpec.HEIGHT)

                // Subtle drop shadow around 16:9 stage
                if (settings.showStageFrame || slide.backgroundImagePath != null) {
                    val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = if (surface.isDark) 0x55000000 else 0x22000000
                        style = Paint.Style.FILL
                    }
                    nc.drawRoundRect(
                        RectF(6f, 10f, StageSpec.WIDTH + 6f, StageSpec.HEIGHT + 10f),
                        10f, 10f, shadowPaint
                    )
                }

                // Stage surface color fill (or full-bleed when stage frame is hidden and no slide image)
                val bgPaint = Paint().apply { color = surface.colorArgb.toInt() }
                if (!settings.showStageFrame && slide.backgroundImagePath == null) {
                    val visLeft = -stageOriginX / currentScale
                    val visTop = -stageOriginY / currentScale
                    val visRight = (size.width - stageOriginX) / currentScale
                    val visBottom = (size.height - stageOriginY) / currentScale
                    nc.drawRect(visLeft, visTop, visRight, visBottom, bgPaint)
                    StrokeRenderer.drawGridPattern(nc, grid, surface, visLeft, visTop, visRight, visBottom)
                } else {
                    nc.drawRect(stageRect, bgPaint)
                    val bgPath = slide.backgroundImagePath
                    if (bgPath != null) {
                        BitmapMemoryCache.get(bgPath, 1920)?.let { bmp ->
                            StrokeRenderer.drawBackgroundBitmapFitted(nc, bmp)
                        }
                    }
                    if (grid != GridPattern.BLANK) {
                        nc.save()
                        nc.clipRect(stageRect)
                        StrokeRenderer.drawGridPattern(nc, grid, surface)
                        nc.restore()
                    }
                }

                // 1920x1080 fast cached committed annotations layer
                if (!committedBitmap.isRecycled) {
                    nc.drawBitmap(committedBitmap, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG))
                }

                // Any margin doodles drawn outside the 1920x1080 stage frame
                if (hasOutOfBoundsElements) {
                    for (st in slide.strokes) {
                        if (isStrokeOutsideStage(st)) {
                            StrokeRenderer.drawStroke(nc, st, settings.pressureSensitivity, settings.curveSmoothing)
                        }
                    }
                    for (sh in slide.shapes) {
                        if (isShapeOutsideStage(sh)) {
                            StrokeRenderer.drawShape(nc, sh)
                        }
                    }
                }

                // Live in-progress stroke (drawn direct for lowest latency)
                activeStrokeMeta?.let { meta ->
                    if (activeStrokePoints.isNotEmpty()) {
                        StrokeRenderer.drawStroke(
                            nc,
                            meta.copy(points = activeStrokePoints),
                            settings.pressureSensitivity,
                            settings.curveSmoothing
                        )
                    }
                }

                // Live shape rubber-band preview
                activeShapePreview?.let { sh ->
                    StrokeRenderer.drawShape(nc, sh)
                }

                // Crisp subtle 16:9 broadcast frame guide border
                if (settings.showStageFrame || slide.backgroundImagePath != null) {
                    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = if (surface.isDark) 0x33FFFFFF else 0x260F172A
                        strokeWidth = 2f / currentScale.coerceAtLeast(0.25f)
                        style = Paint.Style.STROKE
                    }
                    nc.drawRect(stageRect, borderPaint)
                }

                // Selection bounds & corner resize/rotate handles
                selectedObject?.let { sel ->
                    drawSelectionHandles(nc, slide, sel, currentScale, sansTypeface, monoTypeface)
                }

                // Eraser live contact ring
                eraserCursorStage?.let { pos ->
                    val fillP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = if (surface.isDark) 0x24FFFFFF else 0x1A0F172A
                        style = Paint.Style.FILL
                    }
                    val ringP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = if (surface.isDark) 0xCCFFFFFF.toInt() else 0xCC1E293B.toInt()
                        strokeWidth = 2.2f / currentScale.coerceAtLeast(0.25f)
                        style = Paint.Style.STROKE
                    }
                    nc.drawCircle(pos.x, pos.y, eraserRadius, fillP)
                    nc.drawCircle(pos.x, pos.y, eraserRadius, ringP)
                }

                // Stylus hover nib indicator
                hoverCursorStage?.let { pos ->
                    val r = when (activeTool) {
                        DrawingTool.ERASER -> eraserRadius
                        DrawingTool.SELECT, DrawingTool.TEXT -> 10f / currentScale
                        else -> max(activeBrush.width * 0.5f, 4f / currentScale)
                    }
                    val ringP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = if (activeTool == DrawingTool.ERASER) {
                            if (surface.isDark) 0xAAFFFFFF.toInt() else 0xAA0F172A.toInt()
                        } else {
                            (activeBrush.colorArgb.toInt() and 0x00FFFFFF) or 0xAA000000.toInt()
                        }
                        strokeWidth = 2f / currentScale.coerceAtLeast(0.25f)
                        style = Paint.Style.STROKE
                    }
                    nc.drawCircle(pos.x, pos.y, r, ringP)
                }

                // Fading glowing laser pointer comet trail (for YouTube Live!)
                if (laserPoints.isNotEmpty()) {
                    drawLaserTrail(nc, laserPoints, laserColorArgb, laserSize)
                }

                nc.restore()
            }
        }

        // Subtle floating empty-canvas welcome cue (vanishes instantly on first stroke or PPT import)
        if (slide.isEmpty) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 32.dp)
            ) {
                Text(
                    text = if (settings.palmRejection) {
                        stringResource(R.string.hint_palm_on)
                    } else {
                        stringResource(R.string.hint_stylus_ready)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (surface.isDark) {
                        Color.White.copy(alpha = 0.24f)
                    } else {
                        Color(0xFF0F172A).copy(alpha = 0.28f)
                    }
                )
            }
        }

        // Live rotation angle badge while rotating an image overlay
        liveRotationLabel?.let { angleText ->
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = chrome.dockBackground,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 84.dp)
                    .border(1.dp, chrome.dockBorder, RoundedCornerShape(20.dp))
            ) {
                Text(
                    text = angleText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }

        // Contextual mini action bar for the selected floating image, text, or shape
        selectedObject?.let { sel ->
            val anchorStage: Offset? = when (sel) {
                is SelectedObject.Image -> slide.images.firstOrNull { it.id == sel.id }?.let {
                    Offset(it.centerX, it.centerY + it.height * 0.5f)
                }

                is SelectedObject.Text -> slide.texts.firstOrNull { it.id == sel.id }?.let {
                    val b = StrokeRenderer.measureTextBounds(it, sansTypeface, monoTypeface)
                    Offset(b.centerX(), b.bottom)
                }

                is SelectedObject.Shape -> slide.shapes.firstOrNull { it.id == sel.id }?.let {
                    Offset((it.startX + it.endX) * 0.5f, max(it.startY, it.endY))
                }
            }
            if (anchorStage != null) {
                val screenPos = stageToScreen(anchorStage.x, anchorStage.y)
                val barW = with(density) { 188.dp.toPx() }
                val xPx = (screenPos.x - barW * 0.5f).coerceIn(16f, (viewW - barW - 16f).coerceAtLeast(16f))
                val yPx = (screenPos.y + with(density) { 14.dp.toPx() })
                    .coerceIn(with(density) { 80.dp.toPx() }, (viewH - with(density) { 150.dp.toPx() }).coerceAtLeast(80f))

                val isLockedImage = (sel as? SelectedObject.Image)?.let { s ->
                    slide.images.firstOrNull { it.id == s.id }?.locked == true
                } ?: false

                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .offset { IntOffset(xPx.roundToInt(), yPx.roundToInt()) }
                        .shadow(10.dp, RoundedCornerShape(24.dp))
                        .clip(RoundedCornerShape(24.dp))
                        .background(chrome.dockBackground)
                        .border(1.dp, chrome.dockBorder, RoundedCornerShape(24.dp))
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                        .testTag("selection_action_bar")
                ) {
                    if (sel is SelectedObject.Text) {
                        MiniActionIcon(
                            icon = Icons.Rounded.Edit,
                            description = "Edit text",
                            onClick = { onEditText(sel.id) }
                        )
                    }
                    if (sel is SelectedObject.Image) {
                        MiniActionIcon(
                            icon = if (isLockedImage) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                            description = if (isLockedImage) "Unlock image" else "Lock image",
                            tint = if (isLockedImage) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            onClick = onToggleLockImage
                        )
                    }
                    MiniActionIcon(
                        icon = Icons.Rounded.ContentCopy,
                        description = "Duplicate object",
                        onClick = onDuplicateSelected
                    )
                    MiniActionIcon(
                        icon = Icons.Rounded.DeleteOutline,
                        description = "Delete object",
                        tint = MaterialTheme.colorScheme.error,
                        onClick = onDeleteSelected
                    )
                }
            }
        }
    }
}

@Composable
private fun MiniActionIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = tint,
            modifier = Modifier.size(19.dp)
        )
    }
}

private fun drawSelectionHandles(
    canvas: AndroidCanvas,
    slide: SlideContent,
    selected: SelectedObject,
    currentScale: Float,
    sans: android.graphics.Typeface?,
    mono: android.graphics.Typeface?
) {
    val inv = 1f / currentScale.coerceAtLeast(0.25f)
    val accent = 0xFF3B6EF5.toInt()
    val strokeP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = accent
        strokeWidth = 2.4f * inv
        style = Paint.Style.STROKE
    }
    val handleFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        style = Paint.Style.FILL
    }
    val handleRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = accent
        strokeWidth = 2.8f * inv
        style = Paint.Style.STROKE
    }
    val handleR = 11f * inv

    when (selected) {
        is SelectedObject.Image -> {
            val img = slide.images.firstOrNull { it.id == selected.id } ?: return
            canvas.save()
            canvas.translate(img.centerX, img.centerY)
            canvas.rotate(img.rotationDeg)
            val hw = img.width * 0.5f
            val hh = img.height * 0.5f
            canvas.drawRect(-hw, -hh, hw, hh, strokeP)
            if (!img.locked) {
                // Resize corner handle (bottom-right)
                canvas.drawCircle(hw, hh, handleR, handleFill)
                canvas.drawCircle(hw, hh, handleR, handleRing)
                // Visual corner dots
                canvas.drawCircle(-hw, -hh, handleR * 0.55f, handleFill)
                canvas.drawCircle(-hw, -hh, handleR * 0.55f, handleRing)
                canvas.drawCircle(hw, -hh, handleR * 0.55f, handleFill)
                canvas.drawCircle(hw, -hh, handleR * 0.55f, handleRing)
                canvas.drawCircle(-hw, hh, handleR * 0.55f, handleFill)
                canvas.drawCircle(-hw, hh, handleR * 0.55f, handleRing)
                // Rotation stem handle (top center)
                val stemLen = 40f * inv
                canvas.drawLine(0f, -hh, 0f, -hh - stemLen, strokeP)
                canvas.drawCircle(0f, -hh - stemLen, handleR * 0.95f, handleFill)
                canvas.drawCircle(0f, -hh - stemLen, handleR * 0.95f, handleRing)
            }
            canvas.restore()
        }

        is SelectedObject.Text -> {
            val txt = slide.texts.firstOrNull { it.id == selected.id } ?: return
            val b = StrokeRenderer.measureTextBounds(txt, sans, mono)
            canvas.drawRoundRect(b, 8f * inv, 8f * inv, strokeP)
        }

        is SelectedObject.Shape -> {
            val sh = slide.shapes.firstOrNull { it.id == selected.id } ?: return
            val pad = sh.strokeWidth + 10f * inv
            val r = RectF(
                min(sh.startX, sh.endX) - pad,
                min(sh.startY, sh.endY) - pad,
                max(sh.startX, sh.endX) + pad,
                max(sh.startY, sh.endY) + pad
            )
            canvas.drawRoundRect(r, 8f * inv, 8f * inv, strokeP)
        }
    }
}

private fun drawLaserTrail(
    canvas: AndroidCanvas,
    points: List<LaserPoint>,
    colorArgb: Long,
    baseSize: Float
) {
    val now = System.currentTimeMillis()
    val baseRgb = colorArgb.toInt()
    val r = AndroidColor.red(baseRgb)
    val g = AndroidColor.green(baseRgb)
    val b = AndroidColor.blue(baseRgb)

    val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    for (i in 1 until points.size) {
        val a = points[i - 1]
        val c = points[i]
        // Break trail if user lifted stylus between taps
        if (c.timestampMs - a.timestampMs > 180L) continue
        val age = (now - c.timestampMs).toFloat()
        val life = (1f - age / LASER_LIFETIME_MS).coerceIn(0f, 1f)
        if (life <= 0.02f) continue

        glowPaint.color = AndroidColor.argb((life * 110).toInt(), r, g, b)
        glowPaint.strokeWidth = baseSize * (1.2f + life * 1.4f)
        canvas.drawLine(a.x, a.y, c.x, c.y, glowPaint)

        corePaint.color = AndroidColor.argb((life * 245).toInt(), min(255, r + 90), min(255, g + 90), min(255, b + 90))
        corePaint.strokeWidth = max(2f, baseSize * 0.55f * life)
        canvas.drawLine(a.x, a.y, c.x, c.y, corePaint)
    }

    // Glowing tip dot at the newest point
    val head = points.last()
    val headLife = (1f - (now - head.timestampMs).toFloat() / LASER_LIFETIME_MS).coerceIn(0f, 1f)
    if (headLife > 0.05f) {
        val haloP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.argb((headLife * 95).toInt(), r, g, b)
        }
        val dotP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.argb((headLife * 255).toInt(), 255, 255, 255)
        }
        canvas.drawCircle(head.x, head.y, baseSize * 1.45f * headLife, haloP)
        canvas.drawCircle(head.x, head.y, baseSize * 0.52f * headLife, dotP)
    }
}

private fun normalizedPressure(raw: Float, isStylus: Boolean): Float {
    if (!isStylus) return 0.5f
    if (raw <= 0.001f) return 0.5f
    return raw.coerceIn(0.08f, 1f)
}

private fun isStrokeOutsideStage(stroke: InkStroke): Boolean {
    val margin = stroke.baseWidth
    return stroke.points.any {
        it.x < -margin || it.x > StageSpec.WIDTH + margin ||
            it.y < -margin || it.y > StageSpec.HEIGHT + margin
    }
}

private fun isShapeOutsideStage(shape: ShapeElement): Boolean {
    val m = shape.strokeWidth + 20f
    return shape.startX < -m || shape.endX < -m ||
        shape.startX > StageSpec.WIDTH + m || shape.endX > StageSpec.WIDTH + m ||
        shape.startY < -m || shape.endY < -m ||
        shape.startY > StageSpec.HEIGHT + m || shape.endY > StageSpec.HEIGHT + m
}

private fun computeCentroid(changes: List<androidx.compose.ui.input.pointer.PointerInputChange>): Offset {
    var sx = 0f
    var sy = 0f
    for (c in changes) {
        sx += c.position.x
        sy += c.position.y
    }
    val n = changes.size.coerceAtLeast(1)
    return Offset(sx / n, sy / n)
}

private fun computeSpan(
    changes: List<androidx.compose.ui.input.pointer.PointerInputChange>,
    centroid: Offset
): Float {
    var sum = 0f
    for (c in changes) {
        sum += (c.position - centroid).getDistance()
    }
    return sum / changes.size.coerceAtLeast(1)
}
