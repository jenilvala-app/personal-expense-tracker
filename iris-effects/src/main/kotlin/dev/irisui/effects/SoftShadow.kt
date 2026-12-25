package dev.irisui.effects

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.ceil

/**
 * A soft drop shadow that looks the same on every Android version from 26 on. It needs no shader, no blur effect and no
 * system elevation: the shadow is the outline of [shape] drawn again and again, each time a little bigger and a little
 * fainter, so that the layers add up to a smooth fall-off. It starts inside the outline (up to half of [blur]) and ends
 * [blur] outside it, so a shadow that is moved by [offsetY] stays soft and never shows as a second copy of the element.
 * A dark shadow cannot be seen on a black background: in a dark theme it needs a lighter surface under it and more alpha.
 *
 * The shadow sits behind the element. With [cutOut] (the default) the area under the element is left free, so that the
 * shadow does not darken a translucent surface such as glass; turn it off for opaque elements to save the clip.
 * Give the parent some room and do not clip it, the shadow is drawn outside the bounds.
 *
 * It follows any [Shape], also the pill and the metaball shape: corners get round, thin necks keep their width.
 */
fun Modifier.softShadow(
    shape: Shape,
    blur: Dp = 20.dp,
    color: Color = Color.Black.copy(alpha = 0.22f),
    offsetY: Dp = 6.dp,
    offsetX: Dp = 0.dp,
    spread: Dp = 0.dp,
    cutOut: Boolean = true,
): Modifier = this.drawWithCache {
    val outline = shape.createOutline(size, layoutDirection, this)
    val blurPx = blur.toPx().coerceAtLeast(1f)
    val spreadPx = spread.toPx()
    val offset = Offset(offsetX.toPx(), offsetY.toPx())
    val cutPath = if (cutOut) Path().apply { addOutline(outline) } else null
    val layerPath = Path()
    // One layer for about every dp of fall-off, so that there are no visible steps.
    // How far inside the outline the fall-off starts; limited so that thin elements keep a core.
    val inner = minOf(blurPx / 2f, size.minDimension * 0.4f)
    val range = inner + blurPx
    val layers = ceil(range / 1.dp.toPx()).toInt().coerceIn(6, 56)
    val alphas = layerAlphas(color.alpha, layers)

    onDrawBehind {
        fun draw(grow: Float, alpha: Float) {
            if (alpha <= 0f) return
            val c = color.copy(alpha = alpha)
            when (outline) {
                is Outline.Generic -> {
                    translateAndDraw(outline.path, offset, c, grow, size)
                }
                is Outline.Rounded -> {
                    val r = outline.roundRect
                    val g = RoundRect(
                        r.left - grow + offset.x, r.top - grow + offset.y, r.right + grow + offset.x, r.bottom + grow + offset.y,
                        CornerRadius((r.topLeftCornerRadius.x + grow).coerceAtLeast(0f), (r.topLeftCornerRadius.y + grow).coerceAtLeast(0f)),
                        CornerRadius((r.topRightCornerRadius.x + grow).coerceAtLeast(0f), (r.topRightCornerRadius.y + grow).coerceAtLeast(0f)),
                        CornerRadius((r.bottomRightCornerRadius.x + grow).coerceAtLeast(0f), (r.bottomRightCornerRadius.y + grow).coerceAtLeast(0f)),
                        CornerRadius((r.bottomLeftCornerRadius.x + grow).coerceAtLeast(0f), (r.bottomLeftCornerRadius.y + grow).coerceAtLeast(0f)),
                    )
                    layerPath.rewind()
                    layerPath.addRoundRect(g)
                    drawPath(layerPath, c)
                }
                is Outline.Rectangle -> {
                    val r = outline.rect
                    val g = RoundRect(
                        r.left - grow + offset.x, r.top - grow + offset.y, r.right + grow + offset.x, r.bottom + grow + offset.y,
                        CornerRadius(grow.coerceAtLeast(0f)),
                    )
                    layerPath.rewind()
                    layerPath.addRoundRect(g)
                    drawPath(layerPath, c)
                }
            }
        }

        fun paintLayers() {
            // Outermost first: every layer lies over the bigger, fainter ones.
            for (k in layers downTo 0) draw(spreadPx - inner + range * k / layers, alphas[k])
        }
        if (cutPath != null) clipPath(cutPath, ClipOp.Difference) { paintLayers() } else paintLayers()
    }
}

/**
 * Opacity of every layer, index 0 being the core (the outline itself) and `layers` the outermost. The layers lie on top of each
 * other, so what is seen in the band of layer k is `1 - prod(1 - a_j)` for all j >= k: this is solved from the outside in so that
 * the total follows `peak * (1 - smoothstep(distance / blur))`.
 */
internal fun layerAlphas(peak: Float, layers: Int): FloatArray {
    val a = FloatArray(layers + 1)
    fun target(k: Int): Float {
        if (k > layers) return 0f
        if (k == 0) return peak
        val t = (k - 0.5f) / layers
        val s = t * t * (3f - 2f * t)
        return peak * (1f - s)
    }
    for (k in layers downTo 0) {
        val inner = 1f - target(k)
        val outer = 1f - target(k + 1)
        a[k] = if (outer <= 0f) 0f else (1f - inner / outer).coerceIn(0f, 1f)
    }
    return a
}

private fun DrawScope.translateAndDraw(path: Path, offset: Offset, color: Color, grow: Float, size: Size) {
    withTransform({ translate(offset.x, offset.y) }) {
        if (grow < 0f) {
            // A path cannot be inset, so it is scaled down around the middle instead.
            val sx = ((size.width + 2f * grow) / size.width).coerceAtLeast(0f)
            val sy = ((size.height + 2f * grow) / size.height).coerceAtLeast(0f)
            withTransform({ scale(sx, sy, size.center) }) { drawPath(path, color) }
        } else {
            drawPath(path, color)
            // Only the half of the stroke outside the path, or the inside would be painted twice.
            if (grow > 0f) clipPath(path, ClipOp.Difference) {
                drawPath(path, color, style = Stroke(width = grow * 2f, join = StrokeJoin.Round))
            }
        }
    }
}
