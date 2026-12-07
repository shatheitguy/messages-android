package com.messages.shatheitguy.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

/** Where each selectable row is on screen, so a finger position can be turned into a row. */
class DragSelectTargets {
    internal val rects = HashMap<Any, Rect>()
    internal var origin = Offset.Zero
    internal fun keyAt(local: Offset): Any? {
        val p = origin + local
        return rects.entries.firstOrNull { it.value.contains(p) }?.key
    }
}

@Composable
fun rememberDragSelectTargets() = remember { DragSelectTargets() }

/** Marks a row that drag-to-select can reach. [key] is the same key the row has in the selection. */
fun Modifier.selectTarget(targets: DragSelectTargets, key: Any): Modifier = composed {
    DisposableEffect(key) { onDispose { targets.rects.remove(key) } }
    onGloballyPositioned { targets.rects[key] = it.boundsInRoot() }
}

/**
 * Drag to select, like iPhone: while selecting, slide up or down over the selection circles (or swipe sideways
 * across rows, or press and hold then drag) and every row you pass is selected, or deselected if the first one
 * was selected. Near the top or bottom edge the list scrolls and keeps selecting.
 *
 * [order] is every selectable key in list order. Set [reverse] for lists laid out bottom-up (a chat).
 */
fun <K : Any> Modifier.dragToSelect(
    enabled: Boolean,
    state: LazyListState,
    targets: DragSelectTargets,
    order: List<K>,
    selected: Set<K>,
    onSelect: (Set<K>) -> Unit,
    reverse: Boolean = false,
    circleZone: Dp = 64.dp,
): Modifier = composed {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val current by rememberUpdatedState(selected)
    val set by rememberUpdatedState(onSelect)
    val index = remember(order) { HashMap<Any, Int>(order.size).also { m -> order.forEachIndexed { i, k -> m[k] = i } } }
    onGloballyPositioned { targets.origin = it.positionInRoot() }.pointerInput(enabled, order, reverse) {
        if (!enabled) return@pointerInput
        val slop = viewConfiguration.touchSlop
        val circles = circleZone.toPx()
        val edge = 70.dp.toPx()
        val maxSpeed = 26.dp.toPx()
        fun indexAt(p: Offset): Int = targets.keyAt(p)?.let { index[it] } ?: -1
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            var pos = down.position
            val inCircles = down.position.x < circles
            val decided = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                while (true) {
                    // Looked at before the list scrolls, so a slide over the circles is taken for selecting.
                    val ev = awaitPointerEvent(PointerEventPass.Initial)
                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: return@withTimeoutOrNull false
                    if (!ch.pressed || ch.isConsumed || ev.changes.count { it.pressed } > 1) return@withTimeoutOrNull false
                    val d = ch.position - down.position
                    if (inCircles && abs(d.y) > slop) { ch.consume(); pos = ch.position; return@withTimeoutOrNull true }
                    if (abs(d.x) > slop && abs(d.x) > abs(d.y)) { ch.consume(); pos = ch.position; return@withTimeoutOrNull true }
                    if (d.getDistance() > slop) return@withTimeoutOrNull false
                }
                @Suppress("UNREACHABLE_CODE")
                false
            } ?: true // held still past the long-press time: press-and-drag selecting
            if (!decided) return@awaitEachGesture
            val start = indexAt(down.position).takeIf { it >= 0 } ?: indexAt(pos).takeIf { it >= 0 } ?: return@awaitEachGesture
            val base = current
            val adding = order[start] !in base
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            var lastEnd = -1
            fun apply(end: Int) {
                if (end < 0 || end == lastEnd) return
                lastEnd = end
                val range = (minOf(start, end)..maxOf(start, end)).map { order[it] }
                set(if (adding) base + range else base - range.toSet())
            }
            apply(start)
            var last = pos
            val auto = scope.launch {
                while (isActive) {
                    val topZone = edge
                    val bottomZone = size.height - edge
                    // Visually up or down; a bottom-up list scrolls the other way.
                    val speed = when {
                        last.y < topZone -> -maxSpeed * ((topZone - last.y) / edge).coerceIn(0.2f, 1.5f)
                        last.y > bottomZone -> maxSpeed * ((last.y - bottomZone) / edge).coerceIn(0.2f, 1.5f)
                        else -> 0f
                    }
                    if (speed != 0f) {
                        state.scrollBy(if (reverse) -speed else speed)
                        apply(indexAt(Offset(last.x, last.y.coerceIn(1f, size.height - 1f))))
                    }
                    delay(16)
                }
            }
            try {
                while (true) {
                    val ev = awaitPointerEvent(PointerEventPass.Initial)
                    ev.changes.forEach { it.consume() }
                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                    if (!ch.pressed) break
                    last = ch.position
                    apply(indexAt(last))
                }
            } finally {
                auto.cancel()
            }
        }
    }
}
