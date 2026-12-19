package dev.glaze.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.glaze.ui.theme.Hairline
import dev.glaze.ui.theme.P
import dev.glaze.ui.theme.Shapes
import dev.glaze.ui.theme.T
import kotlin.math.roundToInt

/** A grouped card: a small grey header above a flat rounded surface. */
@Composable
fun Group(header: String?, modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth()) {
        if (header != null) {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(header, style = T.Label, color = P.text2)
                Spacer(Modifier.weight(1f))
                trailing?.invoke()
            }
        }
        Column(Modifier.fillMaxWidth().clip(Shapes.Card).background(P.surface), content = content)
    }
}

/** Standard row padding inside a Group. */
@Composable
fun GroupRow(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), content = content)
}

/** iOS-style segmented control: grey track, the selected segment lifted on a white (or lighter) pill. */
@Composable
fun Segmented(options: List<String>, selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    val p = P
    val shape = Shapes.Control
    BoxWithConstraints(modifier.fillMaxWidth().height(36.dp).clip(shape).background(p.surface2).padding(2.dp)) {
        val w = maxWidth / options.size
        val x by animateDpAsState(w * selected, spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMedium), label = "segment")
        Box(
            Modifier.offset(x = x).width(w).fillMaxHeight()
                .shadow(if (p.dark) 0.dp else 2.dp, RoundedCornerShape(7.dp), clip = false, ambientColor = Color.Black.copy(0.2f), spotColor = Color.Black.copy(0.25f))
                .clip(RoundedCornerShape(7.dp)).background(if (p.dark) p.surface3 else p.surface3),
        )
        Row(Modifier.fillMaxSize()) {
            options.forEachIndexed { i, label ->
                Box(
                    Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(7.dp))
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onSelect(i) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label, style = T.Label.copy(fontWeight = if (i == selected) androidx.compose.ui.text.font.FontWeight.W600 else androidx.compose.ui.text.font.FontWeight.W500), color = if (i == selected) p.text else p.text2)
                }
            }
        }
    }
}

@Composable
fun Swatch(color: Color, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, content: (@Composable BoxScope.() -> Unit)? = null) {
    val p = P
    val ring by animateFloatAsState(if (selected) 1f else 0f, label = "ring")
    Box(
        modifier.size(40.dp).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.fillMaxSize().border(2.dp, p.tint.copy(alpha = ring), CircleShape))
        Box(
            Modifier.size(30.dp).clip(CircleShape).background(color).border(1.dp, p.text.copy(alpha = 0.1f), CircleShape),
            contentAlignment = Alignment.Center,
        ) { content?.invoke(this) }
    }
}

/** Thin track, round white knob with a soft shadow. Commits on release; the read-out follows live. */
@Composable
fun GlassSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    valueText: (Float) -> String,
    modifier: Modifier = Modifier,
) {
    val p = P
    var dragging by remember { mutableStateOf<Float?>(null) }
    val shown = dragging ?: value
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = T.Body)
            Spacer(Modifier.weight(1f))
            Text(valueText(shown), style = T.Numbers, color = p.text2)
        }
        Spacer(Modifier.height(4.dp))
        BoxWithConstraints(Modifier.fillMaxWidth().height(34.dp)) {
            val density = LocalDensity.current
            val widthPx = with(density) { maxWidth.toPx() }
            val knob = 26.dp
            val knobPx = with(density) { knob.toPx() }
            val span = range.endInclusive - range.start
            val frac = ((shown - range.start) / span).coerceIn(0f, 1f)
            fun at(x: Float): Float {
                val f = ((x - knobPx / 2) / (widthPx - knobPx)).coerceIn(0f, 1f)
                return range.start + f * span
            }
            Box(
                Modifier.fillMaxSize()
                    .pointerInput(range, widthPx) { detectTapGestures { onChange(at(it.x)) } }
                    .pointerInput(range, widthPx) {
                        detectHorizontalDragGestures(
                            onDragEnd = { dragging?.let(onChange); dragging = null },
                            onDragCancel = { dragging = null },
                        ) { change, _ -> dragging = at(change.position.x) }
                    },
            ) {
                Box(Modifier.align(Alignment.CenterStart).fillMaxWidth().height(4.dp).clip(CircleShape).background(p.surface2))
                Box(Modifier.align(Alignment.CenterStart).fillMaxWidth(frac).height(4.dp).clip(CircleShape).background(p.tint))
                Box(
                    Modifier.align(Alignment.CenterStart)
                        .offset { IntOffset(((widthPx - knobPx) * frac).roundToInt(), 0) }
                        .size(knob)
                        .shadow(3.dp, CircleShape, ambientColor = Color.Black.copy(0.25f), spotColor = Color.Black.copy(0.3f))
                        .background(Color.White, CircleShape),
                )
            }
        }
    }
}

@Composable
fun ToggleRow(label: String, detail: String?, checked: Boolean, modifier: Modifier = Modifier, onChange: (Boolean) -> Unit) {
    val p = P
    Row(
        modifier.fillMaxWidth()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = T.Body)
            if (detail != null) Text(detail, style = T.Footnote, color = p.text2)
        }
        Spacer(Modifier.width(14.dp))
        Switch(
            checked, onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White, checkedTrackColor = p.tint, checkedBorderColor = Color.Transparent,
                uncheckedThumbColor = Color.White, uncheckedTrackColor = p.surface2, uncheckedBorderColor = Color.Transparent,
            ),
        )
    }
}

@Composable
fun SearchField(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier) {
    val p = P
    Row(
        modifier.fillMaxWidth().height(40.dp).clip(RoundedCornerShape(11.dp)).background(p.surface2).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Search, null, tint = p.text3, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        BasicTextField(
            value, onChange,
            modifier = Modifier.weight(1f),
            textStyle = T.Body.copy(color = p.text),
            singleLine = true,
            cursorBrush = SolidColor(p.tint),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) Text(placeholder, style = T.Body, color = p.text3)
                    inner()
                }
            },
        )
        if (value.isNotEmpty()) {
            Icon(
                Icons.Rounded.Close, "Clear", tint = p.text2,
                modifier = Modifier.size(18.dp).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onChange("") },
            )
        }
    }
}

@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, leading: (@Composable () -> Unit)? = null) {
    val p = P
    Row(
        modifier.height(36.dp).clip(CircleShape)
            .background(if (selected) p.primary else p.surface2)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(start = if (leading != null) 6.dp else 14.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            leading()
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = T.Label, color = if (selected) p.onPrimary else p.text)
    }
}

@Composable
fun RowDivider() = Hairline()
