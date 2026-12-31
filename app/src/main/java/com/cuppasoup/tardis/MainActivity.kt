package com.cuppasoup.tardis

import android.annotation.SuppressLint
import android.app.Activity
import android.opengl.GLSurfaceView
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import com.cuppasoup.tardis.math.DEG
import com.cuppasoup.tardis.render.SceneRenderer
import kotlin.math.hypot

/**
 * One activity, one GL surface, no layout XML.
 *
 * The console room is generated on the render thread when the surface is
 * created — there is nothing to load from disk because there are no assets.
 */
class MainActivity : Activity() {

    private lateinit var view: TardisSurface

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        view = TardisSurface(this)
        setContentView(view)
        goFullscreen()
    }

    private fun goFullscreen() {
        @Suppress("DEPRECATION")
        view.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_FULLSCREEN
                or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            )
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) goFullscreen()
    }

    override fun onResume() { super.onResume(); view.onResume() }

    override fun onPause() { view.onPause(); super.onPause() }
}

/**
 * GL surface with drag-to-orbit, pinch-to-dolly, and hold-to-walk.
 *
 * The walk is a placeholder. The Doctor is the next piece of work and will take
 * over movement entirely; until then this is here so the doorway can actually
 * be walked through, because a portal you cannot cross is a portal you cannot
 * judge.
 */
@SuppressLint("ViewConstructor")
class TardisSurface(activity: Activity) : GLSurfaceView(activity) {

    private val renderer = SceneRenderer()
    private var lastX = 0f
    private var lastY = 0f
    private var downX = 0f
    private var downY = 0f
    private var downAt = 0L
    private var pinch = 0f
    @Volatile private var onControl = false

    init {
        setEGLContextClientVersion(3)
        // The portal's stencil lives on the offscreen HDR target, not here, but
        // asking for stencil on the window config too keeps the two consistent
        // and costs nothing on any device that renders this scene at all.
        setEGLConfigChooser(8, 8, 8, 8, 24, 8)
        preserveEGLContextOnPause = true
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastX = e.x; lastY = e.y
                downX = e.x; downY = e.y
                downAt = System.currentTimeMillis()
                // A touch that lands on a control operates it; anything else
                // falls through to the camera. Queued onto the render thread
                // because picking needs the view-projection it builds.
                onControl = false
                queueEvent { onControl = renderer.tryGrab(e.x, e.y) }
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                pinch = spread(e)
                renderer.walking = false
            }
            MotionEvent.ACTION_MOVE -> {
                if (onControl && e.pointerCount == 1) {
                    val y = e.y
                    queueEvent { renderer.interaction.drag(y) }
                    return true
                }
                if (e.pointerCount >= 2) {
                    val d = spread(e)
                    if (pinch > 1f) {
                        renderer.distance *= (pinch / d)
                    }
                    pinch = d
                    renderer.walking = false
                } else {
                    val dx = e.x - lastX
                    val dy = e.y - lastY
                    lastX = e.x; lastY = e.y
                    renderer.orbit -= dx * 0.35f * DEG
                    renderer.pitch += dy * 0.25f * DEG
                    // Held roughly still for a moment: that is a walk, not a drag.
                    val moved = hypot(e.x - downX, e.y - downY)
                    renderer.walking =
                        moved < HOLD_SLOP && System.currentTimeMillis() - downAt > HOLD_MS
                }
            }
            MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                pinch = 0f
                renderer.walking = false
                if (onControl) {
                    onControl = false
                    queueEvent { renderer.interaction.release() }
                }
            }
        }
        return true
    }

    private fun spread(e: MotionEvent): Float =
        if (e.pointerCount < 2) 0f else hypot(e.getX(0) - e.getX(1), e.getY(0) - e.getY(1))

    private companion object {
        const val HOLD_MS = 260L
        const val HOLD_SLOP = 36f
    }
}
