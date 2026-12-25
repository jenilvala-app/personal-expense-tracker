package dev.irisui.effects

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.irisui.core.IrisTheme
import kotlinx.coroutines.launch

/**
 * A column whose items can be re-ordered by dragging their [handle]. Items shift out of the way
 * with springs, the dragged item lifts and follows the finger, and it settles into its slot on release.
 */
@Composable
fun <T> ReorderableColumn(
    items: List<T>,
    key: (T) -> Any,
    onMove: (from: Int, to: Int) -> Unit,
    modifier: Modifier = Modifier,
    itemContent: @Composable (item: T, isDragging: Boolean, handle: Modifier) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val haptics = LocalColorOSHaptics.current
    val motion = IrisTheme.motion
    val heights = remember { mutableStateMapOf<Any, Int>() }
    val shifts = remember { mutableMapOf<Any, Animatable<Float, AnimationVector1D>>() }
    val dragOffset = remember { Animatable(0f) }
    var draggingIndex by remember { mutableIntStateOf(-1) }
    var targetIndex by remember { mutableIntStateOf(-1) }
    var rawOffset by remember { mutableFloatStateOf(0f) }
    // True while the finger holds an item; after the release it still glides into its slot but no longer looks held.
    var held by remember { mutableStateOf(false) }
    val currentItems by rememberUpdatedState(items)
    val currentOnMove by rememberUpdatedState(onMove)
    val currentKey by rememberUpdatedState(key)

    fun heightAt(i: Int): Int = heights[currentKey(currentItems[i])] ?: 0
    fun shiftOf(k: Any) = shifts.getOrPut(k) { Animatable(0f) }

    fun computeTarget(offset: Float): Int {
        val list = currentItems
        val d = draggingIndex
        if (d !in list.indices) return d
        val tops = FloatArray(list.size)
        var top = 0f
        for (i in list.indices) {
            tops[i] = top
            top += heightAt(i)
        }
        val center = tops[d] + heightAt(d) / 2f + offset
        if (center < 0f) return 0
        if (center >= top) return list.lastIndex
        for (i in list.indices) {
            if (center >= tops[i] && center < tops[i] + heightAt(i)) return i
        }
        return d
    }

    fun applyShifts() {
        val d = draggingIndex
        val t = targetIndex
        val hd = if (d in currentItems.indices) heightAt(d).toFloat() else 0f
        currentItems.forEachIndexed { i, item ->
            val desired = when {
                d < 0 || i == d -> 0f
                i in (d + 1)..t -> -hd
                i in t until d -> hd
                else -> 0f
            }
            val anim = shiftOf(currentKey(item))
            scope.launch { anim.animateTo(desired, spring(dampingRatio = 0.8f, stiffness = 500f)) }
        }
    }

    fun settle() {
        val d = draggingIndex
        val t = targetIndex
        if (d < 0) return
        held = false
        scope.launch {
            val finalOffset = when {
                t > d -> ((d + 1)..t).sumOf { heightAt(it) }.toFloat()
                t < d -> -(t until d).sumOf { heightAt(it) }.toFloat()
                else -> 0f
            }
            // Done within half a pixel, or the invisible tail of the spring delays the new order.
            dragOffset.animateTo(finalOffset, spring(dampingRatio = 0.68f, stiffness = 420f, visibilityThreshold = 0.5f))
            if (t != d) currentOnMove(d, t)
            // Reset everything in the same frame the new order appears, so nothing jumps.
            shifts.values.forEach { it.snapTo(0f) }
            dragOffset.snapTo(0f)
            draggingIndex = -1
            targetIndex = -1
            rawOffset = 0f
            haptics.perform(IrisHaptic.DragEnd)
        }
    }

    Column(modifier) {
        items.forEachIndexed { index, item ->
            val k = key(item)
            key(k) {
                val dragging = index == draggingIndex
                val lifted = dragging && held
                val lift by animateFloatAsState(if (lifted) 1.035f else 1f, motion.press, label = "reorderLift")
                val shift = shiftOf(k)
                val handle = Modifier.pointerInput(index) {
                    detectDragGestures(
                        onDragStart = {
                            if (draggingIndex < 0) {
                                draggingIndex = index
                                held = true
                                targetIndex = index
                                rawOffset = 0f
                                haptics.perform(IrisHaptic.DragStart)
                                scope.launch { dragOffset.snapTo(0f) }
                            }
                        },
                        onDrag = { change, amount ->
                            if (draggingIndex == index) {
                                change.consume()
                                rawOffset += amount.y
                                val o = rawOffset
                                scope.launch { dragOffset.snapTo(o) }
                                val t = computeTarget(o)
                                if (t != targetIndex) {
                                    targetIndex = t
                                    haptics.perform(IrisHaptic.Selection)
                                    applyShifts()
                                }
                            }
                        },
                        onDragEnd = { if (draggingIndex == index) settle() },
                        onDragCancel = { if (draggingIndex == index) settle() },
                    )
                }
                Box(
                    Modifier
                        .onSizeChanged { heights[k] = it.height }
                        .zIndex(if (dragging) 1f else 0f)
                        .graphicsLayer {
                            translationY = if (dragging) dragOffset.value else shift.value
                            scaleX = lift
                            scaleY = lift
                        },
                ) {
                    itemContent(item, lifted, handle)
                }
            }
        }
    }
}
