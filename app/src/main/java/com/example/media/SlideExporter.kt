package com.example.media

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.engine.StrokeRenderer
import com.example.model.CanvasSurface
import com.example.model.GridPattern
import com.example.model.SlideContent
import com.example.model.StageSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Exports annotated slides to 1920x1080 PNG images or multi-page PDF decks
 * using Android MediaStore (API 29+) and FileProvider share sheets (zero storage permissions).
 */
class SlideExporter(private val context: Context) {

    private fun exportsCacheDir(): File {
        val dir = File(context.cacheDir, "exports")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun safeFileName(base: String, ext: String): String {
        val slug = base.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(28)
            .ifBlank { "slateboard" }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        return "${slug}_$stamp.$ext"
    }

    private fun renderSlideBitmap(
        slide: SlideContent,
        defaultSurface: CanvasSurface,
        defaultGrid: GridPattern,
        pressureEnabled: Boolean,
        smoothingEnabled: Boolean
    ): Bitmap {
        val sans = runCatching { ResourcesCompat.getFont(context, R.font.plus_jakarta_sans) }.getOrNull()
        val mono = runCatching { ResourcesCompat.getFont(context, R.font.jetbrains_mono) }.getOrNull()
        val bmp = Bitmap.createBitmap(
            StageSpec.EXPORT_WIDTH,
            StageSpec.EXPORT_HEIGHT,
            Bitmap.Config.ARGB_8888
        )
        val canvas = Canvas(bmp)
        StrokeRenderer.renderSlideComposite(
            canvas = canvas,
            slide = slide,
            defaultSurface = defaultSurface,
            defaultGrid = defaultGrid,
            bitmapProvider = { path -> BitmapMemoryCache.getOrLoadSync(path, 1920) },
            pressureEnabled = pressureEnabled,
            smoothingEnabled = smoothingEnabled,
            sansTypeface = sans,
            monoTypeface = mono,
            drawBackground = true
        )
        return bmp
    }

    suspend fun exportSlidePngToGallery(
        boardTitle: String,
        slideIndex: Int,
        slide: SlideContent,
        defaultSurface: CanvasSurface,
        defaultGrid: GridPattern,
        pressureEnabled: Boolean,
        smoothingEnabled: Boolean
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val fileName = safeFileName("${boardTitle}_s${slideIndex + 1}", "png")
            val bmp = renderSlideBitmap(slide, defaultSurface, defaultGrid, pressureEnabled, smoothingEnabled)
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/SlateBoard")
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                    val resolver = context.contentResolver
                    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                        ?: error("Could not create MediaStore image entry")
                    resolver.openOutputStream(uri)?.use { out ->
                        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
                    } ?: error("Could not open output stream")
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                    uri
                } else {
                    val file = File(exportsCacheDir(), fileName)
                    FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                }
            } finally {
                bmp.recycle()
            }
        }
    }

    suspend fun createShareablePngUri(
        boardTitle: String,
        slideIndex: Int,
        slide: SlideContent,
        defaultSurface: CanvasSurface,
        defaultGrid: GridPattern,
        pressureEnabled: Boolean,
        smoothingEnabled: Boolean
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val file = File(exportsCacheDir(), safeFileName("${boardTitle}_s${slideIndex + 1}", "png"))
            val bmp = renderSlideBitmap(slide, defaultSurface, defaultGrid, pressureEnabled, smoothingEnabled)
            try {
                FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            } finally {
                bmp.recycle()
            }
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }
    }

    suspend fun exportDeckPdf(
        boardTitle: String,
        slides: List<SlideContent>,
        defaultSurface: CanvasSurface,
        defaultGrid: GridPattern,
        pressureEnabled: Boolean,
        smoothingEnabled: Boolean,
        saveToDocuments: Boolean,
        onProgress: (current: Int, total: Int) -> Unit
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val fileName = safeFileName(boardTitle, "pdf")
            val pdf = PdfDocument()
            try {
                // Crisp 16:9 presentation page points (960x540 scaled 2x via 1920x1080 bitmap or 1280x720)
                val pageW = 1280
                val pageH = 720
                slides.forEachIndexed { idx, slide ->
                    onProgress(idx + 1, slides.size)
                    val pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, idx + 1).create()
                    val page = pdf.startPage(pageInfo)
                    val bmp = renderSlideBitmap(slide, defaultSurface, defaultGrid, pressureEnabled, smoothingEnabled)
                    page.canvas.drawBitmap(
                        bmp,
                        null,
                        android.graphics.RectF(0f, 0f, pageW.toFloat(), pageH.toFloat()),
                        android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
                    )
                    bmp.recycle()
                    pdf.finishPage(page)
                }

                if (saveToDocuments && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Files.FileColumns.DISPLAY_NAME, fileName)
                        put(MediaStore.Files.FileColumns.MIME_TYPE, "application/pdf")
                        put(MediaStore.Files.FileColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOCUMENTS}/SlateBoard")
                        put(MediaStore.Files.FileColumns.IS_PENDING, 1)
                    }
                    val resolver = context.contentResolver
                    val uri = resolver.insert(MediaStore.Files.getContentUri("external"), values)
                        ?: error("Could not create MediaStore PDF entry")
                    resolver.openOutputStream(uri)?.use { out ->
                        pdf.writeTo(out)
                    } ?: error("Could not open PDF stream")
                    values.clear()
                    values.put(MediaStore.Files.FileColumns.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                    uri
                } else {
                    val file = File(exportsCacheDir(), fileName)
                    FileOutputStream(file).use { pdf.writeTo(it) }
                    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                }
            } finally {
                pdf.close()
            }
        }
    }

    fun buildShareIntent(uri: Uri, mimeType: String, title: String): Intent {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(send, title)
    }
}
