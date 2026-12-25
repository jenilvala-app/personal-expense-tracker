package com.jenil.expensetracker.features.categories

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.unit.dp
import com.jenil.expensetracker.domain.Category
import com.jenil.expensetracker.ui.theme.ExpenseSemanticColors
import dev.irisui.buttons.IrisIconButton
import dev.irisui.buttons.IrisTextButton
import dev.irisui.content.IrisCard
import dev.irisui.content.IrisGroupedList
import dev.irisui.content.IrisIconTile
import dev.irisui.content.IrisListItem
import dev.irisui.content.IrisSectionHeader
import dev.irisui.core.IrisIcons
import dev.irisui.core.IrisText
import dev.irisui.core.IrisTheme
import dev.irisui.inputs.IrisUnderlineTextField
import dev.irisui.navigation.IrisBackButton
import dev.irisui.navigation.IrisLargeTitleScaffold
import dev.irisui.navigation.titleScrollOffset
import dev.irisui.popups.IrisDialog
import dev.irisui.popups.IrisInputDialog

/** Screen 7: Categories — add, rename, and soft-delete using authentic glass Iris dialogs. */
@Composable
fun CategoriesScreen(
    categories: List<Category>,
    onBack: () -> Unit,
    onAddCategory: (String) -> String?,
    onRenameCategory: (id: String, newName: String) -> String?,
    onDeleteCategory: (String) -> Unit,
) {
    val colors = IrisTheme.colors
    val listState = rememberLazyListState()

    var showAddDialog by remember { mutableStateOf(false) }
    var newCategoryName by remember { mutableStateOf("") }
    var addError by remember { mutableStateOf<String?>(null) }

    var editingCategory by remember { mutableStateOf<Category?>(null) }
    var renameText by remember { mutableStateOf("") }
    var renameError by remember { mutableStateOf<String?>(null) }

    var deleteTarget by remember { mutableStateOf<Category?>(null) }

    IrisLargeTitleScaffold(
        title = "Categories",
        subtitle = "Tap a category to rename or delete",
        scrollOffset = listState.titleScrollOffset(),
        navigationIcon = { IrisBackButton(onClick = onBack) },
        actions = {
            IrisIconButton(
                icon = IrisIcons.Plus,
                onClick = {
                    newCategoryName = ""
                    addError = null
                    showAddDialog = true
                },
                contentDescription = "Add category",
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            contentPadding = padding,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { LargeTitle() }
            item { IrisSectionHeader("Active categories", topPadding = 0.dp) }
            if (categories.isEmpty()) {
                item {
                    IrisCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                        IrisText("No categories left", style = IrisTheme.typography.headline)
                        Spacer(Modifier.height(2.dp))
                        IrisText(
                            "Tap + in the top right to add one.",
                            style = IrisTheme.typography.bodySmall,
                            color = colors.contentSecondary,
                        )
                    }
                }
            } else {
                item {
                    IrisGroupedList(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        dividerStart = 68.dp,
                    ) {
                        for (category in categories) {
                            item {
                                IrisListItem(
                                    headline = category.name,
                                    leading = {
                                        IrisIconTile(
                                            icon = IrisIcons.Grid,
                                            color = ExpenseSemanticColors.Categories,
                                            size = 34.dp,
                                        )
                                    },
                                    showChevron = true,
                                    onClick = {
                                        editingCategory = category
                                        renameText = category.name
                                        renameError = null
                                    },
                                )
                            }
                        }
                    }
                }
            }
            item {
                IrisText(
                    "Deleted categories are hidden from new spends, while old entries keep showing their original category.",
                    style = IrisTheme.typography.caption,
                    color = colors.contentSecondary,
                    modifier = Modifier.padding(horizontal = 24.dp),
                )
            }
        }
    }

    IrisInputDialog(
        visible = showAddDialog,
        onDismissRequest = { showAddDialog = false },
        title = "Add category",
        message = addError,
        value = newCategoryName,
        onValueChange = {
            newCategoryName = it
            addError = null
        },
        placeholder = "Category name",
        confirmText = "Add",
        maxLength = 32,
        onConfirm = { typed ->
            val err = onAddCategory(typed)
            if (err == null) {
                showAddDialog = false
            } else {
                addError = err
            }
        },
    )

    val currentEdit = editingCategory
    val renameFocus = remember { FocusRequester() }
    IrisDialog(
        visible = currentEdit != null,
        onDismissRequest = { editingCategory = null },
        title = "Edit category",
        message = renameError,
        confirmText = "Save",
        confirmEnabled = renameText.isNotBlank(),
        onConfirm = {
            if (currentEdit != null) {
                val err = onRenameCategory(currentEdit.id, renameText)
                if (err == null) {
                    editingCategory = null
                } else {
                    renameError = err
                }
            }
        },
        content = {
            LaunchedEffect(currentEdit?.id) {
                runCatching { renameFocus.requestFocus() }
            }
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                IrisUnderlineTextField(
                    value = renameText,
                    onValueChange = {
                        renameText = it
                        renameError = null
                    },
                    placeholder = "Category name",
                    maxLength = 32,
                    focusRequester = renameFocus,
                )
                IrisTextButton(
                    text = "Delete category",
                    color = colors.destructive,
                    onClick = {
                        deleteTarget = currentEdit
                        editingCategory = null
                    },
                )
            }
        },
    )

    val toDelete = deleteTarget
    IrisDialog(
        visible = toDelete != null,
        onDismissRequest = { deleteTarget = null },
        title = "Delete category?",
        message = toDelete?.let {
            "\"${it.name}\" will be removed from new spends. Old entries will keep their category."
        },
        confirmText = "Delete",
        destructive = true,
        onConfirm = {
            toDelete?.let { onDeleteCategory(it.id) }
            deleteTarget = null
        },
    )
}
