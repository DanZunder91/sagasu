package app.sagasu.data

import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap

/** App icons as bitmaps, kept in memory so scrolling never reloads them. */
class IconCache(private val repository: AppRepository) {

    private val cache = LruCache<String, ImageBitmap>(500)

    fun peek(key: String): ImageBitmap? = cache.get(key)

    /** Loads the icon (with the work-profile badge where there is one). Call off the main thread. */
    fun load(entry: AppEntry, sizePx: Int): ImageBitmap? {
        cache.get(entry.key)?.let { return it }
        val info = repository.activity(entry.key) ?: return null
        val bitmap = runCatching { info.getBadgedIcon(0).toBitmap(sizePx, sizePx).asImageBitmap() }.getOrNull()
            ?: return null
        cache.put(entry.key, bitmap)
        return bitmap
    }

    fun evict(packageName: String) {
        cache.snapshot().keys.filter { it.startsWith("$packageName/") }.forEach { cache.remove(it) }
    }
}
