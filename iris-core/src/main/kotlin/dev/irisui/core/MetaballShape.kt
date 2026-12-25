package dev.irisui.core

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Two bodies side by side that melt into each other like real metaballs: a long pill on the left (a search bar) and a
 * circle on the right (the button that leaves it), as high as the shape is high. [gap] is how far the circle has moved away:
 * at 0 they are one pill; as it grows the circle leaves the pill, the two bodies bulge towards each other, a neck stretches
 * between them and gets thinner and thinner; shortly before [reach] the neck tears, the two tips pull back, and at [reach] they are a plain pill and a circle.
 *
 * The outline is the zero line of a smoothly blended distance field (the smooth union of a pill and a circle), followed
 * point by point and returned as a plain [Path]. That needs no shader and no render effect, so it looks the same on every
 * Android version the kit supports (API 26 and up), is sharp at any size, and can be used with `clip`, `background` and
 * `softShadow` like any other [Shape]. The blend widens with the distance, so the bodies are exact while they are far apart
 * or merged and only deform where they pull on each other.
 *
 * The shape is laid out left to right; the circle always sits at the right edge of the area, the pill shrinks to make room.
 */
@Immutable
class MetaballShape(private val gap: Dp, private val reach: Dp = 24.dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val w = size.width.toDouble()
        val h = size.height.toDouble()
        val r = h / 2.0
        if (r <= 0.0 || w <= 0.0) return Outline.Rectangle(Rect(0f, 0f, size.width, size.height))
        val reachPx = max(with(density) { reach.toPx() }.toDouble(), 1.0)
        // The left body needs room for its own round end.
        val gapPx = with(density) { gap.toPx() }.toDouble().coerceIn(0.0, max(0.0, w - 4.0 * r))
        val cR = w - r

        // p runs from 0 (one pill) to 1 (two bodies, exactly [reach] apart).
        val p = gapPx / reachPx
        if (p >= 1.0) return separate(w, h, r, w - 2.0 * r - gapPx)
        // Distance between the centres. It grows fastest at the start, so the waist shows with the first bit of movement.
        val distance = (2.0 * r + reachPx) * p.pow(0.6)
        if (distance < 0.5) return Outline.Rounded(RoundRect(0f, 0f, w.toFloat(), h.toFloat(), CornerRadius(r.toFloat())))
        val cL = max(cR - distance, r)
        val fallback = { separate(w, h, r, w - 2.0 * r - gapPx) }

        if (p < Tear) {
            // The blend width follows from how thick the neck should be, so the neck thins evenly instead of
            // collapsing all at once just before it tears.
            val u = p / Tear
            val neck = max(r * (1.0 - u * u), MinNeck)
            val field = Field(r, cL, cR, max(4.0 * (hypot(distance / 2.0, neck) - r), 0.0))
            val upper = field.traceUpperHalf(0.0, w) ?: return fallback()
            return Outline.Generic(Path().apply { addBody(upper, h) })
        }
        // Torn: each body keeps a tip that points at the other one and pulls back until both are round again.
        val atTear = 4.0 * max((2.0 * r + reachPx) * Tear.pow(0.6) / 2.0 - r, 0.0)
        val rest = (1.0 - p) / (1.0 - Tear)
        val field = Field(r, cL, cR, atTear * rest * rest * 0.98)
        val left = field.traceUpperHalf(0.0, null) ?: return fallback()
        val tip = field.leftEdge((cL + cR) / 2.0, cR) ?: return fallback()
        val right = field.traceUpperHalf(tip, w) ?: return fallback()
        return Outline.Generic(Path().apply { addBody(left, h); addBody(right, h) })
    }

    /** Adds the closed outline made of an upper half (x, y pairs, left to right) and its mirror image. */
    private fun Path.addBody(upper: DoubleArray, h: Double) {
        moveTo(upper[0].toFloat(), upper[1].toFloat())
        var i = 2
        while (i < upper.size) {
            lineTo(upper[i].toFloat(), upper[i + 1].toFloat())
            i += 2
        }
        i = upper.size - 2
        while (i >= 0) {
            lineTo(upper[i].toFloat(), (h - upper[i + 1]).toFloat())
            i -= 2
        }
        close()
    }

    /** Two bodies that do not touch: the pill ending at [leftEnd] and the circle at the right edge. */
    private fun separate(w: Double, h: Double, r: Double, leftEnd: Double): Outline {
        val path = Path().apply {
            addRoundRect(RoundRect(0f, 0f, leftEnd.toFloat(), h.toFloat(), CornerRadius(r.toFloat())))
            addOval(Rect((w - 2.0 * r).toFloat(), 0f, w.toFloat(), h.toFloat()))
        }
        return Outline.Generic(path)
    }

    override fun equals(other: Any?): Boolean = other is MetaballShape && gap == other.gap && reach == other.reach

    override fun hashCode(): Int = 31 * gap.hashCode() + reach.hashCode()

    /**
     * Distance field of the pill (a segment from the left cap centre to [cL], radius [r]) and the circle (centre [cR]),
     * blended with a polynomial smooth minimum of width [k] and cut off at the top and bottom of the area so the blend can
     * never swell past the box.
     */
    private class Field(val r: Double, val cL: Double, val cR: Double, val k: Double) {
        fun value(x: Double, y: Double): Double {
            val ax = min(max(x, r), cL)
            val a = hypot(x - ax, y - r) - r
            val b = hypot(x - cR, y - r) - r
            val blended = if (k < 0.01) {
                min(a, b)
            } else {
                val h = max(k - abs(a - b), 0.0) / k
                min(a, b) - h * h * k / 4.0
            }
            return max(blended, abs(y - r) - r)
        }

        private fun gradient(x: Double, y: Double, out: DoubleArray) {
            val e = 0.25
            out[0] = (value(x + e, y) - value(x - e, y)) / (2.0 * e)
            out[1] = (value(x, y + e) - value(x, y - e)) / (2.0 * e)
        }

        /** Where the body around [inside] begins on the middle line, searching from [outside] (a point in no body). */
        fun leftEdge(outside: Double, inside: Double): Double? {
            if (value(outside, r) <= 0.0 || value(inside, r) >= 0.0) return null
            var a = outside
            var b = inside
            repeat(40) {
                val m = (a + b) / 2.0
                if (value(m, r) > 0.0) a = m else b = m
            }
            return b
        }

        /**
         * Follows the zero line from its point ([start], middle), up and over until it is back on the middle line, in steps of
         * 1.5 px (x, y pairs; the lower half is the mirror image). Null if the line cannot be followed or does not end at
         * [end] (null: anywhere), which the caller answers with two plain bodies.
         */
        fun traceUpperHalf(start: Double, end: Double?): DoubleArray? {
            val points = ArrayList<Double>(1024)
            var x = start
            var y = r
            points.add(x)
            points.add(y)
            val g = DoubleArray(2)
            for (i in 0 until MaxSteps) {
                gradient(x, y, g)
                val n = hypot(g[0], g[1])
                if (n < 1e-9) return null
                // Along the line, with the inside on the right: up on the left side, then over the top to the right.
                var nx = x + -g[1] / n * Step
                var ny = y + g[0] / n * Step
                for (j in 0 until 3) {
                    gradient(nx, ny, g)
                    val nn = g[0] * g[0] + g[1] * g[1]
                    if (nn < 1e-12) return null
                    val d = value(nx, ny)
                    nx -= d * g[0] / nn
                    ny -= d * g[1] / nn
                }
                if (ny >= r && i > 4) {
                    val f = (r - y) / (ny - y)
                    val endX = x + (nx - x) * f
                    if (end != null && abs(endX - end) > 2.0) return null
                    points.add(endX)
                    points.add(r)
                    return points.toDoubleArray()
                }
                x = nx
                y = ny
                points.add(x)
                points.add(y)
                if (end != null && x > end + 3.0) return null
            }
            return null
        }
    }

    private companion object {
        const val Step = 1.5

        /** Share of the reach at which the neck tears; the rest is the tips pulling back. */
        const val Tear = 0.72
        const val MinNeck = 2.0
        const val MaxSteps = 6000
    }
}
