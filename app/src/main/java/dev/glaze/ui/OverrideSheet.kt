package dev.glaze.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.glaze.engine.AppEntry
import dev.glaze.engine.Glyphs
import dev.glaze.engine.IconRenderer
import dev.glaze.engine.LocalEngine
import dev.glaze.model.Override
import dev.glaze.model.ThemeSpec
import dev.glaze.ui.theme.P
import dev.glaze.ui.theme.PrimaryButton
import dev.glaze.ui.theme.T
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Everything Glaze could draw for one app; tap one to use it. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun OverrideSheet(spec: ThemeSpec, app: AppEntry, onPick: (Override?) -> Unit, onDismiss: () -> Unit) {
    val engine = LocalEngine.current
    val p = P
    val current = spec.overrides[app.pkg]
    val candidates by produceState<List<IconRenderer.Candidate>>(emptyList(), spec.renderKey(), app.pkg) {
        value = engine.background { engine.renderer.candidates(spec, app) }
    }
    var query by remember { mutableStateOf("") }
    val results by produceState(emptyList<String>(), query) {
        value = withContext(Dispatchers.Default) { engine.glyphs.searchSimpleIcons(query) }
    }
    var letters by remember { mutableStateOf(current?.takeIf { it.kind == "monogram" }?.value ?: "") }
    val original = rememberRendered("orig/${app.pkg}") { Glyphs.render(engine.apps.originalIcon(app), 128) }
    val searchAnchor = remember { BringIntoViewRequester() }
    var searchFocused by remember { mutableStateOf(false) }
    LaunchedEffect(searchFocused, results.size) { if (searchFocused) searchAnchor.bringIntoView() }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = p.bg,
        contentColor = p.text,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = { SheetHandle() },
    ) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).imePadding().padding(horizontal = 20.dp)
                .padding(bottom = 28.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                BitmapBox(original, null, Modifier.size(44.dp))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(app.label, style = T.Headline)
                    Text(app.pkg, style = T.Footnote, color = p.text2, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.height(22.dp))
            Text("How Glaze draws it", style = T.Label, color = p.text2)
            Spacer(Modifier.height(10.dp))
            if (candidates.isEmpty()) {
                Box(Modifier.fillMaxWidth().height(110.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = p.text2, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                candidates.forEach { c ->
                    CandidateCell(c.bitmap.asImageBitmap(), c.label, c.detail, selected = c.override == current) { onPick(c.override) }
                }
            }

            Spacer(Modifier.height(24.dp))
            Text("Brand logo", style = T.Label, color = p.text2)
            Spacer(Modifier.height(10.dp))
            SearchField(query, { query = it }, "Search 3,000+ logos", Modifier.onFocusChanged { searchFocused = it.isFocused })
            if (results.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                FlowRow(modifier = Modifier.bringIntoViewRequester(searchAnchor), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    results.forEach { slug ->
                        val bmp = rememberRendered("si/${spec.renderKey()}/$slug") {
                            engine.glyphs.simpleIconBySlug(slug)?.let { engine.renderer.onTile(spec, it) }
                        }
                        CandidateCell(bmp, slug, null, selected = current == Override("si", slug)) { onPick(Override("si", slug)) }
                    }
                }
            } else if (query.length >= 2) {
                Spacer(Modifier.height(10.dp))
                Text("No logo called “$query”.", style = T.Footnote, color = p.text3, modifier = Modifier.bringIntoViewRequester(searchAnchor))
            } else {
                Spacer(Modifier.height(1.dp).bringIntoViewRequester(searchAnchor))
            }

            Spacer(Modifier.height(24.dp))
            Text("Monogram", style = T.Label, color = p.text2)
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(11.dp)).background(p.surface2).padding(horizontal = 12.dp), contentAlignment = Alignment.CenterStart) {
                    BasicTextField(
                        letters, { letters = it.take(3) },
                        textStyle = T.Body.copy(color = p.text), singleLine = true, cursorBrush = SolidColor(p.tint),
                        decorationBox = { inner ->
                            if (letters.isEmpty()) Text("Up to three letters", style = T.Body, color = p.text3)
                            inner()
                        },
                    )
                }
                Spacer(Modifier.width(10.dp))
                PrimaryButton("Use", onClick = { onPick(Override("monogram", letters.trim())) }, enabled = letters.isNotBlank(), small = true)
            }
        }
    }
}

@Composable
private fun CandidateCell(bitmap: ImageBitmap?, label: String, detail: String?, selected: Boolean, onClick: () -> Unit) {
    val p = P
    Column(
        Modifier.width(76.dp).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(76.dp).clip(RoundedCornerShape(18.dp)).background(p.surface)
                .then(if (selected) Modifier.border(2.dp, p.tint, RoundedCornerShape(18.dp)) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            if (bitmap != null) Image(bitmap, null, Modifier.size(58.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text(label, style = T.Caption.copy(textAlign = TextAlign.Center), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (detail != null) Text(detail, style = T.Caption.copy(textAlign = TextAlign.Center), color = p.text3, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
