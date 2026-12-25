package dev.irisui.effects

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.unit.dp
import kotlin.math.pow

/** How many strokes of growing width add up to the soft edge. */
private const val RimLayers = 4

/**
 * The lit edge of a ColorOS button: a soft light along the bottom edge and a fainter one along the top, nothing at the
 * sides. It fades inwards without a second line and is equally thick on every size of button. Put it after `clip(shape)` and `background(...)`; the clip keeps the
 * outer half of the strokes away. [strength] is the opacity at the very bottom edge.
 */
fun Modifier.buttonRim(shape: Shape, strength: Float = 0.28f): Modifier = this.drawWithCache {
    val outline = shape.createOutline(size, layoutDirection, this)
    // Every layer gets the same share, so together they reach the wanted strength at the edge.
    fun share(peak: Float) = 1f - (1f - peak.coerceIn(0f, 0.99f)).pow(1f / RimLayers)
    val bottom = Color.White.copy(alpha = share(strength))
    val top = Color.White.copy(alpha = share(strength * 0.6f))
    // How far the light reaches down from the top and up from the bottom: the same on every button, however big.
    val reach = (15.dp.toPx() / size.height).coerceAtMost(0.5f)
    val light = Brush.verticalGradient(
        0f to top,
        reach * 0.4f to top.copy(alpha = top.alpha * 0.45f),
        reach to Color.Transparent,
        1f - reach to Color.Transparent,
        1f - reach * 0.4f to bottom.copy(alpha = bottom.alpha * 0.45f),
        1f to bottom,
        startY = 0f,
        endY = size.height,
    )
    val strokes = List(RimLayers) { Stroke(width = (it + 1) * 1.2.dp.toPx()) }
    // Stroking the pill path several times is expensive, so it is painted once into a layer of its own that every
    // following frame only copies. Without this a page full of buttons stutters while it scrolls.
    val cached = obtainGraphicsLayer()
    cached.compositingStrategy = CompositingStrategy.Offscreen
    cached.record { strokes.forEach { drawOutline(outline, light, style = it) } }
    onDrawBehind { drawLayer(cached) }
}
