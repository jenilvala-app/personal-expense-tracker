package dev.irisui.inputs

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.irisui.core.IrisText
import dev.irisui.core.IrisTheme
import dev.irisui.effects.IrisHaptic
import dev.irisui.effects.LocalColorOSHaptics
import dev.irisui.effects.TouchMotionMath
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToInt

private fun response(seconds: Float) = (2.0 * PI / seconds).let { (it * it).toFloat() }

/**
 * Progress bar of a ColorOS player: the elapsed time, a thin rail and the remaining time in one line. While [playing] a cone
 * of light in [color] trails behind the current position, widening and fading the further back it is, and the end of the
 * filled part glows white. The rail gets a little thicker while it is touched; a tap slides to the spot, a drag follows the
 * finger (with a tick every 5 %) and takes the whole line, times included, a little with it. It needs no shader and works from Android 8.
 *
 * [progress] is the played part (0..1), [onSeek] is called with the wanted position while the user touches the bar,
 * [onSeekFinished] when the finger is lifted. The texts are optional; give them in the form you want ("1:24", "-2:11").
 */
@Composable
fun IrisMusicProgress(
    progress: Float,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
    onSeekFinished: () -> Unit = {},
    playing: Boolean = true,
    enabled: Boolean = true,
    elapsed: String? = null,
    remaining: String? = null,
    color: Color = IrisTheme.colors.accent,
    /** Colour of the times and, faintly, of the rail: set it to what reads well on the surface behind the bar. */
    contentColor: Color = IrisTheme.colors.content,
) {
    val haptics = LocalColorOSHaptics.current
    val scope = rememberCoroutineScope()
    val currentOnSeek by rememberUpdatedState(onSeek)
    val currentFinished by rememberUpdatedState(onSeekFinished)
    val shown = remember { Animatable(progress.coerceIn(0f, 1f)) }
    // The whole player line, times included, follows the finger with the rubber band of the other draggable elements.
    val pullX = remember { Animatable(0f) }
    val pullY = remember { Animatable(0f) }
    var pressed by remember { mutableStateOf(false) }
    var dragging by remember { mutableStateOf(false) }
    var lastTick by remember { mutableFloatStateOf(-1f) }

    // Normal playback moves the bar by tiny steps: it just follows. A jump (a tap, another song) slides there.
    LaunchedEffect(progress, dragging) {
        if (dragging) return@LaunchedEffect
        val target = progress.coerceIn(0f, 1f)
        if (abs(target - shown.value) > 0.02f) {
            shown.animateTo(target, spring(dampingRatio = 1f, stiffness = response(0.3f), visibilityThreshold = 0.0005f))
        } else {
            shown.snapTo(target)
        }
    }

    val swell by animateFloatAsState(if (pressed && enabled) 1f else 0f, spring(1f, response(0.5f)), label = "musicSwell")
    // How much of the light is there, and how far it has changed into the short one of a drag.
    val light by animateFloatAsState(if (playing && enabled) 1f else 0f, spring(1f, response(0.6f)), label = "musicLight")
    val held by animateFloatAsState(if (dragging) 1f else 0f, spring(1f, response(0.4f)), label = "musicHeld")
    val shine by animateFloatAsState(if ((playing || dragging) && enabled) 1f else 0f, spring(1f, response(0.5f)), label = "musicShine")

    val track = contentColor.copy(alpha = 0.16f)
    val timeColor = contentColor.copy(alpha = 0.62f)
    val timeStyle = IrisTheme.typography.caption.copy(fontFeatureSettings = "tnum")
    Row(
        modifier
            .fillMaxWidth()
            .graphicsLayer {
                translationX = pullX.value
                translationY = pullY.value
            },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (elapsed != null) IrisText(elapsed, style = timeStyle, color = timeColor)
        Canvas(
            Modifier
                .weight(1f)
                .height(40.dp)
                .semantics {
                    progressBarRangeInfo = ProgressBarRangeInfo(shown.value, 0f..1f)
                    setProgress { value ->
                        if (!enabled) false else {
                            currentOnSeek(value.coerceIn(0f, 1f))
                            true
                        }
                    }
                }
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        fun valueAt(x: Float) = (x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        pressed = true
                        lastTick = -1f
                        val slop = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
                        if (slop == null) {
                            // No horizontal drag: a tap, or a vertical scroll that took the gesture away (then the finger is still down).
                            val last = currentEvent.changes.firstOrNull { it.id == down.id }
                            if (last != null && !last.pressed && !last.isConsumed) {
                                haptics.perform(IrisHaptic.Tap)
                                currentOnSeek(valueAt(down.position.x))
                                currentFinished()
                            }
                        } else {
                            dragging = true
                            fun follow(position: Offset) {
                                // The line itself has moved by the pull, which is taken out again to find the finger.
                                val x = position.x + pullX.value
                                val v = valueAt(x)
                                val tick = floor(v * 20f)
                                if (tick != lastTick) {
                                    if (lastTick >= 0f) haptics.perform(IrisHaptic.SliderStep)
                                    lastTick = tick
                                }
                                // Catches up with the finger on a very quick spring instead of jumping to it.
                                scope.launch { shown.animateTo(v, spring(1f, response(0.15f), visibilityThreshold = 0.0005f)) }
                                val toX = TouchMotionMath.translation(x - down.position.x, density)
                                val toY = TouchMotionMath.translation(position.y + pullY.value - down.position.y, density)
                                val chase = spring<Float>(dampingRatio = 0.85f, stiffness = response(0.15f))
                                scope.launch { pullX.animateTo(toX, chase) }
                                scope.launch { pullY.animateTo(toY, chase) }
                                currentOnSeek(v)
                            }
                            follow(slop.position)
                            horizontalDrag(slop.id) { change ->
                                change.consume()
                                follow(change.position)
                            }
                            dragging = false
                            // Springs back past its place and settles.
                            val back = spring<Float>(dampingRatio = 0.52f, stiffness = response(0.42f))
                            scope.launch { pullX.animateTo(0f, back) }
                            scope.launch { pullY.animateTo(0f, back) }
                            currentFinished()
                        }
                        pressed = false
                    }
                },
        ) {
            val h = 4.dp.toPx() + 2.dp.toPx() * swell
            val cy = size.height / 2f
            val p = shown.value.coerceIn(0f, 1f)
            val head = size.width * p
            drawRoundRect(track, Offset(0f, cy - h / 2f), Size(size.width, h), CornerRadius(h / 2f))
            if (head > 0f) {
                val rail = Path().apply { addRoundRect(RoundRect(0f, cy - h / 2f, size.width, cy + h / 2f, CornerRadius(h / 2f))) }
                clipPath(rail) {
                    drawRoundRect(color, Offset(0f, cy - h / 2f), Size(head.coerceAtLeast(h), h), CornerRadius(h / 2f))
                    // The white shine at the end of the filled part: the last fifth while playing, a tenth while dragging.
                    val length = size.width * minOf(p, 0.2f - 0.1f * held)
                    if (length > 1f && shine > 0.01f) {
                        drawRoundRect(
                            Brush.horizontalGradient(listOf(Color.Transparent, Color.White), head - length, head),
                            Offset(head - length, cy - h / 2f),
                            Size(length, h),
                            CornerRadius(h / 2f),
                            alpha = shine,
                        )
                    }
                }
                // Near the start there is not much room behind the head yet, so the light comes up gradually.
                val room = (p / 0.2f).coerceIn(0f, 1f)
                val strength = light * room * room * (3f - 2f * room)
                lightCone(color, Offset(head, cy), PlayingCone, strength * (1f - held))
                lightCone(color, Offset(head, cy), DraggingCone, strength * held)
            }
        }
        if (remaining != null) IrisText(remaining, style = timeStyle, color = timeColor)
    }
}

/**
 * The shape of the light behind the head, computed pixel by pixel into a small picture that is then drawn stretched and
 * tinted. That gives a perfectly smooth gradient on every Android version, without a shader. The head is in the middle of
 * the right edge; the picture is [length] x [ConeHeight] dp.
 *
 * [atHead] is the half width of the cone at the head and [opening] how much it widens per dp towards the start,
 * [falloff] shapes how it dies out along its length.
 */
private class LightCone(val length: Float, private val atHead: Float, private val opening: Float, private val falloff: Float) {
    val image: ImageBitmap by lazy {
        val w = 256
        val h = 160
        val pixels = IntArray(w * h)
        val noise = java.util.Random(7)
        for (y in 0 until h) {
            val v = abs((y + 0.5f) / h - 0.5f) * ConeHeight
            for (x in 0 until w) {
                val d = (1f - (x + 0.5f) / w) * length
                val width = atHead + opening * d
                val across = exp(-(v / width) * (v / width))
                val t = d / length
                val along = (1f - t.pow(falloff)).coerceAtLeast(0f) * exp(-2f * d / 167f)
                val start = (d / 5f).coerceIn(0f, 1f)
                // A wide faint haze around the bright core, gone before the upper and lower border.
                val haze = 0.22f * exp(-(v / (width * 2.4f)) * (v / (width * 2.4f)))
                val border = ((ConeHeight / 2f - v) / 10f).coerceIn(0f, 1f)
                val light = ((across * 1.5f + haze) * along * start * start * (3f - 2f * start) * border).coerceIn(0f, 1f)
                // A trace of noise hides the steps between the 256 shades.
                val alpha = (light * 255f + noise.nextFloat() - 0.5f).toInt().coerceIn(0, 255)
                pixels[y * w + x] = (alpha shl 24) or 0xFFFFFF
            }
        }
        Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888).asImageBitmap()
    }
}

private const val ConeHeight = 90f

/** The long cone of playback and the short even one of a drag. */
private val PlayingCone = LightCone(length = 110f, atHead = 2f, opening = 0.19f, falloff = 0.6f)
private val DraggingCone = LightCone(length = 38f, atHead = 2.8f, opening = 0f, falloff = 2f)

private fun DrawScope.lightCone(color: Color, head: Offset, cone: LightCone, strength: Float) {
    if (strength <= 0.01f) return
    val width = cone.length.dp.toPx()
    val height = ConeHeight.dp.toPx()
    drawImage(
        image = cone.image,
        dstOffset = IntOffset((head.x - width).roundToInt(), (head.y - height / 2f).roundToInt()),
        dstSize = IntSize(width.roundToInt(), height.roundToInt()),
        alpha = strength.coerceIn(0f, 1f),
        colorFilter = ColorFilter.tint(color),
        blendMode = BlendMode.Screen,
        filterQuality = FilterQuality.Medium,
    )
}
