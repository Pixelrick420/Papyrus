package io.github.pixelrick420.papyrus.viewer.pptx

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import io.github.pixelrick420.papyrus.viewer.bitmapCacheBudgetBytes
import java.io.File

internal data class ImageBounds(val width: Int, val height: Int) {

    val pixels: Long get() = width.toLong() * height
}

internal object ImageSizing {

    fun sampleSize(width: Int, height: Int, targetWidth: Int, maxEdgePx: Int): Int {
        if (width <= 0 || height <= 0 || targetWidth <= 0 || maxEdgePx <= 0) return 1
        val target = targetWidth.coerceAtMost(maxEdgePx)
        var sample = 1
        while (sample <= width / 2 && sample <= height / 2) {
            val next = sample * 2
            val w = width / next
            val h = height / next
            if (w > maxEdgePx || h > maxEdgePx) {
                sample = next
                continue
            }
            if (w < target) break
            sample = next
        }
        while ((width / sample > maxEdgePx || height / sample > maxEdgePx) && sample < 1 shl 30) {
            sample *= 2
        }
        return sample
    }

    fun withinCap(bounds: ImageBounds, maxPixels: Long): Boolean = bounds.pixels in 1..maxPixels
}

internal class PictureImage(val bitmap: Bitmap, val bounds: ImageBounds)

internal class ImageCache(
    private val budgetBytes: Int = bitmapCacheBudgetBytes(),
    private val maxPixels: Long = PptxLimits().maxImagePixels,
    private val maxEdgePx: Int = PptxLimits().maxRenderEdgePx,
    private val boundsOf: (File) -> ImageBounds? = ::platformBounds,
    private val decode: (File, Int) -> Bitmap? = ::platformDecode,
) {

    private val cache = object : LruCache<ImageKey, PictureImage>(budgetBytes) {
        override fun sizeOf(key: ImageKey, value: PictureImage): Int =
            value.bitmap.allocationByteCount.coerceAtLeast(1)
    }

    // `inJustDecodeBounds` is file I/O; a tiled picture asks for the same bounds twice per paint.
    private val boundsCache = LruCache<String, ImageBounds>(MAX_BOUNDS_ENTRIES)
    private val failed = object : LruCache<String, Boolean>(MAX_BOUNDS_ENTRIES) {}

    /** The source size, or null for an unreadable or over-cap image, without allocating a bitmap. */
    fun bounds(file: File): ImageBounds? {
        val path = file.path
        if (failed.get(path) == true) return null
        boundsCache.get(path)?.let { return it }
        val bounds = boundsOf(file)?.takeIf { ImageSizing.withinCap(it, maxPixels) }
        if (bounds == null) {
            failed.put(path, true)
            return null
        }
        boundsCache.put(path, bounds)
        return bounds
    }

    /**
     * Decodes [file] at no more than [targetWidthPx], or returns null. The sample is kept in the key so a wider
     * request does not reuse a coarser decode.
     */
    fun load(file: File, targetWidthPx: Int): PictureImage? {
        val path = file.path
        if (failed.get(path) == true) return null
        val bounds = bounds(file) ?: return null
        val target = targetWidthPx.coerceIn(1, maxEdgePx)
        val sample = ImageSizing.sampleSize(bounds.width, bounds.height, target, maxEdgePx)
        val key = ImageKey(path, sample)
        cache.get(key)?.let { return it }
        val bitmap = try {
            decode(file, sample)
        } catch (_: OutOfMemoryError) {
            null
        } catch (_: RuntimeException) {
            null
        }
        if (bitmap == null) {
            failed.put(path, true)
            return null
        }
        if (bitmap.allocationByteCount > budgetBytes) {
            bitmap.recycle()
            failed.put(path, true)
            return null
        }
        val image = PictureImage(bitmap, bounds)
        cache.put(key, image)
        return image
    }

    fun trimMemory(evictAll: Boolean) {
        if (evictAll) {
            cache.evictAll()
            boundsCache.evictAll()
            failed.evictAll()
        } else {
            cache.trimToSize(cache.maxSize() / 2)
            boundsCache.trimToSize(boundsCache.maxSize() / 2)
            failed.trimToSize(failed.maxSize() / 2)
        }
    }

    fun clear() {
        cache.evictAll()
        boundsCache.evictAll()
        failed.evictAll()
    }

    private data class ImageKey(val path: String, val sample: Int)

    private companion object {
        const val MAX_BOUNDS_ENTRIES = 128
    }
}

private fun platformBounds(file: File): ImageBounds? {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, options)
    if (options.outWidth <= 0 || options.outHeight <= 0) return null
    return ImageBounds(options.outWidth, options.outHeight)
}

private fun platformDecode(file: File, sampleSize: Int): Bitmap? {
    val options = BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    return BitmapFactory.decodeFile(file.path, options)
}
