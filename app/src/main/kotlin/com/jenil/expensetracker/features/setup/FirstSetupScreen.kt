package com.jenil.expensetracker.features.setup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.jenil.expensetracker.ui.components.ExpensePrimaryButton
import com.jenil.expensetracker.ui.theme.ExpenseIcons
import dev.irisui.content.IrisCard
import dev.irisui.content.IrisSectionHeader
import dev.irisui.core.IrisText
import dev.irisui.core.IrisTheme
import dev.irisui.inputs.IrisTextField
import dev.irisui.navigation.IrisBackButton
import dev.irisui.navigation.IrisLargeTitleScaffold
import dev.irisui.navigation.titleScrollOffset

/** Screen 2: First setup — enter starting money in UPI and Cash. */
@Composable
fun FirstSetupScreen(
    onBack: () -> Unit,
    onSaveOpeningBalances: (upiRaw: String, cashRaw: String) -> String?,
) {
    val listState = rememberLazyListState()
    val focusManager = LocalFocusManager.current
    val colors = IrisTheme.colors

    var upiInput by rememberSaveable { mutableStateOf("") }
    var cashInput by rememberSaveable { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    fun submit() {
        focusManager.clearFocus()
        errorMessage = onSaveOpeningBalances(upiInput, cashInput)
    }

    IrisLargeTitleScaffold(
        title = "First setup",
        subtitle = "Enter the money you have right now",
        scrollOffset = listState.titleScrollOffset(),
        navigationIcon = { IrisBackButton(onClick = onBack) },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .imePadding(),
            state = listState,
            contentPadding = padding,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { LargeTitle() }
            item { IrisSectionHeader("Opening balances", topPadding = 0.dp) }
            item {
                IrisCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        IrisTextField(
                            value = upiInput,
                            onValueChange = {
                                upiInput = sanitizeMoneyInput(it)
                                errorMessage = null
                            },
                            label = "UPI balance",
                            placeholder = "0.00",
                            leadingIcon = ExpenseIcons.Wallet,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Decimal,
                                imeAction = ImeAction.Next,
                            ),
                            keyboardActions = KeyboardActions(
                                onNext = { focusManager.moveFocus(FocusDirection.Down) },
                            ),
                        )
                        IrisTextField(
                            value = cashInput,
                            onValueChange = {
                                cashInput = sanitizeMoneyInput(it)
                                errorMessage = null
                            },
                            label = "Cash balance",
                            placeholder = "0.00",
                            leadingIcon = ExpenseIcons.Cash,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Decimal,
                                imeAction = ImeAction.Done,
                            ),
                            keyboardActions = KeyboardActions(onDone = { submit() }),
                        )
                        IrisText(
                            text = errorMessage ?: "Leave blank if starting with ₹0.00. Opening balances are not counted as spending.",
                            style = IrisTheme.typography.caption,
                            color = if (errorMessage != null) colors.destructive else colors.contentSecondary,
                        )
                    }
                }
            }
            item {
                Spacer(Modifier.height(8.dp))
                ExpensePrimaryButton(
                    text = "Save and continue",
                    onClick = ::submit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                )
            }
        }
    }
}

internal fun sanitizeMoneyInput(raw: String): String {
    val result = StringBuilder()
    var seenDot = false
    var decimals = 0
    for (ch in raw) {
        when {
            ch.isDigit() -> {
                if (seenDot) {
                    if (decimals < 2) {
                        result.append(ch)
                        decimals++
                    }
                } else {
                    result.append(ch)
                }
            }
            ch == '.' && !seenDot -> {
                seenDot = true
                result.append(ch)
            }
        }
    }
    return result.toString()
}
