package dev.glaze.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import dev.glaze.engine.AppEntry
import dev.glaze.engine.LocalEngine
import dev.glaze.model.ThemeSpec
import dev.glaze.ui.theme.P

/** One app's icon as this theme draws it, rendered off the main thread and cached. */
@Composable
fun AppIcon(spec: ThemeSpec, app: AppEntry, modifier: Modifier = Modifier) {
    val engine = LocalEngine.current
    val key = spec.iconKey(app.pkg)
    val bmp by produceState<ImageBitmap?>(engine.cached(key)?.asImageBitmap(), key) {
        value = engine.icon(spec, app).asImageBitmap()
    }
    BitmapBox(bmp, app.label, modifier)
}

@Composable
fun BitmapBox(bitmap: ImageBitmap?, description: String?, modifier: Modifier = Modifier) {
    Box(modifier) {
        if (bitmap != null) {
            Image(bitmap, description, Modifier.fillMaxSize(), filterQuality = FilterQuality.High)
        } else {
            Box(Modifier.fillMaxSize().padding(3.dp).background(P.surface2, RoundedCornerShape(30)))
        }
    }
}

/** Render something expensive once per key, off the main thread. */
@Composable
fun rememberRendered(key: Any, render: () -> Bitmap?): ImageBitmap? {
    val engine = LocalEngine.current
    val bmp by produceState<ImageBitmap?>(null, key) {
        value = engine.background { render()?.asImageBitmap() }
    }
    return bmp
}
