package dev.irisui.inputs

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.dp
import dev.irisui.buttons.IconButtonStyle
import dev.irisui.buttons.IrisIconButton
import dev.irisui.core.IrisIcons
import dev.irisui.core.IrisText
import dev.irisui.core.IrisTheme
import dev.irisui.core.SmoothRoundedCornerShape
import dev.irisui.effects.Backdrop
import dev.irisui.effects.GlassDefaults
import dev.irisui.effects.LocalBackdrop
import dev.irisui.effects.glass

/**
 * The bar of a chat screen: a glass field that grows with what is typed (up to [maxLines], then it scrolls), an optional
 * [leading] slot in front of it (an attach button) and a round send button that appears as soon as there is something to
 * send. It moves up with the keyboard (the activity must draw edge to edge, as with `enableEdgeToEdge()`). [onSend] is called with the current [value]; clearing the field afterwards is up to you.
 */
@Composable
fun IrisMessageInputBar(
    value: String,
    onValueChange: (String) -> Unit,
    onSend: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "Message",
    enabled: Boolean = true,
    maxLines: Int = 5,
    leading: (@Composable () -> Unit)? = null,
    backdrop: Backdrop? = LocalBackdrop.current,
) {
    val colors = IrisTheme.colors
    val shape = SmoothRoundedCornerShape(22.dp)
    val canSend = enabled && value.isNotBlank()
    Row(
        modifier
            .fillMaxWidth()
            // Stays on top of the keyboard. What a parent has already left free for the navigation bar is not added twice.
            .imePadding()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        leading?.invoke()
        Box(
            Modifier
                .weight(1f)
                .heightIn(min = 44.dp)
                .glass(shape, GlassDefaults.bottomBar(), backdrop)
                .clip(shape)
                .alpha(if (enabled) 1f else 0.5f),
            contentAlignment = Alignment.CenterStart,
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                enabled = enabled,
                maxLines = maxLines,
                textStyle = IrisTheme.typography.body.copy(color = colors.content),
                cursorBrush = SolidColor(colors.accent),
                keyboardOptions = KeyboardOptions.Default,
                keyboardActions = KeyboardActions.Default,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                decorationBox = { inner ->
                    Box {
                        if (value.isEmpty()) {
                            IrisText(placeholder, style = IrisTheme.typography.body, color = colors.contentTertiary)
                        }
                        inner()
                    }
                },
            )
        }
        AnimatedVisibility(
            visible = canSend,
            enter = scaleIn(spring(dampingRatio = 0.7f, stiffness = 520f)) + fadeIn(),
            exit = scaleOut() + fadeOut(),
        ) {
            IrisIconButton(
                icon = IrisIcons.ArrowUp,
                onClick = { onSend(value) },
                contentDescription = "Send",
                style = IconButtonStyle.Filled,
                size = 44.dp,
            )
        }
    }
}
