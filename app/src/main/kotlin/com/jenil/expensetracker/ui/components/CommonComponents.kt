package com.jenil.expensetracker.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.jenil.expensetracker.BuildConfig
import com.jenil.expensetracker.domain.DateFormatting
import com.jenil.expensetracker.domain.ExpenseTransaction
import com.jenil.expensetracker.domain.MoneyRules
import com.jenil.expensetracker.domain.TransactionType
import com.jenil.expensetracker.services.AppUpdateInfo
import com.jenil.expensetracker.services.AppUpdateService
import com.jenil.expensetracker.services.ReceiptPhotoService
import com.jenil.expensetracker.ui.theme.ExpenseIcons
import com.jenil.expensetracker.ui.theme.ExpenseSemanticColors
import com.jenil.expensetracker.ui.theme.LocalReducedMotion
import com.jenil.expensetracker.ui.theme.TransactionVisuals
import dev.irisui.buttons.IconButtonStyle
import dev.irisui.buttons.IrisIconButton
import dev.irisui.content.IrisCard
import dev.irisui.content.IrisIconTile
import dev.irisui.content.IrisListItem
import dev.irisui.core.IrisIcon
import dev.irisui.core.IrisIcons
import dev.irisui.core.IrisText
import dev.irisui.core.IrisTheme
import dev.irisui.effects.GlassDefaults
import dev.irisui.effects.IrisHaptic
import dev.irisui.effects.TouchDragAxes
import dev.irisui.effects.buttonRim
import dev.irisui.effects.glass
import dev.irisui.effects.irisClickable
import dev.irisui.effects.persistentGlow
import dev.irisui.effects.touchGlow
import dev.irisui.effects.touchMotion
import dev.irisui.inputs.IrisLoadingSpinner
import dev.irisui.inputs.IrisProgressBar
import dev.irisui.popups.IrisDialogContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

/**
 * Pure monochrome primary pill button matching Iris primary button geometry, rim, and glow
 * without the blue-tinted gradient shift in Iris's default `fabGradient`.
 */
@Composable
fun ExpensePrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
    glow: Boolean = true,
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
            .buttonRim(shape, if (colors.isDark) 0.28f else 0.16f)
            .touchGlow(strength = if (reducedMotion || !glow) 0f else 0.26f, enabled = enabled && !reducedMotion && glow)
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
            spread = 10.dp,
            offsetY = 2.dp,
            alpha = if (colors.isDark) 0.28f else 0.16f,
            halfWidth = 21.dp * (size.value / 56f),
        )
    }
    Box(
        modifier
            .size(size)
            .then(motionMod)
            .then(glowMod)
            .clip(shape)
            .background(colors.accent)
            .buttonRim(shape, if (colors.isDark) 0.32f else 0.18f)
            .touchGlow(strength = if (reducedMotion) 0f else 0.3f, radius = 70.dp, enabled = !reducedMotion)
            .irisClickable(onClick, haptic = IrisHaptic.Tap),
        contentAlignment = Alignment.Center,
    ) {
        IrisIcon(icon, contentDescription, tint = colors.onAccent, size = size * 0.46f)
    }
}

/**
 * Authentic frosted-glass Iris dialog built directly on [IrisDialogContainer] for the rare
 * case where the left button performs a separate action (e.g. Guest warning → "Login with Google").
 * Matches Iris `DialogButton` metrics, `buttonRim`, `touchGlow`, and `touchMotion` exactly.
 */
@Composable
fun IrisGlassActionDialog(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    title: String,
    confirmText: String,
    onConfirm: () -> Unit,
    dismissText: String,
    onDismissButtonClick: () -> Unit,
    modifier: Modifier = Modifier,
    destructive: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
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
            Spacer(Modifier.height(8.dp))
            Column(Modifier.padding(horizontal = 24.dp).fillMaxWidth(), content = content)
            Spacer(Modifier.height(22.dp))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                IrisGlassDialogPill(
                    text = dismissText,
                    textColor = colors.content,
                    modifier = Modifier.weight(1f),
                    onClick = onDismissButtonClick,
                )
                IrisGlassDialogPill(
                    text = confirmText,
                    textColor = if (destructive) colors.destructive else colors.content,
                    modifier = Modifier.weight(1f),
                    onClick = onConfirm,
                )
            }
        }
    }
}

@Composable
private fun IrisGlassDialogPill(
    text: String,
    textColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = IrisTheme.colors
    val tint = if (colors.isDark) Color.White else Color.Black
    Box(
        modifier
            .height(44.dp)
            .touchMotion(shape = IrisTheme.shapes.pill, highlightAlpha = 0f)
            .clip(IrisTheme.shapes.pill)
            .background(tint.copy(alpha = 0.25f))
            .buttonRim(IrisTheme.shapes.pill, if (colors.isDark) 0.14f else 0.8f)
            .touchGlow()
            .irisClickable(onClick),
        contentAlignment = Alignment.Center,
    ) {
        IrisText(text, style = IrisTheme.typography.body, color = textColor)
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
 * Reusable ledger row for Home and History with vivid Iris solid icon tile (`IrisIconTile`).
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
        if (!entry.locationName.isNullOrBlank()) {
            append(" · ")
            append(entry.locationName)
        } else if (!entry.receiptPhotoName.isNullOrBlank()) {
            append(" · Bill photo")
        }
        if (entry.splitOwedPaise > 0L) {
            append(" · ")
            append(
                if (entry.splitSettled) {
                    "Split settled (${MoneyRules.formatInr(entry.splitOwedPaise)})"
                } else {
                    "${MoneyRules.formatInr(entry.splitOwedPaise)} owed"
                },
            )
        }
    }

    IrisListItem(
        headline = TransactionVisuals.displayTitle(entry, categoryNames),
        supporting = subtitle,
        modifier = modifier,
        leading = {
            IrisIconTile(
                icon = TransactionVisuals.iconFor(entry),
                color = iconTint,
                size = 36.dp,
            )
        },
        trailing = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                if (!entry.receiptPhotoName.isNullOrBlank()) {
                    IrisIcon(
                        ExpenseIcons.Photo,
                        "Has bill photo",
                        tint = colors.contentTertiary,
                        size = 14.dp,
                    )
                }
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
            }
        },
        onClick = onClick,
    )
}

/**
 * Floating Liquid Glass capsule shown briefly after deleting an entry so the user can Undo.
 * Placed inside `IrisScaffold`'s overlay layer so `LocalBackdrop` blurs the list underneath it.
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
            .glass(shape, GlassDefaults.popup())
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
 * Frosted glass pull-to-refresh container using `NestedScrollConnection` (zero Material3 widgets).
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
            delay(180L)
            if (!isRefreshing) {
                pullPx = 0f
                releaseTriggered = false
            }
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
                    .glass(IrisTheme.shapes.pill, GlassDefaults.toolbarButton())
                    .clip(IrisTheme.shapes.pill)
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

/**
 * Full-screen pinch-to-zoom receipt viewer with dark translucent glass controls
 * so combined bills are easy to read in both Light and Dark themes.
 */
@Composable
fun ReceiptPhotoViewerOverlay(
    fileName: String,
    locationName: String?,
    latitude: Double?,
    longitude: Double?,
    onOpenInMaps: (() -> Unit)?,
    onRemove: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val colors = IrisTheme.colors
    var bitmap by remember(fileName) { mutableStateOf<android.graphics.Bitmap?>(null) }
    var loaded by remember(fileName) { mutableStateOf(false) }
    var scale by remember(fileName) { mutableFloatStateOf(1f) }
    var offset by remember(fileName) { mutableStateOf(Offset.Zero) }

    LaunchedEffect(fileName) {
        loaded = false
        bitmap = withContext(Dispatchers.IO) {
            ReceiptPhotoService.loadPreviewBitmap(
                ReceiptPhotoService.receiptFile(context, fileName),
                maxSizePx = 1600,
            )
        }
        loaded = true
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.94f)),
    ) {
        when {
            !loaded -> {
                IrisLoadingSpinner(
                    size = 28.dp,
                    color = Color.White,
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
            bitmap == null -> {
                Column(
                    Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    IrisIcon(ExpenseIcons.Photo, null, tint = Color.White.copy(alpha = 0.7f), size = 36.dp)
                    IrisText(
                        "Bill photo is not on this phone yet",
                        style = IrisTheme.typography.headline,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                    )
                    IrisText(
                        "Connect to the internet and pull down to refresh from Google Drive.",
                        style = IrisTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.7f),
                        textAlign = TextAlign.Center,
                    )
                }
            }
            else -> {
                Image(
                    bitmap = bitmap!!.asImageBitmap(),
                    contentDescription = "Bill photo",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(fileName) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val nextScale = (scale * zoom).coerceIn(1f, 4f)
                                scale = nextScale
                                offset = if (nextScale > 1f) {
                                    Offset(
                                        x = (offset.x + pan.x).coerceIn(-600f * nextScale, 600f * nextScale),
                                        y = (offset.y + pan.y).coerceIn(-900f * nextScale, 900f * nextScale),
                                    )
                                } else {
                                    Offset.Zero
                                }
                            }
                        }
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offset.x
                            translationY = offset.y
                        },
                )
            }
        }

        // Top bar with guaranteed-contrast close pill over any bright or dark receipt.
        Row(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IrisText(
                if (scale > 1.05f) "Pinch to zoom (${String.format(java.util.Locale.ENGLISH, "%.1f", scale)}x)" else "Bill photo",
                style = IrisTheme.typography.headline,
                color = Color.White,
            )
            Box(
                Modifier
                    .size(40.dp)
                    .touchMotion(shape = IrisTheme.shapes.pill, highlightAlpha = 0f)
                    .clip(IrisTheme.shapes.pill)
                    .background(Color.White.copy(alpha = 0.16f))
                    .buttonRim(IrisTheme.shapes.pill, 0.22f)
                    .irisClickable(onDismiss, haptic = IrisHaptic.Tap),
                contentAlignment = Alignment.Center,
            ) {
                IrisIcon(IrisIcons.Close, "Close photo", tint = Color.White, size = 20.dp)
            }
        }

        val hasLocationText = !locationName.isNullOrBlank()
        val hasGps = latitude != null && longitude != null
        if (hasLocationText || hasGps || onRemove != null) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .clip(IrisTheme.shapes.card)
                    .background(Color.Black.copy(alpha = 0.68f))
                    .buttonRim(IrisTheme.shapes.card, 0.16f)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (hasLocationText || hasGps) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        IrisIcon(ExpenseIcons.LocationPin, null, tint = Color.White, size = 18.dp)
                        IrisText(
                            locationName?.takeIf { it.isNotBlank() }
                                ?: ReceiptPhotoService.formatCoordinates(latitude!!, longitude!!),
                            style = IrisTheme.typography.bodySmall,
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (hasGps && onOpenInMaps != null) {
                        Box(
                            Modifier
                                .weight(1f)
                                .height(42.dp)
                                .touchMotion(shape = IrisTheme.shapes.pill, highlightAlpha = 0f)
                                .clip(IrisTheme.shapes.pill)
                                .background(Color.White.copy(alpha = 0.22f))
                                .buttonRim(IrisTheme.shapes.pill, 0.22f)
                                .irisClickable(onOpenInMaps, haptic = IrisHaptic.Tap),
                            contentAlignment = Alignment.Center,
                        ) {
                            IrisText("Open in Maps", style = IrisTheme.typography.chip, color = Color.White)
                        }
                    }
                    if (onRemove != null) {
                        Box(
                            Modifier
                                .height(42.dp)
                                .touchMotion(shape = IrisTheme.shapes.pill, highlightAlpha = 0f)
                                .clip(IrisTheme.shapes.pill)
                                .background(colors.destructive.copy(alpha = 0.22f))
                                .buttonRim(IrisTheme.shapes.pill, 0.22f)
                                .irisClickable(onRemove, haptic = IrisHaptic.Tap)
                                .padding(horizontal = 18.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            IrisText("Remove", style = IrisTheme.typography.chip, color = Color(0xFFFF8A80))
                        }
                    }
                }
            }
        }
    }
}

/** UI state for the in-app GitHub Releases updater dialog. */
sealed interface AppUpdateDialogState {
    data object Hidden : AppUpdateDialogState
    data object Checking : AppUpdateDialogState
    data class UpToDate(val latestTag: String?) : AppUpdateDialogState
    data class Error(val message: String) : AppUpdateDialogState
    data class Available(val info: AppUpdateInfo) : AppUpdateDialogState
    data class Downloading(
        val info: AppUpdateInfo,
        val downloadedBytes: Long,
        val totalBytes: Long,
    ) : AppUpdateDialogState

    data class NeedsInstallPermission(val info: AppUpdateInfo, val apkFile: File) : AppUpdateDialogState
    data class ReadyToInstall(val info: AppUpdateInfo, val apkFile: File) : AppUpdateDialogState
}

/**
 * Top-corner frosted-glass app update icon shown inside [dev.irisui.navigation.IrisTopBar].
 * Displays a crisp emerald notification dot whenever a newer APK is ready on GitHub Releases.
 */
@Composable
fun TopUpdateCornerButton(
    hasUpdate: Boolean,
    isBusy: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = IrisTheme.colors
    Box(modifier.size(40.dp), contentAlignment = Alignment.Center) {
        if (isBusy) {
            Box(
                Modifier
                    .size(38.dp)
                    .glass(IrisTheme.shapes.pill, GlassDefaults.toolbarButton())
                    .clip(IrisTheme.shapes.pill)
                    .irisClickable(onClick = onClick, haptic = IrisHaptic.Tap),
                contentAlignment = Alignment.Center,
            ) {
                IrisLoadingSpinner(size = 16.dp, color = colors.content, strokeWidth = 2.dp)
            }
        } else {
            IrisIconButton(
                icon = ExpenseIcons.Update,
                onClick = onClick,
                contentDescription = if (hasUpdate) "App update available" else "Check for updates",
                style = IconButtonStyle.Glass,
                tint = if (hasUpdate) ExpenseSemanticColors.Income else colors.content,
                size = 38.dp,
            )
            if (hasUpdate) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 2.dp, end = 2.dp)
                        .size(9.dp)
                        .clip(IrisTheme.shapes.pill)
                        .background(ExpenseSemanticColors.Income),
                )
            }
        }
    }
}

/**
 * Authentic frosted-glass Iris dialog driving in-app update prompts, live APK download progress,
 * Unknown Sources permission guidance, and package installer launch.
 */
@Composable
fun AppUpdateDialog(
    state: AppUpdateDialogState,
    onDismiss: () -> Unit,
    onStartDownload: (AppUpdateInfo) -> Unit,
    onCancelDownload: () -> Unit,
    onRetryCheck: () -> Unit,
    onOpenInstallPermission: (AppUpdateInfo, File) -> Unit,
    onInstallApk: (AppUpdateInfo, File) -> Unit,
) {
    val colors = IrisTheme.colors
    val visible = state !is AppUpdateDialogState.Hidden
    IrisDialogContainer(
        visible = visible,
        onDismissRequest = {
            when (state) {
                is AppUpdateDialogState.Downloading -> Unit
                else -> onDismiss()
            }
        },
    ) {
        Column(
            Modifier.padding(top = 22.67.dp, bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val title = when (state) {
                AppUpdateDialogState.Hidden -> ""
                AppUpdateDialogState.Checking -> "Checking for updates"
                is AppUpdateDialogState.UpToDate -> "You're up to date"
                is AppUpdateDialogState.Error -> "Update check failed"
                is AppUpdateDialogState.Available -> "Update available"
                is AppUpdateDialogState.Downloading -> "Downloading update"
                is AppUpdateDialogState.NeedsInstallPermission -> "Allow app installs"
                is AppUpdateDialogState.ReadyToInstall -> "Ready to install"
            }
            IrisText(
                title,
                Modifier.padding(horizontal = 24.dp).fillMaxWidth(),
                style = IrisTheme.typography.dialogTitle,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(10.dp))

            Column(
                Modifier.padding(horizontal = 24.dp).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                when (state) {
                    AppUpdateDialogState.Hidden -> Unit
                    AppUpdateDialogState.Checking -> {
                        IrisLoadingSpinner(size = 24.dp, color = colors.content, strokeWidth = 2.4.dp)
                        IrisText(
                            "Checking GitHub Releases for a newer version...",
                            style = IrisTheme.typography.bodySmall,
                            color = colors.contentSecondary,
                            textAlign = TextAlign.Center,
                        )
                    }
                    is AppUpdateDialogState.UpToDate -> {
                        IrisText(
                            "Personal Expense Tracker v${BuildConfig.VERSION_NAME} is already the latest version.",
                            style = IrisTheme.typography.bodySmall,
                            color = colors.contentSecondary,
                            textAlign = TextAlign.Center,
                        )
                    }
                    is AppUpdateDialogState.Error -> {
                        IrisText(
                            state.message,
                            style = IrisTheme.typography.bodySmall,
                            color = colors.contentSecondary,
                            textAlign = TextAlign.Center,
                        )
                    }
                    is AppUpdateDialogState.Available -> {
                        val sizeText = AppUpdateService.formatMegabytes(state.info.sizeBytes)
                        IrisText(
                            buildString {
                                append("v${BuildConfig.VERSION_NAME} → ${state.info.tagName}")
                                if (sizeText.isNotEmpty()) append(" · $sizeText")
                            },
                            style = IrisTheme.typography.label.copy(fontFeatureSettings = "tnum"),
                            color = ExpenseSemanticColors.Income,
                            textAlign = TextAlign.Center,
                        )
                        if (state.info.releaseNotes.isNotBlank()) {
                            IrisText(
                                state.info.releaseNotes,
                                style = IrisTheme.typography.bodySmall,
                                color = colors.contentSecondary,
                                maxLines = 6,
                                overflow = TextOverflow.Ellipsis,
                            )
                        } else {
                            IrisText(
                                "A new version is ready to download and install inside the app.",
                                style = IrisTheme.typography.bodySmall,
                                color = colors.contentSecondary,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                    is AppUpdateDialogState.Downloading -> {
                        val progress = if (state.totalBytes > 0L) {
                            (state.downloadedBytes.toFloat() / state.totalBytes.toFloat()).coerceIn(0f, 1f)
                        } else {
                            0f
                        }
                        val pct = (progress * 100f).roundToInt()
                        val dlText = if (state.totalBytes > 0L) {
                            "${AppUpdateService.formatMegabytes(state.downloadedBytes)} / ${AppUpdateService.formatMegabytes(state.totalBytes)} ($pct%)"
                        } else {
                            "Downloading ${state.info.tagName}..."
                        }
                        IrisText(
                            dlText,
                            style = IrisTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = colors.contentSecondary,
                            textAlign = TextAlign.Center,
                        )
                        IrisProgressBar(
                            progress = progress,
                            color = colors.accent,
                            trackColor = colors.trackEmpty,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    is AppUpdateDialogState.NeedsInstallPermission -> {
                        IrisText(
                            "Allow \"Install unknown apps\" for Expense Tracker in Android Settings so it can install ${state.info.tagName} automatically.",
                            style = IrisTheme.typography.bodySmall,
                            color = colors.contentSecondary,
                            textAlign = TextAlign.Center,
                        )
                    }
                    is AppUpdateDialogState.ReadyToInstall -> {
                        IrisText(
                            "${state.info.tagName} has finished downloading. Tap Install if Android's installer did not open automatically.",
                            style = IrisTheme.typography.bodySmall,
                            color = colors.contentSecondary,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }

            Spacer(Modifier.height(22.dp))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                when (state) {
                    AppUpdateDialogState.Hidden -> Unit
                    AppUpdateDialogState.Checking -> {
                        IrisGlassDialogPill("Cancel", colors.content, Modifier.weight(1f), onDismiss)
                    }
                    is AppUpdateDialogState.UpToDate -> {
                        IrisGlassDialogPill("OK", colors.content, Modifier.weight(1f), onDismiss)
                    }
                    is AppUpdateDialogState.Error -> {
                        IrisGlassDialogPill("Close", colors.content, Modifier.weight(1f), onDismiss)
                        IrisGlassDialogPill("Try again", colors.content, Modifier.weight(1f), onRetryCheck)
                    }
                    is AppUpdateDialogState.Available -> {
                        IrisGlassDialogPill("Later", colors.content, Modifier.weight(1f), onDismiss)
                        IrisGlassDialogPill(
                            "Update now",
                            ExpenseSemanticColors.Income,
                            Modifier.weight(1f),
                        ) { onStartDownload(state.info) }
                    }
                    is AppUpdateDialogState.Downloading -> {
                        IrisGlassDialogPill("Cancel", colors.destructive, Modifier.weight(1f), onCancelDownload)
                    }
                    is AppUpdateDialogState.NeedsInstallPermission -> {
                        IrisGlassDialogPill("Cancel", colors.content, Modifier.weight(1f), onDismiss)
                        IrisGlassDialogPill(
                            "Allow & Install",
                            colors.content,
                            Modifier.weight(1f),
                        ) { onOpenInstallPermission(state.info, state.apkFile) }
                    }
                    is AppUpdateDialogState.ReadyToInstall -> {
                        IrisGlassDialogPill("Close", colors.content, Modifier.weight(1f), onDismiss)
                        IrisGlassDialogPill(
                            "Install",
                            ExpenseSemanticColors.Income,
                            Modifier.weight(1f),
                        ) { onInstallApk(state.info, state.apkFile) }
                    }
                }
            }
        }
    }
}
