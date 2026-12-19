package dev.glaze.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.glaze.engine.Honor
import dev.glaze.ui.theme.P
import dev.glaze.ui.theme.PrimaryButton
import dev.glaze.ui.theme.SecondaryButton
import dev.glaze.ui.theme.T
import java.io.File

sealed class BuildState {
    data class Running(val done: Int, val total: Int) : BuildState()
    data class Done(val file: File, val icons: Int, val settingsIcons: Int) : BuildState()
    data class Failed(val message: String) : BuildState()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BuildSheet(state: BuildState, themeName: String, extraParts: List<String>, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val p = P
    val running = state is BuildState.Running
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true, confirmValueChange = { it != SheetValue.Hidden || !running })
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheet,
        containerColor = p.bg,
        contentColor = p.text,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = { SheetHandle() },
    ) {
        Column(Modifier.padding(horizontal = 24.dp).padding(top = 8.dp, bottom = 36.dp)) {
            when (state) {
                is BuildState.Running -> {
                    Text("Exporting $themeName", style = T.Title)
                    Spacer(Modifier.height(18.dp))
                    LinearProgressIndicator(
                        progress = { if (state.total == 0) 0f else state.done.toFloat() / state.total },
                        modifier = Modifier.fillMaxWidth().height(4.dp),
                        color = p.tint, trackColor = p.surface2, strokeCap = StrokeCap.Round,
                    )
                    Spacer(Modifier.height(10.dp))
                    Text("${state.done} of ${state.total} icons", style = T.Numbers, color = p.text2)
                    Spacer(Modifier.height(8.dp))
                }
                is BuildState.Done -> {
                    Text("Exported to Themes", style = T.Title)
                    Spacer(Modifier.height(4.dp))
                    val extras = extraParts.filter { it != "Icons" }
                    Text("Honor/Themes/${state.file.name} · ${state.icons} icons" + (if (state.settingsIcons > 0) " · Settings icons" else ""), style = T.Footnote, color = p.text2)
                    Spacer(Modifier.height(16.dp))
                    Text(
                        if (extras.isEmpty())
                            "In Themes, open Downloads, then the Icons tab, and apply it from there. Applying only the icons leaves your wallpaper, lock screen and always-on display as they are."
                        else
                            "This theme also carries ${extras.joinToString(", ").lowercase()}. In Themes, open Downloads › Themes, then the theme: Apply takes everything, Customise lets you tick parts. Applying the whole theme also replaces the lock screen and always-on display with Honor's defaults.",
                        style = T.Callout, color = p.text2,
                    )
                    Spacer(Modifier.height(22.dp))
                    Row {
                        PrimaryButton("Open Themes", onClick = {
                            (if (extras.isEmpty()) Honor.themesIconsIntent(context) else Honor.themesTabIntent(context))?.let(context::startActivity)
                        })
                        Spacer(Modifier.width(10.dp))
                        SecondaryButton("Later", onClick = onDismiss)
                    }
                }
                is BuildState.Failed -> {
                    Text("Couldn't export", style = T.Title, color = p.danger)
                    Spacer(Modifier.height(8.dp))
                    Text(state.message, style = T.Callout, color = p.text2)
                    Spacer(Modifier.height(20.dp))
                    SecondaryButton("Close", onClick = onDismiss)
                }
            }
        }
    }
}

@Composable
fun SheetHandle() {
    Box(Modifier.padding(top = 10.dp, bottom = 2.dp).width(36.dp).height(5.dp).background(P.surface2, CircleShape))
}
