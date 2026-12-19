package dev.glaze.engine

import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.runtime.staticCompositionLocalOf
import dev.glaze.model.ThemeSpec
import dev.glaze.model.ThemeStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/** Everything the UI needs, built once per process. */
class Engine(context: Context) {
    val app: Context = context.applicationContext
    val store = ThemeStore(app)
    val apps = Apps(app)
    val glyphs = Glyphs(app)
    val packs = IconPacks(app)
    val renderer = IconRenderer(apps, glyphs, packs)
    val writer = HntWriter(renderer)

    private val cache = LruCache<String, Bitmap>(600)
    private val permits = Semaphore(3)

    fun cached(key: String): Bitmap? = cache.get(key)

    suspend fun icon(spec: ThemeSpec, app: AppEntry): Bitmap {
        val key = spec.iconKey(app.pkg)
        cache.get(key)?.let { return it }
        return permits.withPermit {
            cache.get(key) ?: withContext(Dispatchers.Default) { renderer.icon(spec, app) }.also { cache.put(key, it) }
        }
    }

    suspend fun <T> background(block: () -> T): T = permits.withPermit { withContext(Dispatchers.Default) { block() } }
}

val LocalEngine = staticCompositionLocalOf<Engine> { error("No Engine") }
