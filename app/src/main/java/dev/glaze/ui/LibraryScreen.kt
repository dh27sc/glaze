package dev.glaze.ui

import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import dev.glaze.engine.AppEntry
import dev.glaze.engine.Honor
import dev.glaze.engine.LocalEngine
import dev.glaze.model.IconSource
import dev.glaze.model.ThemeSpec
import dev.glaze.ui.theme.CircleButton
import dev.glaze.ui.theme.Hairline
import dev.glaze.ui.theme.P
import dev.glaze.ui.theme.PrimaryButton
import dev.glaze.ui.theme.T
import dev.glaze.ui.theme.barMaterial
import dev.glaze.ui.theme.bottomHairline
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun LibraryScreen(haze: HazeState, onOpen: (String) -> Unit, selectedId: String? = null) {
    val engine = LocalEngine.current
    val context = LocalContext.current
    val p = P
    val themes = engine.store.themes
    var hasAccess by remember { mutableStateOf(Honor.hasFileAccess()) }
    var installed by remember { mutableStateOf<List<Honor.Installed>>(emptyList()) }
    LifecycleResumeEffect(Unit) {
        hasAccess = Honor.hasFileAccess()
        onPauseOrDispose { }
    }
    LaunchedEffect(hasAccess, themes.size) { installed = withContext(Dispatchers.IO) { Honor.installedThemes() } }
    val insets = WindowInsets.safeDrawing.asPaddingValues()
    val glazeFiles = themes.mapNotNull { it.builtFile }.toSet()
    val others = installed.filter { it.file.name !in glazeFiles }
    val previewApps by produceState<List<AppEntry>>(emptyList()) { value = withContext(Dispatchers.IO) { engine.apps.forPreview(4) } }
    val listState = rememberLazyListState()
    val scrolled by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 8 } }
    val barHeight = 52.dp

    fun newTheme() {
        val spec = ThemeSpec(name = engine.store.newName())
        engine.store.save(spec)
        onOpen(spec.id)
    }

    Box(Modifier.fillMaxSize().background(p.bg)) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().hazeSource(haze, zIndex = 1f).widthIn(max = Adaptive.MaxContentWidth).align(Alignment.TopCenter),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = insets.calculateTopPadding() + barHeight, bottom = insets.calculateBottomPadding() + 40.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            item {
                Column(Modifier.padding(start = 4.dp, top = 4.dp)) {
                    Text("Glaze", style = T.LargeTitle)
                    Spacer(Modifier.height(4.dp))
                    Text("Icon themes for MagicOS, made on the phone.", style = T.Callout, color = p.text2)
                }
            }
            if (!hasAccess) item {
                Group(null) {
                    GroupRow {
                        Text("One permission first", style = T.Headline)
                        Spacer(Modifier.height(4.dp))
                        Text("Themes live in Honor/Themes on your storage. Glaze needs All files access to save there; it reads nothing else.", style = T.Subhead, color = p.text2)
                        Spacer(Modifier.height(14.dp))
                        PrimaryButton("Allow access", onClick = { context.startActivity(Honor.fileAccessIntent(context)) }, small = true)
                    }
                }
            }
            if (themes.isEmpty()) item {
                Group(null) {
                    GroupRow(Modifier.padding(vertical = 6.dp)) {
                        Text("Nothing here yet", style = T.Headline)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Start a theme and Glaze draws an icon for every app on this phone: one tile, one glyph style, every app matching. Tap any app to change its glyph.",
                            style = T.Subhead, color = p.text2,
                        )
                        Spacer(Modifier.height(16.dp))
                        PrimaryButton("New theme", onClick = ::newTheme)
                    }
                }
            } else item {
                Group("Themes") {
                    themes.forEachIndexed { i, spec ->
                        ThemeRow(spec, previewApps, selected = spec.id == selectedId) { onOpen(spec.id) }
                        if (i < themes.lastIndex) Hairline(inset = 88.dp)
                    }
                }
            }
            if (others.isNotEmpty()) item {
                Group("Also on this phone") {
                    others.forEachIndexed { i, t ->
                        InstalledRow(t)
                        if (i < others.lastIndex) Hairline()
                    }
                }
            }
            item {
                Text(
                    "Glyphs from Simple Icons, Arcticons and the apps themselves. Apply a theme from Themes › Downloads › Icons so your wallpaper and lock screen stay as they are.",
                    style = T.Caption, color = p.text3, modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
        }
        Row(
            Modifier.align(Alignment.TopCenter).fillMaxWidth()
                .then(if (scrolled) Modifier.barMaterial(haze).bottomHairline() else Modifier)
                .padding(top = insets.calculateTopPadding()).height(barHeight).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (scrolled) Text("Glaze", style = T.Headline, modifier = Modifier.weight(1f)) else Spacer(Modifier.weight(1f))
            CircleButton(Icons.Rounded.Add, "New theme", ::newTheme)
        }
    }
}

@Composable
private fun ThemeRow(spec: ThemeSpec, previewApps: List<AppEntry>, selected: Boolean, onClick: () -> Unit) {
    val p = P
    Row(
        Modifier.fillMaxWidth()
            .background(if (selected) p.surface2 else Color.Transparent)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = ripple(color = p.text), onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(56.dp).clip(RoundedCornerShape(13.dp)).background(if (spec.isLightTile()) p.surface2 else p.surface2), contentAlignment = Alignment.Center) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                for (row in 0 until 2) Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    for (col in 0 until 2) previewApps.getOrNull(row * 2 + col)?.let { AppIcon(spec, it, Modifier.size(22.dp)) } ?: Spacer(Modifier.size(22.dp))
                }
            }
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(spec.displayName, style = T.BodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            val source = if (spec.source == IconSource.PACK) "Icon pack" else "Glaze glyphs"
            val built = spec.builtAt
            val status = when {
                built == null -> "Not exported yet"
                spec.updatedAt > built + 2000 -> "Edited since export"
                System.currentTimeMillis() - built < 60_000 -> "Exported just now"
                else -> "Exported ${DateUtils.getRelativeTimeSpanString(built, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE)}"
            }
            val what = if (spec.hasExtraParts()) spec.partNames().joinToString(" · ") else if (spec.source == IconSource.PACK) "${spec.shape.label} · $source" else spec.shape.label
            Text("$what · $status", style = T.Footnote, color = p.text2, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = p.text3)
    }
}

@Composable
private fun InstalledRow(t: Honor.Installed) {
    val context = LocalContext.current
    val p = P
    Row(
        Modifier.fillMaxWidth()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = ripple(color = p.text)) {
                Honor.themesIconsIntent(context)?.let(context::startActivity)
            }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(t.title, style = T.Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${t.author.ifEmpty { "Unknown author" }} · ${"%.1f".format(t.file.length() / 1e6)} MB", style = T.Footnote, color = p.text2)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = p.text3)
    }
}
