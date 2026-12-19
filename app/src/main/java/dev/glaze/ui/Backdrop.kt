package dev.glaze.ui

import android.app.WallpaperManager
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The phone's current wallpaper, downscaled, for the editor's preview; null when it can't be read. */
@Composable
fun rememberWallpaper(refreshKey: Any? = Unit): State<ImageBitmap?> {
    val context = LocalContext.current
    return produceState<ImageBitmap?>(null, refreshKey) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val d = WallpaperManager.getInstance(context).drawable ?: return@runCatching null
                val w = d.intrinsicWidth.takeIf { it > 0 } ?: 1080
                val h = d.intrinsicHeight.takeIf { it > 0 } ?: 2400
                val k = minOf(1f, 900f / w)
                val b = Bitmap.createBitmap((w * k).toInt().coerceAtLeast(1), (h * k).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
                d.setBounds(0, 0, b.width, b.height)
                d.draw(Canvas(b))
                b.asImageBitmap()
            }.getOrNull()
        }
    }
}
