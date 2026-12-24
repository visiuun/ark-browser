package dev.vis.ark.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import dev.vis.ark.data.Pin
import dev.vis.ark.data.Prefs
import dev.vis.ark.t
import kotlinx.coroutines.flow.collectLatest

/** Pins put in another order: hold one and drag it, and the others make room. */
internal class PinDrag {
    /** The pin under the finger, by [pinKey]. */
    var key by mutableStateOf<String?>(null)
    /** Where the middle of it is, in the coordinates of the row or grid. */
    var middle by mutableStateOf(Offset.Zero)
    /** Where every pin's place is, whatever is being dragged or still sliding there. */
    val places = mutableStateMapOf<String, Rect>()

    /** Gives the dragged pin the place it's over. True if the order changed. */
    fun settle(): Boolean {
        val pins = Prefs.visiblePins()
        val pin = pins.firstOrNull { pinKey(it) == key } ?: return false
        val over = pins.firstOrNull { it !== pin && places[pinKey(it)]?.contains(middle) == true } ?: return false
        Prefs.movePin(pin, over)
        return true
    }
}

internal fun pinKey(p: Pin) = p.space.toString() + " " + p.url

/**
 * The place a pin takes up: it stays put while the pin ([pinFace]) follows the finger. Holding it starts editing
 * ([onHold]), and moving it from there puts it somewhere else. Goes after the click modifier: once a hold has
 * begun, letting go is not a click.
 */
@Composable
internal fun Modifier.pinPlace(drag: PinDrag, pin: Pin, onHold: () -> Unit, onMoved: () -> Unit = {}): Modifier {
    val id = pinKey(pin)
    val haptics = LocalHapticFeedback.current
    val hold by rememberUpdatedState(onHold)
    val moved by rememberUpdatedState(onMoved)
    DisposableEffect(id) { onDispose { drag.places.remove(id) } }
    fun step(by: Int): Boolean {
        val pins = Prefs.visiblePins()
        val to = pins.getOrNull(pins.indexOfFirst { pinKey(it) == id } + by) ?: return false
        Prefs.movePin(pins.first { pinKey(it) == id }, to); Prefs.pinsMoved()
        return true
    }
    fun drop() { if (drag.key == id) { drag.key = null; Prefs.pinsMoved() } }
    val earlier = "Move earlier".t
    val later = "Move later".t
    val edit = "Edit".t
    return this
        .semantics {
            onLongClick(edit) { hold(); true }
            customActions = listOf(CustomAccessibilityAction(earlier) { step(-1) }, CustomAccessibilityAction(later) { step(1) })
        }
        .onPlaced { drag.places[id] = it.boundsInParent() }
        .pointerInput(id) {
            detectDragGesturesAfterLongPress(
                onDragStart = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    hold()
                    drag.places[id]?.let { drag.middle = it.center; drag.key = id }
                },
                onDragEnd = { drop() },
                onDragCancel = { drop() },
            ) { c, d ->
                c.consume()
                drag.middle += d
                if (drag.settle()) { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); moved() }
            }
        }
}

/**
 * What a pin looks like: under the finger while it's dragged, gliding to its place when let go. With [glides] it
 * also glides when others make it move over (a lazy row does that by itself).
 */
@Composable
internal fun Modifier.pinFace(drag: PinDrag, pin: Pin, glides: Boolean): Modifier {
    val id = pinKey(pin)
    val up = drag.key == id
    val grow by animateFloatAsState(if (up) 1.1f else 1f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "pin")
    val spec = MaterialTheme.motionScheme.defaultSpatialSpec<Offset>()
    val glide = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    LaunchedEffect(id) {
        var at: Offset? = null
        var held = false
        snapshotFlow { drag.places[id]?.center to (if (drag.key == id) drag.middle else null) }.collectLatest { (place, finger) ->
            val before = at
            if (place == null) return@collectLatest
            if (finger != null) { held = true; at = place; glide.snapTo(finger - place); return@collectLatest }
            at = place
            when {
                held -> { held = false; glide.animateTo(Offset.Zero, spec) }
                glides && drag.key != null && before != null && before != place -> { glide.snapTo(before + glide.value - place); glide.animateTo(Offset.Zero, spec) }
                glide.value != Offset.Zero -> glide.animateTo(Offset.Zero, spec)
            }
        }
    }
    return graphicsLayer {
        val r = drag.places[id]
        val o = if (drag.key == id && r != null) drag.middle - r.center else glide.value
        translationX = o.x; translationY = o.y
        scaleX = grow; scaleY = grow
    }
}
