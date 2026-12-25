package dev.irisui.effects

import androidx.compose.foundation.OverscrollEffect
import androidx.compose.foundation.OverscrollFactory
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.PointerInputModifierNode
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.requireDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import androidx.compose.runtime.withFrameNanos
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sign
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Overscroll of the stock apps instead of the Android stretch: when a list is pulled past its end the content simply
 * translates, and returns on a spring when the finger lets go. Measured on Settings by recording the screen:
 *
 *  * the content follows 24 % of a slow pull (0.5 px per ms at 480 dpi) and up to 34 % of a fast one, the offset stays
 *    where it is while the finger rests,
 *  * after the release it returns in about 0.6 s with a long, soft tail; a fling that hits the end throws the content out
 *    by up to about 280 px within 60 ms and the same return brings it back.
 *
 * **One physical model for all of it.** Every movement after the finger has gone is a damped spring toward the resting
 * place, `x'' = -k x - c x'`, with `k = 260` and `c = 35.5` (slightly overdamped, so it never swings past the edge). Its
 * return curve lies within 2 % of the measured one, and its response to an initial speed has its peak after 60 ms like the
 * measured throw. The spring is evaluated in closed form from the frame time, so a late frame lands where it should instead
 * of slowing the motion down, and the motion never depends on how long the previous frames took.
 *
 *  * **Release.** The spring starts at the current offset with the speed the content has at that moment (the speed of the
 *    finger times the share of it that reaches the content), so there is no kink where the finger lets go.
 *  * **Fling into the end.** What the list could not use of a fling is the starting speed of the spring, which therefore
 *    throws the content out and brings it back in one continuous curve (an earlier version pushed the content out with a
 *    separate animation first, which showed as a jump).
 *  * **A finger on the content** freezes whatever is running right where it is and drags on from there.
 *
 * What the effect promises (the contract of [OverscrollEffect]):
 *
 *  * It only ever reacts to what the list could *not* take. A fling that runs out on its own in the middle of a list
 *    leaves nothing, so nothing bounces; `performFling` answers with the velocity the list *used*, and the bounce is built
 *    from the rest.
 *  * The spring-back can never leave the content displaced, not even when the node is removed while it runs.
 *  * `performScroll` and `performFling` are each called exactly once per event, so nested scrolling parents keep working.
 *
 * ColorOS gives a short tick when a fling hits the end and when a pulled-out list is let go; the effect fires the same
 * through the haptics of the app ([LocalColorOSHaptics], silent where none are provided).
 *
 * Provide it for a whole app with `CompositionLocalProvider(LocalOverscrollFactory provides IrisOverscrollFactory)`
 * (`IrisApp` does).
 */
object IrisOverscrollFactory : OverscrollFactory {
    override fun createOverscrollEffect(): OverscrollEffect = IrisOverscrollEffect()

    override fun hashCode(): Int = 17

    override fun equals(other: Any?): Boolean = other === this
}

/**
 * A damped spring toward 0 that starts at [from] px with [speed] px/s, in closed form. [Stiffness] and [Damping] make it
 * overdamped (damping ratio 1.10), the one case that is needed: the content returns without crossing its resting place.
 */
internal class SpringReturn(from: Float, speed: Float) {
    private val slow: Float
    private val fast: Float
    private val a: Float
    private val b: Float

    init {
        val omega = sqrt(Stiffness)
        val zeta = Damping / (2f * omega)
        val s = sqrt(zeta * zeta - 1f)
        slow = -omega * (zeta - s)
        fast = -omega * (zeta + s)
        a = (speed - fast * from) / (slow - fast)
        b = from - a
    }

    /** Offset in px after [t] seconds. */
    fun position(t: Float): Float = a * exp(slow * t) + b * exp(fast * t)

    /** Speed in px/s after [t] seconds. */
    fun speed(t: Float): Float = a * slow * exp(slow * t) + b * fast * exp(fast * t)

    companion object {
        const val Stiffness = 260f
        const val Damping = 35.5f

        /** Highest offset a spring started at 0 with speed 1 px/s reaches (peak 0.0214 s after 60 ms), for the calibration. */
        const val PeakPerSpeed = 0.0214f
    }
}

internal class IrisOverscrollEffect : OverscrollEffect {
    /** Offsets of the content in px; positive means the content has been pulled down / to the right. */
    var offsetX by mutableFloatStateOf(0f)
        private set
    var offsetY by mutableFloatStateOf(0f)
        private set

    /** Pixels per dp, handed over by the node when it is attached (the constants below are measured at 3 px per dp). */
    var density = 3f

    private var lastEventNanos = 0L
    private var pullSpeed = 0.5f // px per ms, smoothed

    /** The spring that runs now, and the node that owns the scope it runs in (set while the node is attached). */
    private var animation: Job? = null
    private var host: OverscrollNode? = null

    override val isInProgress: Boolean
        get() = offsetX != 0f || offsetY != 0f || animation != null

    override val node: DelegatableNode = OverscrollNode(this).also { host = it }

    /** Share of the finger movement that reaches the content: 24 % for a slow pull, up to 34 % for a fast one. */
    private fun gain(): Float {
        val speed = (pullSpeed / density).coerceAtLeast(0f) // dp per ms
        return (0.238f + 0.108f * tanh((speed - 0.167f).coerceAtLeast(0f) / 0.33f))
    }

    override fun applyToScroll(
        delta: Offset,
        source: NestedScrollSource,
        performScroll: (Offset) -> Offset,
    ): Offset {
        // The frames of a fling and programmatic scrolling belong to the list. When a fling runs into the end the list
        // takes less than it was offered, DefaultFlingBehavior stops there, and applyToFling turns what is left into the
        // bounce.
        if (source != NestedScrollSource.UserInput) return performScroll(delta)

        // A finger on the content takes over from a running throw / spring-back, which simply stops where it is.
        stopAnimation()

        val now = System.nanoTime()
        if (lastEventNanos != 0L) {
            val ms = ((now - lastEventNanos) / 1_000_000f).coerceAtLeast(1f)
            pullSpeed = 0.6f * pullSpeed + 0.4f * (hypot(delta.x, delta.y) / ms)
        }
        lastEventNanos = now
        val g = gain()

        var restX = delta.x
        var restY = delta.y
        // Moving back against an existing pull first lets the pull go, and only what is left of the movement scrolls.
        if (offsetX != 0f && restX != 0f && sign(restX) != sign(offsetX)) {
            val next = offsetX + restX * g
            if (sign(next) == sign(offsetX)) {
                offsetX = next
                restX = 0f
            } else {
                restX = next / g
                offsetX = 0f
            }
        }
        if (offsetY != 0f && restY != 0f && sign(restY) != sign(offsetY)) {
            val next = offsetY + restY * g
            if (sign(next) == sign(offsetY)) {
                offsetY = next
                restY = 0f
            } else {
                restY = next / g
                offsetY = 0f
            }
        }

        // The list is asked exactly once, even when there is nothing left to scroll with.
        val consumed = performScroll(Offset(restX, restY))

        // What the list could not take is pulled into the overscroll (rounding noise is not).
        val overX = restX - consumed.x
        val overY = restY - consumed.y
        if (abs(overX) > Noise) offsetX += overX * g
        if (abs(overY) > Noise) offsetY += overY * g
        return delta
    }

    override suspend fun applyToFling(velocity: Velocity, performFling: suspend (Velocity) -> Velocity) {
        val g = gain()
        lastEventNanos = 0L
        pullSpeed = 0.5f
        stopAnimation()

        if (abs(offsetX) > Rest || abs(offsetY) > Rest) {
            // Let go while the content is pulled out: there is nothing to fling, it only springs back, starting with the
            // speed the content has at this moment. The list still gets its (empty) fling so that the scrolling parents
            // see the end of the gesture.
            performFling(Velocity.Zero)
            val big = abs(offsetX) > TickOffsetDp * density || abs(offsetY) > TickOffsetDp * density
            if (big) host?.tick()
            release(
                fromX = offsetX, speedX = if (abs(offsetX) > Rest) velocity.x * g else 0f,
                fromY = offsetY, speedY = if (abs(offsetY) > Rest) velocity.y * g else 0f,
                throwing = false,
            )
            return
        }
        offsetX = 0f
        offsetY = 0f

        // performFling answers with the velocity the list *used*. What it could not use (the fling ran into the end of the
        // list) is what bounces; a fling that fades out inside the list leaves nothing.
        val used = performFling(velocity)
        val leftX = (velocity.x - used.x) * ThrowGain
        val leftY = (velocity.y - used.y) * ThrowGain
        val throwX = abs(leftX) * SpringReturn.PeakPerSpeed > Rest
        val throwY = abs(leftY) * SpringReturn.PeakPerSpeed > Rest
        if (throwX || throwY) {
            if (abs(leftX) > TickSpeed * ThrowGain || abs(leftY) > TickSpeed * ThrowGain) host?.tick()
            release(
                fromX = 0f, speedX = if (throwX) leftX else 0f,
                fromY = 0f, speedY = if (throwY) leftY else 0f,
                throwing = true,
            )
        }
    }

    /** The finger is down: whatever runs stops where it is. */
    fun touchDown() = stopAnimation()

    /** The finger is up. A throw or a spring that was frozen by a touch without a drag carries on (a drag ends in a fling). */
    fun touchUp() {
        if (animation == null && (abs(offsetX) > Rest || abs(offsetY) > Rest)) {
            release(offsetX, 0f, offsetY, 0f, throwing = false)
        }
    }

    private fun stopAnimation() {
        animation?.cancel()
        animation = null
    }

    /**
     * Starts the spring of both axes. An axis with no offset and no speed stays out of it. [throwing] marks the offset as
     * the raw position of a throw out of the end, which is limited softly to [MaxBounceDp] on its way to the screen.
     */
    private fun release(fromX: Float, speedX: Float, fromY: Float, speedY: Float, throwing: Boolean) {
        val scope = host?.scope
        val springX = if (abs(fromX) > Rest || abs(speedX) * SpringReturn.PeakPerSpeed > Rest) SpringReturn(fromX, speedX) else null
        val springY = if (abs(fromY) > Rest || abs(speedY) * SpringReturn.PeakPerSpeed > Rest) SpringReturn(fromY, speedY) else null
        if (scope == null || (springX == null && springY == null)) {
            offsetX = 0f
            offsetY = 0f
            return
        }
        val limit = MaxBounceDp * density
        val job = scope.launch {
            var start = -1L
            try {
                while (true) {
                    val frame = withFrameNanos { it }
                    if (start < 0L) start = frame
                    val t = (frame - start) / 1_000_000_000f
                    val x = axisAt(springX, fromX, t, throwing, limit)
                    val y = axisAt(springY, fromY, t, throwing, limit)
                    if (springX != null) offsetX = if (x.isNaN()) 0f else x
                    if (springY != null) offsetY = if (y.isNaN()) 0f else y
                    if (x.isNaN() && y.isNaN()) break
                }
            } finally {
                // Finished, or the node is gone: never leave the content displaced. A finger that has taken over cancels
                // this job first and keeps the offset where it is (stopAnimation clears [animation] before this runs).
                if (animation === coroutineContext[Job]) {
                    offsetX = 0f
                    offsetY = 0f
                    animation = null
                }
            }
        }
        animation = job
    }

    /** Offset of one axis [t] seconds into its spring, or NaN once it has come to rest (or has no spring). */
    private fun axisAt(spring: SpringReturn?, from: Float, t: Float, throwing: Boolean, limit: Float): Float {
        if (spring == null) return Float.NaN
        val x = spring.position(t)
        // Content that was let go returns the way it came: it never crosses its resting place.
        if (!throwing && x * from <= 0f) return Float.NaN
        if (abs(x) <= Rest && abs(spring.speed(t)) <= RestSpeed) return Float.NaN
        return if (throwing) softLimit(x, limit) else x
    }

    /** Limits a throw softly: linear up to 60 % of [limit], then a smooth approach to it (no corner at the join). */
    private fun softLimit(x: Float, limit: Float): Float {
        val ax = abs(x)
        val knee = 0.6f * limit
        if (ax <= knee) return x
        val room = limit - knee
        return sign(x) * (limit - room * exp(-(ax - knee) / room))
    }

    /** The node is gone: nothing may stay displaced. */
    fun detached() {
        stopAnimation()
        offsetX = 0f
        offsetY = 0f
        lastEventNanos = 0L
        pullSpeed = 0.5f
    }

    private companion object {
        /**
         * The spring gives 0.0214 px of peak per px/s of starting speed; a hard fling at the end throws the content out about
         * 280 px at 6000 px/s of leftover velocity (0.047 px per px/s, measured), so the leftover is scaled by this.
         */
        const val ThrowGain = 0.047f / SpringReturn.PeakPerSpeed

        /** Largest throw of a fling: 107 dp (320 px at 480 dpi). */
        const val MaxBounceDp = 106.7f

        /** Below this (px) the content counts as at rest, and a leftover this small is not worth a bounce. */
        const val Rest = 0.5f

        /** ... and this slow (px/s) as well. */
        const val RestSpeed = 12f

        /** Rounding noise of the list's scroll accounting (px). */
        const val Noise = 0.05f

        /** A fling that runs into the end faster than this (px/s) gets the tick of the edge. */
        const val TickSpeed = 1500f

        /** A pulled-out list that is let go further out than this (dp) gets the tick of the edge. */
        const val TickOffsetDp = 4f
    }
}

private class OverscrollNode(private val effect: IrisOverscrollEffect) :
    Modifier.Node(), LayoutModifierNode, PointerInputModifierNode, CompositionLocalConsumerModifierNode {
    private var touching = false

    /** The scope that lives as long as the node is attached; the springs run in it. */
    val scope get() = if (isAttached) coroutineScope else null

    override fun onAttach() {
        effect.density = requireDensity().density
    }

    override fun onDetach() {
        touching = false
        effect.detached()
    }

    /** The tick ColorOS gives when a fling hits the end of a list and when a pulled-out list is let go. */
    fun tick() {
        if (isAttached) currentValueOf(LocalColorOSHaptics).perform(IrisHaptic.Edge)
    }

    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
        val placeable = measurable.measure(constraints)
        return layout(placeable.width, placeable.height) {
            placeable.placeWithLayer(0, 0) {
                translationX = effect.offsetX
                translationY = effect.offsetY
            }
        }
    }

    // Only watching: the touches are never consumed here.
    override fun onPointerEvent(pointerEvent: PointerEvent, pass: PointerEventPass, bounds: IntSize) {
        if (pass != PointerEventPass.Initial) return
        val changes = pointerEvent.changes
        val pressed = changes.any { it.pressed }
        if (!touching && pressed && changes.any { it.pressed && !it.previousPressed }) {
            touching = true
            effect.touchDown()
        } else if (touching && !pressed) {
            touching = false
            effect.touchUp()
        }
    }

    override fun onCancelPointerInput() {
        if (touching) {
            touching = false
            effect.touchUp()
        }
    }
}
