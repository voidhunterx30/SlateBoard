package com.example.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.AbsoluteSizeSpan
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.util.Xml
import com.example.model.StageSpec
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.UUID
import java.util.zip.ZipInputStream
import kotlin.math.max
import kotlin.math.min

/**
 * Native pure-Android OOXML (.pptx) parser and high-resolution (1920x1080) Canvas renderer.
 * Enforces strict Zip Slip normalization and uncompressed size/entry caps against malformed archives.
 */
object PptxRenderer {

    private const val MAX_ENTRIES = 600
    private const val MAX_TOTAL_BYTES = 120L * 1024L * 1024L
    private const val MAX_SINGLE_XML_BYTES = 8 * 1024 * 1024
    private const val MAX_SINGLE_MEDIA_BYTES = 24 * 1024 * 1024
    private const val DEFAULT_SLIDE_CX = 12_192_000L // 16:9 widescreen in EMUs (13.333 in)
    private const val DEFAULT_SLIDE_CY = 6_858_000L  // 7.5 in
    private const val EMU_PER_POINT = 12_700f

    data class RenderedSlide(
        val filePath: String,
        val title: String
    )

    private data class RectEmu(val x: Long, val y: Long, val cx: Long, val cy: Long)

    private data class TextRun(
        val text: String,
        val fontSizePt: Float,
        val bold: Boolean,
        val italic: Boolean,
        val colorInt: Int?
    )

    private data class TextPara(
        val runs: List<TextRun>,
        val alignment: Layout.Alignment,
        val bulletPrefix: String,
        val level: Int
    )

    private sealed class SlideDrawItem {
        data class Picture(val rect: RectEmu, val rId: String) : SlideDrawItem()
        data class Shape(
            val rect: RectEmu,
            val geom: String,
            val fillColor: Int?,
            val strokeColor: Int?,
            val strokeWidthPt: Float,
            val placeholderType: String?,
            val paragraphs: List<TextPara>,
            val isConnector: Boolean = false
        ) : SlideDrawItem()

        data class Table(
            val rect: RectEmu,
            val rows: List<List<String>>
        ) : SlideDrawItem()
    }

    private data class ParsedSlide(
        val bgSolidColor: Int?,
        val bgGradColors: Pair<Int, Int>?,
        val bgImageRId: String?,
        val items: List<SlideDrawItem>,
        val titleHint: String
    )

    fun renderPptxToPngSlides(
        inputStream: InputStream,
        targetDir: File,
        onProgress: (current: Int, total: Int) -> Unit
    ): List<RenderedSlide> {
        val xmlFiles = mutableMapOf<String, ByteArray>()
        val mediaFiles = mutableMapOf<String, ByteArray>()

        ZipInputStream(inputStream).use { zis ->
            var entryCount = 0
            var totalBytes = 0L
            val buffer = ByteArray(8192)
            while (true) {
                val entry = zis.nextEntry ?: break
                entryCount++
                if (entryCount > MAX_ENTRIES) break
                val normalized = normalizeZipPath(entry.name) ?: continue
                if (entry.isDirectory) {
                    zis.closeEntry()
                    continue
                }
                val isXml = normalized.endsWith(".xml", ignoreCase = true) ||
                    normalized.endsWith(".rels", ignoreCase = true)
                val isMedia = normalized.startsWith("ppt/media/", ignoreCase = true)
                if (!isXml && !isMedia) {
                    zis.closeEntry()
                    continue
                }
                val cap = if (isXml) MAX_SINGLE_XML_BYTES else MAX_SINGLE_MEDIA_BYTES
                val baos = ByteArrayOutputStream()
                var entryBytes = 0
                var read: Int
                var exceeded = false
                while (zis.read(buffer).also { read = it } != -1) {
                    entryBytes += read
                    totalBytes += read
                    if (entryBytes > cap || totalBytes > MAX_TOTAL_BYTES) {
                        exceeded = true
                        break
                    }
                    baos.write(buffer, 0, read)
                }
                zis.closeEntry()
                if (!exceeded) {
                    if (isXml) xmlFiles[normalized] = baos.toByteArray()
                    else mediaFiles[normalized] = baos.toByteArray()
                }
            }
        }

        val themeColors = xmlFiles["ppt/theme/theme1.xml"]?.let { parseThemeColors(it) }
            ?: defaultThemeColors()

        val presRels = xmlFiles["ppt/_rels/presentation.xml.rels"]?.let { parseRels(it) }
            ?: emptyMap()
        val (slideCx, slideCy, orderedSlideRIds) = xmlFiles["ppt/presentation.xml"]
            ?.let { parsePresentation(it) }
            ?: Triple(DEFAULT_SLIDE_CX, DEFAULT_SLIDE_CY, emptyList())

        val slidePaths = if (orderedSlideRIds.isNotEmpty()) {
            orderedSlideRIds.mapNotNull { rId ->
                val relTarget = presRels[rId] ?: return@mapNotNull null
                resolveRelPath("ppt/", relTarget)
            }.filter { xmlFiles.containsKey(it) }
        } else {
            xmlFiles.keys
                .filter { it.matches(Regex("ppt/slides/slide\\d+\\.xml")) }
                .sortedBy { it.substringAfter("slide").substringBefore(".xml").toIntOrNull() ?: 0 }
        }

        if (slidePaths.isEmpty()) return emptyList()

        val results = mutableListOf<RenderedSlide>()
        val total = slidePaths.size

        for ((index, slidePath) in slidePaths.withIndex()) {
            onProgress(index + 1, total)
            val slideBytes = xmlFiles[slidePath] ?: continue
            val slideFileName = slidePath.substringAfterLast('/')
            val relsPath = "ppt/slides/_rels/$slideFileName.rels"
            val slideRels = xmlFiles[relsPath]?.let { parseRels(it) } ?: emptyMap()

            val parsed = parseSlideXml(slideBytes, themeColors, slideCx, slideCy)
            val outBitmap = Bitmap.createBitmap(
                StageSpec.EXPORT_WIDTH,
                StageSpec.EXPORT_HEIGHT,
                Bitmap.Config.ARGB_8888
            )
            val canvas = Canvas(outBitmap)
            renderParsedSlide(
                canvas = canvas,
                parsed = parsed,
                slideCx = slideCx,
                slideCy = slideCy,
                slideRels = slideRels,
                mediaFiles = mediaFiles,
                themeColors = themeColors
            )

            val outFile = File(targetDir, "pptx_${UUID.randomUUID()}.png")
            FileOutputStream(outFile).use { fos ->
                outBitmap.compress(Bitmap.CompressFormat.PNG, 95, fos)
            }
            outBitmap.recycle()

            results.add(
                RenderedSlide(
                    filePath = outFile.absolutePath,
                    title = parsed.titleHint.ifBlank { "Slide ${index + 1}" }
                )
            )
        }
        return results
    }

    private fun normalizeZipPath(raw: String): String? {
        val cleaned = raw.replace('\\', '/').trimStart('/')
        if (cleaned.isEmpty() || cleaned.contains('\u0000')) return null
        val parts = cleaned.split('/')
        if (parts.any { it == ".." }) return null
        return parts.filter { it.isNotEmpty() && it != "." }.joinToString("/")
    }

    private fun resolveRelPath(baseDir: String, target: String): String? {
        if (target.startsWith("http://", true) || target.startsWith("https://", true)) return null
        val combined = if (target.startsWith("/")) {
            target.trimStart('/')
        } else {
            baseDir + target
        }
        val stack = ArrayDeque<String>()
        for (part in combined.replace('\\', '/').split('/')) {
            when (part) {
                "", "." -> Unit
                ".." -> if (stack.isNotEmpty()) stack.removeLast() else return null
                else -> stack.addLast(part)
            }
        }
        return stack.joinToString("/")
    }

    private fun parseRels(bytes: ByteArray): Map<String, String> {
        val map = mutableMapOf<String, String>()
        val parser = newParser(bytes)
        while (parser.eventType != XmlPullParser.END_DOCUMENT) {
            if (parser.eventType == XmlPullParser.START_TAG && localName(parser) == "Relationship") {
                val id = parser.getAttributeValue(null, "Id")
                val target = parser.getAttributeValue(null, "Target")
                if (!id.isNullOrBlank() && !target.isNullOrBlank()) {
                    map[id] = target
                }
            }
            parser.next()
        }
        return map
    }

    private fun parsePresentation(bytes: ByteArray): Triple<Long, Long, List<String>> {
        var cx = DEFAULT_SLIDE_CX
        var cy = DEFAULT_SLIDE_CY
        val rIds = mutableListOf<String>()
        val parser = newParser(bytes)
        while (parser.eventType != XmlPullParser.END_DOCUMENT) {
            if (parser.eventType == XmlPullParser.START_TAG) {
                when (localName(parser)) {
                    "sldSz" -> {
                        cx = parser.getAttributeValue(null, "cx")?.toLongOrNull() ?: cx
                        cy = parser.getAttributeValue(null, "cy")?.toLongOrNull() ?: cy
                    }

                    "sldId" -> {
                        val rId = findAttr(parser, "id")
                        if (!rId.isNullOrBlank() && rId.startsWith("rId")) {
                            rIds.add(rId)
                        }
                    }
                }
            }
            parser.next()
        }
        return Triple(cx.coerceAtLeast(1_000_000L), cy.coerceAtLeast(1_000_000L), rIds)
    }

    private fun defaultThemeColors(): Map<String, Int> = mapOf(
        "dk1" to 0xFF1A202C.toInt(),
        "tx1" to 0xFF1A202C.toInt(),
        "lt1" to 0xFFFFFFFF.toInt(),
        "bg1" to 0xFFFFFFFF.toInt(),
        "dk2" to 0xFF2D3748.toInt(),
        "tx2" to 0xFF4A5568.toInt(),
        "lt2" to 0xFFF1F5F9.toInt(),
        "bg2" to 0xFFF1F5F9.toInt(),
        "accent1" to 0xFF3B6EF5.toInt(),
        "accent2" to 0xFF00B4D8.toInt(),
        "accent3" to 0xFF10B981.toInt(),
        "accent4" to 0xFFF59E0B.toInt(),
        "accent5" to 0xFFEF4444.toInt(),
        "accent6" to 0xFF8B5CF6.toInt(),
        "hlink" to 0xFF2563EB.toInt()
    )

    private fun parseThemeColors(bytes: ByteArray): Map<String, Int> {
        val colors = defaultThemeColors().toMutableMap()
        val parser = newParser(bytes)
        var currentKey: String? = null
        while (parser.eventType != XmlPullParser.END_DOCUMENT) {
            when (parser.eventType) {
                XmlPullParser.START_TAG -> {
                    val name = localName(parser)
                    if (name in setOf("dk1", "lt1", "dk2", "lt2", "accent1", "accent2", "accent3", "accent4", "accent5", "accent6", "hlink")) {
                        currentKey = name
                    } else if (currentKey != null && (name == "srgbClr" || name == "sysClr")) {
                        val hex = parser.getAttributeValue(null, "lastClr")
                            ?: parser.getAttributeValue(null, "val")
                        parseHexColor(hex)?.let { colors[currentKey!!] = it }
                    }
                }

                XmlPullParser.END_TAG -> {
                    if (localName(parser) == currentKey) currentKey = null
                }
            }
            parser.next()
        }
        colors["tx1"] = colors["dk1"] ?: 0xFF1A202C.toInt()
        colors["bg1"] = colors["lt1"] ?: 0xFFFFFFFF.toInt()
        colors["tx2"] = colors["dk2"] ?: 0xFF4A5568.toInt()
        colors["bg2"] = colors["lt2"] ?: 0xFFF1F5F9.toInt()
        return colors
    }

    private fun parseSlideXml(
        bytes: ByteArray,
        themeColors: Map<String, Int>,
        slideCx: Long,
        slideCy: Long
    ): ParsedSlide {
        var bgSolid: Int? = null
        val bgGradStops = mutableListOf<Int>()
        var bgImageRId: String? = null
        val items = mutableListOf<SlideDrawItem>()
        var titleHint = ""

        val parser = newParser(bytes)
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) {
                when (localName(parser)) {
                    "bgPr" -> {
                        val depth = parser.depth
                        var inSolid = false
                        var inGrad = false
                        while (!(parser.next() == XmlPullParser.END_TAG && parser.depth == depth)) {
                            when (parser.eventType) {
                                XmlPullParser.START_TAG -> when (localName(parser)) {
                                    "solidFill" -> inSolid = true
                                    "gradFill" -> inGrad = true
                                    "srgbClr" -> parseHexColor(parser.getAttributeValue(null, "val"))?.let { c ->
                                        if (inSolid && bgSolid == null) bgSolid = c
                                        if (inGrad) bgGradStops.add(c)
                                    }

                                    "schemeClr" -> themeColors[parser.getAttributeValue(null, "val")]?.let { c ->
                                        if (inSolid && bgSolid == null) bgSolid = c
                                        if (inGrad) bgGradStops.add(c)
                                    }

                                    "blip" -> {
                                        bgImageRId = findAttr(parser, "embed") ?: bgImageRId
                                    }
                                }

                                XmlPullParser.END_TAG -> when (localName(parser)) {
                                    "solidFill" -> inSolid = false
                                    "gradFill" -> inGrad = false
                                }
                            }
                        }
                    }

                    "pic" -> {
                        parsePicture(parser)?.let { items.add(it) }
                    }

                    "sp", "cxnSp" -> {
                        val isConn = localName(parser) == "cxnSp"
                        val shape = parseShape(parser, themeColors, slideCx, slideCy, isConn)
                        if (shape != null) {
                            if (titleHint.isBlank() &&
                                (shape.placeholderType == "title" || shape.placeholderType == "ctrTitle")
                            ) {
                                titleHint = shape.paragraphs
                                    .joinToString(" ") { p -> p.runs.joinToString("") { it.text } }
                                    .trim()
                                    .take(40)
                            }
                            items.add(shape)
                        }
                    }

                    "graphicFrame" -> {
                        parseTable(parser)?.let { items.add(it) }
                    }
                }
            }
            event = parser.next()
        }

        val gradPair = if (bgGradStops.size >= 2) bgGradStops.first() to bgGradStops.last() else null
        return ParsedSlide(bgSolid, gradPair, bgImageRId, items, titleHint)
    }

    private fun parsePicture(parser: XmlPullParser): SlideDrawItem.Picture? {
        val depth = parser.depth
        var rId: String? = null
        var x = 0L
        var y = 0L
        var cx = 0L
        var cy = 0L
        while (!(parser.next() == XmlPullParser.END_TAG && parser.depth == depth)) {
            if (parser.eventType == XmlPullParser.START_TAG) {
                when (localName(parser)) {
                    "blip" -> rId = findAttr(parser, "embed") ?: rId
                    "off" -> {
                        x = parser.getAttributeValue(null, "x")?.toLongOrNull() ?: x
                        y = parser.getAttributeValue(null, "y")?.toLongOrNull() ?: y
                    }

                    "ext" -> {
                        val w = parser.getAttributeValue(null, "cx")?.toLongOrNull()
                        val h = parser.getAttributeValue(null, "cy")?.toLongOrNull()
                        if (w != null && w > 0) cx = w
                        if (h != null && h > 0) cy = h
                    }
                }
            }
        }
        if (rId.isNullOrBlank() || cx <= 0 || cy <= 0) return null
        return SlideDrawItem.Picture(RectEmu(x, y, cx, cy), rId)
    }

    private fun parseShape(
        parser: XmlPullParser,
        themeColors: Map<String, Int>,
        slideCx: Long,
        slideCy: Long,
        isConnector: Boolean
    ): SlideDrawItem.Shape? {
        val depth = parser.depth
        var x = 0L
        var y = 0L
        var cx = 0L
        var cy = 0L
        var hasXfrm = false
        var geom = if (isConnector) "line" else "rect"
        var fillColor: Int? = null
        var noFill = false
        var strokeColor: Int? = null
        var strokeWidthPt = 1.5f
        var placeholderType: String? = null
        val paragraphs = mutableListOf<TextPara>()

        var inSpPr = false
        var inLn = false
        var inSolidFill = false
        var inTxBody = false

        var currentRuns = mutableListOf<TextRun>()
        var currentAlign = Layout.Alignment.ALIGN_NORMAL
        var currentBullet = ""
        var currentLevel = 0
        var hasBulletNone = false
        var inRun = false
        var runFontPt = 18f
        var runBold = false
        var runItalic = false
        var runColor: Int? = null
        var inRunColor = false

        while (!(parser.next() == XmlPullParser.END_TAG && parser.depth == depth)) {
            when (parser.eventType) {
                XmlPullParser.START_TAG -> {
                    val name = localName(parser)
                    when (name) {
                        "ph" -> placeholderType = parser.getAttributeValue(null, "type") ?: "body"
                        "spPr" -> inSpPr = true
                        "txBody" -> inTxBody = true
                        "ln" -> if (inSpPr) {
                            inLn = true
                            parser.getAttributeValue(null, "w")?.toFloatOrNull()?.let { w ->
                                strokeWidthPt = (w / EMU_PER_POINT).coerceIn(0.5f, 12f)
                            }
                        }

                        "noFill" -> {
                            if (inSpPr && !inLn) noFill = true
                            if (inLn) strokeColor = null
                        }

                        "solidFill" -> {
                            if (inSpPr) inSolidFill = true
                            if (inRun) inRunColor = true
                        }

                        "prstGeom" -> if (inSpPr) {
                            geom = parser.getAttributeValue(null, "prst") ?: geom
                        }

                        "off" -> if (inSpPr) {
                            x = parser.getAttributeValue(null, "x")?.toLongOrNull() ?: x
                            y = parser.getAttributeValue(null, "y")?.toLongOrNull() ?: y
                            hasXfrm = true
                        }

                        "ext" -> if (inSpPr) {
                            val w = parser.getAttributeValue(null, "cx")?.toLongOrNull()
                            val h = parser.getAttributeValue(null, "cy")?.toLongOrNull()
                            if (w != null) cx = w
                            if (h != null) cy = h
                        }

                        "srgbClr" -> {
                            val c = parseHexColor(parser.getAttributeValue(null, "val"))
                            if (c != null) {
                                when {
                                    inRunColor -> runColor = c
                                    inSpPr && inLn && inSolidFill -> strokeColor = c
                                    inSpPr && inSolidFill && !noFill -> fillColor = c
                                }
                            }
                        }

                        "schemeClr" -> {
                            val c = themeColors[parser.getAttributeValue(null, "val")]
                            if (c != null) {
                                when {
                                    inRunColor -> runColor = c
                                    inSpPr && inLn && inSolidFill -> strokeColor = c
                                    inSpPr && inSolidFill && !noFill -> fillColor = c
                                }
                            }
                        }

                        "p" -> if (inTxBody) {
                            currentRuns = mutableListOf()
                            currentAlign = if (placeholderType == "ctrTitle" || placeholderType == "subTitle") {
                                Layout.Alignment.ALIGN_CENTER
                            } else {
                                Layout.Alignment.ALIGN_NORMAL
                            }
                            currentBullet = ""
                            currentLevel = 0
                            hasBulletNone = false
                        }

                        "pPr" -> if (inTxBody) {
                            currentLevel = parser.getAttributeValue(null, "lvl")?.toIntOrNull() ?: 0
                            when (parser.getAttributeValue(null, "algn")) {
                                "ctr" -> currentAlign = Layout.Alignment.ALIGN_CENTER
                                "r" -> currentAlign = Layout.Alignment.ALIGN_OPPOSITE
                                "l" -> currentAlign = Layout.Alignment.ALIGN_NORMAL
                            }
                        }

                        "buNone" -> if (inTxBody) hasBulletNone = true
                        "buChar" -> if (inTxBody) {
                            currentBullet = (parser.getAttributeValue(null, "char") ?: "•") + " "
                        }

                        "buAutoNum" -> if (inTxBody) {
                            currentBullet = "${paragraphs.size + 1}. "
                        }

                        "r" -> if (inTxBody) {
                            inRun = true
                            runFontPt = defaultFontSizeForPlaceholder(placeholderType)
                            runBold = placeholderType == "title" || placeholderType == "ctrTitle"
                            runItalic = false
                            runColor = null
                        }

                        "rPr" -> if (inRun) {
                            parser.getAttributeValue(null, "sz")?.toFloatOrNull()?.let { sz ->
                                runFontPt = (sz / 100f).coerceIn(8f, 96f)
                            }
                            parser.getAttributeValue(null, "b")?.let { runBold = it == "1" || it == "true" }
                            parser.getAttributeValue(null, "i")?.let { runItalic = it == "1" || it == "true" }
                        }

                        "br" -> if (inTxBody) {
                            currentRuns.add(TextRun("\n", runFontPt, false, false, runColor))
                        }

                        "t" -> if (inRun) {
                            val text = parser.nextText()
                            if (text.isNotEmpty()) {
                                currentRuns.add(TextRun(text, runFontPt, runBold, runItalic, runColor))
                            }
                        }
                    }
                }

                XmlPullParser.END_TAG -> {
                    when (localName(parser)) {
                        "spPr" -> {
                            inSpPr = false
                            inLn = false
                            inSolidFill = false
                        }

                        "ln" -> {
                            inLn = false
                            inSolidFill = false
                        }

                        "solidFill" -> {
                            inSolidFill = false
                            inRunColor = false
                        }

                        "r" -> {
                            inRun = false
                            inRunColor = false
                        }

                        "p" -> if (inTxBody) {
                            val defaultBullet = if (!hasBulletNone &&
                                currentBullet.isEmpty() &&
                                placeholderType == "body" &&
                                currentRuns.any { it.text.isNotBlank() }
                            ) "• " else currentBullet
                            paragraphs.add(TextPara(currentRuns, currentAlign, defaultBullet, currentLevel))
                        }

                        "txBody" -> inTxBody = false
                    }
                }
            }
        }

        // Smart layout fallback when placeholder inherits transform from slideLayout/slideMaster
        if (!hasXfrm || (cx <= 0L && cy <= 0L)) {
            if (paragraphs.none { p -> p.runs.any { it.text.isNotBlank() } }) return null
            val fallback = fallbackRectForPlaceholder(placeholderType, slideCx, slideCy)
            x = fallback.x
            y = fallback.y
            cx = fallback.cx
            cy = fallback.cy
        }

        val hasText = paragraphs.any { p -> p.runs.any { it.text.isNotBlank() } }
        if (!hasText && fillColor == null && strokeColor == null) return null

        return SlideDrawItem.Shape(
            rect = RectEmu(x, y, cx, cy),
            geom = geom,
            fillColor = if (noFill) null else fillColor,
            strokeColor = strokeColor,
            strokeWidthPt = strokeWidthPt,
            placeholderType = placeholderType,
            paragraphs = paragraphs,
            isConnector = isConnector
        )
    }

    private fun parseTable(parser: XmlPullParser): SlideDrawItem.Table? {
        val depth = parser.depth
        var x = 0L
        var y = 0L
        var cx = 0L
        var cy = 0L
        val rows = mutableListOf<List<String>>()
        var currentRow = mutableListOf<String>()
        var currentCell = StringBuilder()
        var inCell = false
        var hasTable = false

        while (!(parser.next() == XmlPullParser.END_TAG && parser.depth == depth)) {
            when (parser.eventType) {
                XmlPullParser.START_TAG -> when (localName(parser)) {
                    "tbl" -> hasTable = true
                    "off" -> {
                        x = parser.getAttributeValue(null, "x")?.toLongOrNull() ?: x
                        y = parser.getAttributeValue(null, "y")?.toLongOrNull() ?: y
                    }

                    "ext" -> {
                        val w = parser.getAttributeValue(null, "cx")?.toLongOrNull()
                        val h = parser.getAttributeValue(null, "cy")?.toLongOrNull()
                        if (w != null && w > 0) cx = w
                        if (h != null && h > 0) cy = h
                    }

                    "tr" -> currentRow = mutableListOf()
                    "tc" -> {
                        inCell = true
                        currentCell = StringBuilder()
                    }

                    "t" -> if (inCell) {
                        if (currentCell.isNotEmpty()) currentCell.append(" ")
                        currentCell.append(parser.nextText())
                    }
                }

                XmlPullParser.END_TAG -> when (localName(parser)) {
                    "tc" -> {
                        inCell = false
                        currentRow.add(currentCell.toString().trim())
                    }

                    "tr" -> if (currentRow.isNotEmpty()) rows.add(currentRow)
                }
            }
        }
        if (!hasTable || rows.isEmpty() || cx <= 0 || cy <= 0) return null
        return SlideDrawItem.Table(RectEmu(x, y, cx, cy), rows)
    }

    private fun renderParsedSlide(
        canvas: Canvas,
        parsed: ParsedSlide,
        slideCx: Long,
        slideCy: Long,
        slideRels: Map<String, String>,
        mediaFiles: Map<String, ByteArray>,
        themeColors: Map<String, Int>
    ) {
        val targetW = StageSpec.WIDTH
        val targetH = StageSpec.HEIGHT
        val scale = min(targetW / slideCx.toFloat(), targetH / slideCy.toFloat())
        val offsetX = (targetW - slideCx * scale) * 0.5f
        val offsetY = (targetH - slideCy * scale) * 0.5f
        val ptToPx = EMU_PER_POINT * scale

        fun mapRect(r: RectEmu): RectF = RectF(
            offsetX + r.x * scale,
            offsetY + r.y * scale,
            offsetX + (r.x + r.cx) * scale,
            offsetY + (r.y + r.cy) * scale
        )

        // Outer letterbox color
        val baseBg = parsed.bgSolidColor ?: themeColors["bg1"] ?: Color.WHITE
        canvas.drawColor(baseBg)

        val slideRect = RectF(offsetX, offsetY, offsetX + slideCx * scale, offsetY + slideCy * scale)

        parsed.bgGradColors?.let { (c1, c2) ->
            val gradPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    slideRect.left, slideRect.top, slideRect.right, slideRect.bottom,
                    c1, c2, Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(slideRect, gradPaint)
        }

        parsed.bgImageRId?.let { rId ->
            decodeMediaBitmap(rId, slideRels, mediaFiles, 1920)?.let { bmp ->
                canvas.drawBitmap(bmp, null, slideRect, Paint(Paint.FILTER_BITMAP_FLAG))
                bmp.recycle()
            }
        }

        val isDarkSlide = isColorDark(baseBg)
        val defaultTextColor = if (isDarkSlide) 0xFFF8FAFC.toInt() else (themeColors["tx1"] ?: 0xFF1A202C.toInt())

        for (item in parsed.items) {
            when (item) {
                is SlideDrawItem.Picture -> {
                    val dst = mapRect(item.rect)
                    val maxDim = max(dst.width(), dst.height()).toInt().coerceIn(256, 1920)
                    decodeMediaBitmap(item.rId, slideRels, mediaFiles, maxDim)?.let { bmp ->
                        canvas.drawBitmap(bmp, null, dst, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
                        bmp.recycle()
                    }
                }

                is SlideDrawItem.Shape -> {
                    val dst = mapRect(item.rect)
                    item.fillColor?.let { fill ->
                        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = fill
                            style = Paint.Style.FILL
                        }
                        drawPptGeom(canvas, item.geom, dst, p)
                    }
                    item.strokeColor?.let { stroke ->
                        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = stroke
                            strokeWidth = max(1.5f, item.strokeWidthPt * ptToPx)
                            style = Paint.Style.STROKE
                            strokeCap = Paint.Cap.ROUND
                            strokeJoin = Paint.Join.ROUND
                        }
                        if (item.isConnector || item.geom == "line" || item.geom.startsWith("straightConnector")) {
                            canvas.drawLine(dst.left, dst.top, dst.right, dst.bottom, p)
                        } else {
                            drawPptGeom(canvas, item.geom, dst, p)
                        }
                    }

                    if (item.paragraphs.any { p -> p.runs.any { it.text.isNotBlank() } }) {
                        val textFallbackColor = item.fillColor?.let {
                            if (isColorDark(it)) 0xFFF8FAFC.toInt() else 0xFF111827.toInt()
                        } ?: defaultTextColor
                        drawParagraphs(canvas, dst, item.paragraphs, ptToPx, textFallbackColor)
                    }
                }

                is SlideDrawItem.Table -> {
                    drawTable(canvas, mapRect(item.rect), item.rows, isDarkSlide, themeColors["accent1"] ?: 0xFF3B6EF5.toInt())
                }
            }
        }
    }

    private fun drawPptGeom(canvas: Canvas, geom: String, rect: RectF, paint: Paint) {
        when (geom) {
            "roundRect", "round2SameRect", "snip1Rect" -> {
                val r = min(rect.width(), rect.height()) * 0.14f
                canvas.drawRoundRect(rect, r, r, paint)
            }

            "ellipse" -> canvas.drawOval(rect, paint)
            "triangle" -> {
                val path = Path().apply {
                    moveTo(rect.centerX(), rect.top)
                    lineTo(rect.right, rect.bottom)
                    lineTo(rect.left, rect.bottom)
                    close()
                }
                canvas.drawPath(path, paint)
            }

            "rightArrow" -> {
                val headX = rect.right - min(rect.width() * 0.35f, rect.height() * 0.65f)
                val barTop = rect.top + rect.height() * 0.28f
                val barBottom = rect.bottom - rect.height() * 0.28f
                val path = Path().apply {
                    moveTo(rect.left, barTop)
                    lineTo(headX, barTop)
                    lineTo(headX, rect.top)
                    lineTo(rect.right, rect.centerY())
                    lineTo(headX, rect.bottom)
                    lineTo(headX, barBottom)
                    lineTo(rect.left, barBottom)
                    close()
                }
                canvas.drawPath(path, paint)
            }

            else -> canvas.drawRect(rect, paint)
        }
    }

    private fun drawParagraphs(
        canvas: Canvas,
        box: RectF,
        paragraphs: List<TextPara>,
        ptToPx: Float,
        fallbackColor: Int
    ) {
        val padH = 14f
        val padV = 10f
        val availW = (box.width() - padH * 2).toInt().coerceAtLeast(40)
        var cursorY = box.top + padV
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.SANS_SERIF
            color = fallbackColor
        }

        canvas.save()
        canvas.clipRect(box.left, box.top, box.right + 16f, box.bottom + 40f)
        for (para in paragraphs) {
            val sb = SpannableStringBuilder()
            val indent = (para.level * 28f).coerceAtMost(140f)
            if (para.bulletPrefix.isNotEmpty()) {
                val firstPt = para.runs.firstOrNull()?.fontSizePt ?: 18f
                val start = sb.length
                sb.append(para.bulletPrefix)
                sb.setSpan(
                    AbsoluteSizeSpan((firstPt * ptToPx).toInt().coerceIn(12, 160), false),
                    start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
                sb.setSpan(
                    ForegroundColorSpan(para.runs.firstOrNull()?.colorInt ?: fallbackColor),
                    start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
            }
            for (run in para.runs) {
                val start = sb.length
                sb.append(run.text)
                val end = sb.length
                val sizePx = (run.fontSizePt * ptToPx).toInt().coerceIn(12, 160)
                sb.setSpan(AbsoluteSizeSpan(sizePx, false), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                val style = when {
                    run.bold && run.italic -> Typeface.BOLD_ITALIC
                    run.bold -> Typeface.BOLD
                    run.italic -> Typeface.ITALIC
                    else -> Typeface.NORMAL
                }
                if (style != Typeface.NORMAL) {
                    sb.setSpan(StyleSpan(style), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                sb.setSpan(
                    ForegroundColorSpan(run.colorInt ?: fallbackColor),
                    start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
            }
            if (sb.isEmpty()) {
                cursorY += 18f
                continue
            }
            val layoutW = (availW - indent.toInt()).coerceAtLeast(36)
            val layout = StaticLayout.Builder.obtain(sb, 0, sb.length, tp, layoutW)
                .setAlignment(para.alignment)
                .setLineSpacing(4f, 1.16f)
                .setIncludePad(false)
                .build()
            canvas.save()
            canvas.translate(box.left + padH + indent, cursorY)
            layout.draw(canvas)
            canvas.restore()
            cursorY += layout.height + 12f
        }
        canvas.restore()
    }

    private fun drawTable(
        canvas: Canvas,
        rect: RectF,
        rows: List<List<String>>,
        isDark: Boolean,
        accent: Int
    ) {
        val rowCount = rows.size.coerceAtLeast(1)
        val colCount = rows.maxOf { it.size }.coerceAtLeast(1)
        val cellW = rect.width() / colCount
        val cellH = (rect.height() / rowCount).coerceAtLeast(44f)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isDark) 0x55FFFFFF else 0x441E293B
            strokeWidth = 2f
            style = Paint.Style.STROKE
        }
        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accent
            style = Paint.Style.FILL
        }
        val zebraPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isDark) 0x1AFFFFFF else 0x0D0F172A
            style = Paint.Style.FILL
        }
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = (cellH * 0.36f).coerceIn(16f, 28f)
        }

        for (r in rows.indices) {
            val top = rect.top + r * cellH
            val rowRect = RectF(rect.left, top, rect.right, top + cellH)
            if (r == 0) canvas.drawRect(rowRect, headerPaint)
            else if (r % 2 == 0) canvas.drawRect(rowRect, zebraPaint)

            val cols = rows[r]
            for (c in 0 until colCount) {
                val left = rect.left + c * cellW
                val cellRect = RectF(left, top, left + cellW, top + cellH)
                canvas.drawRect(cellRect, borderPaint)
                val value = cols.getOrNull(c).orEmpty()
                if (value.isNotEmpty()) {
                    textPaint.color = when {
                        r == 0 -> Color.WHITE
                        isDark -> 0xFFF1F5F9.toInt()
                        else -> 0xFF1E293B.toInt()
                    }
                    textPaint.typeface = Typeface.create(
                        Typeface.SANS_SERIF,
                        if (r == 0) Typeface.BOLD else Typeface.NORMAL
                    )
                    val layout = StaticLayout.Builder
                        .obtain(value, 0, value.length, textPaint, (cellW - 18f).toInt().coerceAtLeast(24))
                        .setMaxLines(2)
                        .build()
                    canvas.save()
                    canvas.translate(left + 10f, top + (cellH - layout.height) * 0.5f)
                    layout.draw(canvas)
                    canvas.restore()
                }
            }
        }
    }

    private fun decodeMediaBitmap(
        rId: String,
        slideRels: Map<String, String>,
        mediaFiles: Map<String, ByteArray>,
        maxDim: Int
    ): Bitmap? {
        val target = slideRels[rId] ?: return null
        val path = resolveRelPath("ppt/slides/", target) ?: return null
        val bytes = mediaFiles[path] ?: return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            val largest = max(bounds.outWidth, bounds.outHeight)
            while (largest / sample > maxDim * 1.4f) sample *= 2
            BitmapFactory.decodeByteArray(
                bytes, 0, bytes.size,
                BitmapFactory.Options().apply {
                    inSampleSize = sample
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
            )
        }.getOrNull()
    }

    private fun defaultFontSizeForPlaceholder(ph: String?): Float = when (ph) {
        "ctrTitle" -> 42f
        "title" -> 34f
        "subTitle" -> 22f
        "body" -> 20f
        "ftr", "dt", "sldNum" -> 12f
        else -> 18f
    }

    private fun fallbackRectForPlaceholder(ph: String?, cx: Long, cy: Long): RectEmu = when (ph) {
        "ctrTitle" -> RectEmu((cx * 0.08).toLong(), (cy * 0.28).toLong(), (cx * 0.84).toLong(), (cy * 0.24).toLong())
        "subTitle" -> RectEmu((cx * 0.14).toLong(), (cy * 0.55).toLong(), (cx * 0.72).toLong(), (cy * 0.18).toLong())
        "title" -> RectEmu((cx * 0.06).toLong(), (cy * 0.06).toLong(), (cx * 0.88).toLong(), (cy * 0.15).toLong())
        "ftr" -> RectEmu((cx * 0.06).toLong(), (cy * 0.90).toLong(), (cx * 0.6).toLong(), (cy * 0.07).toLong())
        "sldNum" -> RectEmu((cx * 0.86).toLong(), (cy * 0.90).toLong(), (cx * 0.08).toLong(), (cy * 0.07).toLong())
        else -> RectEmu((cx * 0.06).toLong(), (cy * 0.24).toLong(), (cx * 0.88).toLong(), (cy * 0.65).toLong())
    }

    private fun parseHexColor(raw: String?): Int? {
        if (raw.isNullOrBlank()) return null
        val hex = raw.trim().removePrefix("#")
        if (hex.length != 6 && hex.length != 8) return null
        return runCatching {
            val value = hex.toLong(16)
            if (hex.length == 6) (0xFF000000L or value).toInt() else value.toInt()
        }.getOrNull()
    }

    private fun isColorDark(color: Int): Boolean {
        val lum = 0.299 * Color.red(color) + 0.587 * Color.green(color) + 0.114 * Color.blue(color)
        return lum < 128.0
    }

    private fun newParser(bytes: ByteArray): XmlPullParser =
        Xml.newPullParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            setInput(ByteArrayInputStream(bytes), "UTF-8")
        }

    private fun localName(parser: XmlPullParser): String {
        val raw = parser.name ?: return ""
        val colon = raw.indexOf(':')
        return if (colon >= 0) raw.substring(colon + 1) else raw
    }

    private fun findAttr(parser: XmlPullParser, local: String): String? {
        for (i in 0 until parser.attributeCount) {
            val attrName = parser.getAttributeName(i)
            if (attrName == local || attrName.endsWith(":$local")) {
                return parser.getAttributeValue(i)
            }
        }
        return null
    }
}
