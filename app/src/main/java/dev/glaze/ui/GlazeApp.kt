package dev.glaze.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.chrisbanes.haze.rememberHazeState
import dev.glaze.engine.Engine
import dev.glaze.engine.LocalEngine
import dev.glaze.ui.theme.GlazeTheme
import dev.glaze.ui.theme.P

@Composable
fun GlazeApp(engine: Engine) {
    CompositionLocalProvider(LocalEngine provides engine) {
        GlazeTheme {
            val haze = rememberHazeState()
            // Re-read the wallpaper when the app comes back (e.g. after granting file access)
            var resumes by remember { mutableIntStateOf(0) }
            LifecycleResumeEffect(Unit) { resumes++; onPauseOrDispose { } }
            val wallpaper by rememberWallpaper(resumes)
            var editing by rememberSaveable { mutableStateOf<String?>(null) }
            Box(Modifier.fillMaxSize().background(P.bg)) {
                AnimatedContent(
                    targetState = editing,
                    transitionSpec = {
                        val forward = targetState != null
                        (fadeIn(tween(200)) + slideInHorizontally(tween(300)) { if (forward) it / 6 else -it / 6 })
                            .togetherWith(fadeOut(tween(150)) + slideOutHorizontally(tween(300)) { if (forward) -it / 6 else it / 6 })
                    },
                    label = "screens",
                ) { id ->
                    if (id == null) LibraryScreen(haze, onOpen = { editing = it })
                    else EditorScreen(id, haze, wallpaper, onBack = { editing = null })
                }
            }
        }
    }
}
