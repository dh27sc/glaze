package dev.glaze.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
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
    val settings = SettingsIcons(app, renderer)
    val writer = HntWriter(renderer, settings)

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

    /** Copy a picked image into the theme's folder as a JPEG no larger than 2400 px; returns the file name. */
    suspend fun importWallpaper(themeId: String, uri: Uri, name: String): String = withContext(Dispatchers.IO) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        app.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 2800) sample *= 2
        val bmp = app.contentResolver.openInputStream(uri)!!.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: error("Couldn't read that image")
        val out = File(store.dir(themeId), name)
        out.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        name
    }

    fun wallpaperFile(themeId: String, name: String?): File? = name?.let { File(store.dir(themeId), it) }?.takeIf { it.exists() }
}

val LocalEngine = staticCompositionLocalOf<Engine> { error("No Engine") }
