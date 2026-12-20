package io.github.atharvashelkeatwork.nullroute.apps

import android.content.Context
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Small access-ordered LRU cache.
 *
 * Kept platform-free so the eviction behaviour is testable on the JVM; the
 * Apps tab instantiates it with [ImageBitmap] while the unit tests use
 * strings. Android's `LruCache` is deliberately avoided because it is a
 * stubbed no-op in local unit tests.
 */
class AppIconCache<V : Any>(private val maxEntries: Int = DEFAULT_MAX_ENTRIES) {

    private val entries = object : LinkedHashMap<String, V>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, V>?): Boolean =
            size > maxEntries
    }

    init {
        require(maxEntries > 0) { "maxEntries must be positive" }
    }

    @Synchronized
    fun get(key: String): V? = entries[key]

    /** Inserts [value] and returns the evicted entry, if any. */
    @Synchronized
    fun put(key: String, value: V): V? {
        val previous = entries.put(key, value)
        if (entries.size > maxEntries) {
            val eldest = entries.entries.firstOrNull()
            if (eldest != null) entries.remove(eldest.key)
        }
        return previous
    }

    @Synchronized
    fun size(): Int = entries.size

    @Synchronized
    fun clear() = entries.clear()

    companion object {
        const val DEFAULT_MAX_ENTRIES = 96
    }
}

/**
 * Loads and caches launcher icons off the main thread.
 *
 * Call from a `LaunchedEffect` per row, never during composition: decoding a
 * drawable in composition is exactly the jank this cache exists to prevent.
 */
class AppIconLoader(
    context: Context,
    private val cache: AppIconCache<ImageBitmap> = AppIconCache(),
) {

    private val packageManager = context.applicationContext.packageManager

    suspend fun load(packageName: String, sizePx: Int): ImageBitmap? =
        withContext(Dispatchers.IO) {
            cache.get(packageName)?.let { return@withContext it }

            val drawable = runCatching {
                packageManager.getApplicationIcon(packageName)
            }.getOrNull() ?: return@withContext null

            val bitmap = runCatching {
                drawable.toBitmap(sizePx, sizePx)
            }.getOrNull() ?: return@withContext null

            bitmap.asImageBitmap().also { cache.put(packageName, it) }
        }
}
