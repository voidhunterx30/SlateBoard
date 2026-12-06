package com.example.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.example.model.CanvasSurface
import com.example.model.DrawingTool
import com.example.model.GridPattern
import com.example.model.ImageOverlay
import com.example.model.InkStroke
import com.example.model.ShapeElement
import com.example.model.ShapeType
import com.example.model.SlideContent
import com.example.model.StageSpec
import com.example.model.StrokePoint
import com.example.model.TextElement
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Shared native Android Canvas renderer for high-speed committed-layer caching,
 * live active stroke drawing, slide thumbnails, and 1:1 1920x1080 PNG/PDF export.
 */
object StrokeRenderer {

    private fun argbWithAlpha(colorArgb: Long, alphaMultiplier: Float): Int {
        val base = colorArgb.toInt()
        val origAlpha = Color.alpha(base)
        val newAlpha = (origAlpha * alphaMultiplier.coerceIn(0f, 1f)).toInt().coerceIn(0, 255)
        return Color.argb(newAlpha, Color.red(base), Color.green(base), Color.blue(base))
    }

    fun drawGridPattern(
        canvas: Canvas,
        pattern: GridPattern,
        surface: CanvasSurface,
        left: Float = 0f,
        top: Float = 0f,
        right: Float = StageSpec.WIDTH,
        bottom: Float = StageSpec.HEIGHT
    ) {
        if (pattern == GridPattern.BLANK) return

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = surface.gridLineArgb.toInt()
            strokeWidth = 1.6f
            style = Paint.Style.STROKE
        }

        when (pattern) {
            GridPattern.BLANK -> Unit
            GridPattern.DOTS -> {
                paint.style = Paint.Style.FILL
                val step = 48f
                val startX = (left / step).toInt() * step
                val startY = (top / step).toInt() * step
                var y = startY
                while (y <= bottom) {
                    var x = startX
                    while (x <= right) {
                        canvas.drawCircle(x, y, 2.3f, paint)
                        x += step
                    }
                    y += step
                }
            }

            GridPattern.GRAPH -> {
                val step = 48f
                val majorEvery = 5
                val majorPaint = Paint(paint).apply {
                    strokeWidth = 2.4f
                    color = argbWithAlpha(surface.gridLineArgb, 1.55f)
                }
                val startXi = (left / step).toInt()
                val endXi = (right / step).toInt()
                for (xi in startXi..endXi) {
                    val x = xi * step
                    canvas.drawLine(x, top, x, bottom, if (xi % majorEvery == 0) majorPaint else paint)
                }
                val startYi = (top / step).toInt()
                val endYi = (bottom / step).toInt()
                for (yi in startYi..endYi) {
                    val y = yi * step
                    canvas.drawLine(left, y, right, y, if (yi % majorEvery == 0) majorPaint else paint)
                }
            }

            GridPattern.RULED -> {
                val step = 64f
                val startY = ((top / step).toInt() * step).coerceAtLeast(top + step)
                var y = startY
                while (y <= bottom) {
                    canvas.drawLine(left, y, right, y, paint)
                    y += step
                }
                // Subtle left margin rule inside stage
                val marginPaint = Paint(paint).apply {
                    color = if (surface.isDark) 0x33FF6B6B else 0x33DC2626
                    strokeWidth = 2f
                }
                if (160f in left..right) {
                    canvas.drawLine(160f, top, 160f, bottom, marginPaint)
                }
            }

            GridPattern.ISOMETRIC -> {
                val spacing = 64f
                val dx = spacing * cos(Math.toRadians(30.0)).toFloat()
                val dy = spacing * sin(Math.toRadians(30.0)).toFloat()
                val width = right - left
                val height = bottom - top
                val span = width + height
                // Vertical lines
                var x = (left / dx).toInt() * dx
                while (x <= right) {
                    canvas.drawLine(x, top, x, bottom, paint)
                    x += dx
                }
                // +30 deg & -30 deg diagonals
                val slope = dy / dx
                var intercept = top - span
                while (intercept <= bottom + span) {
                    canvas.drawLine(left, intercept, right, intercept + width * slope, paint)
                    canvas.drawLine(left, intercept, right, intercept - width * slope, paint)
                    intercept += spacing
                }
            }

            GridPattern.AXES -> {
                // Soft background graph first
                drawGridPattern(canvas, GridPattern.GRAPH, surface, left, top, right, bottom)
                val cx = StageSpec.WIDTH / 2f
                val cy = StageSpec.HEIGHT / 2f
                val axisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = if (surface.isDark) 0xAA94A3B8.toInt() else 0xAA334155.toInt()
                    strokeWidth = 3.5f
                    style = Paint.Style.STROKE
                    strokeCap = Paint.Cap.ROUND
                }
                canvas.drawLine(left + 48f, cy, right - 48f, cy, axisPaint)
                canvas.drawLine(cx, top + 48f, cx, bottom - 48f, axisPaint)
                drawArrowHead(canvas, right - 48f, cy, 0f, 18f, axisPaint)
                drawArrowHead(canvas, cx, top + 48f, (-Math.PI / 2.0).toFloat(), 18f, axisPaint)
                // Ticks along axes
                val tick = 48f
                var tx = cx + tick
                while (tx < right - 72f) {
                    canvas.drawLine(tx, cy - 8f, tx, cy + 8f, axisPaint)
                    tx += tick
                }
                tx = cx - tick
                while (tx > left + 72f) {
                    canvas.drawLine(tx, cy - 8f, tx, cy + 8f, axisPaint)
                    tx -= tick
                }
                var ty = cy + tick
                while (ty < bottom - 72f) {
                    canvas.drawLine(cx - 8f, ty, cx + 8f, ty, axisPaint)
                    ty += tick
                }
                ty = cy - tick
                while (ty > top + 72f) {
                    canvas.drawLine(cx - 8f, ty, cx + 8f, ty, axisPaint)
                    ty -= tick
                }
            }
        }
    }

    fun drawStroke(
        canvas: Canvas,
        stroke: InkStroke,
        pressureEnabled: Boolean = true,
        smoothingEnabled: Boolean = true
    ) {
        val pts = stroke.points
        if (pts.isEmpty()) return

        when (stroke.tool) {
            DrawingTool.HIGHLIGHTER -> drawHighlighterStroke(canvas, stroke, smoothingEnabled)
            DrawingTool.CHALK_PEN -> drawChalkStroke(canvas, stroke, smoothingEnabled)
            DrawingTool.FOUNTAIN_PEN -> {
                if (pressureEnabled && pts.size >= 2 && hasMeaningfulPressure(pts)) {
                    drawVariableWidthStroke(canvas, stroke)
                } else {
                    drawSmoothMonoStroke(canvas, stroke, smoothingEnabled, softTaper = true)
                }
            }

            else -> drawSmoothMonoStroke(canvas, stroke, smoothingEnabled, softTaper = false)
        }
    }

    private fun hasMeaningfulPressure(pts: List<StrokePoint>): Boolean {
        var minP = 1f
        var maxP = 0f
        for (p in pts) {
            if (p.pressure < minP) minP = p.pressure
            if (p.pressure > maxP) maxP = p.pressure
            if (maxP - minP > 0.04f) return true
        }
        return false
    }

    private fun drawSmoothMonoStroke(
        canvas: Canvas,
        stroke: InkStroke,
        smoothing: Boolean,
        softTaper: Boolean
    ) {
        val pts = stroke.points
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = argbWithAlpha(stroke.colorArgb, stroke.alpha)
            strokeWidth = stroke.baseWidth
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        if (pts.size == 1) {
            paint.style = Paint.Style.FILL
            canvas.drawCircle(pts[0].x, pts[0].y, stroke.baseWidth * 0.5f, paint)
            return
        }

        val path = buildSmoothPath(pts, smoothing)
        canvas.drawPath(path, paint)

        // Subtle endpoint rounding if very short stroke with taper
        if (softTaper && pts.size == 2) {
            paint.style = Paint.Style.FILL
            canvas.drawCircle(pts.last().x, pts.last().y, stroke.baseWidth * 0.48f, paint)
        }
    }

    /**
     * Smooth pressure-sensitive ribbon renderer using quadratic Bézier subdivision
     * and smoothly interpolated segment widths — ideal for 120Hz S-Pen / tablet styluses.
     */
    private fun drawVariableWidthStroke(canvas: Canvas, stroke: InkStroke) {
        val pts = stroke.points
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = argbWithAlpha(stroke.colorArgb, stroke.alpha)
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        if (pts.size == 1) {
            paint.style = Paint.Style.FILL
            val r = widthForPressure(stroke.baseWidth, pts[0].pressure) * 0.5f
            canvas.drawCircle(pts[0].x, pts[0].y, r, paint)
            return
        }

        var prevMidX = pts[0].x
        var prevMidY = pts[0].y
        var prevWidth = widthForPressure(stroke.baseWidth, pts[0].pressure)
        val segPath = Path()

        for (i in 1 until pts.size) {
            val prev = pts[i - 1]
            val curr = pts[i]
            val midX = if (i == pts.lastIndex) curr.x else (prev.x + curr.x) * 0.5f
            val midY = if (i == pts.lastIndex) curr.y else (prev.y + curr.y) * 0.5f
            val targetW = widthForPressure(stroke.baseWidth, curr.pressure)
            // Exponential smoothing on width avoids ugly bulging blobs
            val smoothW = prevWidth * 0.58f + targetW * 0.42f
            val segW = (prevWidth + smoothW) * 0.5f

            segPath.reset()
            segPath.moveTo(prevMidX, prevMidY)
            segPath.quadTo(prev.x, prev.y, midX, midY)
            paint.strokeWidth = segW
            canvas.drawPath(segPath, paint)

            prevMidX = midX
            prevMidY = midY
            prevWidth = smoothW
        }
    }

    private fun widthForPressure(baseWidth: Float, pressure: Float): Float {
        val normalized = pressure.coerceIn(0.08f, 1f)
        // Smooth nonlinear curve: light touch = 0.42x, medium (0.5) = 0.96x, firm = 1.55x
        val factor = 0.42f + (normalized * 1.13f)
        return (baseWidth * factor).coerceAtLeast(1.2f)
    }

    private fun drawHighlighterStroke(canvas: Canvas, stroke: InkStroke, smoothing: Boolean) {
        val pts = stroke.points
        val effectiveAlpha = (stroke.alpha * 0.34f).coerceIn(0.08f, 0.55f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = argbWithAlpha(stroke.colorArgb, effectiveAlpha)
            strokeWidth = stroke.baseWidth
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.SQUARE
            strokeJoin = Paint.Join.ROUND
        }
        if (pts.size == 1) {
            val half = stroke.baseWidth * 0.5f
            paint.style = Paint.Style.FILL
            canvas.drawRect(pts[0].x - half, pts[0].y - half, pts[0].x + half, pts[0].y + half, paint)
            return
        }
        canvas.drawPath(buildSmoothPath(pts, smoothing), paint)
    }

    private fun drawChalkStroke(canvas: Canvas, stroke: InkStroke, smoothing: Boolean) {
        val pts = stroke.points
        if (pts.isEmpty()) return
        val path = buildSmoothPath(pts, smoothing)
        // Layered dusty chalk effect: soft wide aura + core stroke + crisp offset bristle
        val outerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = argbWithAlpha(stroke.colorArgb, stroke.alpha * 0.24f)
            strokeWidth = stroke.baseWidth * 1.38f
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val midPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = argbWithAlpha(stroke.colorArgb, stroke.alpha * 0.62f)
            strokeWidth = stroke.baseWidth * 0.94f
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val grainPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = argbWithAlpha(stroke.colorArgb, stroke.alpha * 0.48f)
            strokeWidth = max(1.5f, stroke.baseWidth * 0.42f)
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            pathEffect = DashPathEffect(
                floatArrayOf(stroke.baseWidth * 0.45f, stroke.baseWidth * 0.32f, stroke.baseWidth * 0.22f, stroke.baseWidth * 0.28f),
                0f
            )
        }

        if (pts.size == 1) {
            outerPaint.style = Paint.Style.FILL
            midPaint.style = Paint.Style.FILL
            canvas.drawCircle(pts[0].x, pts[0].y, stroke.baseWidth * 0.65f, outerPaint)
            canvas.drawCircle(pts[0].x, pts[0].y, stroke.baseWidth * 0.42f, midPaint)
            return
        }

        canvas.drawPath(path, outerPaint)
        canvas.drawPath(path, midPaint)
        canvas.save()
        canvas.translate(stroke.baseWidth * 0.14f, -stroke.baseWidth * 0.11f)
        canvas.drawPath(path, grainPaint)
        canvas.restore()
    }

    private fun buildSmoothPath(pts: List<StrokePoint>, smoothing: Boolean): Path {
        val path = Path()
        path.moveTo(pts[0].x, pts[0].y)
        if (!smoothing || pts.size <= 2) {
            for (i in 1 until pts.size) {
                path.lineTo(pts[i].x, pts[i].y)
            }
            return path
        }
        for (i in 1 until pts.size - 1) {
            val midX = (pts[i].x + pts[i + 1].x) * 0.5f
            val midY = (pts[i].y + pts[i + 1].y) * 0.5f
            path.quadTo(pts[i].x, pts[i].y, midX, midY)
        }
        val last = pts.last()
        path.lineTo(last.x, last.y)
        return path
    }

    fun drawShape(canvas: Canvas, shape: ShapeElement) {
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = argbWithAlpha(shape.colorArgb, shape.alpha)
            strokeWidth = shape.strokeWidth
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val fillPaint = if (shape.filled) {
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = argbWithAlpha(shape.colorArgb, shape.alpha * 0.18f)
                style = Paint.Style.FILL
            }
        } else {
            null
        }

        val left = min(shape.startX, shape.endX)
        val top = min(shape.startY, shape.endY)
        val right = max(shape.startX, shape.endX)
        val bottom = max(shape.startY, shape.endY)
        val rect = RectF(left, top, right, bottom)

        when (shape.type) {
            ShapeType.LINE -> {
                canvas.drawLine(shape.startX, shape.startY, shape.endX, shape.endY, strokePaint)
            }

            ShapeType.DASHED_LINE -> {
                strokePaint.pathEffect = DashPathEffect(
                    floatArrayOf(shape.strokeWidth * 3.2f, shape.strokeWidth * 2.2f),
                    0f
                )
                canvas.drawLine(shape.startX, shape.startY, shape.endX, shape.endY, strokePaint)
            }

            ShapeType.ARROW -> {
                canvas.drawLine(shape.startX, shape.startY, shape.endX, shape.endY, strokePaint)
                val angle = atan2(shape.endY - shape.startY, shape.endX - shape.startX)
                val headLen = (shape.strokeWidth * 3.6f).coerceIn(18f, 44f)
                drawArrowHead(canvas, shape.endX, shape.endY, angle, headLen, strokePaint)
            }

            ShapeType.DOUBLE_ARROW -> {
                canvas.drawLine(shape.startX, shape.startY, shape.endX, shape.endY, strokePaint)
                val angle = atan2(shape.endY - shape.startY, shape.endX - shape.startX)
                val headLen = (shape.strokeWidth * 3.4f).coerceIn(16f, 40f)
                drawArrowHead(canvas, shape.endX, shape.endY, angle, headLen, strokePaint)
                drawArrowHead(canvas, shape.startX, shape.startY, angle + Math.PI.toFloat(), headLen, strokePaint)
            }

            ShapeType.RECTANGLE -> {
                fillPaint?.let { canvas.drawRect(rect, it) }
                canvas.drawRect(rect, strokePaint)
            }

            ShapeType.ROUNDED_RECT -> {
                val radius = min(rect.width(), rect.height()).coerceAtLeast(0f) * 0.14f
                fillPaint?.let { canvas.drawRoundRect(rect, radius, radius, it) }
                canvas.drawRoundRect(rect, radius, radius, strokePaint)
            }

            ShapeType.ELLIPSE -> {
                fillPaint?.let { canvas.drawOval(rect, it) }
                canvas.drawOval(rect, strokePaint)
            }

            ShapeType.TRIANGLE -> {
                val path = Path().apply {
                    moveTo((left + right) * 0.5f, top)
                    lineTo(right, bottom)
                    lineTo(left, bottom)
                    close()
                }
                fillPaint?.let { canvas.drawPath(path, it) }
                canvas.drawPath(path, strokePaint)
            }

            ShapeType.RIGHT_TRIANGLE -> {
                val path = Path().apply {
                    moveTo(left, top)
                    lineTo(left, bottom)
                    lineTo(right, bottom)
                    close()
                }
                fillPaint?.let { canvas.drawPath(path, it) }
                canvas.drawPath(path, strokePaint)
                // Crisp right-angle corner square marker
                val corner = min(rect.width(), rect.height()) * 0.14f
                if (corner >= 10f) {
                    val c = corner.coerceAtMost(28f)
                    canvas.drawLine(left, bottom - c, left + c, bottom - c, strokePaint)
                    canvas.drawLine(left + c, bottom - c, left + c, bottom, strokePaint)
                }
            }

            ShapeType.AXES -> {
                val cx = (left + right) * 0.5f
                val cy = (top + bottom) * 0.5f
                val headLen = (shape.strokeWidth * 3.2f).coerceIn(14f, 32f)
                canvas.drawLine(left, cy, right, cy, strokePaint)
                canvas.drawLine(cx, bottom, cx, top, strokePaint)
                if (rect.width() > 30f) {
                    drawArrowHead(canvas, right, cy, 0f, headLen, strokePaint)
                    drawArrowHead(canvas, left, cy, Math.PI.toFloat(), headLen, strokePaint)
                }
                if (rect.height() > 30f) {
                    drawArrowHead(canvas, cx, top, (-Math.PI / 2.0).toFloat(), headLen, strokePaint)
                    drawArrowHead(canvas, cx, bottom, (Math.PI / 2.0).toFloat(), headLen, strokePaint)
                }
                // Subtle evenly spaced ticks
                val step = max(28f, min(rect.width(), rect.height()) / 8f)
                val tickHalf = max(5f, shape.strokeWidth * 1.4f)
                var tx = cx + step
                while (tx < right - headLen) {
                    canvas.drawLine(tx, cy - tickHalf, tx, cy + tickHalf, strokePaint)
                    tx += step
                }
                tx = cx - step
                while (tx > left + headLen) {
                    canvas.drawLine(tx, cy - tickHalf, tx, cy + tickHalf, strokePaint)
                    tx -= step
                }
                var ty = cy + step
                while (ty < bottom - headLen) {
                    canvas.drawLine(cx - tickHalf, ty, cx + tickHalf, ty, strokePaint)
                    ty += step
                }
                ty = cy - step
                while (ty > top + headLen) {
                    canvas.drawLine(cx - tickHalf, ty, cx + tickHalf, ty, strokePaint)
                    ty -= step
                }
            }
        }
    }

    private fun drawArrowHead(
        canvas: Canvas,
        tipX: Float,
        tipY: Float,
        angleRad: Float,
        length: Float,
        paint: Paint
    ) {
        val spread = Math.toRadians(28.0).toFloat()
        val x1 = tipX - length * cos(angleRad - spread)
        val y1 = tipY - length * sin(angleRad - spread)
        val x2 = tipX - length * cos(angleRad + spread)
        val y2 = tipY - length * sin(angleRad + spread)
        canvas.drawLine(tipX, tipY, x1, y1, paint)
        canvas.drawLine(tipX, tipY, x2, y2, paint)
    }

    fun drawTextElement(
        canvas: Canvas,
        element: TextElement,
        sansTypeface: Typeface? = null,
        monoTypeface: Typeface? = null
    ) {
        if (element.text.isEmpty()) return
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = element.colorArgb.toInt()
            textSize = element.fontSize
            val base = if (element.mono) monoTypeface ?: Typeface.MONOSPACE else sansTypeface ?: Typeface.SANS_SERIF
            typeface = Typeface.create(base, if (element.bold) Typeface.BOLD else Typeface.NORMAL)
        }
        val lines = element.text.split("\n")
        val maxLineW = lines.maxOfOrNull { tp.measureText(it) }?.coerceAtLeast(40f) ?: 40f
        val layoutWidth = (maxLineW + 16f).toInt().coerceIn(40, 1700)
        val staticLayout = StaticLayout.Builder
            .obtain(element.text, 0, element.text.length, tp, layoutWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(4f, 1.12f)
            .setIncludePad(false)
            .build()

        canvas.save()
        canvas.translate(element.x, element.y)
        staticLayout.draw(canvas)
        canvas.restore()
    }

    fun measureTextBounds(
        element: TextElement,
        sansTypeface: Typeface? = null,
        monoTypeface: Typeface? = null
    ): RectF {
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = element.fontSize
            val base = if (element.mono) monoTypeface ?: Typeface.MONOSPACE else sansTypeface ?: Typeface.SANS_SERIF
            typeface = Typeface.create(base, if (element.bold) Typeface.BOLD else Typeface.NORMAL)
        }
        val lines = element.text.split("\n")
        val maxLineW = lines.maxOfOrNull { tp.measureText(it) }?.coerceAtLeast(48f) ?: 48f
        val layoutWidth = (maxLineW + 16f).toInt().coerceIn(48, 1700)
        val staticLayout = StaticLayout.Builder
            .obtain(element.text, 0, element.text.length, tp, layoutWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(4f, 1.12f)
            .setIncludePad(false)
            .build()
        return RectF(
            element.x - 10f,
            element.y - 8f,
            element.x + maxLineW + 12f,
            element.y + staticLayout.height + 10f
        )
    }

    fun drawImageOverlay(canvas: Canvas, overlay: ImageOverlay, bitmap: Bitmap) {
        canvas.save()
        canvas.translate(overlay.centerX, overlay.centerY)
        if (overlay.rotationDeg != 0f) {
            canvas.rotate(overlay.rotationDeg)
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            alpha = (overlay.alpha.coerceIn(0.05f, 1f) * 255).toInt()
        }
        val dst = RectF(
            -overlay.width * 0.5f,
            -overlay.height * 0.5f,
            overlay.width * 0.5f,
            overlay.height * 0.5f
        )
        canvas.drawBitmap(bitmap, null, dst, paint)
        canvas.restore()
    }

    fun drawBackgroundBitmapFitted(canvas: Canvas, bitmap: Bitmap) {
        val stageAspect = StageSpec.WIDTH / StageSpec.HEIGHT
        val bmpAspect = bitmap.width.toFloat() / bitmap.height.toFloat().coerceAtLeast(1f)
        val dst = if (bmpAspect >= stageAspect) {
            val h = StageSpec.WIDTH / bmpAspect
            val top = (StageSpec.HEIGHT - h) * 0.5f
            RectF(0f, top, StageSpec.WIDTH, top + h)
        } else {
            val w = StageSpec.HEIGHT * bmpAspect
            val left = (StageSpec.WIDTH - w) * 0.5f
            RectF(left, 0f, left + w, StageSpec.HEIGHT)
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(bitmap, null, dst, paint)
    }

    /**
     * Composites a complete 1920x1080 slide in strict layer order:
     * 1. Surface color -> 2. Imported PPTX/PDF/PNG background -> 3. Grid pattern
     * 4. Floating image overlays -> 5. Highlighters (behind crisp ink!) ->
     * 6. Shapes -> 7. Ink strokes -> 8. Text labels
     */
    fun renderSlideComposite(
        canvas: Canvas,
        slide: SlideContent,
        defaultSurface: CanvasSurface,
        defaultGrid: GridPattern,
        bitmapProvider: (String) -> Bitmap?,
        pressureEnabled: Boolean = true,
        smoothingEnabled: Boolean = true,
        sansTypeface: Typeface? = null,
        monoTypeface: Typeface? = null,
        drawBackground: Boolean = true
    ) {
        val surface = slide.effectiveSurface(defaultSurface)
        val grid = slide.effectiveGrid(defaultGrid)

        if (drawBackground) {
            canvas.drawColor(surface.colorArgb.toInt())
            val bgPath = slide.backgroundImagePath
            if (bgPath != null) {
                bitmapProvider(bgPath)?.let { drawBackgroundBitmapFitted(canvas, it) }
            } else {
                drawGridPattern(canvas, grid, surface)
            }
            if (bgPath != null && grid != GridPattern.BLANK) {
                drawGridPattern(canvas, grid, surface)
            }
        }

        // Floating placed images
        for (img in slide.images) {
            val bmp = bitmapProvider(img.filePath) ?: continue
            drawImageOverlay(canvas, img, bmp)
        }

        // Highlighters rendered beneath opaque pens so equations stay razor sharp
        for (stroke in slide.strokes) {
            if (stroke.tool == DrawingTool.HIGHLIGHTER) {
                drawStroke(canvas, stroke, pressureEnabled, smoothingEnabled)
            }
        }

        // Geometric shapes
        for (shape in slide.shapes) {
            drawShape(canvas, shape)
        }

        // Opaque ink & chalk strokes
        for (stroke in slide.strokes) {
            if (stroke.tool != DrawingTool.HIGHLIGHTER) {
                drawStroke(canvas, stroke, pressureEnabled, smoothingEnabled)
            }
        }

        // Text / equation labels
        for (text in slide.texts) {
            drawTextElement(canvas, text, sansTypeface, monoTypeface)
        }
    }

    fun segmentLength(a: StrokePoint, b: StrokePoint): Float = hypot(b.x - a.x, b.y - a.y)
}
