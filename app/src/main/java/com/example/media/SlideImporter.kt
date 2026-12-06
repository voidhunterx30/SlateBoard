package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.provider.OpenableColumns
import com.example.model.ImageOverlay
import com.example.model.StageSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max
import kotlin.math.min

sealed class ImportResult {
    data class Slides(val items: List<ImportedSlideItem>) : ImportResult()
    data class LegacyPptUnsupported(val fileName: String) : ImportResult()
    data class Error(val message: String) : ImportResult()
}

data class ImportedSlideItem(
    val filePath: String,
    val title: String
)

/**
 * Zero-permission file importer supporting SAF (OpenDocument) & Android Photo Picker URIs:
 * - .pptx (PowerPoint OOXML slides)
 * - .pdf  (Multi-page slide decks via Android native PdfRenderer)
 * - .png / .jpg / .webp (Imported either as full slides or floating movable overlays)
 */
class SlideImporter(private val context: Context) {

    suspend fun importDocument(
        uri: Uri,
        targetDir: File,
        onProgress: (label: String, current: Int, total: Int) -> Unit
    ): ImportResult = withContext(Dispatchers.IO) {
        if (!targetDir.exists()) targetDir.mkdirs()
        val displayName = queryDisplayName(uri).orEmpty()
        val mime = context.contentResolver.getType(uri).orEmpty().lowercase()
        val lowerName = displayName.lowercase()

        when {
            lowerName.endsWith(".ppt") && !lowerName.endsWith(".pptx") ||
                mime == "application/vnd.ms-powerpoint" -> {
                ImportResult.LegacyPptUnsupported(displayName.ifBlank { "presentation.ppt" })
            }

            lowerName.endsWith(".pptx") ||
                mime.contains("presentationml") ||
                mime.contains("openxmlformats") -> {
                importPptx(uri, targetDir, onProgress)
            }

            lowerName.endsWith(".pdf") || mime == "application/pdf" -> {
                importPdf(uri, targetDir, onProgress)
            }

            mime.startsWith("image/") ||
                lowerName.endsWith(".png") ||
                lowerName.endsWith(".jpg") ||
                lowerName.endsWith(".jpeg") ||
                lowerName.endsWith(".webp") -> {
                val item = importImageAsSlide(uri, targetDir, displayName)
                if (item != null) ImportResult.Slides(listOf(item))
                else ImportResult.Error("Could not decode the selected image.")
            }

            else -> {
                // Attempt PPTX first if zip-like, otherwise report unsupported
                ImportResult.Error("Unsupported format. Please select .pptx, .pdf, or PNG/JPG images.")
            }
        }
    }

    suspend fun importImagesAsSlides(
        uris: List<Uri>,
        targetDir: File,
        onProgress: (label: String, current: Int, total: Int) -> Unit
    ): List<ImportedSlideItem> = withContext(Dispatchers.IO) {
        if (!targetDir.exists()) targetDir.mkdirs()
        val items = mutableListOf<ImportedSlideItem>()
        uris.forEachIndexed { idx, uri ->
            onProgress("Importing image ${idx + 1} of ${uris.size}", idx + 1, uris.size)
            val name = queryDisplayName(uri) ?: "Image ${idx + 1}"
            importImageAsSlide(uri, targetDir, name)?.let { items.add(it) }
        }
        items
    }

    suspend fun importImageAsOverlay(
        uri: Uri,
        targetDir: File
    ): ImageOverlay? = withContext(Dispatchers.IO) {
        if (!targetDir.exists()) targetDir.mkdirs()
        val bmp = decodeSampledUri(uri, 1600) ?: return@withContext null
        val outFile = File(targetDir, "overlay_${UUID.randomUUID()}.png")
        FileOutputStream(outFile).use { fos ->
            bmp.compress(Bitmap.CompressFormat.PNG, 94, fos)
        }
        val bw = bmp.width.toFloat().coerceAtLeast(1f)
        val bh = bmp.height.toFloat().coerceAtLeast(1f)
        bmp.recycle()

        // Scale nicely to occupy roughly 48% of the 1920x1080 stage preserving aspect ratio
        val maxW = StageSpec.WIDTH * 0.48f
        val maxH = StageSpec.HEIGHT * 0.56f
        val scale = min(maxW / bw, maxH / bh)
        ImageOverlay(
            filePath = outFile.absolutePath,
            centerX = StageSpec.WIDTH * 0.5f,
            centerY = StageSpec.HEIGHT * 0.5f,
            width = (bw * scale).coerceAtLeast(120f),
            height = (bh * scale).coerceAtLeast(90f)
        )
    }

    suspend fun generateSampleSlides(targetDir: File): List<ImportedSlideItem> =
        withContext(Dispatchers.IO) {
            SampleDeckGenerator.generatePhysicsCalculusDeck(targetDir).map {
                ImportedSlideItem(it.filePath, it.title)
            }
        }

    private fun importPptx(
        uri: Uri,
        targetDir: File,
        onProgress: (label: String, current: Int, total: Int) -> Unit
    ): ImportResult {
        return runCatching {
            val stream = context.contentResolver.openInputStream(uri)
                ?: return ImportResult.Error("Unable to open the selected PPTX file.")
            val slides = PptxRenderer.renderPptxToPngSlides(stream, targetDir) { cur, tot ->
                onProgress("Rendering slide $cur of $tot", cur, tot)
            }
            if (slides.isEmpty()) {
                ImportResult.Error("No slides were found inside this PPTX file.")
            } else {
                ImportResult.Slides(slides.map { ImportedSlideItem(it.filePath, it.title) })
            }
        }.getOrElse { err ->
            ImportResult.Error(err.localizedMessage ?: "Failed to render PPTX slides.")
        }
    }

    private fun importPdf(
        uri: Uri,
        targetDir: File,
        onProgress: (label: String, current: Int, total: Int) -> Unit
    ): ImportResult {
        return runCatching {
            val pfd = context.contentResolver.openFileDescriptor(uri, "r")
                ?: return ImportResult.Error("Unable to open the selected PDF file.")
            val out = mutableListOf<ImportedSlideItem>()
            pfd.use { descriptor ->
                PdfRenderer(descriptor).use { renderer ->
                    val count = renderer.pageCount.coerceAtMost(80)
                    for (i in 0 until count) {
                        onProgress("Importing page ${i + 1} of $count", i + 1, count)
                        renderer.openPage(i).use { page ->
                            val aspect = page.width.toFloat() / page.height.toFloat().coerceAtLeast(1f)
                            val targetW: Int
                            val targetH: Int
                            if (aspect >= 16f / 9f) {
                                targetW = 1920
                                targetH = (1920f / aspect).toInt().coerceAtLeast(100)
                            } else {
                                targetH = 1080
                                targetW = (1080f * aspect).toInt().coerceAtLeast(100)
                            }
                            val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                            Canvas(bmp).drawColor(Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

                            val outFile = File(targetDir, "pdf_${UUID.randomUUID()}.png")
                            FileOutputStream(outFile).use { fos ->
                                bmp.compress(Bitmap.CompressFormat.PNG, 94, fos)
                            }
                            bmp.recycle()
                            out.add(ImportedSlideItem(outFile.absolutePath, "Page ${i + 1}"))
                        }
                    }
                }
            }
            if (out.isEmpty()) ImportResult.Error("This PDF has no pages.")
            else ImportResult.Slides(out)
        }.getOrElse { err ->
            ImportResult.Error(err.localizedMessage ?: "Failed to import PDF slides.")
        }
    }

    private fun importImageAsSlide(uri: Uri, targetDir: File, title: String): ImportedSlideItem? {
        val bmp = decodeSampledUri(uri, 1920) ?: return null
        val outFile = File(targetDir, "slide_img_${UUID.randomUUID()}.png")
        FileOutputStream(outFile).use { fos ->
            bmp.compress(Bitmap.CompressFormat.PNG, 94, fos)
        }
        bmp.recycle()
        return ImportedSlideItem(
            filePath = outFile.absolutePath,
            title = title.substringBeforeLast('.').take(36).ifBlank { "Image Slide" }
        )
    }

    private fun decodeSampledUri(uri: Uri, maxDim: Int): Bitmap? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            val largest = max(bounds.outWidth, bounds.outHeight)
            while (largest / sample > maxDim * 1.4f) sample *= 2
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            }
        }.getOrNull()
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        }.getOrNull()
    }
}
