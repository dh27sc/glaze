package dev.glaze.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

/**
 * The one place blur is used: a bar that floats over scrolling content, the way an iOS navigation bar
 * does. Mostly the page colour, with the content showing through faintly.
 */
@Composable
fun Modifier.barMaterial(state: HazeState): Modifier {
    val p = P
    return this
        .hazeEffect(state) {
            backgroundColor = p.bg
            tints = listOf(HazeTint(p.bg.copy(alpha = if (p.dark) 0.78f else 0.8f)))
            blurRadius = 22.dp
            noiseFactor = 0f
        }
}

/** 1 px line along the bottom edge. */
@Composable
fun Modifier.bottomHairline(color: Color = P.separator): Modifier = drawBehind {
    val y = size.height - 0.5f
    drawLine(color, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
}

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, small: Boolean = false) {
    val p = P
    Box(
        modifier.height(if (small) 36.dp else 48.dp).clip(CircleShape)
            .background(if (enabled) p.primary else p.primary.copy(alpha = 0.35f))
            .clickable(enabled = enabled, interactionSource = remember { MutableInteractionSource() }, indication = ripple(color = p.onPrimary), onClick = onClick)
            .padding(horizontal = if (small) 16.dp else 22.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = if (small) T.Label.copy(fontSize = 15.sp) else T.BodyMedium, color = p.onPrimary) }
}

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true, small: Boolean = false) {
    val p = P
    Row(
        modifier.height(if (small) 36.dp else 48.dp).clip(CircleShape).background(p.surface2)
            .clickable(enabled = enabled, interactionSource = remember { MutableInteractionSource() }, indication = ripple(color = p.text), onClick = onClick)
            .padding(horizontal = if (small) 14.dp else 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = p.text, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(text, style = if (small) T.Label else T.BodyMedium, color = p.text.copy(alpha = if (enabled) 1f else 0.4f))
    }
}

@Composable
fun CircleButton(icon: ImageVector, contentDescription: String, onClick: () -> Unit, modifier: Modifier = Modifier, size: Dp = 36.dp, filled: Boolean = true) {
    val p = P
    Box(
        modifier.size(size).clip(CircleShape).background(if (filled) p.surface2 else Color.Transparent)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = ripple(color = p.text), onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription, tint = p.text, modifier = Modifier.size(20.dp)) }
}

/** Width-filling hairline, for separating rows inside a grouped card. */
@Composable
fun Hairline(modifier: Modifier = Modifier, inset: Dp = 16.dp) {
    Box(modifier.fillMaxWidth().padding(start = inset).height(1.dp).background(P.separator))
}
