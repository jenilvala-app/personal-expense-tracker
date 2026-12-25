package dev.irisui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import dev.irisui.core.IrisText
import dev.irisui.core.IrisTheme
import dev.irisui.effects.GlassDefaults
import dev.irisui.effects.GlassFade
import dev.irisui.effects.ProgressiveBlur
import dev.irisui.effects.TouchDragAxes
import dev.irisui.effects.LocalBackdrop
import dev.irisui.effects.backdropSource
import dev.irisui.effects.glass
import dev.irisui.effects.rememberBackdrop
import dev.irisui.effects.touchMotion

/**
 * Page scaffold. The content fills the whole screen and scrolls under a progressive blur at the
 * top and a floating glass pill / round button at the bottom. Everything in the slots that uses
 * glass automatically blurs the page content through [LocalBackdrop].
 *
 * The content lambda receives padding that already accounts for the bars, so lists should use it
 * as `contentPadding`.
 */
@Composable
fun IrisScaffold(
    modifier: Modifier = Modifier,
    topBar: (@Composable () -> Unit)? = null,
    topBlurAlpha: () -> Float = { 1f },
    bottomBar: (@Composable () -> Unit)? = null,
    floatingActionButton: (@Composable () -> Unit)? = null,
    /** Put the round button centered above the pill (Clock style) instead of beside it (Notes style). */
    fabAbovePill: Boolean = false,
    content: @Composable (PaddingValues) -> Unit,
) {
    val colors = IrisTheme.colors
    val backdrop = rememberBackdrop()
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val topBarHeight = if (topBar != null) IrisTopBarDefaults.Height else 0.dp
    val hasBottom = bottomBar != null || floatingActionButton != null
    val fabAbove = fabAbovePill && floatingActionButton != null && bottomBar != null
    val bottomArea = if (hasBottom) 56.dp + 16.dp + 16.dp + (if (fabAbove) 64.dp else 0.dp) else 0.dp

    Box(modifier.fillMaxSize().background(colors.background)) {
        // The background lives inside the source so the blurred copy is opaque and fully covers
        // the sharp content underneath the glass.
        Box(Modifier.fillMaxSize().backdropSource(backdrop).background(colors.background)) {
            content(PaddingValues(top = statusTop + topBarHeight, bottom = navBottom + bottomArea))
        }

        CompositionLocalProvider(LocalBackdrop provides backdrop) {
            // Progressive blur under the status bar and top bar (radius and page colour fade out towards the content).
            ProgressiveBlur(
                Modifier
                    .fillMaxWidth()
                    .height(statusTop + topBarHeight)
                    .graphicsLayer { alpha = topBlurAlpha() },
            )
            if (topBar != null) {
                Column(Modifier.fillMaxWidth().statusBarsPadding()) { topBar() }
            }

            if (hasBottom) {
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                ) {
                    if (fabAbove) {
                        Column(
                            Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            floatingActionButton?.invoke()
                            bottomBar?.invoke()
                        }
                    } else {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.weight(1f)) { bottomBar?.invoke() }
                            floatingActionButton?.invoke()
                        }
                    }
                }
            }
        }
    }
}

/** How the large title hands over to the small one in the top bar while the page scrolls. */
enum class TitleCollapse {
    /** The title scrolls away with the content, getting smaller and dimmer; the small title fades in on top (measured on ColorOS). */
    Fade,

    /**
     * The title does not leave the screen: it runs along a curve into the bar, first straight up with the content and then
     * bending towards the back button while it shrinks to the size of the small title, and becomes the small title there.
     */
    Arc,
}

/** The path of [TitleCollapse.Arc]: a quadratic curve from the resting place to the small title, driven by the scroll offset. */
internal object TitleArc {
    /** Vertical distance from the middle of the large title to the middle of the top bar. */
    val Rise = 46.dp

    /** How far the title moves sideways: from the page margin (16 dp) to just after the back button (16 + 40 + 10 dp). */
    val Shift = 50.dp

    /** Scale that turns the 32 sp large title into the 18 sp small title. */
    const val EndScale = 18f / 32f

    /** Progress (0..1) of the title along its path after [offset] px of scrolling. The curve is finished after twice the rise. */
    fun progress(offset: Float, risePx: Float): Float = (offset / (2f * risePx)).coerceIn(0f, 1f)

    /** Where the small title takes over: the large one is gone at 1, the small one fully there. */
    const val HandoverStart = 0.85f
}

/** Gives pages a [LargeTitle] to place as the first item of their scrolling content. */
@Stable
class LargeTitleScope internal constructor(
    private val title: String,
    private val subtitle: String?,
    private val collapse: TitleCollapse = TitleCollapse.Fade,
    private val scrollOffset: () -> Float = { 0f },
) {
    /**
     * The expanded title: 32 sp, 16 dp from the screen edge, with an optional 14 sp subtitle. Metrics are those of the
     * Clock and Files pages (title ink starts 25 px below the toolbar, first content 60 px under the subtitle or 80 px
     * under the title at 480 dpi).
     */
    @Composable
    fun LargeTitle(modifier: Modifier = Modifier) {
        val unit = with(LocalDensity.current) { 38.dp.toPx() }
        Column(
            modifier
                .graphicsLayer {
                    if (collapse == TitleCollapse.Arc) {
                        applyArc(scrollOffset().coerceIn(0f, 100_000f))
                    } else {
                        // Measured on the Settings home page: while the page scrolls the title shrinks by about 16 % and
                        // loses about 47 % of its brightness per 38 dp, fully gone after roughly twice that.
                        val p = (scrollOffset() / unit).coerceAtLeast(0f)
                        val s = (1f - 0.16f * p).coerceIn(0.6f, 1f)
                        scaleX = s
                        scaleY = s
                        alpha = (1f - 0.47f * p).coerceIn(0f, 1f)
                        transformOrigin = TransformOrigin(0.04f, 0.3f)
                    }
                }
                .fillMaxWidth()
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    top = 1.33.dp,
                    bottom = if (subtitle != null) 20.67.dp else 26.67.dp,
                ),
        ) {
            // The title and its subtitle follow a finger that drags them sideways; up and down drags still scroll the page.
            val titleDrag = Modifier.touchMotion(
                shape = IrisTheme.shapes.small,
                dragAxes = TouchDragAxes.Horizontal,
                claimAxes = TouchDragAxes.Horizontal,
                highlightAlpha = 0f,
            )
            IrisText(title, titleDrag, style = IrisTheme.typography.largeTitle)
            if (subtitle != null) {
                IrisText(
                    subtitle,
                    Modifier
                        .graphicsLayer {
                            // On the curve the subtitle is the first thing to go: it has no place in the bar.
                            if (collapse == TitleCollapse.Arc) {
                                alpha = (1f - TitleArc.progress(scrollOffset().coerceIn(0f, 100_000f), TitleArc.Rise.toPx()) / 0.3f).coerceIn(0f, 1f)
                            }
                        }
                        .padding(top = 6.dp)
                        .touchMotion(
                        shape = IrisTheme.shapes.small,
                        dragAxes = TouchDragAxes.Horizontal,
                        claimAxes = TouchDragAxes.Horizontal,
                        highlightAlpha = 0f,
                    ),
                    style = IrisTheme.typography.subtitleSmall,
                    color = IrisTheme.colors.contentSecondary,
                )
            }
        }
    }

    /**
     * Places the title on its curve. With t the progress along it, the title sits on the quadratic curve
     * (x, y) = (shift * t^2, rise * (2t - t^2)): at the start it follows the content one to one, at the end it has stopped
     * under the bar title and only moved sideways. It shrinks to the small title's size on the way and is replaced by it at the end.
     */
    private fun GraphicsLayerScope.applyArc(offset: Float) {
        val rise = TitleArc.Rise.toPx()
        val t = TitleArc.progress(offset, rise)
        // The content has moved by `offset`; the title only by what its curve allows, so the difference is added back.
        translationY = offset - rise * (2f * t - t * t)
        translationX = TitleArc.Shift.toPx() * t * t
        val scale = 1f - (1f - TitleArc.EndScale) * t
        scaleX = scale
        scaleY = scale
        // Pivot at the start of the first line and at its vertical middle, so that the scale does not change where it sits.
        val pivotX = 16.dp.toPx() / size.width.coerceAtLeast(1f)
        val pivotY = (1.33.dp.toPx() + 19.dp.toPx()) / size.height.coerceAtLeast(1f)
        transformOrigin = TransformOrigin(pivotX, pivotY)
        alpha = 1f - ((t - TitleArc.HandoverStart) / (1f - TitleArc.HandoverStart)).coerceIn(0f, 1f)
    }
}

/**
 * Collapsing large title. Place `LargeTitle()` as the first item of the scrolling content and
 * hand over how far the content is scrolled: the small title fades into the top bar once the large
 * one has scrolled away, and the blur under the bar fades in as soon as content passes below it.
 */
@Composable
fun IrisLargeTitleScaffold(
    title: String,
    scrollOffset: () -> Float,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    navigationIcon: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    bottomBar: (@Composable () -> Unit)? = null,
    floatingActionButton: (@Composable () -> Unit)? = null,
    fabAbovePill: Boolean = false,
    titleCollapse: TitleCollapse = TitleCollapse.Fade,
    content: @Composable LargeTitleScope.(PaddingValues) -> Unit,
) {
    val density = LocalDensity.current
    val blurStart = with(density) { 6.dp.toPx() }
    val titleStart = with(density) { 40.dp.toPx() }
    val titleEnd = with(density) { 72.dp.toPx() }
    val currentOffset by rememberUpdatedState(scrollOffset)
    val scope = remember(title, subtitle, titleCollapse) { LargeTitleScope(title, subtitle, titleCollapse) { currentOffset() } }
    val arcRise = with(density) { TitleArc.Rise.toPx() }
    IrisScaffold(
        modifier = modifier,
        topBar = {
            IrisTopBar(
                title = title,
                titleAlpha = {
                    if (titleCollapse == TitleCollapse.Arc) {
                        val t = TitleArc.progress(scrollOffset(), arcRise)
                        ((t - TitleArc.HandoverStart) / (1f - TitleArc.HandoverStart)).coerceIn(0f, 1f)
                    } else {
                        ((scrollOffset() - titleStart) / (titleEnd - titleStart)).coerceIn(0f, 1f)
                    }
                },
                navigationIcon = navigationIcon,
                actions = actions,
            )
        },
        topBlurAlpha = { (scrollOffset() / blurStart).coerceIn(0f, 1f) },
        bottomBar = bottomBar,
        floatingActionButton = floatingActionButton,
        fabAbovePill = fabAbovePill,
        content = { padding -> scope.content(padding) },
    )
}

/** Scroll offset (px) for a lazy list, for [IrisLargeTitleScaffold]. */
fun LazyListState.titleScrollOffset(): () -> Float = {
    if (firstVisibleItemIndex == 0) firstVisibleItemScrollOffset.toFloat() else Float.MAX_VALUE
}
