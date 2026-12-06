package com.example.model

import androidx.compose.runtime.Immutable
import com.example.ui.theme.DefaultSavedColors
import java.util.UUID

/**
 * Canonical 16:9 presentation coordinate space used for every slide.
 * All stylus ink, shapes, text, and image overlays are stored in this space so annotations
 * stay pixel-locked to imported PPTX/PDF/PNG slides across phones, tablets, and orientations,
 * and export identically to 1920x1080 PNG or multi-page PDF.
 */
object StageSpec {
    const val WIDTH = 1920f
    const val HEIGHT = 1080f
    const val EXPORT_WIDTH = 1920
    const val EXPORT_HEIGHT = 1080
    const val MIN_ZOOM = 0.35f
    const val MAX_ZOOM = 4.5f
}

enum class DrawingTool {
    SELECT,
    FOUNTAIN_PEN,
    BALLPOINT_PEN,
    CHALK_PEN,
    HIGHLIGHTER,
    ERASER,
    SHAPE,
    TEXT,
    LASER;

    fun isPenFamily(): Boolean =
        this == FOUNTAIN_PEN || this == BALLPOINT_PEN || this == CHALK_PEN
}

enum class EraserMode {
    STROKE,
    PRECISION
}

enum class ShapeType {
    LINE,
    DASHED_LINE,
    ARROW,
    DOUBLE_ARROW,
    RECTANGLE,
    ROUNDED_RECT,
    ELLIPSE,
    TRIANGLE,
    RIGHT_TRIANGLE,
    AXES
}

enum class CanvasSurface(
    val colorArgb: Long,
    val gridLineArgb: Long,
    val outerSurroundArgb: Long,
    val isDark: Boolean
) {
    STUDIO_CHALK(
        colorArgb = 0xFF141D1A,
        gridLineArgb = 0x26E2F0E9,
        outerSurroundArgb = 0xFF0B100E,
        isDark = true
    ),
    OBSIDIAN(
        colorArgb = 0xFF0E1117,
        gridLineArgb = 0x24CBD5E1,
        outerSurroundArgb = 0xFF06080B,
        isDark = true
    ),
    PURE_PAPER(
        colorArgb = 0xFFFAF9F5,
        gridLineArgb = 0x221E293B,
        outerSurroundArgb = 0xFFE5E3DC,
        isDark = false
    ),
    WARM_IVORY(
        colorArgb = 0xFFF4EDE0,
        gridLineArgb = 0x245C4B37,
        outerSurroundArgb = 0xFFDFD5C3,
        isDark = false
    ),
    BLUEPRINT(
        colorArgb = 0xFF0E2038,
        gridLineArgb = 0x2B7DD3FC,
        outerSurroundArgb = 0xFF081322,
        isDark = true
    );

    companion object {
        fun fromName(name: String?): CanvasSurface =
            entries.firstOrNull { it.name == name } ?: STUDIO_CHALK
    }
}

enum class GridPattern {
    BLANK,
    DOTS,
    GRAPH,
    RULED,
    ISOMETRIC,
    AXES;

    companion object {
        fun fromName(name: String?): GridPattern =
            entries.firstOrNull { it.name == name } ?: DOTS
    }
}

@Immutable
data class StrokePoint(
    val x: Float,
    val y: Float,
    val pressure: Float = 0.5f
)

@Immutable
data class InkStroke(
    val id: String = UUID.randomUUID().toString(),
    val points: List<StrokePoint>,
    val colorArgb: Long,
    val baseWidth: Float,
    val alpha: Float = 1f,
    val tool: DrawingTool = DrawingTool.FOUNTAIN_PEN,
    val createdAt: Long = System.currentTimeMillis()
)

@Immutable
data class ShapeElement(
    val id: String = UUID.randomUUID().toString(),
    val type: ShapeType,
    val startX: Float,
    val startY: Float,
    val endX: Float,
    val endY: Float,
    val colorArgb: Long,
    val strokeWidth: Float,
    val alpha: Float = 1f,
    val filled: Boolean = false
)

@Immutable
data class TextElement(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val x: Float,
    val y: Float,
    val fontSize: Float = 42f,
    val colorArgb: Long,
    val bold: Boolean = false,
    val mono: Boolean = false
)

@Immutable
data class ImageOverlay(
    val id: String = UUID.randomUUID().toString(),
    val filePath: String,
    val centerX: Float,
    val centerY: Float,
    val width: Float,
    val height: Float,
    val rotationDeg: Float = 0f,
    val locked: Boolean = false,
    val alpha: Float = 1f
)

@Immutable
data class SlideContent(
    val id: String = UUID.randomUUID().toString(),
    val boardId: String,
    val orderIndex: Int,
    val title: String = "",
    val backgroundImagePath: String? = null,
    val surfaceOverride: CanvasSurface? = null,
    val gridOverride: GridPattern? = null,
    val strokes: List<InkStroke> = emptyList(),
    val shapes: List<ShapeElement> = emptyList(),
    val texts: List<TextElement> = emptyList(),
    val images: List<ImageOverlay> = emptyList(),
    val revision: Long = 0L
) {
    val hasAnnotations: Boolean
        get() = strokes.isNotEmpty() || shapes.isNotEmpty() || texts.isNotEmpty() || images.isNotEmpty()

    val isEmpty: Boolean
        get() = backgroundImagePath == null && !hasAnnotations

    fun effectiveSurface(defaultSurface: CanvasSurface): CanvasSurface =
        surfaceOverride ?: defaultSurface

    fun effectiveGrid(defaultGrid: GridPattern): GridPattern =
        gridOverride ?: defaultGrid
}

@Immutable
data class BoardSummary(
    val id: String,
    val title: String,
    val defaultSurface: CanvasSurface,
    val defaultGrid: GridPattern,
    val slideCount: Int,
    val activeSlideIndex: Int,
    val updatedAt: Long,
    val previewImagePath: String? = null
)

@Immutable
data class StudioSettings(
    val palmRejection: Boolean = false,
    val pressureSensitivity: Boolean = true,
    val curveSmoothing: Boolean = true,
    val hoverCursor: Boolean = true,
    val keepScreenOn: Boolean = true,
    val showTimer: Boolean = false,
    val showStageFrame: Boolean = true,
    val savedColors: List<Long> = DefaultSavedColors
)

@Immutable
data class ToolBrushConfig(
    val colorArgb: Long,
    val width: Float,
    val alpha: Float = 1f
)

sealed class SelectedObject {
    data class Image(val id: String) : SelectedObject()
    data class Text(val id: String) : SelectedObject()
    data class Shape(val id: String) : SelectedObject()
}

data class LaserPoint(
    val x: Float,
    val y: Float,
    val timestampMs: Long
)

data class SlideSnapshot(
    val strokes: List<InkStroke>,
    val shapes: List<ShapeElement>,
    val texts: List<TextElement>,
    val images: List<ImageOverlay>
) {
    companion object {
        fun from(slide: SlideContent) = SlideSnapshot(
            strokes = slide.strokes,
            shapes = slide.shapes,
            texts = slide.texts,
            images = slide.images
        )
    }
}

enum class ActivePopover {
    NONE,
    PEN_SETTINGS,
    HIGHLIGHTER_SETTINGS,
    ERASER_SETTINGS,
    SHAPE_SETTINGS,
    LASER_SETTINGS,
    COLOR_STUDIO,
    SURFACE_GRID
}

enum class ActiveSheet {
    NONE,
    BOARDS,
    SLIDE_TRAY,
    IMPORT,
    EXPORT,
    SETTINGS
}

@Immutable
data class ImportProgress(
    val label: String,
    val current: Int,
    val total: Int
)

val QuickMathSymbols = listOf(
    "∫", "∑", "√", "π", "θ", "α", "β", "γ", "Δ", "λ", "ω",
    "∞", "±", "≈", "≠", "≤", "≥", "→", "⇒", "×", "÷", "²", "³", "°", "∈", "∀"
)
