package com.example.media

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import com.example.model.StageSpec
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Generates 4 crisp, broadcast-ready 1920x1080 educational slides with dedicated
 * blank workspace areas so educators can immediately test stylus live-annotation.
 */
object SampleDeckGenerator {

    data class GeneratedSlide(val filePath: String, val title: String)

    fun generatePhysicsCalculusDeck(targetDir: File): List<GeneratedSlide> {
        if (!targetDir.exists()) targetDir.mkdirs()
        return listOf(
            renderSlide(targetDir, "01 · Projectile Motion") { canvas ->
                drawBaseTemplate(canvas, "PHYSICS 101  •  LIVE LECTURE", "01 / 04", 0xFF38BDF8.toInt())
                drawTitle(canvas, "Projectile Motion", "Derive time of flight, peak height & horizontal range")

                // Left side diagram box
                val diagBox = RectF(104f, 310f, 940f, 830f)
                drawCardBox(canvas, diagBox)
                drawAxes(canvas, 180f, 750f, 860f, 390f)
                // Parabolic trajectory curve
                val trajPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0xFF38BDF8.toInt()
                    strokeWidth = 6f
                    style = Paint.Style.STROKE
                    pathEffect = DashPathEffect(floatArrayOf(18f, 12f), 0f)
                }
                val path = Path().apply {
                    moveTo(180f, 750f)
                    quadTo(500f, 260f, 820f, 750f)
                }
                canvas.drawPath(path, trajPaint)
                // Initial velocity vector v0
                val vecPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0xFFFFD166.toInt()
                    strokeWidth = 7f
                    strokeCap = Paint.Cap.ROUND
                }
                canvas.drawLine(180f, 750f, 340f, 520f, vecPaint)
                drawLabel(canvas, "v₀", 270f, 560f, 34f, 0xFFFFD166.toInt(), bold = true)
                drawLabel(canvas, "θ", 256f, 732f, 30f, 0xFFE2E8F0.toInt(), bold = false)
                drawLabel(canvas, "H_max", 460f, 470f, 28f, 0xFF4ADE80.toInt(), bold = true)
                drawLabel(canvas, "Range (R)", 445f, 795f, 28f, 0xFF94A3B8.toInt(), bold = false)

                // Formula reminder chips at bottom left
                drawPill(canvas, 104f, 875f, "vₓ = v₀ cos θ", 0xFF1E293B.toInt(), 0xFF38BDF8.toInt())
                drawPill(canvas, 420f, 875f, "vᵧ = v₀ sin θ − gt", 0xFF1E293B.toInt(), 0xFFFFD166.toInt())

                // Right side open derivation area
                drawWorkZone(canvas, RectF(990f, 310f, 1816f, 940f), "LIVE DERIVATION WORKSPACE")
            },
            renderSlide(targetDir, "02 · Fundamental Theorem") { canvas ->
                drawBaseTemplate(canvas, "CALCULUS II  •  LIVE LECTURE", "02 / 04", 0xFF4ADE80.toInt())
                drawTitle(canvas, "Fundamental Theorem of Calculus", "Connecting definite integrals with antiderivatives")

                // Core formula hero strip
                val hero = RectF(104f, 300f, 1140f, 470f)
                drawCardBox(canvas, hero, borderColor = 0x554ADE80)
                drawLabel(canvas, "∫ₐᵇ f(x) dx  =  F(b) − F(a)", 160f, 405f, 58f, 0xFF4ADE80.toInt(), bold = true, mono = true)

                // Shaded area curve sketch
                val graphBox = RectF(104f, 515f, 900f, 940f)
                drawCardBox(canvas, graphBox)
                drawAxes(canvas, 175f, 865f, 835f, 575f)
                val fillPath = Path().apply {
                    moveTo(310f, 865f)
                    for (px in 310..690 step 8) {
                        val t = (px - 175f) / 600f
                        val py = 740f - sin(t * PI * 1.4).toFloat() * 110f - t * 35f
                        lineTo(px.toFloat(), py)
                    }
                    lineTo(690f, 865f)
                    close()
                }
                canvas.drawPath(fillPath, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x3A4ADE80 })
                val curvePath = Path().apply {
                    moveTo(190f, 770f)
                    for (px in 190..800 step 8) {
                        val t = (px - 175f) / 600f
                        val py = 740f - sin(t * PI * 1.4).toFloat() * 110f - t * 35f
                        lineTo(px.toFloat(), py)
                    }
                }
                canvas.drawPath(curvePath, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0xFF4ADE80.toInt()
                    strokeWidth = 6f
                    style = Paint.Style.STROKE
                })
                drawLabel(canvas, "a", 302f, 905f, 28f, 0xFFE2E8F0.toInt(), mono = true)
                drawLabel(canvas, "b", 682f, 905f, 28f, 0xFFE2E8F0.toInt(), mono = true)

                // Example problem work zone
                drawWorkZone(canvas, RectF(950f, 515f, 1816f, 940f), "EXAMPLE:  EVALUATE  ∫₀² (3x² − 4x + 1) dx")
                drawCardBox(canvas, RectF(1185f, 300f, 1816f, 470f))
                drawLabel(canvas, "Key Condition", 1225f, 360f, 26f, 0xFF94A3B8.toInt(), bold = true)
                drawLabel(canvas, "f(x) continuous on [a, b]", 1225f, 412f, 30f, 0xFFF8FAFC.toInt())
            },
            renderSlide(targetDir, "03 · Harmonic Waves") { canvas ->
                drawBaseTemplate(canvas, "WAVES & OPTICS  •  LIVE LECTURE", "03 / 04", 0xFFC084FC.toInt())
                drawTitle(canvas, "Simple Harmonic Motion", "Compare displacement, velocity, and phase shift")

                val waveBox = RectF(104f, 305f, 1816f, 640f)
                drawCardBox(canvas, waveBox)
                drawAxes(canvas, 170f, 472f, 1750f, 345f, extendDown = 595f)
                val sinPath = Path()
                val cosPath = Path()
                for (i in 0..320) {
                    val t = i / 320f
                    val px = 170f + t * 1540f
                    val sy = 472f - sin(t * PI * 4.0).toFloat() * 105f
                    val cy = 472f - cos(t * PI * 4.0).toFloat() * 82f
                    if (i == 0) {
                        sinPath.moveTo(px, sy)
                        cosPath.moveTo(px, cy)
                    } else {
                        sinPath.lineTo(px, sy)
                        cosPath.lineTo(px, cy)
                    }
                }
                canvas.drawPath(sinPath, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0xFFC084FC.toInt(); strokeWidth = 6f; style = Paint.Style.STROKE
                })
                canvas.drawPath(cosPath, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0xFF38BDF8.toInt(); strokeWidth = 4.5f; style = Paint.Style.STROKE
                    pathEffect = DashPathEffect(floatArrayOf(14f, 10f), 0f)
                })
                drawLabel(canvas, "— x(t) = A sin(ωt)", 1330f, 355f, 26f, 0xFFC084FC.toInt(), bold = true, mono = true)
                drawLabel(canvas, "-- v(t) = Aω cos(ωt)", 1330f, 392f, 26f, 0xFF38BDF8.toInt(), bold = true, mono = true)

                drawWorkZone(canvas, RectF(104f, 680f, 930f, 945f), "FIND ACCELERATION  a(t) = d²x / dt²")
                drawWorkZone(canvas, RectF(980f, 680f, 1816f, 945f), "SOLVE FOR PERIOD  T = 2π √(m / k)")
            },
            renderSlide(targetDir, "04 · Practice Problems") { canvas ->
                drawBaseTemplate(canvas, "Q&A CHECKPOINT  •  YOUTUBE LIVE", "04 / 04", 0xFFFF6B6B.toInt())
                drawTitle(canvas, "Live Chat Challenge", "Drop your answers in the stream chat before we solve!")

                drawWorkZone(canvas, RectF(104f, 310f, 645f, 935f), "Q1 · KINEMATICS")
                drawLabel(canvas, "A ball is launched at", 140f, 405f, 28f, 0xFFF1F5F9.toInt())
                drawLabel(canvas, "20 m/s at θ = 30°.", 140f, 448f, 28f, 0xFFFFD166.toInt(), bold = true)
                drawLabel(canvas, "Find max height H.", 140f, 495f, 26f, 0xFF94A3B8.toInt())

                drawWorkZone(canvas, RectF(690f, 310f, 1230f, 935f), "Q2 · INTEGRAL")
                drawLabel(canvas, "Evaluate the area:", 726f, 405f, 28f, 0xFFF1F5F9.toInt())
                drawLabel(canvas, "∫₁ᵉ (1 / x) dx  =  ?", 726f, 456f, 32f, 0xFF4ADE80.toInt(), bold = true, mono = true)

                drawWorkZone(canvas, RectF(1275f, 310f, 1816f, 935f), "Q3 · SPRING SHM")
                drawLabel(canvas, "m = 0.5 kg, k = 50 N/m", 1310f, 405f, 27f, 0xFFC084FC.toInt(), bold = true, mono = true)
                drawLabel(canvas, "Find angular freq ω.", 1310f, 452f, 26f, 0xFF94A3B8.toInt())
            }
        )
    }

    private fun renderSlide(targetDir: File, title: String, draw: (Canvas) -> Unit): GeneratedSlide {
        val bmp = Bitmap.createBitmap(StageSpec.EXPORT_WIDTH, StageSpec.EXPORT_HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        draw(canvas)
        val file = File(targetDir, "sample_${UUID.randomUUID()}.png")
        FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.PNG, 94, it) }
        bmp.recycle()
        return GeneratedSlide(file.absolutePath, title)
    }

    private fun drawBaseTemplate(canvas: Canvas, eyebrow: String, counter: String, accent: Int) {
        canvas.drawColor(0xFF111917.toInt())
        // Subtle dot texture
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x18E2F0E9 }
        var y = 48f
        while (y < StageSpec.HEIGHT) {
            var x = 48f
            while (x < StageSpec.WIDTH) {
                canvas.drawCircle(x, y, 2f, dotPaint)
                x += 48f
            }
            y += 48f
        }
        // Top accent bar
        canvas.drawRect(0f, 0f, StageSpec.WIDTH, 8f, Paint().apply { color = accent })
        drawLabel(canvas, eyebrow, 104f, 88f, 22f, accent, bold = true, mono = true)
        drawLabel(canvas, counter, 1715f, 88f, 22f, 0xFF94A3B8.toInt(), bold = true, mono = true)
    }

    private fun drawTitle(canvas: Canvas, title: String, subtitle: String) {
        drawLabel(canvas, title, 104f, 172f, 64f, 0xFFF8FAFC.toInt(), bold = true)
        drawLabel(canvas, subtitle, 104f, 226f, 29f, 0xFF94A3B8.toInt(), bold = false)
    }

    private fun drawCardBox(canvas: Canvas, rect: RectF, borderColor: Int = 0x26FFFFFF) {
        canvas.drawRoundRect(rect, 24f, 24f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF17221F.toInt()
        })
        canvas.drawRoundRect(rect, 24f, 24f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = borderColor
            strokeWidth = 2.5f
            style = Paint.Style.STROKE
        })
    }

    private fun drawWorkZone(canvas: Canvas, rect: RectF, heading: String) {
        canvas.drawRoundRect(rect, 24f, 24f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x660B110F
        })
        canvas.drawRoundRect(rect, 24f, 24f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x33CBD5E1
            strokeWidth = 2.5f
            style = Paint.Style.STROKE
            pathEffect = DashPathEffect(floatArrayOf(12f, 10f), 0f)
        })
        drawLabel(canvas, heading, rect.left + 32f, rect.top + 46f, 20f, 0xFF64748B.toInt(), bold = true, mono = true)
    }

    private fun drawAxes(
        canvas: Canvas,
        ox: Float,
        oy: Float,
        rightX: Float,
        topY: Float,
        extendDown: Float = oy
    ) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF64748B.toInt()
            strokeWidth = 3.5f
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawLine(ox, oy, rightX, oy, p)
        canvas.drawLine(ox, extendDown, ox, topY, p)
    }

    private fun drawPill(canvas: Canvas, x: Float, y: Float, text: String, bg: Int, fg: Int) {
        val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 27f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            color = fg
        }
        val w = tp.measureText(text) + 48f
        val r = RectF(x, y, x + w, y + 60f)
        canvas.drawRoundRect(r, 30f, 30f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bg })
        canvas.drawText(text, x + 24f, y + 40f, tp)
    }

    private fun drawLabel(
        canvas: Canvas,
        text: String,
        x: Float,
        y: Float,
        size: Float,
        color: Int,
        bold: Boolean = false,
        mono: Boolean = false
    ) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            textSize = size
            val base = if (mono) Typeface.MONOSPACE else Typeface.SANS_SERIF
            typeface = Typeface.create(base, if (bold) Typeface.BOLD else Typeface.NORMAL)
        }
        canvas.drawText(text, x, y, p)
    }
}
