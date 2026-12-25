package dev.irisui.popups

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.irisui.core.IrisIcon
import dev.irisui.core.IrisIcons
import dev.irisui.core.IrisText
import dev.irisui.core.IrisTheme
import dev.irisui.effects.Backdrop
import dev.irisui.effects.GlassDefaults
import dev.irisui.effects.LocalBackdrop
import dev.irisui.effects.glass
import dev.irisui.effects.irisClickable
import dev.irisui.effects.touchGlow
import dev.irisui.effects.touchMotion

/** One action of an [IrisFloatingToolbar]. */
@Immutable
class ToolbarAction(
    val label: String,
    val icon: ImageVector,
    val onClick: () -> Unit,
    val enabled: Boolean = true,
    /** Shown in the warning colour (a delete action). */
    val destructive: Boolean = false,
)

private val ItemWidth = 72.dp
private val ToolbarMargin = 16.dp
private val ToolbarInset = 8.dp

/**
 * A floating glass pill with actions side by side, for what can be done with a selection (share, move, delete ...): each
 * action is an icon with its label. The pill is only as wide as its actions. When they do not fit the width that is
 * available, the first ones stay and the last ones move into a "More" menu that opens above the toolbar, so the toolbar never
 * outgrows the screen. With [visible] false the toolbar shrinks away and is gone; it springs back when [visible] is true again.
 */
@Composable
fun IrisFloatingToolbar(
    actions: List<ToolbarAction>,
    modifier: Modifier = Modifier,
    visible: Boolean = true,
    backdrop: Backdrop? = LocalBackdrop.current,
) {
    val show by animateFloatAsState(if (visible) 1f else 0f, spring(dampingRatio = 0.86f, stiffness = 420f), label = "toolbarShow")
    if (!visible && show < 0.01f) return
    val shape = IrisTheme.shapes.pill
    val colors = IrisTheme.colors
    var moreOpen by remember { mutableStateOf(false) }
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .padding(horizontal = ToolbarMargin)
            .graphicsLayer {
                alpha = show.coerceIn(0f, 1f)
                val s = 0.85f + 0.15f * show
                scaleX = s
                scaleY = s
                transformOrigin = TransformOrigin(0.5f, 1f)
            },
        contentAlignment = Alignment.BottomCenter,
    ) {
        val room = ((maxWidth - ToolbarInset * 2) / ItemWidth).toInt().coerceAtLeast(1)
        val overflow = actions.size > room
        val shown = if (overflow) actions.take(room - 1) else actions
        val hidden = if (overflow) actions.drop(room - 1) else emptyList()
        val slots = shown.size + if (overflow) 1 else 0
        Row(
            Modifier
                .width(ItemWidth * slots + ToolbarInset * 2)
                .height(56.dp)
                .touchMotion(shape = shape, yieldToConsumers = false, highlightAlpha = 0f)
                .glass(shape, GlassDefaults.bottomBar(), backdrop)
                .clip(shape)
                .touchGlow(strength = 0.135f, radius = 140.dp)
                .padding(horizontal = ToolbarInset),
        ) {
            shown.forEach { action -> ToolbarItem(action.label, action.icon, action.enabled, action.destructive, Modifier, action.onClick) }
            if (overflow) {
                IrisPopupMenuBox(
                    expanded = moreOpen,
                    onDismissRequest = { moreOpen = false },
                    modifier = Modifier.width(ItemWidth).fillMaxHeight(),
                    menu = {
                        hidden.forEach { action ->
                            IrisMenuItem(
                                action.label,
                                onClick = action.onClick,
                                icon = action.icon,
                                destructive = action.destructive,
                                enabled = action.enabled,
                            )
                        }
                    },
                ) {
                    ToolbarItem("More", IrisIcons.More, true, false, Modifier.fillMaxHeight()) { moreOpen = true }
                }
            }
        }
    }
}

@Composable
private fun ToolbarItem(
    label: String,
    icon: ImageVector,
    enabled: Boolean,
    destructive: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val colors = IrisTheme.colors
    val tint = when {
        !enabled -> colors.contentTertiary
        destructive -> colors.destructive
        else -> colors.content
    }
    Column(
        modifier
            .width(ItemWidth)
            .fillMaxHeight()
            .irisClickable(onClick, enabled, role = Role.Button),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        IrisIcon(icon, null, tint = tint, size = 24.dp)
        IrisText(label, style = IrisTheme.typography.tabLabel, color = tint, maxLines = 1)
    }
}
