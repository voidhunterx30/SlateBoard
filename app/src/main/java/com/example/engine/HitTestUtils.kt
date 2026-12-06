package com.example.engine

import com.example.model.ImageOverlay
import com.example.model.InkStroke
import com.example.model.ShapeElement
import com.example.model.ShapeType
import com.example.model.StrokePoint
import com.example.model.TextElement
import java.util.UUID
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

object HitTestUtils {

    fun distancePointToSegment(
        px: Float,
        py: Float,
        ax: Float,
        ay: Float,
        bx: Float,
        by: Float
    ): Float {
        val dx = bx - ax
        val dy = by - ay
        val lenSq = dx * dx + dy * dy
        if (lenSq < 0.0001f) return hypot(px - ax, py - ay)
        val t = (((px - ax) * dx + (py - ay) * dy) / lenSq).coerceIn(0f, 1f)
        val projX = ax + t * dx
        val projY = ay + t * dy
        return hypot(px - projX, py - projY)
    }

    fun hitTestStroke(stroke: InkStroke, x: Float, y: Float, eraserRadius: Float): Boolean {
        val pts = stroke.points
        if (pts.isEmpty()) return false
        val threshold = eraserRadius + stroke.baseWidth * 0.55f
        if (pts.size == 1) {
            return hypot(x - pts[0].x, y - pts[0].y) <= threshold
        }
        for (i in 0 until pts.lastIndex) {
            val a = pts[i]
            val b = pts[i + 1]
            // Fast AABB reject
            if (x < min(a.x, b.x) - threshold || x > max(a.x, b.x) + threshold) continue
            if (y < min(a.y, b.y) - threshold || y > max(a.y, b.y) + threshold) continue
            if (distancePointToSegment(x, y, a.x, a.y, b.x, b.y) <= threshold) return true
        }
        return false
    }

    /**
     * Precision eraser: splits a stroke around points touched by the eraser circle
     * without painting white cover-up blobs over imported PPTX/PDF slides.
     */
    fun precisionEraseStroke(
        stroke: InkStroke,
        x: Float,
        y: Float,
        eraserRadius: Float
    ): Pair<Boolean, List<InkStroke>> {
        val pts = stroke.points
        if (pts.isEmpty()) return false to emptyList()
        val threshold = eraserRadius + stroke.baseWidth * 0.35f

        // Subdivide long segments slightly if stroke is hit so erasing long straight strokes feels smooth
        if (!hitTestStroke(stroke, x, y, eraserRadius)) {
            return false to listOf(stroke)
        }

        val dense = ArrayList<StrokePoint>(pts.size)
        val maxStep = (eraserRadius * 0.45f).coerceIn(6f, 16f)
        dense.add(pts[0])
        for (i in 1 until pts.size) {
            val a = pts[i - 1]
            val b = pts[i]
            val dist = hypot(b.x - a.x, b.y - a.y)
            if (dist > maxStep) {
                val steps = (dist / maxStep).toInt().coerceAtMost(40)
                for (s in 1 until steps) {
                    val t = s.toFloat() / steps.toFloat()
                    dense.add(
                        StrokePoint(
                            x = a.x + (b.x - a.x) * t,
                            y = a.y + (b.y - a.y) * t,
                            pressure = a.pressure + (b.pressure - a.pressure) * t
                        )
                    )
                }
            }
            dense.add(b)
        }

        val chunks = mutableListOf<MutableList<StrokePoint>>()
        var current = mutableListOf<StrokePoint>()
        var removedAny = false

        for (pt in dense) {
            if (hypot(pt.x - x, pt.y - y) <= threshold) {
                removedAny = true
                if (current.size >= 2) {
                    chunks.add(current)
                }
                current = mutableListOf()
            } else {
                current.add(pt)
            }
        }
        if (current.size >= 2) {
            chunks.add(current)
        }

        if (!removedAny) return false to listOf(stroke)

        val result = chunks.mapIndexed { idx, chunk ->
            stroke.copy(
                id = if (idx == 0) stroke.id else UUID.randomUUID().toString(),
                points = chunk
            )
        }
        return true to result
    }

    fun hitTestShape(shape: ShapeElement, x: Float, y: Float, radius: Float): Boolean {
        val pad = radius + shape.strokeWidth * 0.7f
        val left = min(shape.startX, shape.endX)
        val top = min(shape.startY, shape.endY)
        val right = max(shape.startX, shape.endX)
        val bottom = max(shape.startY, shape.endY)

        if (x < left - pad || x > right + pad || y < top - pad || y > bottom + pad) return false

        return when (shape.type) {
            ShapeType.LINE, ShapeType.DASHED_LINE, ShapeType.ARROW, ShapeType.DOUBLE_ARROW ->
                distancePointToSegment(x, y, shape.startX, shape.startY, shape.endX, shape.endY) <= pad

            ShapeType.RECTANGLE, ShapeType.ROUNDED_RECT -> {
                if (shape.filled && x in left..right && y in top..bottom) return true
                distancePointToSegment(x, y, left, top, right, top) <= pad ||
                    distancePointToSegment(x, y, right, top, right, bottom) <= pad ||
                    distancePointToSegment(x, y, right, bottom, left, bottom) <= pad ||
                    distancePointToSegment(x, y, left, bottom, left, top) <= pad
            }

            ShapeType.ELLIPSE -> {
                val cx = (left + right) * 0.5f
                val cy = (top + bottom) * 0.5f
                val rx = ((right - left) * 0.5f).coerceAtLeast(1f)
                val ry = ((bottom - top) * 0.5f).coerceAtLeast(1f)
                val norm = ((x - cx) * (x - cx)) / (rx * rx) + ((y - cy) * (y - cy)) / (ry * ry)
                if (shape.filled) norm <= 1.25f else norm in 0.55f..1.45f
            }

            ShapeType.TRIANGLE -> {
                val topX = (left + right) * 0.5f
                if (shape.filled && x in left..right && y in top..bottom) return true
                distancePointToSegment(x, y, topX, top, right, bottom) <= pad ||
                    distancePointToSegment(x, y, right, bottom, left, bottom) <= pad ||
                    distancePointToSegment(x, y, left, bottom, topX, top) <= pad
            }

            ShapeType.RIGHT_TRIANGLE -> {
                if (shape.filled && x in left..right && y in top..bottom) return true
                distancePointToSegment(x, y, left, top, left, bottom) <= pad ||
                    distancePointToSegment(x, y, left, bottom, right, bottom) <= pad ||
                    distancePointToSegment(x, y, right, bottom, left, top) <= pad
            }

            ShapeType.AXES -> {
                val cx = (left + right) * 0.5f
                val cy = (top + bottom) * 0.5f
                distancePointToSegment(x, y, left, cy, right, cy) <= pad ||
                    distancePointToSegment(x, y, cx, top, cx, bottom) <= pad
            }
        }
    }

    fun toImageLocal(overlay: ImageOverlay, stageX: Float, stageY: Float): Pair<Float, Float> {
        val dx = stageX - overlay.centerX
        val dy = stageY - overlay.centerY
        val rad = Math.toRadians(-overlay.rotationDeg.toDouble())
        val c = cos(rad).toFloat()
        val s = sin(rad).toFloat()
        return (dx * c - dy * s) to (dx * s + dy * c)
    }

    fun hitTestImage(overlay: ImageOverlay, stageX: Float, stageY: Float, pad: Float = 16f): Boolean {
        val (lx, ly) = toImageLocal(overlay, stageX, stageY)
        val hw = overlay.width * 0.5f + pad
        val hh = overlay.height * 0.5f + pad
        return lx in -hw..hw && ly in -hh..hh
    }

    fun hitTestText(element: TextElement, stageX: Float, stageY: Float, pad: Float = 18f): Boolean {
        val bounds = StrokeRenderer.measureTextBounds(element)
        return stageX in (bounds.left - pad)..(bounds.right + pad) &&
            stageY in (bounds.top - pad)..(bounds.bottom + pad)
    }
}
