package com.jenil.expensetracker.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.mutableFloatStateOf
import dev.irisui.inputs.IrisLoadingSpinner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalDensity
import dev.irisui.content.IrisCard
import dev.irisui.content.IrisListItem
import dev.irisui.core.IrisEasing
import dev.irisui.core.IrisIcon
import dev.irisui.core.IrisIcons
import dev.irisui.core.IrisText
import dev.irisui.core.IrisTheme
import dev.irisui.core.OverlayPortal
import dev.irisui.effects.GlassDefaults
import dev.irisui.effects.IrisHaptic
import dev.irisui.effects.TouchDragAxes
import dev.irisui.effects.buttonRim
import dev.irisui.effects.glass
import dev.irisui.effects.irisClickable
import dev.irisui.effects.persistentGlow
import dev.irisui.effects.touchGlow
import dev.irisui.effects.touchMotion
import com.jenil.expensetracker.domain.DateFormatting
import com.jenil.expensetracker.domain.ExpenseTransaction
import com.jenil.expensetracker.domain.TransactionType
import com.jenil.expensetracker.ui.theme.ExpenseSemanticColors
import com.jenil.expensetracker.ui.theme.LocalReducedMotion
import com.jenil.expensetracker.ui.theme.TransactionVisuals

/**
 * Pure monochrome primary pill button using ColorOS 17 Iris physics.
 * Avoids the blue-tinted gradient shift in Iris's default `fabGradient` when accent is near-black.
 */
@Composable
fun ExpensePrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
) {
    val colors = IrisTheme.colors
    val reducedMotion = LocalReducedMotion.current
    val shape = IrisTheme.shapes.pill
    val motionMod = if (reducedMotion) Modifier else Modifier.touchMotion(enabled = enabled, shape = shape, highlightAlpha = 0f)
    Box(
        modifier
            .defaultMinSize(minHeight = 50.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .then(motionMod)
            .clip(shape)
            .background(colors.accent)
            .buttonRim(shape, if (colors.isDark) 0.24f else 0.16f)
            .touchGlow(strength = if (reducedMotion) 0f else 0.22f, enabled = enabled && !reducedMotion)
            .irisClickable(onClick, enabled)
            .padding(horizontal = 24.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (leadingIcon != null) {
                IrisIcon(leadingIcon, null, tint = colors.onAccent, size = 20.dp)
            }
            IrisText(text, style = IrisTheme.typography.button, color = colors.onAccent, textAlign = TextAlign.Center)
        }
    }
}

/** Neutral matte secondary pill button with Iris press & drag feel. */
@Composable
fun ExpenseSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
) {
    val colors = IrisTheme.colors
    val reducedMotion = LocalReducedMotion.current
    val shape = IrisTheme.shapes.pill
    val motionMod = if (reducedMotion) Modifier else Modifier.touchMotion(enabled = enabled, shape = shape, highlightAlpha = 0f)
    Box(
        modifier
            .defaultMinSize(minHeight = 50.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .then(motionMod)
            .clip(shape)
            .background(colors.surfaceVariant)
            .buttonRim(shape, if (colors.isDark) 0.14f else 0.8f)
            .touchGlow(strength = if (reducedMotion) 0f else 0.14f, enabled = enabled && !reducedMotion)
            .irisClickable(onClick, enabled)
            .padding(horizontal = 24.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (leadingIcon != null) {
                IrisIcon(leadingIcon, null, tint = colors.content, size = 20.dp)
            }
            IrisText(text, style = IrisTheme.typography.button, color = colors.content, textAlign = TextAlign.Center)
        }
    }
}

/** Neutral monochrome floating "+" action button matching the bottom pill height (56 dp). */
@Composable
fun ExpensePlusButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector = IrisIcons.Plus,
    contentDescription: String = "Add entry",
    size: Dp = 56.dp,
) {
    val colors = IrisTheme.colors
    val reducedMotion = LocalReducedMotion.current
    val shape = IrisTheme.shapes.pill
    val motionMod = if (reducedMotion) Modifier else Modifier.touchMotion(shape = shape, cancelOnLeave = false, highlightAlpha = 0f)
    val glowMod = if (reducedMotion) {
        Modifier
    } else {
        Modifier.persistentGlow(
            color = if (colors.isDark) Color.White else Color.Black,
            spread = 8.dp,
            offsetY = 2.dp,
            alpha = if (colors.isDark) 0.22f else 0.16f,
            halfWidth = 20.dp,
        )
    }
    Box(
        modifier
            .size(size)
            .then(motionMod)
            .then(glowMod)
            .clip(shape)
            .background(colors.accent)
            .buttonRim(shape, if (colors.isDark) 0.28f else 0.18f)
            .touchGlow(strength = if (reducedMotion) 0f else 0.26f, radius = 70.dp, enabled = !reducedMotion)
            .irisClickable(onClick, haptic = IrisHaptic.Tap),
        contentAlignment = Alignment.Center,
    ) {
        IrisIcon(icon, contentDescription, tint = colors.onAccent, size = size * 0.44f)
    }
}

/**
 * Dim-only modal dialog matching the design policy:
 * zero blur behind confirmation dialogs, light 0.22f scrim, solid matte surface card.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExpenseDialog(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    title: String,
    confirmText: String,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    message: String? = null,
    dismissText: String? = "Cancel",
    destructive: Boolean = false,
    onDismissButtonClick: (() -> Unit)? = null,
    content: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val colors = IrisTheme.colors
    val reducedMotion = LocalReducedMotion.current
    val enterSpec: AnimationSpec<Float> = if (reducedMotion) tween(70) else spring(dampingRatio = 0.84f, stiffness = 420f)
    val exitSpec: AnimationSpec<Float> = tween(if (reducedMotion) 60 else 160, easing = IrisEasing.Accelerate)
    val progress = remember { Animatable(0f) }
    var shown by remember { mutableStateOf(visible) }
    LaunchedEffect(visible) {
        if (visible) {
            shown = true
            progress.animateTo(1f, enterSpec)
        } else {
            progress.animateTo(0f, exitSpec)
            shown = false
        }
    }
    if (!shown) return

    OverlayPortal {
        BackHandler(enabled = visible) { onDismissRequest() }
        Box(Modifier.fillMaxSize()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = progress.value.coerceIn(0f, 1f) }
                    .background(colors.scrim)
                    .pointerInput(Unit) { detectTapGestures { onDismissRequest() } },
            )
            Column(
                modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(
                        WindowInsets.navigationBars.union(WindowInsets.ime).only(WindowInsetsSides.Bottom),
                    )
                    .padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
                    .graphicsLayer {
                        val p = progress.value
                        alpha = p.coerceIn(0f, 1f)
                        if (!reducedMotion) {
                            translationY = (1f - p) * 48.dp.toPx()
                            val s = 0.92f + 0.08f * p
                            scaleX = s
                            scaleY = s
                            transformOrigin = TransformOrigin(0.5f, 1f)
                        }
                    }
                    .fillMaxWidth()
                    .pointerInput(Unit) { detectTapGestures { } }
                    .clip(IrisTheme.shapes.dialog)
                    .background(colors.dialog)
                    .padding(top = 22.dp, bottom = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                IrisText(
                    title,
                    Modifier.padding(horizontal = 24.dp).fillMaxWidth(),
                    style = IrisTheme.typography.dialogTitle,
                    textAlign = TextAlign.Center,
                )
                if (message != null) {
                    IrisText(
                        message,
                        Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp).fillMaxWidth(),
                        style = IrisTheme.typography.bodySmall,
                        color = colors.contentSecondary,
                    )
                }
                if (content != null) {
                    Spacer(Modifier.height(8.dp))
                    Column(Modifier.padding(horizontal = 24.dp).fillMaxWidth(), content = content)
                }
                Spacer(Modifier.height(20.dp))
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (dismissText != null) {
                        DialogActionPill(
                            text = dismissText,
                            color = colors.content,
                            modifier = Modifier.weight(1f),
                            onClick = onDismissButtonClick ?: onDismissRequest,
                        )
                    }
                    DialogActionPill(
                        text = confirmText,
                        color = if (destructive) colors.destructive else colors.onAccent,
                        containerColor = if (destructive) colors.surfaceVariant else colors.accent,
                        modifier = Modifier.weight(1f),
                        onClick = onConfirm,
                    )
                }
            }
        }
    }
}

@Composable
private fun DialogActionPill(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    containerColor: Color = IrisTheme.colors.surfaceVariant,
    onClick: () -> Unit,
) {
    val reducedMotion = LocalReducedMotion.current
    val shape = IrisTheme.shapes.pill
    val motionMod = if (reducedMotion) Modifier else Modifier.touchMotion(shape = shape, highlightAlpha = 0f)
    Box(
        modifier
            .height(44.dp)
            .then(motionMod)
            .clip(shape)
            .background(containerColor)
            .irisClickable(onClick),
        contentAlignment = Alignment.Center,
    ) {
        IrisText(text, style = IrisTheme.typography.body, color = color)
    }
}

/** Matte placeholder card used for empty Phase 1 screen slots. */
@Composable
fun PlaceholderCard(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    iconTint: Color = IrisTheme.colors.contentSecondary,
) {
    val colors = IrisTheme.colors
    IrisCard(modifier = modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (icon != null) {
                Box(
                    Modifier
                        .size(40.dp)
                        .clip(IrisTheme.shapes.small)
                        .background(iconTint.copy(alpha = if (colors.isDark) 0.18f else 0.12f)),
                    contentAlignment = Alignment.Center,
                ) {
                    IrisIcon(icon, null, tint = iconTint, size = 22.dp)
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                IrisText(title, style = IrisTheme.typography.headline)
                IrisText(subtitle, style = IrisTheme.typography.bodySmall, color = colors.contentSecondary)
            }
        }
    }
}

/**
 * Collapsing large title for shared-scaffold tabs (so the floating bottom pill never re-mounts).
 * Mirrors `LargeTitleScope.LargeTitle` metrics and scroll fade/scale while honoring reduced motion.
 */
@Composable
fun TabLargeTitle(
    title: String,
    scrollOffset: () -> Float,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
) {
    val reducedMotion = LocalReducedMotion.current
    val unit = with(LocalDensity.current) { 38.dp.toPx() }
    Column(
        modifier
            .graphicsLayer {
                val p = (scrollOffset() / unit).coerceAtLeast(0f)
                if (!reducedMotion) {
                    val s = (1f - 0.16f * p).coerceIn(0.6f, 1f)
                    scaleX = s
                    scaleY = s
                    transformOrigin = TransformOrigin(0.04f, 0.3f)
                }
                alpha = (1f - 0.47f * p).coerceIn(0f, 1f)
            }
            .fillMaxWidth()
            .padding(
                start = 16.dp,
                end = 16.dp,
                top = 1.33.dp,
                bottom = if (subtitle != null) 20.67.dp else 26.67.dp,
            ),
    ) {
        val titleDrag = if (reducedMotion) {
            Modifier
        } else {
            Modifier.touchMotion(
                shape = IrisTheme.shapes.small,
                dragAxes = TouchDragAxes.Horizontal,
                claimAxes = TouchDragAxes.Horizontal,
                highlightAlpha = 0f,
            )
        }
        IrisText(title, titleDrag, style = IrisTheme.typography.largeTitle)
        if (subtitle != null) {
            IrisText(
                subtitle,
                Modifier.padding(top = 6.dp).then(titleDrag),
                style = IrisTheme.typography.subtitleSmall,
                color = IrisTheme.colors.contentSecondary,
            )
        }
    }
}

/**
 * Reusable ledger row for Home (and History in Phase 4).
 * Uses matte `IrisListItem` (no drag claiming) with a colorful semantic icon badge.
 */
@Composable
fun TransactionRow(
    entry: ExpenseTransaction,
    categoryNames: Map<String, String>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = IrisTheme.colors
    val iconTint = TransactionVisuals.tintFor(entry)
    val amountColor = when (entry.type) {
        TransactionType.CREDIT -> ExpenseSemanticColors.Income
        TransactionType.DEBIT -> colors.content
        TransactionType.TRANSFER, TransactionType.OPENING -> colors.contentSecondary
    }
    val subtitle = buildString {
        append(TransactionVisuals.displayAccountLabel(entry))
        if (entry.type == TransactionType.DEBIT && !entry.note.isNullOrBlank()) {
            val cat = categoryNames[entry.categoryId]
            if (!cat.isNullOrBlank()) append(" · $cat")
        }
        append(" · ")
        append(DateFormatting.formatEntryTimestamp(entry.dateTimeMillis))
    }

    IrisListItem(
        headline = TransactionVisuals.displayTitle(entry, categoryNames),
        supporting = subtitle,
        modifier = modifier,
        leading = {
            Box(
                Modifier
                    .size(36.dp)
                    .clip(IrisTheme.shapes.small)
                    .background(iconTint.copy(alpha = if (colors.isDark) 0.18f else 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                IrisIcon(TransactionVisuals.iconFor(entry), null, tint = iconTint, size = 19.dp)
            }
        },
        trailing = {
            IrisText(
                text = TransactionVisuals.displayAmount(entry),
                style = IrisTheme.typography.label.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum",
                ),
                color = amountColor,
                maxLines = 1,
                overflow = TextOverflow.Clip,
            )
        },
        onClick = onClick,
    )
}

/**
 * Floating Liquid Glass capsule shown briefly after deleting an entry so the user can Undo.
 */
@Composable
fun UndoToastPill(
    message: String,
    onUndo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = IrisTheme.colors
    val reducedMotion = LocalReducedMotion.current
    val shape = IrisTheme.shapes.pill
    val motionMod = if (reducedMotion) Modifier else Modifier.touchMotion(shape = shape, highlightAlpha = 0f)
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .glass(shape, GlassDefaults.bottomBar())
            .clip(shape)
            .padding(start = 18.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        IrisText(
            text = message,
            modifier = Modifier.weight(1f),
            style = IrisTheme.typography.bodySmall,
            color = colors.content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Box(
            Modifier
                .then(motionMod)
                .clip(shape)
                .background(colors.accent)
                .irisClickable(onUndo, haptic = IrisHaptic.Tap)
                .padding(horizontal = 14.dp, vertical = 7.dp),
            contentAlignment = Alignment.Center,
        ) {
            IrisText(
                text = "Undo",
                style = IrisTheme.typography.chip,
                color = colors.onAccent,
            )
        }
    }
}

/**
 * Neutral monochrome ColorOS-styled pull-to-refresh container using `NestedScrollConnection`
 * (no Material3 dependencies). Triggers [onRefresh] when pulled past the threshold at list top.
 */
@Composable
fun ExpensePullToRefresh(
    isRefreshing: Boolean,
    topIndicatorOffset: Dp,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val colors = IrisTheme.colors
    val reducedMotion = LocalReducedMotion.current
    val density = LocalDensity.current
    val triggerPx = with(density) { 68.dp.toPx() }
    val maxPullPx = with(density) { 108.dp.toPx() }

    var pullPx by remember { mutableFloatStateOf(0f) }
    var releaseTriggered by remember { mutableStateOf(false) }

    LaunchedEffect(isRefreshing, releaseTriggered) {
        if (!isRefreshing && releaseTriggered) {
            kotlinx.coroutines.delay(180L)
            if (!isRefreshing) {
                pullPx = 0f
                releaseTriggered = false
            }
        } else if (!isRefreshing && pullPx > 0f && !releaseTriggered) {
            // Keep tracking while user drags; reset happens on release.
        }
    }

    val connection = remember(isRefreshing, triggerPx, maxPullPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (isRefreshing || pullPx <= 0f || available.y >= 0f) return Offset.Zero
                val consumedY = available.y.coerceAtLeast(-pullPx)
                pullPx = (pullPx + consumedY).coerceAtLeast(0f)
                return Offset(0f, consumedY)
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (isRefreshing || source != NestedScrollSource.UserInput || available.y <= 0f) {
                    return Offset.Zero
                }
                releaseTriggered = false
                val damped = available.y * 0.55f
                pullPx = (pullPx + damped).coerceIn(0f, maxPullPx)
                return Offset(0f, available.y)
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (!isRefreshing && pullPx >= triggerPx) {
                    pullPx = triggerPx * 0.75f
                    releaseTriggered = true
                    onRefresh()
                } else if (!isRefreshing) {
                    pullPx = 0f
                    releaseTriggered = false
                }
                return Velocity.Zero
            }
        }
    }

    Box(modifier.fillMaxSize().nestedScroll(connection)) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    if (!reducedMotion) {
                        translationY = pullPx * 0.45f
                    }
                },
        ) {
            content()
        }

        val showIndicator = isRefreshing || pullPx > 12f
        if (showIndicator) {
            val indicatorOffsetY = if (isRefreshing) {
                with(density) { (topIndicatorOffset + 8.dp).toPx() }.roundToInt()
            } else {
                (with(density) { topIndicatorOffset.toPx() } + (pullPx * 0.55f) - with(density) { 24.dp.toPx() }).roundToInt()
            }
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset { IntOffset(0, indicatorOffsetY) }
                    .clip(IrisTheme.shapes.pill)
                    .background(colors.surfaceElevated)
                    .buttonRim(IrisTheme.shapes.pill, if (colors.isDark) 0.16f else 0.7f)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (isRefreshing) {
                    IrisLoadingSpinner(size = 16.dp, color = colors.content, strokeWidth = 2.dp)
                    IrisText("Syncing...", style = IrisTheme.typography.caption, color = colors.content)
                } else {
                    val ready = pullPx >= triggerPx
                    IrisText(
                        if (ready) "Release to refresh" else "Pull to refresh",
                        style = IrisTheme.typography.caption,
                        color = if (ready) colors.content else colors.contentSecondary,
                    )
                }
            }
        }
    }
}
