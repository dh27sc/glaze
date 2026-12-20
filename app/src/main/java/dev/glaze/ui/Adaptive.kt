package dev.glaze.ui

import android.app.Activity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker

/**
 * Layout decisions follow the window, not the device: a folded Magic V is a phone (~350 dp wide),
 * open it is a small tablet (~730–830 dp). Compose re-measures on fold, so these are just thresholds.
 */
object Adaptive {
    /** Library and editor side by side. */
    val TwoPane = 600.dp
    /** Inside the editor: preview on the left, controls scrolling on the right. */
    val SplitEditor = 560.dp
    val LibraryPaneWidth = 360.dp
    val MaxContentWidth = 760.dp
}

@Composable
fun isTwoPane(): Boolean = LocalConfiguration.current.screenWidthDp.dp >= Adaptive.TwoPane

/**
 * Where a vertical fold runs through the window, as an x offset in dp, or null when there is none
 * (flat phone, tablet, or a fold running horizontally). Updates as the device opens and closes.
 */
@Composable
fun rememberVerticalHingeX(): Dp? {
    val activity = LocalContext.current as? Activity ?: return null
    val density = LocalDensity.current
    val flow = remember(activity) { WindowInfoTracker.getOrCreate(activity).windowLayoutInfo(activity) }
    val info by flow.collectAsState(initial = null)
    val fold = info?.displayFeatures?.filterIsInstance<FoldingFeature>()
        ?.firstOrNull { it.orientation == FoldingFeature.Orientation.VERTICAL } ?: return null
    return with(density) { fold.bounds.left.toDp() }
}
