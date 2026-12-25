package dev.irisui.popups

import dev.irisui.effects.rememberIrisFlingBehavior
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.irisui.core.IrisIcon
import dev.irisui.core.IrisIcons
import dev.irisui.core.IrisText
import dev.irisui.core.IrisTheme
import dev.irisui.core.OverlayPortal
import dev.irisui.effects.GlassDefaults
import dev.irisui.effects.TouchDragAxes
import dev.irisui.effects.touchGlow
import dev.irisui.effects.glass
import dev.irisui.effects.touchMotion
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private fun response(seconds: Float) = (2.0 * PI / seconds).let { (it * it).toFloat() }

private fun menuSpring(seconds: Float, bounce: Float = 0f) =
    spring<Float>(dampingRatio = 1f - bounce, stiffness = response(seconds), visibilityThreshold = 0.001f)

// Opening: the card flies out of the anchor on an arc while it grows past its size and settles; closing is quicker and
// does not bounce. Three springs of their own for the way, the size and the opacity.
private val OpenPath = menuSpring(0.29f, bounce = 0.13f)
private val OpenScale = menuSpring(0.40f, bounce = 0.20f)
private val OpenAlpha = menuSpring(0.27f)
private val ClosePath = menuSpring(0.26f)
private val CloseScale = menuSpring(0.21f)
private val CloseAlpha = menuSpring(0.23f)
private val LightSpring = spring<Float>(dampingRatio = 1f, stiffness = response(0.17f))
private val PillFadeSpring = spring<Float>(dampingRatio = 1f, stiffness = response(0.30f))
private val PillMoveSpring = spring<Rect>(dampingRatio = 1f, stiffness = response(0.15f))

/** Where the card is on its way out of the anchor. [from] is the anchor seen from the middle of the placed card, in px. */

private class MenuFlight {
    val path = Animatable(0f)
    val scale = Animatable(0f)
    var from by mutableStateOf(Offset.Zero)

    /** The way from the anchor to the resting place, bent downwards like something thrown. */
    fun offset(): Offset {
        val t = path.value
        val rest = 1f - t
        val distance = from.getDistance()
        if (distance < 1f) return from * rest
        val delta = -from
        // The arc is deepest for a long diagonal way and flat for a straight one.
        val diagonal = min(abs(delta.x), abs(delta.y)) / (max(abs(delta.x), abs(delta.y)) + 0.001f)
        val depth = 130f * ((distance - 30f) / 370f).coerceIn(0f, 1f) * diagonal
        var normal = Offset(-delta.y / distance, delta.x / distance)
        if (normal.y < 0f) normal = -normal
        val bend = normal * depth
        val first = from + delta * 0.35f + bend
        val second = from + delta * 0.65f + bend
        return from * (rest * rest * rest) + first * (3f * rest * rest * t) + second * (3f * rest * t * t)
    }
}

/**
 * Touch state of one open menu. The real ColorOS popup is not a list of independent buttons: one finger on the panel
 * lights up the whole panel and a single capsule highlight under the finger slides between the rows; the row under the
 * finger when it lifts is the one that gets selected, lifting outside only lets the finger go.
 */
@Stable
internal class MenuController(val dismiss: () -> Unit) {
    private class Entry(var onClick: () -> Unit, val closes: Boolean, var bounds: Rect = Rect.Zero)

    /** An open submenu: its card grows out of the row at [row] (in the coordinates of the card behind it). */
    class Sub(
        val title: String,
        val icon: ImageVector?,
        val content: @Composable ColumnScope.() -> Unit,
        val row: Rect,
        val controller: MenuController,
    ) {
        var open by mutableStateOf(true)
        var fullHeight = 0
    }

    private val entries = LinkedHashMap<Any, Entry>()
    var panel: LayoutCoordinates? = null
    var pressedKey by mutableStateOf<Any?>(null)
    var fingerDown by mutableStateOf(false)

    /** Whether the rows are taller than the card, so a vertical drag scrolls them. */
    var scrollable by mutableStateOf(false)
    /** True once the running touch has turned into a scroll: nothing is highlighted or chosen any more. */
    var scrolled by mutableStateOf(false)
    var scroll: ScrollState? = null

    /** The submenu lying on top of this card, also while it is closing. */
    var sub by mutableStateOf<Sub?>(null)
    private var chosen = Rect.Zero

    fun openSub(title: String, icon: ImageVector?, content: @Composable ColumnScope.() -> Unit) {
        sub = Sub(title, icon, content, chosen, MenuController(dismiss))
    }

    /** Closes the innermost submenu. False if there was none. */
    fun back(): Boolean {
        val open = sub?.takeIf { it.open } ?: return false
        if (!open.controller.back()) open.open = false
        return true
    }

    /** [closes] says whether choosing the row closes the menu (every row but one that opens a submenu or goes back). */
    fun register(key: Any, closes: Boolean = true, onClick: () -> Unit) {
        entries[key] = Entry(onClick, closes)
    }

    fun update(key: Any, onClick: () -> Unit) {
        entries[key]?.onClick = onClick
    }

    fun setBounds(key: Any, bounds: Rect) {
        entries[key]?.bounds = bounds
    }

    fun unregister(key: Any) {
        entries.remove(key)
        if (pressedKey == key) pressedKey = null
    }

    fun boundsOf(key: Any?): Rect? = key?.let { entries[it]?.bounds }

    fun keyAt(position: Offset): Any? = entries.entries.firstOrNull { it.value.bounds.contains(position) }?.key

    fun select(key: Any?) {
        val entry = key?.let { entries[it] } ?: return
        chosen = entry.bounds
        entry.onClick()
        if (entry.closes) dismiss()
    }
}

private val LocalMenuController = compositionLocalOf<MenuController?> { null }

/**
 * Anchors a popup menu to [anchor]. The menu opens as a blurred glass card that flies out of the anchor on a slight arc,
 * grows a little past its size and settles; it goes back the same way, faster.
 */
@Composable
fun IrisPopupMenuBox(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    /**
     * For a menu opened from a full width list row (a dropdown preference): the panel is centered on the screen and
     * its top edge sits at the vertical center of the row, instead of hugging the anchor's edge like a "more" menu.
     */
    centerOnScreen: Boolean = false,
    menu: @Composable ColumnScope.() -> Unit,
    anchor: @Composable () -> Unit,
) {
    var anchorBounds by remember { mutableStateOf(Rect.Zero) }
    Box(modifier.onGloballyPositioned { anchorBounds = it.boundsInRoot() }) { anchor() }

    val transition = rememberPopupTransition(expanded, enterSpec = OpenAlpha, exitSpec = CloseAlpha)
    val flight = remember { MenuFlight() }
    LaunchedEffect(expanded) {
        launch { flight.path.animateTo(if (expanded) 1f else 0f, if (expanded) OpenPath else ClosePath) }
        launch { flight.scale.animateTo(if (expanded) 1f else 0f, if (expanded) OpenScale else CloseScale) }
    }
    if (!transition.shown) return
    val window = LocalWindowInfo.current.containerSize
    val alignEnd = anchorBounds.center.x > window.width / 2f
    val below = anchorBounds.center.y < window.height * 0.62f
    val currentDismiss by rememberUpdatedState(onDismissRequest)
    val controller = remember { MenuController { currentDismiss() } }

    OverlayPortal {
        // Back first leaves a submenu, then closes the menu.
        BackHandler(enabled = expanded) { if (!controller.back()) onDismissRequest() }
        // A touch outside the panel closes the menu right when the finger lands, and is not passed on.
        Box(
            Modifier.fillMaxSize().pointerInput(Unit) {
                awaitEachGesture {
                    // Touches on the panel are consumed by the panel itself, so only outside touches arrive here.
                    val down = awaitFirstDown()
                    down.consume()
                    onDismissRequest()
                }
            },
        ) {
            PopupPositionLayout(anchorBounds, alignEnd, below, centerOnScreen, onPlaced = { flight.from = it }) {
                CompositionLocalProvider(LocalMenuController provides controller) {
                    // The whole stack of cards flies out of the anchor and back into it.
                    MenuStack(
                        controller,
                        Modifier.graphicsLayer {
                            alpha = transition.progress.value.coerceIn(0f, 1f)
                            val s = flight.scale.value.coerceAtLeast(0f)
                            scaleX = s
                            scaleY = s
                            val way = flight.offset()
                            translationX = way.x
                            translationY = way.y
                        },
                        // Cards shrink towards the side the anchor is on.
                        originX = if (alignEnd) 1f else 0f,
                        content = menu,
                    )
                }
            }
        }
    }
}

/**
 * One card and, on top of it, the card of its open submenu (which can have a submenu of its own). While a submenu is open
 * the card behind it shrinks a little and its rows dim, and the new card grows downwards out of the row that opened it.
 */
@Composable
private fun MenuStack(
    controller: MenuController,
    modifier: Modifier,
    originX: Float,
    cardModifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val sub = controller.sub
    val open = remember(sub) { Animatable(0f) }
    if (sub != null) {
        LaunchedEffect(sub, sub.open) {
            open.animateTo(if (sub.open) 1f else 0f, spring(dampingRatio = 0.84f, stiffness = response(0.32f), visibilityThreshold = 0.002f))
            if (!sub.open) controller.sub = null
        }
    }
    var width by remember { mutableIntStateOf(0) }
    var cardTop by remember { mutableFloatStateOf(0f) }
    val screen = LocalWindowInfo.current.containerSize
    Box(modifier) {
        MenuPanel(
            controller,
            Modifier
                .onSizeChanged { width = it.width }
                .onGloballyPositioned { cardTop = it.positionInWindow().y }
                .graphicsLayer {
                    val s = if (sub != null) open.value.coerceIn(0f, 1f) else 0f
                    scaleX = 1f - 0.1f * s
                    scaleY = 1f - 0.06f * s
                    transformOrigin = TransformOrigin(originX, 0f)
                }
                .then(cardModifier),
            rowsAlpha = { if (sub != null) 1f - 0.65f * open.value.coerceIn(0f, 1f) else 1f },
            content = content,
        )
        if (sub != null) {
            key(sub) {
                CompositionLocalProvider(LocalMenuController provides sub.controller) {
                    MenuStack(
                        sub.controller,
                        // Lies over the card without making it bigger: its first row starts on the row that opened it and
                        // rises a little as it opens. It moves up if it would leave the screen.
                        Modifier
                            .layout { measurable, constraints ->
                                val card = measurable.measure(Constraints(minWidth = width, maxWidth = width, maxHeight = constraints.maxHeight))
                                layout(0, 0) {
                                    val margin = 16.dp.toPx()
                                    val wanted = sub.row.top - 8.dp.toPx() - 8.dp.toPx() * open.value.coerceIn(0f, 1f)
                                    val lowest = screen.height - margin - cardTop - sub.fullHeight
                                    card.place(0, minOf(wanted, lowest).roundToInt())
                                }
                            }
                            .graphicsLayer { alpha = (open.value * 5f).coerceIn(0f, 1f) },
                        originX = originX,
                        // Starts as high as the row and unfolds to its full height.
                        cardModifier = Modifier.layout { measurable, constraints ->
                            val card = measurable.measure(constraints)
                            sub.fullHeight = card.height
                            val start = sub.row.height + 16.dp.toPx()
                            val height = (start + (card.height - start) * open.value.coerceAtLeast(0f)).roundToInt()
                            layout(card.width, height.coerceIn(0, constraints.maxHeight)) { card.place(0, 0) }
                        }.clip(IrisTheme.shapes.popup),
                    ) {
                        SubmenuHeader(sub.title, sub.icon) { sub.open = false }
                        sub.content(this)
                    }
                }
            }
        }
    }
}

@Composable
private fun MenuPanel(
    controller: MenuController,
    modifier: Modifier,
    rowsAlpha: () -> Float,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = IrisTheme.colors
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val pillAlpha = remember { Animatable(0f) }
    val pillRect = remember { Animatable(Rect.Zero, Rect.VectorConverter) }
    val inset = with(density) { 8.dp.toPx() }
    val gapY = with(density) { 1.5.dp.toPx() }
    val pressed = controller.pressedKey

    // Pill fade and pill slide follow the finger on springs, the pill hops to a new row quickly.
    LaunchedEffect(pressed) {
        val rect = controller.boundsOf(pressed)
        if (pressed != null && rect != null) {
            val target = Rect(rect.left + inset, rect.top + gapY, rect.right - inset, rect.bottom - gapY)
            if (pillAlpha.value < 0.02f) pillRect.snapTo(target) else scope.launch { pillRect.animateTo(target, PillMoveSpring) }
            launch { pillAlpha.animateTo(1f, PillFadeSpring) }
        } else {
            launch { pillAlpha.animateTo(0f, LightSpring) }
        }
    }
    val shape = IrisTheme.shapes.popup
    val tint = if (colors.isDark) Color.White else Color.Black
    Column(
        modifier
            // The whole panel follows a dragging finger with the rubber-band physics (no shrink).
            // The rows keep the panel's own touch handling, which also marks every move as taken.
            .touchMotion(
                shape = shape,
                pressedScale = 1f,
                claimAxes = TouchDragAxes.None,
                highlightAlpha = 0f,
                yieldToConsumers = false,
            )
            // Blur and colours of the popup glass. Its rim and glows are off: [menuEdgeLight] draws the edge.
            .glass(
                shape,
                GlassDefaults.popup().copy(
                    rimHighlight = Color.Transparent,
                    rimShade = Color.Transparent,
                    edgeGlowTop = Color.Transparent,
                    edgeGlowBottom = Color.Transparent,
                    bottomGlow = Color.Transparent,
                    outerGlow = Color.Transparent,
                ),
            )
            .clip(shape)
            .menuEdgeLight(shape, colors.isDark)
            // A wide soft light under the finger.
            .touchGlow(strength = 0.11f, radius = 180.dp)
            .widthIn(min = 196.dp, max = 256.dp)
            .width(IntrinsicSize.Max)
            .onGloballyPositioned { controller.panel = it }
            .pointerInput(controller) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    // While a submenu lies on top, a touch on this card only closes it.
                    val above = controller.sub?.takeIf { it.open }
                    if (above != null) {
                        do {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            change.consume()
                        } while (change.pressed)
                        above.open = false
                        return@awaitEachGesture
                    }
                    // A touch that stops a fling must not choose a row.
                    if (controller.scroll?.isScrollInProgress == true) controller.scrolled = true
                    controller.fingerDown = true
                    controller.pressedKey = if (controller.scrolled) null else controller.keyAt(down.position)
                    var selected = true
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        // The rows of a long menu need the movement to scroll, so it is only taken when there is nothing to scroll.
                        if (!controller.scrollable) change.consume()
                        if (controller.scrollable && abs(change.position.y - down.position.y) > viewConfiguration.touchSlop) {
                            controller.scrolled = true
                        }
                        val inside = change.position.x in 0f..size.width.toFloat() && change.position.y in 0f..size.height.toFloat()
                        controller.pressedKey = if (inside && !controller.scrolled) controller.keyAt(change.position) else null
                        controller.fingerDown = inside && change.pressed
                        if (!change.pressed) {
                            // Lifting on a row selects it; the highlight is gone at once and the menu closes.
                            val key = controller.pressedKey
                            controller.fingerDown = false
                            controller.pressedKey = null
                            // After a scroll the highlight fades out where it was.
                            if (key != null) scope.launch { pillAlpha.snapTo(0f) }
                            if (selected && key != null) controller.select(key)
                            break
                        }
                        if (!inside) selected = true
                    }
                    controller.fingerDown = false
                    controller.pressedKey = null
                    controller.scrolled = false
                }
            }
            .drawBehind {
                // Only the row under the finger is filled (20 % white, 12 % black), never the whole card.
                if (pillAlpha.value > 0.001f) {
                    val r = pillRect.value
                    drawRoundRect(
                        tint.copy(alpha = (if (colors.isDark) 0.2f else 0.12f) * pillAlpha.value),
                        topLeft = Offset(r.left, r.top),
                        size = Size(r.width, r.height),
                        cornerRadius = CornerRadius(r.height / 2f),
                    )
                }
            },
    ) {
        Box(Modifier.graphicsLayer { alpha = rowsAlpha() }) { MenuScroller(content) }
    }
}

/**
 * One layer of the edge light: a line [depth] thick (measured inwards) with [alpha] of white that fades out over [reach]
 * from the top or the bottom edge, so it gets darker round the corners.
 */
private class EdgeLayer(val top: Boolean, val depth: Dp, val alpha: Float, val reach: Dp)

/**
 * The edge of the ColorOS popup menu, measured pixel by pixel on a system app's menu: along the top a line of 2 px at 24 %
 * white with a third, fainter pixel; along the bottom 3 px at 29 % that run out over another 3 px inwards. The deeper a part
 * of that run-out, the earlier it ends, so the edge gets thinner round the corners. Nothing on the straight sides.
 */
private val EdgeLayers = listOf(
    EdgeLayer(top = true, depth = 0.67.dp, alpha = 0.12f, reach = 31.dp),
    EdgeLayer(top = true, depth = 1.0.dp, alpha = 0.14f, reach = 29.dp),
    EdgeLayer(top = false, depth = 1.0.dp, alpha = 0.14f, reach = 32.dp),
    EdgeLayer(top = false, depth = 1.33.dp, alpha = 0.10f, reach = 26.dp),
    EdgeLayer(top = false, depth = 1.67.dp, alpha = 0.05f, reach = 20.dp),
    EdgeLayer(top = false, depth = 2.0.dp, alpha = 0.03f, reach = 14.dp),
)

private fun Modifier.menuEdgeLight(shape: Shape, dark: Boolean): Modifier = drawWithCache {
    val outline = shape.createOutline(size, layoutDirection, this)
    // On a light card the white edge needs more strength to be seen.
    val boost = if (dark) 1f else 2.4f
    // Toned down a little from the measured values: on screen the full strength looked too hard.
    val soften = 0.72f
    val strokes = EdgeLayers.map { layer ->
        val reach = minOf(layer.reach.toPx(), size.height / 2f)
        val edge = if (layer.top) 0f else size.height
        val end = if (layer.top) reach else size.height - reach
        val white = Color.White.copy(alpha = (layer.alpha * boost * soften).coerceAtMost(1f))
        val fade = Brush.verticalGradient(
            0f to white,
            0.2f to white.copy(alpha = white.alpha * 0.92f),
            0.55f to white.copy(alpha = white.alpha * 0.55f),
            1f to Color.Transparent,
            startY = edge,
            endY = end,
        )
        // The gradient would repeat its last colour past its end, which is transparent. Half of a stroke is clipped away.
        fade to Stroke(width = layer.depth.toPx() * 2f)
    }
    // Above the bottom edge the glass gets a little lighter, which gives the card its depth.
    val lift = Brush.verticalGradient(
        0f to Color.Transparent,
        0.5f to Color.White.copy(alpha = 0.012f * boost),
        1f to Color.White.copy(alpha = 0.04f * boost),
        startY = size.height - 22.dp.toPx(),
        endY = size.height,
    )
    onDrawWithContent {
        drawRect(lift, topLeft = Offset(0f, size.height - 22.dp.toPx()), size = Size(size.width, 22.dp.toPx()))
        drawContent()
        strokes.forEach { (brush, stroke) -> drawOutline(outline, brush, style = stroke) }
    }
}

/** Rows that scroll when there are more than the screen holds, with the thin bar of a scrolling list at the right edge. */
@Composable
private fun MenuScroller(content: @Composable ColumnScope.() -> Unit) {
    val colors = IrisTheme.colors
    val scroll = rememberScrollState()
    val controller = LocalMenuController.current
    val canScroll = scroll.maxValue > 0 && scroll.maxValue != Int.MAX_VALUE
    SideEffect {
        controller?.scroll = scroll
        controller?.scrollable = canScroll
    }
    val moving = scroll.isScrollInProgress
    val barAlpha by animateFloatAsState(
        if (moving) 1f else 0f,
        if (moving) tween(80) else tween(500, delayMillis = 450),
        label = "menuBar",
    )
    val barColor = colors.content
    Column(
        Modifier
            .drawWithContent {
                drawContent()
                val max = scroll.maxValue
                if (barAlpha > 0.01f && max > 0) {
                    // The bar keeps clear of the rounded corners.
                    val inset = 20.dp.toPx()
                    val view = size.height
                    val track = view - 2f * inset
                    val barHeight = (track * view / (view + max)).coerceAtLeast(24.dp.toPx())
                    val top = inset + scroll.value.toFloat() / max * (track - barHeight).coerceAtLeast(0f)
                    val width = 3.dp.toPx()
                    drawRoundRect(
                        barColor.copy(alpha = 0.32f * barAlpha),
                        topLeft = Offset(size.width - width - 3.dp.toPx(), top),
                        size = Size(width, barHeight),
                        cornerRadius = CornerRadius(width / 2f),
                    )
                }
            }
            .verticalScroll(scroll, flingBehavior = rememberIrisFlingBehavior())
            // The space above and below the rows scrolls with them, so they run right up to the edge of the card.
            .padding(vertical = 8.dp),
        content = content,
    )
}

/** The top row of a submenu card: the row that opened it, and a line under it. Choosing it closes the submenu. */
@Composable
private fun SubmenuHeader(title: String, icon: ImageVector?, onBack: () -> Unit) {
    MenuRow(title, onBack, Modifier, icon, checked = false, destructive = false, enabled = true, trailing = { UpDownChevron() }, closes = false)
    IrisMenuDivider(Modifier.padding(vertical = 4.dp))
}

/** The two small arrows of a row that opens a submenu. */
@Composable
private fun UpDownChevron() {
    Column(verticalArrangement = Arrangement.spacedBy((-7).dp)) {
        IrisIcon(IrisIcons.ChevronRight, null, Modifier.rotate(-90f), tint = IrisTheme.colors.contentSecondary, size = 16.dp)
        IrisIcon(IrisIcons.ChevronRight, null, Modifier.rotate(90f), tint = IrisTheme.colors.contentSecondary, size = 16.dp)
    }
}

@Composable
private fun PopupPositionLayout(
    anchor: Rect,
    alignEnd: Boolean,
    below: Boolean,
    centerOnScreen: Boolean,
    onPlaced: (Offset) -> Unit,
    content: @Composable () -> Unit,
) {
    val gap = with(LocalDensity.current) { 8.dp.roundToPx() }
    val margin = with(LocalDensity.current) { 16.dp.roundToPx() }
    Layout(content = content, modifier = Modifier.fillMaxSize()) { measurables, constraints ->
        val placeable = measurables.first().measure(
            // Never more than half the screen; longer menus scroll.
            Constraints(maxWidth = constraints.maxWidth - margin * 2, maxHeight = constraints.maxHeight / 2),
        )
        layout(constraints.maxWidth, constraints.maxHeight) {
            val x = when {
                centerOnScreen -> (constraints.maxWidth - placeable.width) / 2
                alignEnd -> anchor.right.roundToInt() - placeable.width
                else -> anchor.left.roundToInt()
            }
            val y = when {
                centerOnScreen -> anchor.center.y.roundToInt()
                below -> anchor.bottom.roundToInt() + gap
                else -> anchor.top.roundToInt() - gap - placeable.height
            }
            val left = x.coerceIn(margin, (constraints.maxWidth - margin - placeable.width).coerceAtLeast(margin))
            val top = y.coerceIn(margin, (constraints.maxHeight - margin - placeable.height).coerceAtLeast(margin))
            val middle = Offset(left + placeable.width / 2f, top + placeable.height / 2f)
            // The card starts at the edge of the anchor that faces it.
            val edge = if (middle.y > anchor.center.y) anchor.bottom else anchor.top
            onPlaced(Offset(anchor.center.x, edge) - middle)
            placeable.place(left, top)
        }
    }
}

/**
 * One row of a popup menu: 40 dp high, text 20 dp from the panel edge (15 sp). Pressing, sliding and selecting is
 * handled by the panel, so rows have no touch feedback of their own. Closes the menu after [onClick].
 */
@Composable
fun IrisMenuItem(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    checked: Boolean = false,
    destructive: Boolean = false,
    /** A disabled row is dimmed and cannot be chosen; the finger slides over it without lighting it. */
    enabled: Boolean = true,
) {
    MenuRow(text, onClick, modifier, icon, checked, destructive, enabled, trailing = null, closes = true)
}

/**
 * A row that opens a submenu: a second card with the rows of [content] grows out of it, over the menu, which stays visible
 * behind. The back button, the first row of the submenu or a tap on the menu behind close it again; choosing a row of the
 * submenu closes the whole menu like any other row. Submenus can be nested.
 */
@Composable
fun IrisMenuSubmenu(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val controller = LocalMenuController.current
    val currentContent by rememberUpdatedState(content)
    MenuRow(
        text,
        onClick = { controller?.openSub(text, icon) { currentContent() } },
        modifier = modifier,
        icon = icon,
        checked = false,
        destructive = false,
        enabled = enabled,
        trailing = { UpDownChevron() },
        closes = false,
    )
}

/** A small grey line of text above rows, for a hint or the name of a group. It cannot be chosen. */
@Composable
fun IrisMenuHeader(text: String, modifier: Modifier = Modifier) {
    IrisText(
        text,
        modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 4.dp),
        style = IrisTheme.typography.caption,
        color = IrisTheme.colors.contentSecondary,
    )
}

@Composable
private fun MenuRow(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier,
    icon: ImageVector?,
    checked: Boolean,
    destructive: Boolean,
    enabled: Boolean,
    trailing: (@Composable () -> Unit)?,
    closes: Boolean,
) {
    val colors = IrisTheme.colors
    val controller = LocalMenuController.current
    val key = remember { Any() }
    val currentOnClick by rememberUpdatedState(onClick)
    if (controller != null && enabled) {
        DisposableEffect(controller, key, closes) {
            controller.register(key, closes) { currentOnClick() }
            onDispose { controller.unregister(key) }
        }
    }
    val tint: Color = if (destructive) colors.destructive else colors.content
    Row(
        modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = if (enabled) 1f else 0.4f }
            .onGloballyPositioned { coordinates ->
                val panel = controller?.panel
                if (controller != null && panel != null && panel.isAttached) {
                    controller.setBounds(key, panel.localBoundingBoxOf(coordinates))
                }
            }
            .defaultMinSize(minHeight = 40.dp)
            .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (icon != null) IrisIcon(icon, null, tint = tint, size = 20.dp)
        IrisText(text, Modifier.weight(1f), style = IrisTheme.typography.menuItem, color = tint)
        if (checked) {
            Spacer(Modifier.width(8.dp))
            IrisIcon(IrisIcons.Check, null, tint = tint, size = 24.dp)
        }
        if (trailing != null) {
            Spacer(Modifier.width(4.dp))
            trailing()
        }
    }
}

/**
 * Divider between groups of rows: the same hairline as the dividers of lists and menus ([IrisTheme] divider colour, one
 * device pixel high), inset by the 20 dp side padding of the rows.
 */
@Composable
fun IrisMenuDivider(modifier: Modifier = Modifier) {
    val hairline = with(LocalDensity.current) { 1f.toDp() }
    Box(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .height(hairline)
            .background(IrisTheme.colors.divider),
    )
}
