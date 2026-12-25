package dev.irisui.effects

import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalView
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * The coasting of a ColorOS list after the finger has let go. The platform fling of Compose is a spline that glides far
 * and long; ColorOS lists stop sooner and softer, and the distance does not grow in proportion to the speed.
 *
 * It is planned in two passes, then played back along a fixed curve ([FlingPlan]):
 *
 *  1. A friction decay is stepped frame by frame until a frame moves less than 0.2 to 0.35 px (or the speed is under
 *     5 px/s). That gives a raw distance and duration, which are then shortened for fast flings and lengthened for slow
 *     ones.
 *  2. The position over time is `distance * f(t / duration)`, where `f` is the response of an overdamped second-order
 *     system whose initial slope follows the speed. The place where it stops is found by stepping that curve the same
 *     way as in the first pass.
 *
 * Running into the end of the list stops the coasting on that frame and returns the speed that is left, so the overscroll
 * ([IrisOverscrollFactory]) can throw the content out with it.
 */
@Composable
fun rememberIrisFlingBehavior(): FlingBehavior {
    val view = LocalView.current
    val refresh = view.display?.refreshRate?.takeIf { it.isFinite() && it >= 30f } ?: 60f
    return remember(refresh) { IrisFlingBehavior(refresh) }
}

internal class IrisFlingBehavior(private val refreshHz: Float) : FlingBehavior {
    override suspend fun ScrollScope.performFling(initialVelocity: Float): Float {
        val plan = FlingPlan(initialVelocity.toInt(), 1f / refreshHz)
        if (!plan.moving) return 0f
        var shown = 0
        var place = 0.0
        var speed = plan.startSpeed
        var firstNanos = -1L
        while (true) {
            val frame = withFrameNanos { it }
            if (firstNanos < 0L) firstNanos = frame
            // A coasting that has become this slow ends.
            if (abs(speed) <= 20f) return 0f
            val state = plan.at((frame - firstNanos) / 1_000_000f, place)
            place = state.position
            speed = state.speed
            val target = place.roundToInt()
            val step = (target - shown).toFloat()
            shown = target
            val taken = scrollBy(step)
            if (abs(step - taken) > 0.5f) return speed
            if (state.done) return 0f
        }
    }
}

/** One planned fling of [initialSpeed] px/s (signed): distance, duration, stopping place and the curve in between. */
internal class FlingPlan(initialSpeed: Int, private val frame: Float) {
    class State(val position: Double, val speed: Float, val done: Boolean)

    val moving: Boolean
    val startSpeed: Float = initialSpeed.toFloat()

    private val distance: Float
    private val durationMs: Float
    private val stopPlace: Int
    private val slope = min(abs(initialSpeed.toDouble()), 20000.0) / 15000.0

    // Overdamped response with natural frequency sqrt(40) and damping ratio 1.15.
    private val omega = sqrt(40.0)
    private val zeta = 1.15
    private val damped = sqrt(zeta * zeta - 1.0) * omega
    private val slow = zeta - zeta * omega
    private val fast = -(zeta + zeta * omega)
    private val total: Double

    init {
        total = rawResponse(1.0).let { if (it != 0.0 && !it.isNaN()) it else 1.0 }
        val mag = abs(initialSpeed).toFloat()
        val perFrame = when {
            mag <= 5000f -> 0.2
            mag <= 8000f -> 0.3
            else -> 0.35
        }
        val friction = if (mag < 10000f) 2.5 else 1.6
        val decay = exp(-friction * frame)
        var speed = initialSpeed.toDouble()
        var travelled = 0.0
        var frames = 1
        do {
            val step = speed * (1.0 - decay) / friction
            travelled += step
            speed *= decay
            frames++
        } while (abs(speed) >= 5.0 && abs(step) >= perFrame)
        distance = (travelled.toInt() * distanceFactor(mag)).toInt().toFloat()
        durationMs = ((frame * frames * 1000f).toInt() * durationFactor(mag)).toInt().toFloat()
        if (durationMs <= 0f) {
            moving = false
            stopPlace = 0
        } else {
            // Where the curve itself comes to rest: stepped frame by frame like the first pass.
            var count = 1
            var place = 0.0
            var last = 0.0
            var current: Double
            var moved: Double
            do {
                val u = (frame * count * 1000f / durationMs).toDouble()
                place = distance * response(u)
                current = speedAt(u)
                moved = abs(place - last)
                last = place
                count++
            } while (abs(current) >= 5.0 && moved >= perFrame)
            stopPlace = place.toInt()
            moving = abs(initialSpeed) > 20
        }
    }

    /** Position and speed [ms] milliseconds after the lift-off, given the [previous] position of the frame before. */
    fun at(ms: Float, previous: Double): State {
        val u = (ms / durationMs).toDouble()
        val place = distance * response(u)
        val speed = speedAt(u).toFloat()
        return when {
            (place - stopPlace) * (previous - stopPlace) <= 0.0 -> State(stopPlace.toDouble(), speed, true)
            abs(speed) < 5f -> State(place, speed, true)
            else -> State(place, speed, false)
        }
    }

    private fun rawResponse(u: Double): Double {
        val t = u.coerceAtLeast(0.0)
        val a = exp(slow * t)
        val b = exp(fast * t)
        val sinh = (a - b) / 2.0
        val cosh = (a + b) / 2.0
        return 1.0 - (sinh * (omega * zeta - slope) + cosh * damped) / damped
    }

    private fun response(u: Double): Double = rawResponse(u) / total

    /** Speed in px/s at unit time [u]. Not exactly the derivative of [response]; the playback and the stopping rule use this. */
    private fun speedAt(u: Double): Double {
        val t = u.coerceAtLeast(0.0)
        val a = exp(slow * t)
        val b = exp(fast * t)
        val sinh = (a - b) / 2.0
        val cosh = (a + b) / 2.0
        val k = slope * zeta * omega + damped * damped - zeta * zeta * omega * omega
        val unit = abs((cosh * ((zeta * omega - slope) - omega * damped) * zeta + sinh * k) / damped)
        return unit * distance / durationMs * 1000.0
    }

    private fun distanceFactor(speed: Float): Float = when {
        speed <= 2000f -> 1f
        speed <= 6000f -> 1f - (speed - 2000f) / 4000f * 0.2f
        speed <= 10000f -> 0.8f
        speed <= 20000f -> 0.8f - (speed - 10000f) / 10000f * 0.4f
        else -> 0.4f
    }

    private fun durationFactor(speed: Float): Float = when {
        speed <= 2000f -> 1.3f
        speed <= 6000f -> 1.3f - (speed - 2000f) / 4000f * 0.5f
        speed <= 10000f -> 0.8f
        speed <= 20000f -> 0.8f - (speed - 10000f) / 10000f * 0.3f
        else -> 0.5f
    }
}
