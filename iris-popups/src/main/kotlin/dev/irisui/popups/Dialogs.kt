package dev.irisui.popups

import dev.irisui.effects.rememberIrisFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.irisui.core.IrisText
import dev.irisui.core.IrisTheme
import dev.irisui.effects.irisClickable
import dev.irisui.inputs.IrisLoadingSpinner
import dev.irisui.inputs.IrisRadioButton
import dev.irisui.inputs.IrisUnderlineTextField

/**
 * Dialog with a list of options of which exactly one is chosen. Tapping a row calls [onSelect] with its index; closing the
 * dialog afterwards is up to you (set [visible] to false), so you decide whether the choice needs a check first. The radio
 * button sits at the end of each row. Long lists scroll inside the card.
 */
@Composable
fun IrisSingleChoiceDialog(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    title: String,
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    dismissText: String? = "Cancel",
) {
    val colors = IrisTheme.colors
    IrisDialogContainer(visible, onDismissRequest, modifier) {
        Column(
            Modifier.padding(top = 22.67.dp, bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            IrisText(
                title,
                Modifier.padding(horizontal = 24.dp).fillMaxWidth(),
                style = IrisTheme.typography.dialogTitle,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(10.dp))
            Column(Modifier.fillMaxWidth().heightIn(max = 320.dp).verticalScroll(rememberScrollState(), flingBehavior = rememberIrisFlingBehavior())) {
                options.forEachIndexed { index, label ->
                    ChoiceRow(label, selected = index == selectedIndex) { onSelect(index) }
                }
            }
            if (dismissText != null) {
                Spacer(Modifier.height(12.dp))
                Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    DialogButton(dismissText, colors.content, Modifier.fillMaxWidth(), onClick = onDismissRequest)
                }
            }
        }
    }
}

@Composable
private fun ChoiceRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(52.dp)
            .irisClickable(onClick)
            .padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        IrisText(label, Modifier.weight(1f), style = IrisTheme.typography.body)
        IrisRadioButton(selected = selected, onClick = null)
    }
}

/**
 * A dialog that only says that something is going on: a turning ring and a [message]. It cannot be dismissed by a tap
 * outside or the back button unless [cancelable] is true (then [onDismissRequest] is called).
 */
@Composable
fun IrisLoadingDialog(
    visible: Boolean,
    message: String,
    modifier: Modifier = Modifier,
    cancelable: Boolean = false,
    onDismissRequest: () -> Unit = {},
) {
    IrisDialogContainer(visible, if (cancelable) onDismissRequest else ({}), modifier) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            IrisLoadingSpinner(size = 32.dp)
            IrisText(message, Modifier.weight(1f), style = IrisTheme.typography.body)
        }
    }
}

/**
 * Dialog with one line of text to type: [title], an optional [message], and an underlined field that takes the focus (and
 * with it the keyboard) as soon as the dialog is there. The confirm button stays grey while the field is empty unless
 * [allowEmpty] is true. [onConfirm] gets the text that was typed.
 */
@Composable
fun IrisInputDialog(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    title: String,
    value: String,
    onValueChange: (String) -> Unit,
    onConfirm: (String) -> Unit,
    modifier: Modifier = Modifier,
    message: String? = null,
    placeholder: String? = null,
    confirmText: String = "OK",
    dismissText: String? = "Cancel",
    maxLength: Int? = null,
    allowEmpty: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
) {
    val focus = remember { FocusRequester() }
    val canConfirm = allowEmpty || value.isNotBlank()
    IrisDialog(
        visible = visible,
        onDismissRequest = onDismissRequest,
        title = title,
        message = message,
        confirmText = confirmText,
        onConfirm = { onConfirm(value) },
        modifier = modifier,
        dismissText = dismissText,
        confirmEnabled = canConfirm,
        content = {
            LaunchedEffect(Unit) {
                // The field is part of the composition now; a focus request can only fail if it is torn down again.
                try {
                    focus.requestFocus()
                } catch (_: IllegalStateException) {
                }
            }
            IrisUnderlineTextField(
                value = value,
                onValueChange = onValueChange,
                placeholder = placeholder,
                maxLength = maxLength,
                focusRequester = focus,
                keyboardOptions = keyboardOptions,
                keyboardActions = KeyboardActions(onAny = { if (canConfirm) onConfirm(value) }),
            )
        },
    )
}
