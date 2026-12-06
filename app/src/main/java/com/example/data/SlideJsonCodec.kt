package com.example.data

import com.example.model.DrawingTool
import com.example.model.ImageOverlay
import com.example.model.InkStroke
import com.example.model.ShapeElement
import com.example.model.ShapeType
import com.example.model.SlideContent
import com.example.model.StrokePoint
import com.example.model.TextElement
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

/**
 * Compact, fast JSON codec for slide annotations using Android's built-in org.json.
 * Points are packed as flat quantized arrays [x, y, pressure, ...] for small size and rapid I/O.
 */
object SlideJsonCodec {

    fun encode(slide: SlideContent): String {
        val root = JSONObject()

        val strokesArr = JSONArray()
        for (stroke in slide.strokes) {
            val obj = JSONObject()
            obj.put("i", stroke.id)
            obj.put("c", stroke.colorArgb)
            obj.put("w", round1(stroke.baseWidth))
            obj.put("a", round2(stroke.alpha))
            obj.put("t", stroke.tool.name)
            obj.put("ts", stroke.createdAt)
            val pts = JSONArray()
            for (pt in stroke.points) {
                pts.put(round1(pt.x))
                pts.put(round1(pt.y))
                pts.put(round2(pt.pressure))
            }
            obj.put("p", pts)
            strokesArr.put(obj)
        }
        root.put("strokes", strokesArr)

        val shapesArr = JSONArray()
        for (shape in slide.shapes) {
            val obj = JSONObject()
            obj.put("i", shape.id)
            obj.put("t", shape.type.name)
            obj.put("sx", round1(shape.startX))
            obj.put("sy", round1(shape.startY))
            obj.put("ex", round1(shape.endX))
            obj.put("ey", round1(shape.endY))
            obj.put("c", shape.colorArgb)
            obj.put("w", round1(shape.strokeWidth))
            obj.put("a", round2(shape.alpha))
            obj.put("f", shape.filled)
            shapesArr.put(obj)
        }
        root.put("shapes", shapesArr)

        val textsArr = JSONArray()
        for (text in slide.texts) {
            val obj = JSONObject()
            obj.put("i", text.id)
            obj.put("tx", text.text)
            obj.put("x", round1(text.x))
            obj.put("y", round1(text.y))
            obj.put("fs", round1(text.fontSize))
            obj.put("c", text.colorArgb)
            obj.put("b", text.bold)
            obj.put("m", text.mono)
            textsArr.put(obj)
        }
        root.put("texts", textsArr)

        val imagesArr = JSONArray()
        for (img in slide.images) {
            val obj = JSONObject()
            obj.put("i", img.id)
            obj.put("fp", img.filePath)
            obj.put("cx", round1(img.centerX))
            obj.put("cy", round1(img.centerY))
            obj.put("w", round1(img.width))
            obj.put("h", round1(img.height))
            obj.put("r", round1(img.rotationDeg))
            obj.put("l", img.locked)
            obj.put("a", round2(img.alpha))
            imagesArr.put(obj)
        }
        root.put("images", imagesArr)

        return root.toString()
    }

    data class DecodedPayload(
        val strokes: List<InkStroke>,
        val shapes: List<ShapeElement>,
        val texts: List<TextElement>,
        val images: List<ImageOverlay>
    )

    fun decode(json: String): DecodedPayload {
        if (json.isBlank()) {
            return DecodedPayload(emptyList(), emptyList(), emptyList(), emptyList())
        }
        return runCatching {
            val root = JSONObject(json)

            val strokes = buildList {
                val arr = root.optJSONArray("strokes") ?: return@buildList
                for (idx in 0 until arr.length()) {
                    val obj = arr.optJSONObject(idx) ?: continue
                    val ptsArr = obj.optJSONArray("p") ?: continue
                    val count = ptsArr.length() / 3
                    val points = ArrayList<StrokePoint>(count)
                    var k = 0
                    while (k + 2 < ptsArr.length()) {
                        points.add(
                            StrokePoint(
                                x = ptsArr.optDouble(k, 0.0).toFloat(),
                                y = ptsArr.optDouble(k + 1, 0.0).toFloat(),
                                pressure = ptsArr.optDouble(k + 2, 0.5).toFloat().coerceIn(0.05f, 1f)
                            )
                        )
                        k += 3
                    }
                    if (points.isNotEmpty()) {
                        val toolName = obj.optString("t", DrawingTool.FOUNTAIN_PEN.name)
                        val tool = DrawingTool.entries.firstOrNull { it.name == toolName }
                            ?: DrawingTool.FOUNTAIN_PEN
                        add(
                            InkStroke(
                                id = obj.optString("i"),
                                points = points,
                                colorArgb = obj.optLong("c", 0xFFF8FAFC),
                                baseWidth = obj.optDouble("w", 6.0).toFloat(),
                                alpha = obj.optDouble("a", 1.0).toFloat().coerceIn(0.05f, 1f),
                                tool = tool,
                                createdAt = obj.optLong("ts", 0L)
                            )
                        )
                    }
                }
            }

            val shapes = buildList {
                val arr = root.optJSONArray("shapes") ?: return@buildList
                for (idx in 0 until arr.length()) {
                    val obj = arr.optJSONObject(idx) ?: continue
                    val typeName = obj.optString("t", ShapeType.LINE.name)
                    val type = ShapeType.entries.firstOrNull { it.name == typeName } ?: ShapeType.LINE
                    add(
                        ShapeElement(
                            id = obj.optString("i"),
                            type = type,
                            startX = obj.optDouble("sx", 0.0).toFloat(),
                            startY = obj.optDouble("sy", 0.0).toFloat(),
                            endX = obj.optDouble("ex", 0.0).toFloat(),
                            endY = obj.optDouble("ey", 0.0).toFloat(),
                            colorArgb = obj.optLong("c", 0xFFF8FAFC),
                            strokeWidth = obj.optDouble("w", 5.0).toFloat(),
                            alpha = obj.optDouble("a", 1.0).toFloat().coerceIn(0.05f, 1f),
                            filled = obj.optBoolean("f", false)
                        )
                    )
                }
            }

            val texts = buildList {
                val arr = root.optJSONArray("texts") ?: return@buildList
                for (idx in 0 until arr.length()) {
                    val obj = arr.optJSONObject(idx) ?: continue
                    add(
                        TextElement(
                            id = obj.optString("i"),
                            text = obj.optString("tx", ""),
                            x = obj.optDouble("x", 0.0).toFloat(),
                            y = obj.optDouble("y", 0.0).toFloat(),
                            fontSize = obj.optDouble("fs", 42.0).toFloat(),
                            colorArgb = obj.optLong("c", 0xFFF8FAFC),
                            bold = obj.optBoolean("b", false),
                            mono = obj.optBoolean("m", false)
                        )
                    )
                }
            }

            val images = buildList {
                val arr = root.optJSONArray("images") ?: return@buildList
                for (idx in 0 until arr.length()) {
                    val obj = arr.optJSONObject(idx) ?: continue
                    add(
                        ImageOverlay(
                            id = obj.optString("i"),
                            filePath = obj.optString("fp", ""),
                            centerX = obj.optDouble("cx", 960.0).toFloat(),
                            centerY = obj.optDouble("cy", 540.0).toFloat(),
                            width = obj.optDouble("w", 400.0).toFloat(),
                            height = obj.optDouble("h", 300.0).toFloat(),
                            rotationDeg = obj.optDouble("r", 0.0).toFloat(),
                            locked = obj.optBoolean("l", false),
                            alpha = obj.optDouble("a", 1.0).toFloat().coerceIn(0.05f, 1f)
                        )
                    )
                }
            }

            DecodedPayload(strokes, shapes, texts, images)
        }.getOrElse {
            DecodedPayload(emptyList(), emptyList(), emptyList(), emptyList())
        }
    }

    private fun round1(v: Float): Double = (v * 10f).roundToInt() / 10.0
    private fun round2(v: Float): Double = (v * 100f).roundToInt() / 100.0
}
