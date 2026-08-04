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

/** GL surface with drag-to-orbit and pinch-to-dolly. */
@SuppressLint("ViewConstructor")
class TardisSurface(activity: Activity) : GLSurfaceView(activity) {

    private val renderer = SceneRenderer()
    private var lastX = 0f
    private var lastY = 0f
    private var pinch = 0f

    init {
        setEGLContextClientVersion(3)
        // 24-bit depth and no stencil yet; the portal pass will want stencil later.
        setEGLConfigChooser(8, 8, 8, 8, 24, 0)
        preserveEGLContextOnPause = true
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { lastX = e.x; lastY = e.y }
            MotionEvent.ACTION_POINTER_DOWN -> pinch = spread(e)
            MotionEvent.ACTION_MOVE -> {
                if (e.pointerCount >= 2) {
                    val d = spread(e)
                    if (pinch > 1f) {
                        renderer.distance *= (pinch / d)
                    }
                    pinch = d
                } else {
                    val dx = e.x - lastX
                    val dy = e.y - lastY
                    lastX = e.x; lastY = e.y
                    renderer.orbit -= dx * 0.35f * DEG
                    renderer.pitch += dy * 0.25f * DEG
                }
            }
            MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_UP -> pinch = 0f
        }
        return true
    }

    private fun spread(e: MotionEvent): Float =
        if (e.pointerCount < 2) 0f else hypot(e.getX(0) - e.getX(1), e.getY(0) - e.getY(1))
}
