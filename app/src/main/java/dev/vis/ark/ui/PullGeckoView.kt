package dev.vis.ark.ui

import android.annotation.SuppressLint
import android.content.Context
import android.view.MotionEvent
import android.view.ViewConfiguration
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.PanZoomController

/**
 * GeckoView with pull-to-refresh. When a finger goes down, Gecko reports whether the page is scrolled to
 * the top, whether the page itself handled the touch (maps, games and drawing apps call preventDefault),
 * and whether it allows overscrolling (CSS `overscroll-behavior: none` turns pull-to-refresh off, as in
 * Chrome). Only then does dragging down pull the refresh indicator.
 */
class PullGeckoView(ctx: Context) : GeckoView(ctx) {
    /** How far the page is being pulled, in px (0 = not pulling). */
    var onPull: (Float) -> Unit = {}
    /** The finger was lifted after pulling [distance] px. */
    var onRelease: (distance: Float) -> Unit = {}

    /** Which kind of view the page is drawn in (GeckoView.BACKEND_…); see ArkRoot. */
    var backend = BACKEND_SURFACE_VIEW
        private set

    fun useBackend(kind: Int) {
        backend = kind
        setViewBackend(kind)
        if (kind != BACKEND_TEXTURE_VIEW) return
        // GeckoView's own TextureView listener hands the engine a "new" surface on every frame the page
        // draws, and waits for the engine each time: half a second and more per frame while scrolling. The
        // surface only changes when it is created or resized, so those are the only calls passed on.
        for (i in 0 until childCount) {
            val tv = getChildAt(i) as? android.view.TextureView ?: continue
            val own = tv.surfaceTextureListener ?: continue
            if (own is Quiet) continue
            tv.surfaceTextureListener = Quiet(own)
        }
    }

    private class Quiet(val own: android.view.TextureView.SurfaceTextureListener) : android.view.TextureView.SurfaceTextureListener {
        override fun onSurfaceTextureAvailable(s: android.graphics.SurfaceTexture, w: Int, h: Int) = own.onSurfaceTextureAvailable(s, w, h)
        override fun onSurfaceTextureSizeChanged(s: android.graphics.SurfaceTexture, w: Int, h: Int) = own.onSurfaceTextureSizeChanged(s, w, h)
        override fun onSurfaceTextureDestroyed(s: android.graphics.SurfaceTexture): Boolean = own.onSurfaceTextureDestroyed(s)
        override fun onSurfaceTextureUpdated(s: android.graphics.SurfaceTexture) = Unit
    }

    private val slop = ViewConfiguration.get(ctx).scaledTouchSlop
    private var startY = 0f
    private var startX = 0f
    private var canPull = false
    private var pulling = false
    private var distance = 0f

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                startY = ev.y; startX = ev.x
                canPull = false; pulling = false; distance = 0f
                // Ask Gecko about this touch; the answer arrives before the finger has moved far.
                onTouchEventForDetailResult(ev).accept { d ->
                    if (d == null) return@accept
                    canPull = d.handledResult() != PanZoomController.INPUT_RESULT_HANDLED_CONTENT &&
                        d.scrollableDirections() and PanZoomController.SCROLLABLE_FLAG_TOP == 0 &&
                        d.overscrollDirections() and PanZoomController.OVERSCROLL_FLAG_VERTICAL != 0
                }
                return true
            }

            MotionEvent.ACTION_POINTER_DOWN -> cancelPull()

            MotionEvent.ACTION_MOVE -> if (canPull && ev.pointerCount == 1) {
                val dy = ev.y - startY
                val dx = ev.x - startX
                if (!pulling && dy > slop && dy > kotlin.math.abs(dx) * 1.5f) pulling = true
                if (pulling) {
                    distance = (dy - slop).coerceAtLeast(0f)
                    onPull(distance)
                    if (dy < 0) cancelPull()
                }
            }

            MotionEvent.ACTION_UP -> {
                if (pulling) onRelease(distance)
                pulling = false; canPull = false; distance = 0f
            }

            MotionEvent.ACTION_CANCEL -> cancelPull()
        }
        return super.onTouchEvent(ev)
    }

    private fun cancelPull() {
        if (pulling) onPull(0f)
        pulling = false; canPull = false; distance = 0f
    }
}
