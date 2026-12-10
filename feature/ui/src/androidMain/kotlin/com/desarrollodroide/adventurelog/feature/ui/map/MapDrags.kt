package com.desarrollodroide.adventurelog.feature.ui.map

import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalView

/**
 * Lets a map inside a scrolling page keep the drag that starts on it (issue #64).
 *
 * Both engines draw the map in a hosted Android view, and Compose hands such a view its moves only
 * after the page around it has had them. So a page that scrolls took every vertical drag and the
 * map got a cancel: it panned sideways only, and a pinch was a fight with the page. Turning the
 * page's scrolling off on touch-down came a frame late: a quick swipe had already crossed the touch
 * slop, and the page had claimed it (measured on the Pixel).
 *
 * Compose's own interop rule closes the gap: a hosted view that asks its parent not to intercept
 * gets the moves first, and they are consumed before the page sees them. Neither engine's view
 * asks, so the map asks for it the moment a finger lands. Compose clears the request when the
 * gesture ends, so it is made on every touch-down.
 */
@Composable
internal fun Modifier.keepsDragsFromPage(): Modifier {
    val host = LocalView.current
    val placed = remember { Placed() }
    return this
        .onPlaced { placed.coordinates = it }
        .pointerInput(host) {
            awaitEachGesture {
                // Before the hosted view sees the touch: the request must be in when its moves come.
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val coordinates = placed.coordinates?.takeIf { it.isAttached } ?: return@awaitEachGesture
                host.claimTouchesAt(coordinates.localToWindow(down.position))
            }
        }
}

private class Placed {
    var coordinates: LayoutCoordinates? = null
}

/**
 * Asks every parent of the hosted view under [point] (window coordinates) not to intercept.
 *
 * Every parent, not just the nearest: a `ViewGroup` that already holds the request from the last
 * touch ignores it without passing it on, and the one that matters is Compose's holder of the view,
 * which always passes it to Compose.
 */
private fun View.claimTouchesAt(point: Offset) {
    val target = deepestViewAt(this, point.x, point.y) ?: return
    if (target === this) return
    var parent = target.parent
    while (parent is ViewGroup && parent !== this) {
        parent.requestDisallowInterceptTouchEvent(true)
        parent = parent.parent
    }
}

private fun deepestViewAt(view: View, x: Float, y: Float): View? {
    if (view.visibility != View.VISIBLE || !view.contains(x, y)) return null
    if (view is ViewGroup) {
        for (index in view.childCount - 1 downTo 0) {
            deepestViewAt(view.getChildAt(index), x, y)?.let { return it }
        }
    }
    return view
}

private fun View.contains(x: Float, y: Float): Boolean {
    val origin = IntArray(2).also(::getLocationInWindow)
    return x >= origin[0] && y >= origin[1] && x < origin[0] + width && y < origin[1] + height
}
