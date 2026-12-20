package dev.glaze.ui

import android.graphics.Color as AColor
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import dev.glaze.engine.AppEntry
import dev.glaze.engine.Glyphs
import dev.glaze.engine.Honor
import dev.glaze.engine.IconPacks
import dev.glaze.engine.LocalEngine
import dev.glaze.model.GlyphTone
import dev.glaze.model.IconSource
import dev.glaze.model.PanelStyle
import dev.glaze.model.SettingsStyle
import dev.glaze.model.ThemeSpec
import dev.glaze.model.TileShape
import dev.glaze.ui.theme.CircleButton
import dev.glaze.ui.theme.Hairline
import dev.glaze.ui.theme.P
import dev.glaze.ui.theme.PrimaryButton
import dev.glaze.ui.theme.SecondaryButton
import dev.glaze.ui.theme.Shapes
import dev.glaze.ui.theme.T
import dev.glaze.ui.theme.barMaterial
import dev.glaze.ui.theme.bottomHairline
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import java.io.File

private val TILE_PRESETS = listOf(
    0xFF1C1C1E.toInt(), 0xFF2C2C30.toInt(), 0xFF343A46.toInt(), 0xFF2E3A33.toInt(), 0xFF3A2E3C.toInt(),
    0xFFECECEE.toInt(), 0xFFF7F7F8.toInt(),
)
private val ACCENTS = listOf(
    0xFFE0552B.toInt(), 0xFFE9B872.toInt(), 0xFF7FD1AE.toInt(), 0xFF7EB6FF.toInt(), 0xFFB9A4F5.toInt(), 0xFFF08BA7.toInt(), 0xFFFFFFFF.toInt(),
)

private fun LazyGridScope.full(content: @Composable () -> Unit) = item(span = { GridItemSpan(maxLineSpan) }) { content() }

@Composable
fun EditorScreen(id: String, haze: HazeState, wallpaper: ImageBitmap?, onBack: () -> Unit, showBack: Boolean = true) {
    val engine = LocalEngine.current
    val context = LocalContext.current
    val p = P
    val spec = engine.store[id]
    if (spec == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    fun update(f: (ThemeSpec) -> ThemeSpec) = engine.store.save(f(spec).copy(updatedAt = System.currentTimeMillis()))

    val apps by produceState<List<AppEntry>>(emptyList()) { value = withContext(Dispatchers.IO) { engine.apps.all() } }
    val packs by produceState<List<IconPacks.Pack>>(emptyList()) { value = withContext(Dispatchers.IO) { engine.packs.installed() } }
    val systemTones = remember {
        listOf(
            android.R.color.system_accent1_600, android.R.color.system_accent2_700, android.R.color.system_neutral1_800,
            android.R.color.system_accent1_100, android.R.color.system_neutral2_50,
        ).map { context.getColor(it) }.distinct()
    }
    val presets = remember(systemTones) { TILE_PRESETS + systemTones }
    var query by rememberSaveable { mutableStateOf("") }
    var overrideFor by remember { mutableStateOf<AppEntry?>(null) }
    var build by remember { mutableStateOf<BuildState?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val insets = WindowInsets.safeDrawing.asPaddingValues()
    val gridState = rememberLazyGridState()
    val scrolled by remember { derivedStateOf { gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > 8 } }
    val barHeight = 52.dp
    if (showBack) BackHandler(onBack = onBack)

    val filtered = remember(apps, query) {
        if (query.isBlank()) apps else apps.filter { it.label.contains(query, true) || it.pkg.contains(query, true) }
    }

    fun save() {
        if (!Honor.hasFileAccess()) {
            context.startActivity(Honor.fileAccessIntent(context)); return
        }
        val list = apps
        if (list.isEmpty()) return
        build = BuildState.Running(0, list.size)
        scope.launch {
            runCatching { engine.writer.build(spec, list, Honor.themesDir, engine.store.dir(id), wallpaper?.asAndroidBitmap()) { d, t -> build = BuildState.Running(d, t) } }
                .onSuccess { b ->
                    // A renamed theme gets a new file name; don't leave the old export behind.
                    spec.builtFile?.takeIf { it != b.file.name }?.let { File(Honor.themesDir, it).delete() }
                    engine.store[id]?.let { engine.store.save(it.copy(builtAt = System.currentTimeMillis(), builtFile = b.file.name)) }
                    build = BuildState.Done(b.file, b.iconCount, b.settingsIcons)
                }
                .onFailure { e -> build = BuildState.Failed(e.message ?: e.javaClass.simpleName) }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(p.bg)) {
        val split = maxWidth >= Adaptive.SplitEditor
        val stageWidth = (maxWidth * 0.42f).coerceAtMost(440.dp)
        val own = engine.wallpaperFile(id, spec.wallpaper)
        val ownBitmap = rememberRendered("wp/${own?.path}/${own?.lastModified()}") {
            own?.let { BitmapFactory.decodeFile(it.path, BitmapFactory.Options().apply { inSampleSize = 3 }) }
        }
        if (split) {
            // Preview column, stays put while the controls scroll
            Column(
                Modifier.align(Alignment.TopStart).width(stageWidth).fillMaxHeight()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 4.dp, top = insets.calculateTopPadding() + barHeight + 8.dp, bottom = insets.calculateBottomPadding() + 24.dp),
            ) { Stage(spec, apps, ownBitmap ?: wallpaper) }
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 82.dp),
            state = gridState,
            modifier = Modifier.fillMaxSize().hazeSource(haze, zIndex = 1f)
                .padding(start = if (split) stageWidth else 0.dp)
                .widthIn(max = Adaptive.MaxContentWidth),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = insets.calculateTopPadding() + barHeight + 8.dp, bottom = insets.calculateBottomPadding() + 32.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            if (!split) full { Stage(spec, apps, ownBitmap ?: wallpaper) }

            full {
                Group("Name") {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        BasicTextField(
                            spec.name, { v -> update { it.copy(name = v.take(40)) } },
                            modifier = Modifier.weight(1f),
                            textStyle = T.Body.copy(color = p.text),
                            singleLine = true,
                            cursorBrush = SolidColor(p.tint),
                            decorationBox = { inner ->
                                Box(contentAlignment = Alignment.CenterStart) {
                                    if (spec.name.isEmpty()) Text("Untitled", style = T.Body, color = p.text3)
                                    inner()
                                }
                            },
                        )
                        if (spec.name.isNotEmpty()) {
                            Icon(
                                Icons.Rounded.Close, "Clear", tint = p.text3,
                                modifier = Modifier.size(18.dp).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { update { it.copy(name = "") } },
                            )
                        }
                    }
                    Hairline()
                    Text("Also the file name in Honor/Themes and the title in the Themes app. Edits are kept as you make them; Export writes the theme file, replacing the previous export.", style = T.Footnote, color = p.text3, modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp))
                }
            }

            full {
                Group("Shape") {
                    GroupRow {
                        Segmented(TileShape.entries.map { it.label }, spec.shape.ordinal) { i -> update { it.copy(shape = TileShape.entries[i]) } }
                    }
                }
            }

            full { TileGroup(spec, presets, ::update) }

            full {
                Group("Glyph") {
                    GroupRow {
                        Segmented(GlyphTone.entries.map { it.label }, spec.glyphTone.ordinal) { i -> update { it.copy(glyphTone = GlyphTone.entries[i]) } }
                        AnimatedVisibility(spec.glyphTone == GlyphTone.ACCENT) {
                            Column {
                                Spacer(Modifier.height(12.dp))
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(ACCENTS) { c -> Swatch(Color(c), spec.accentColor == c, { update { it.copy(accentColor = c) } }) }
                                }
                            }
                        }
                    }
                    Hairline()
                    GroupRow {
                        GlassSlider(
                            "Glyph size", spec.glyphBox().toFloat(), 44f..112f,
                            onChange = { v -> update { it.copy(glyphSize = (v / 2).roundToInt() * 2) } },
                            valueText = { "${(it / 2).roundToInt() * 2} px" },
                        )
                        Text(
                            if (spec.glyphSize == 0) "Default for this shape" else "Reset to default",
                            style = T.Footnote, color = if (spec.glyphSize == 0) p.text3 else p.tint,
                            modifier = Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { update { it.copy(glyphSize = 0) } },
                        )
                    }
                }
            }

            full {
                Group("Icons from") {
                    GroupRow {
                        Segmented(IconSource.entries.map { it.label }, spec.source.ordinal) { i ->
                            val src = IconSource.entries[i]
                            update { it.copy(source = src, iconPack = it.iconPack ?: packs.firstOrNull()?.pkg) }
                        }
                        AnimatedVisibility(spec.source == IconSource.PACK) {
                            Column {
                                Spacer(Modifier.height(12.dp))
                                if (packs.isEmpty()) {
                                    Text("No icon packs installed. Any pack made for Nova, Lawnchair or ADW shows up here once it's on the phone.", style = T.Footnote, color = p.text2)
                                } else {
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        items(packs, key = { it.pkg }) { pack ->
                                            val icon = rememberRendered("pack/${pack.pkg}") { pack.icon?.let { Glyphs.render(it, 96) } }
                                            Chip(pack.label, spec.iconPack == pack.pkg, { update { it.copy(iconPack = pack.pkg) } },
                                                leading = { BitmapBox(icon, null, Modifier.size(26.dp).clip(RoundedCornerShape(7.dp))) })
                                        }
                                    }
                                }
                            }
                        }
                    }
                    AnimatedVisibility(spec.source == IconSource.PACK) {
                        Column {
                            Hairline()
                            ToggleRow("Fill the gaps with Glaze glyphs", "Apps the pack doesn't cover get a glyph on your tile.", spec.fillGaps) { v -> update { it.copy(fillGaps = v) } }
                        }
                    }
                }
            }

            full { SettingsGroup(spec, ::update) }

            full {
                Group("Control panel") {
                    GroupRow {
                        Segmented(PanelStyle.entries.map { it.label }, spec.controlPanel.ordinal) { i -> update { it.copy(controlPanel = PanelStyle.entries[i]) } }
                        AnimatedVisibility(spec.controlPanel == PanelStyle.ACCENT) {
                            Column {
                                Spacer(Modifier.height(12.dp))
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(ACCENTS.filter { it != 0xFFFFFFFF.toInt() } + listOf(0xFF0A7AFF.toInt(), 0xFF1C1C1E.toInt())) { c ->
                                        Swatch(Color(c), spec.panelColor == c, { update { it.copy(panelColor = c) } })
                                    }
                                }
                            }
                        }
                    }
                    Hairline()
                    Text(
                        when (spec.controlPanel) {
                            PanelStyle.STOCK -> "Honor's colours: blue, green and yellow icons on the active quick-settings tiles."
                            PanelStyle.MONO -> "Near-black icons on the white active tiles, and on the brightness and volume sliders."
                            PanelStyle.ACCENT -> "One colour for the icons on active tiles and on the brightness and volume sliders."
                        },
                        style = T.Footnote, color = p.text3, modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    )
                }
            }

            full { WallpaperGroup(spec, id, ::update) }

            full {
                Group("Live icons") {
                    ToggleRow("Live clock", "The Clock icon keeps ticking, with hands in this theme's colours.", spec.liveClock) { v -> update { it.copy(liveClock = v) } }
                }
            }

            full {
                Column(Modifier.padding(top = 4.dp)) {
                    Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Apps", style = T.Title)
                        Spacer(Modifier.weight(1f))
                        Text("${apps.size}", style = T.Numbers, color = p.text3)
                    }
                    Spacer(Modifier.height(12.dp))
                    SearchField(query, { query = it }, "Search apps")
                    Spacer(Modifier.height(6.dp))
                    Text("Tap an icon to choose a different glyph for that app.", style = T.Footnote, color = p.text3, modifier = Modifier.padding(horizontal = 4.dp))
                }
            }

            items(filtered, key = { it.pkg }) { app ->
                AppCell(spec, app, overridden = app.pkg in spec.overrides) { overrideFor = app }
            }

            full {
                Group(null, Modifier.padding(top = 12.dp)) {
                    Box(
                        Modifier.fillMaxWidth()
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { confirmDelete = true }
                            .padding(vertical = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text("Delete theme", style = T.Body, color = p.danger) }
                }
            }
        }

        // Title bar: back, editable name, save
        Row(
            Modifier.align(Alignment.TopCenter).fillMaxWidth()
                .then(if (scrolled) Modifier.barMaterial(haze).bottomHairline() else Modifier.background(p.bg))
                .padding(top = insets.calculateTopPadding()).height(barHeight).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showBack) CircleButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack, filled = false) else Spacer(Modifier.width(36.dp))
            Text(
                spec.displayName, style = T.Headline, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
            )
            PrimaryButton("Export", onClick = ::save, small = true, enabled = apps.isNotEmpty())
        }
    }

    overrideFor?.let { app ->
        OverrideSheet(
            spec, app,
            onPick = { ov ->
                update { s -> s.copy(overrides = if (ov == null) s.overrides - app.pkg else s.overrides + (app.pkg to ov)) }
                overrideFor = null
            },
            onDismiss = { overrideFor = null },
        )
    }
    build?.let { BuildSheet(it, spec.displayName, spec.partNames()) { if (it !is BuildState.Running) build = null } }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = p.surface,
            shape = RoundedCornerShape(20.dp),
            title = { Text("Delete ${spec.displayName}?", style = T.Headline) },
            text = {
                Text(
                    if (spec.builtFile != null) "The exported file in Honor/Themes stays on the phone." else "This can't be undone.",
                    style = T.Callout, color = p.text2,
                )
            },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; engine.store.delete(id); onBack() }) { Text("Delete", style = T.BodyMedium, color = p.danger) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Keep", style = T.BodyMedium, color = p.tint) } },
        )
    }
}

@Composable
private fun TileGroup(spec: ThemeSpec, presets: List<Int>, update: ((ThemeSpec) -> ThemeSpec) -> Unit) {
    val p = P
    var custom by rememberSaveable(spec.id) { mutableStateOf(spec.tileColor !in presets) }
    var hsv by remember(spec.id) { mutableStateOf(FloatArray(3).also { AColor.colorToHSV(spec.tileColor, it) }) }
    Group("Tile", trailing = { Text("#%06X".format(spec.tileColor and 0xFFFFFF), style = T.Numbers, color = p.text3) }) {
        GroupRow {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                items(presets) { c ->
                    Swatch(Color(c), !custom && spec.tileColor == c, {
                        custom = false
                        hsv = FloatArray(3).also { AColor.colorToHSV(c, it) }
                        update { it.copy(tileColor = c) }
                    })
                }
                item {
                    Swatch(Color.Transparent, custom, { custom = true }) {
                        Box(
                            Modifier.fillMaxSize().background(
                                Brush.sweepGradient(listOf(Color(0xFFE0552B), Color(0xFFE9B872), Color(0xFF7FD1AE), Color(0xFF7EB6FF), Color(0xFFB9A4F5), Color(0xFFE0552B))),
                            ),
                        )
                    }
                }
            }
            AnimatedVisibility(custom) {
                Column {
                    Spacer(Modifier.height(14.dp))
                    fun set(h: Float = hsv[0], s: Float = hsv[1], v: Float = hsv[2]) {
                        hsv = floatArrayOf(h, s, v)
                        update { it.copy(tileColor = AColor.HSVToColor(hsv)) }
                    }
                    GlassSlider("Hue", hsv[0], 0f..360f, { set(h = it) }, { "${it.roundToInt()}°" })
                    GlassSlider("Saturation", hsv[1], 0f..1f, { set(s = it) }, { "${(it * 100).roundToInt()} %" })
                    GlassSlider("Brightness", hsv[2], 0f..1f, { set(v = it) }, { "${(it * 100).roundToInt()} %" })
                }
            }
        }
        Hairline()
        ToggleRow("Soft gradient", "A touch lighter at the top, the way Honor's own tiles are lit.", spec.gradient) { v -> update { it.copy(gradient = v) } }
    }
}

@Composable
private fun SettingsGroup(spec: ThemeSpec, update: ((ThemeSpec) -> ThemeSpec) -> Unit) {
    val engine = LocalEngine.current
    val p = P
    Group("Settings icons") {
        GroupRow {
            Segmented(SettingsStyle.entries.map { it.label }, spec.settingsIcons.ordinal) { i -> update { it.copy(settingsIcons = SettingsStyle.entries[i]) } }
            AnimatedVisibility(spec.settingsIcons != SettingsStyle.STOCK) {
                Column {
                    Spacer(Modifier.height(14.dp))
                    val names = remember { engine.settings.previewNames() }
                    var found by remember { mutableStateOf(true) }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        names.forEach { (pkg, name) ->
                            val bmp = rememberRendered("settings/${spec.renderKey()}/${spec.settingsIcons}/${p.dark}/$pkg/$name") {
                                engine.settings.glyph(pkg, name)?.let { engine.settings.icon(spec, it, dark = p.dark) }
                            }
                            Box(Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).background(p.surface2), contentAlignment = Alignment.Center) {
                                if (bmp != null) Image(bmp, null, Modifier.size(40.dp))
                            }
                        }
                    }
                }
            }
        }
        Hairline()
        Text(
            when (spec.settingsIcons) {
                SettingsStyle.STOCK -> "Honor's coloured tiles on the Settings homepage stay as they are."
                SettingsStyle.GLYPHS -> "Honor's own Settings glyphs, redrawn flat: dark in light mode, white in dark mode. Covers the tiles other apps add to the page too."
                SettingsStyle.TILES -> "Honor's own Settings glyphs on small tiles in this theme's colours, matching the home screen."
            },
            style = T.Footnote, color = p.text3, modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
        )
    }
}

@Composable
private fun WallpaperGroup(spec: ThemeSpec, id: String, update: ((ThemeSpec) -> ThemeSpec) -> Unit) {
    val engine = LocalEngine.current
    val scope = rememberCoroutineScope()
    val p = P
    var target by remember { mutableStateOf("home") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val name = if (target == "home") "wallpaper_home.jpg" else "wallpaper_lock.jpg"
            runCatching { engine.importWallpaper(id, uri, name) }.onSuccess { f ->
                update { if (target == "home") it.copy(wallpaper = f) else it.copy(lockWallpaper = f) }
            }
        }
    }
    fun pick(which: String) {
        target = which
        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }
    @Composable
    fun WallpaperRow(label: String, file: String?, onPick: () -> Unit, onRemove: () -> Unit) {
        val f = engine.wallpaperFile(id, file)
        val thumb = rememberRendered("thumb/${f?.path}/${f?.lastModified()}") {
            f?.let { BitmapFactory.decodeFile(it.path, BitmapFactory.Options().apply { inSampleSize = 8 }) }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp, 56.dp).clip(RoundedCornerShape(10.dp)).background(p.surface2)) {
                if (thumb != null) Image(thumb, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(label, style = T.Body)
                Text(if (f != null) "Set" else "Not set", style = T.Footnote, color = p.text2)
            }
            if (f != null) {
                SecondaryButton("Remove", onClick = onRemove, small = true)
                Spacer(Modifier.width(8.dp))
            }
            SecondaryButton(if (f != null) "Change" else "Choose", onClick = onPick, small = true)
        }
    }
    Group("Wallpaper") {
        WallpaperRow("Home screen", spec.wallpaper, { pick("home") }) { update { it.copy(wallpaper = null) } }
        AnimatedVisibility(spec.wallpaper != null) {
            Column {
                Hairline()
                ToggleRow("Same on the lock screen", null, spec.sameLock) { v -> update { it.copy(sameLock = v) } }
                AnimatedVisibility(!spec.sameLock) {
                    Column {
                        Hairline()
                        WallpaperRow("Lock screen", spec.lockWallpaper, { pick("lock") }) { update { it.copy(lockWallpaper = null) } }
                    }
                }
            }
        }
        Hairline()
        Text(
            "Carried inside the theme and set when the whole theme is applied. Applying only the icons leaves the wallpaper alone.",
            style = T.Footnote, color = p.text3, modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
        )
    }
}

/** A corner of a home screen: this theme's icons on the real wallpaper. */
@Composable
private fun Stage(spec: ThemeSpec, apps: List<AppEntry>, wallpaper: ImageBitmap?) {
    val engine = LocalEngine.current
    val p = P
    val preview = remember(apps) { if (apps.isEmpty()) emptyList() else engine.apps.forPreview(16) }
    Box(Modifier.fillMaxWidth().aspectRatio(0.86f).clip(Shapes.Stage).border(1.dp, p.separator, Shapes.Stage)) {
        if (wallpaper != null) {
            Image(wallpaper, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF26304A), Color(0xFF151823)))))
        }
        Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 16.dp)) {
            Spacer(Modifier.weight(0.4f))
            val labelStyle = T.Caption.copy(color = Color.White, shadow = Shadow(Color.Black.copy(0.6f), blurRadius = 8f), textAlign = TextAlign.Center)
            for (row in 0 until 3) {
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    for (col in 0 until 4) {
                        val app = preview.getOrNull(row * 4 + col)
                        Column(Modifier.width(68.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            if (app != null) {
                                AppIcon(spec, app, Modifier.size(52.dp))
                                Spacer(Modifier.height(5.dp))
                                Text(app.label, style = labelStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            } else Spacer(Modifier.size(52.dp))
                        }
                    }
                }
            }
            Spacer(Modifier.weight(0.3f))
            Row(
                Modifier.fillMaxWidth().height(74.dp).clip(RoundedCornerShape(24.dp)).background(Color.White.copy(alpha = 0.22f)),
                horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically,
            ) {
                preview.drop(12).take(4).forEach { AppIcon(spec, it, Modifier.size(52.dp)) }
            }
        }
    }
}

@Composable
private fun AppCell(spec: ThemeSpec, app: AppEntry, overridden: Boolean, onClick: () -> Unit) {
    val p = P
    Column(
        Modifier.clip(Shapes.Inner)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box {
            AppIcon(spec, app, Modifier.size(56.dp))
            if (overridden) Box(Modifier.align(Alignment.TopEnd).size(10.dp).background(p.bg, CircleShape).padding(2.dp).background(p.tint, CircleShape))
        }
        Spacer(Modifier.height(6.dp))
        Text(app.label, style = T.Caption.copy(textAlign = TextAlign.Center), color = p.text2, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
