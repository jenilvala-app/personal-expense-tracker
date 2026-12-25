package dev.irisui.effects

import android.graphics.BlurMaskFilter
import android.graphics.Paint
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.ceil
import kotlinx.coroutines.launch

/**
 * The always-on colored light that sits under ColorOS buttons (round plus button, primary
 * button, glass icon buttons). Drawn behind the element, so give the parent some room and do
 * not clip it. [intensity] is read while drawing, so animating it never recomposes.
 *
 * It is a colored shadow of the button: its lower half, pulled in at the ends, moved down and blurred. So it is strongest
 * right under the lower edge, thins out towards both ends and does not show above the button. [spread] is how far it
 * fades out, [offsetY] moves it further down.
 */
fun Modifier.persistentGlow(
    color: Color,
    spread: Dp = 26.dp,
    offsetY: Dp = 8.dp,
    alpha: Float = 0.6f,
    intensity: () -> Float = { 1f },
    /** Half width of the light; by default it is a little narrower than the element. */
    halfWidth: Dp? = null,
): Modifier = this.drawWithCache {
    val spreadPx = spread.toPx()
    val blur = (spreadPx * 0.62f).coerceAtLeast(1f)
    // Pulled in at the ends, so the light is gone before the button is and never forms corners under it.
    val half = halfWidth?.toPx() ?: (size.width / 2f - minOf(size.width * 0.12f, spreadPx * 1.1f))
    val left = size.width / 2f - half
    val right = size.width / 2f + half
    // Only the lower half of the button casts it; the upper edge stays hidden behind the button.
    val top = size.height * 0.5f
    val bottom = size.height + offsetY.toPx() * 0.7f
    val round = (bottom - top) / 2f
    // A real Gaussian blur; the hardware canvas can do that from Android 9 on.
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { maskFilter = BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL) }
    onDrawBehind {
        val strength = (alpha * intensity()).coerceIn(0f, 1f)
        if (strength <= 0f || spreadPx < 1f) return@onDrawBehind
        if (Build.VERSION.SDK_INT >= 28) {
            paint.color = color.copy(alpha = strength).toArgb()
            drawIntoCanvas { it.nativeCanvas.drawRoundRect(left, top, right, bottom, round, round, paint) }
        } else {
            // Older versions: rings from inside to outside that add up to about the same fall-off.
            val inner = minOf(blur, round * 0.9f)
            val range = inner + blur * 1.2f
            val layers = ceil(range / 1.dp.toPx()).toInt().coerceIn(6, 32)
            val alphas = layerAlphas(strength, layers)
            for (k in layers downTo 0) {
                val grow = range * k / layers - inner
                val width = right - left + 2f * grow
                val height = bottom - top + 2f * grow
                if (width <= 0f || height <= 0f || alphas[k] <= 0f) continue
                drawRoundRect(
                    color = color.copy(alpha = alphas[k]),
                    topLeft = Offset(left - grow, top - grow),
                    size = Size(width, height),
                    cornerRadius = CornerRadius(minOf(width, height) / 2f),
                )
            }
        }
    }
}

/**
 * Soft light that follows the finger inside the element while it is touched and fades out
 * after release. Apply `clip(shape)` before this modifier so the light stays inside the shape.
 * It only observes touches; it never consumes them.
 *
 * The light is always white, as in ColorOS: it raises contrast and saturation of what is under the finger (an overlay
 * blend, from Android 10 on) and adds a little white on top, so that it also shows on black. The default [strength] and
 * [radius] are those of the Clock bottom pill. Below Android 10 it is plain white.
 */
@Composable
fun Modifier.touchGlow(
    strength: Float = 0.135f,
    radius: Dp = 140.dp,
    enabled: Boolean = true,
): Modifier {
    val alpha = remember { Animatable(0f) }
    var position by remember { mutableStateOf(Offset.Unspecified) }
    val scope = rememberCoroutineScope()
    if (!enabled) return this
    return this
        .pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull() ?: continue
                    if (change.pressed) {
                        position = change.position
                        if (alpha.targetValue != 1f) scope.launch { alpha.animateTo(1f, tween(110)) }
                    } else if (alpha.targetValue != 0f) {
                        scope.launch { alpha.animateTo(0f, tween(480)) }
                    }
                }
            }
        }
        .drawWithContent {
            drawContent()
            val a = alpha.value
            if (a > 0f && position != Offset.Unspecified) {
                val r = radius.toPx()
                // Gaussian-like falloff (sigma = 0.56 radius), as measured on the Clock pill.
                fun light(peak: Float, mode: BlendMode) = drawCircle(
                    brush = Brush.radialGradient(
                        0f to Color.White.copy(alpha = peak),
                        0.25f to Color.White.copy(alpha = peak * 0.815f),
                        0.5f to Color.White.copy(alpha = peak * 0.45f),
                        0.7f to Color.White.copy(alpha = peak * 0.21f),
                        1f to Color.Transparent,
                        center = position,
                        radius = r,
                    ),
                    radius = r,
                    center = position,
                    blendMode = mode,
                )
                if (Build.VERSION.SDK_INT >= 29) {
                    light((strength * 2.4f * a).coerceAtMost(1f), BlendMode.Overlay)
                    light(strength * 0.5f * a, BlendMode.SrcOver)
                } else {
                    light(strength * a, BlendMode.SrcOver)
                }
            }
        }
}
