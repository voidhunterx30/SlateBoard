package com.example.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max

/**
 * Memory-bounded LruCache for imported PPTX/PDF/PNG slide bitmaps and overlays.
 * Uses up to 1/6 of VM max heap (safe alongside largeHeap=true) for smooth zero-flicker slide paging.
 */
object BitmapMemoryCache {

    private val maxKb = ((Runtime.getRuntime().maxMemory() / 1024L) / 6L).toInt().coerceIn(16_384, 160_000)

    private val cache = object : LruCache<String, Bitmap>(maxKb) {
        override fun sizeOf(key: String, value: Bitmap): Int =
            (value.allocationByteCount / 1024).coerceAtLeast(1)
    }

    fun get(path: String, maxDim: Int = 1920): Bitmap? {
        val key = "$path@$maxDim"
        return cache.get(key) ?: if (maxDim <= 480) cache.get("$path@1920") else null
    }

    fun getOrLoadSync(path: String, maxDim: Int = 1920): Bitmap? {
        val key = "$path@$maxDim"
        cache.get(key)?.let { if (!it.isRecycled) return it }
        val file = File(path)
        if (!file.exists()) return null
        val decoded = decodeSampledFile(file, maxDim) ?: return null
        cache.put(key, decoded)
        return decoded
    }

    suspend fun load(path: String, maxDim: Int = 1920): Bitmap? {
        get(path, maxDim)?.let { if (!it.isRecycled) return it }
        return withContext(Dispatchers.IO) {
            getOrLoadSync(path, maxDim)
        }
    }

    fun evict(path: String) {
        cache.remove("$path@1920")
        cache.remove("$path@480")
        cache.remove("$path@360")
    }

    fun decodeSampledFile(file: File, maxDim: Int): Bitmap? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sampleSize = 1
            val largest = max(bounds.outWidth, bounds.outHeight)
            while (largest / sampleSize > maxDim * 1.4f) {
                sampleSize *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeFile(file.absolutePath, opts)
        }.getOrNull()
    }
}
