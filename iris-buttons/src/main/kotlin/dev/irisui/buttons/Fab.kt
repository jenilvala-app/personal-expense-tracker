package dev.irisui.buttons

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import dev.irisui.core.IrisIcon
import dev.irisui.core.IrisText
import dev.irisui.core.IrisTheme
import dev.irisui.effects.buttonRim
import dev.irisui.effects.IrisHaptic
import dev.irisui.effects.irisClickable
import dev.irisui.effects.persistentGlow
import dev.irisui.effects.touchGlow
import dev.irisui.effects.touchMotion

/**
 * The floating action button: an accent pill with the colored glow underneath, which shrinks while held and follows a
 * dragging finger like every ColorOS button. With a [label] it is an extended button (icon and text); set [expanded] to
 * false, for example while a list scrolls down, and it folds into the round button, and unfolds again with true. Without a
 * label it is always round, like [IrisRoundPlusButton].
 */
@Composable
fun IrisFab(
    onClick: () -> Unit,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    label: String? = null,
    expanded: Boolean = true,
    color: Color = IrisTheme.colors.accent,
    contentDescription: String? = label,
) {
    val colors = IrisTheme.colors
    val shape = IrisTheme.shapes.pill
    val extended = label != null && expanded
    Row(
        modifier
            .height(56.dp)
            .widthIn(min = 56.dp)
            .touchMotion(
                shape = shape,
                cancelOnLeave = false,
                highlightAlpha = 0f,
            )
            // The glow is a short ellipse right under the button; it is wider while the button shows its label.
            .persistentGlow(color, spread = 10.dp, offsetY = 2.dp, alpha = 0.34f, halfWidth = if (extended) 40.dp else 21.dp)
            .clip(shape)
            .background(fabGradient(color))
            .buttonRim(shape, 0.32f)
            .touchGlow(strength = 0.3f, radius = 70.dp)
            .irisClickable(onClick, haptic = IrisHaptic.Tap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) {
            IrisIcon(icon, contentDescription, tint = colors.onAccent, size = 26.dp)
        }
        if (label != null) {
            AnimatedVisibility(
                visible = expanded,
                enter = expandHorizontally(spring(dampingRatio = 1f, stiffness = 520f)) + fadeIn(),
                exit = shrinkHorizontally(spring(dampingRatio = 1f, stiffness = 520f)) + fadeOut(),
            ) {
                IrisText(
                    label,
                    Modifier.padding(end = 22.dp),
                    style = IrisTheme.typography.label,
                    color = colors.onAccent,
                    maxLines = 1,
                )
            }
        }
    }
}
