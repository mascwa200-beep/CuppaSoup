package com.cuppasoup.tardis

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import com.cuppasoup.tardis.core.Save
import com.cuppasoup.tardis.render.Sprites
import com.cuppasoup.tardis.tardis.DesktopTheme
import com.cuppasoup.tardis.ui.Screens
import com.cuppasoup.tardis.ui.Ui
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min

/**
 * The whole game runs in this one SurfaceView on its own thread.
 *
 * Left half of the screen is a floating stick that appears under your thumb.
 * Right half feeds the immediate-mode UI. Both are tracked by pointer id so a
 * thumb on the stick and a finger on USE never interfere with each other.
 */
@SuppressLint("ViewConstructor")
class GameView(context: Context) : SurfaceView(context), SurfaceHolder.Callback, Runnable {

    private val game = GameState()
    private val ui = Ui(resources.displayMetrics.density)
    private val screens = Screens(ui, game)

    private var thread: Thread? = null
    @Volatile private var running = false
    private var lastNanos = 0L

    // Stick.
    private var stickPointer = -1
    private var stickOriginX = 0f
    private var stickOriginY = 0f
    private var stickX = 0f
    private var stickY = 0f

    // UI pointer.
    private var uiPointer = -1

    private var runHeld = false
    private var runButtonRect = floatArrayOf(0f, 0f, 0f, 0f)

    // Pinch zoom.
    private var pinchDist = 0f

    var onQuit: (() -> Unit)? = null

    init {
        holder.addCallback(this)
        isFocusable = true
        screens.hasSave = Save.exists(context)
    }

    // ------------------------------------------------------------- lifecycle

    override fun surfaceCreated(holder: SurfaceHolder) {
        running = true
        lastNanos = System.nanoTime()
        thread = Thread(this, "vortex-render").also { it.start() }
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {}

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        running = false
        thread?.join(1500)
        thread = null
    }

    fun pause() {
        if (game.mode != Mode.TITLE) Save.write(context, game)
        running = false
        thread?.join(1200)
        thread = null
    }

    fun resumeView() {
        if (thread == null && holder.surface.isValid) {
            running = true
            lastNanos = System.nanoTime()
            thread = Thread(this, "vortex-render").also { it.start() }
        }
    }

    fun handleBack(): Boolean {
        return when (game.mode) {
            Mode.TITLE -> false
            Mode.INTERIOR, Mode.WORLD -> {
                game.previousMode = game.mode
                game.mode = Mode.PAUSE
                true
            }
            Mode.PAUSE -> { game.mode = game.previousMode; true }
            Mode.CONSOLE -> { game.mode = Mode.INTERIOR; true }
            Mode.PLACE_PICKER, Mode.TIME_PICKER, Mode.ROOMS, Mode.SHELLS, Mode.THEMES -> {
                game.mode = Mode.CONSOLE; true
            }
            else -> { game.mode = game.previousMode; true }
        }
    }

    // ----------------------------------------------------------------- loop

    override fun run() {
        while (running) {
            val now = System.nanoTime()
            var dt = (now - lastNanos) / 1_000_000_000f
            lastNanos = now
            // A long stall (a GC, or the app coming back) should not teleport anyone.
            if (dt > 0.1f) dt = 0.1f

            val canvas = try {
                holder.lockHardwareCanvas()
            } catch (e: Throwable) {
                holder.lockCanvas()
            } ?: continue

            try {
                step(canvas, dt)
            } catch (e: Throwable) {
                canvas.drawColor(Color.BLACK)
            } finally {
                runCatching { holder.unlockCanvasAndPost(canvas) }
            }

            // Aim for 60fps without spinning the CPU flat out.
            val spent = (System.nanoTime() - now) / 1_000_000L
            val sleep = 16L - spent
            if (sleep > 1) {
                try { Thread.sleep(sleep) } catch (e: InterruptedException) { return }
            }
        }
    }

    private fun step(c: Canvas, dt: Float) {
        val w = width
        val h = height
        ui.scale = game.uiScale

        // Movement from the stick, in screen space, normalised.
        var mx = 0f
        var my = 0f
        if (stickPointer >= 0) {
            val max = ui.dp(58f)
            mx = ((stickX - stickOriginX) / max).coerceIn(-1f, 1f)
            my = ((stickY - stickOriginY) / max).coerceIn(-1f, 1f)
            val m = hypot(mx, my)
            if (m > 1f) { mx /= m; my /= m }
        }

        game.update(dt, mx, my, runHeld)

        c.drawColor(Color.BLACK)

        when (game.mode) {
            Mode.TITLE -> {}
            Mode.VORTEX -> {
                game.renderer.drawVortex(
                    c, w, h, game.vortexT, 0.5f + game.vortexDrift,
                    game.vortexSteerX, game.vortexSteerY
                )
                drawShipInVortex(c, w, h)
            }
            Mode.WORLD -> drawWorldScene(c, w, h)
            Mode.INTERIOR, Mode.CONSOLE -> drawInteriorScene(c, w, h)
            Mode.PAUSE ->
                if (game.previousMode == Mode.WORLD) drawWorldScene(c, w, h)
                else drawInteriorScene(c, w, h)
            // The remaining modes are full-screen pages; nothing shows through.
            else -> {}
        }

        screens.frame(c, w.toFloat(), h.toFloat(), dt)

        if (game.mode == Mode.WORLD || game.mode == Mode.INTERIOR || game.mode == Mode.VORTEX) {
            screens.drawStick(c, stickOriginX, stickOriginY, stickX, stickY, stickPointer >= 0)
        }

        handleScreenRequests()
        ui.input.endFrame()
    }

    private fun drawWorldScene(c: Canvas, w: Int, h: Int) {
        val s = game.scene ?: return
        game.renderer.drawSky(c, w, h, s.biome, s.timeOfDay, s.indoors)
        val elev = s.map.elevAt(game.player.x.toInt(), game.player.y.toInt()).toFloat()
        game.renderer.centreOn(game.player.x, game.player.y, elev, s.map.size, w, h)
        game.renderer.drawWorld(c, s.map, s.biome, w, h, game.sceneDrawables(), null, s.timeOfDay, s.indoors)
        game.renderer.drawAtmosphere(c, w, h, s.weather, s.timeOfDay, game.time, s.indoors)
    }

    private fun drawInteriorScene(c: Canvas, w: Int, h: Int) {
        val i = game.interior ?: return
        val theme = game.tardis.theme
        c.drawColor(darken(theme.wall))
        val elev = 0f
        game.renderer.centreOn(game.player.x, game.player.y, elev, i.map.size, w, h)
        game.renderer.drawWorld(
            c, i.map, interiorBiome(theme), w, h, game.sceneDrawables(), theme, 0.5f, true
        )
        // The rotor casts a little light over the console room.
        if (i.wing == 0) {
            val p = game.renderer.screenOf(i.consoleX + 0.5f, i.consoleY + 0.5f, 0f, i.map.size)
            val glow = Sprites.glow(theme.glow, 200)
            c.drawBitmap(glow, p[0] - glow.width / 2f, p[1] - glow.height / 2f - ui.dp(40f), null)
        }
    }

    private fun interiorBiome(theme: DesktopTheme): com.cuppasoup.tardis.world.Biome =
        com.cuppasoup.tardis.world.Biome.STATION

    private fun darken(c: Int): Int {
        val r = ((c shr 16) and 0xFF) / 3
        val g = ((c shr 8) and 0xFF) / 3
        val b = (c and 0xFF) / 3
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    private fun drawShipInVortex(c: Canvas, w: Int, h: Int) {
        val bmp = Sprites.tardis(game.tardis.shell, true, 8)
        val sway = kotlin.math.sin((game.vortexT * 2.4f).toDouble()).toFloat() * 8f
        val s = min(w, h) * 0.0045f
        c.save()
        c.translate(
            w / 2f + game.vortexSteerX * 0.5f - bmp.width * s / 2f,
            h / 2f + game.vortexSteerY * 0.5f + sway - bmp.height * s / 2f
        )
        c.rotate(game.vortexSteerX * 0.02f, bmp.width * s / 2f, bmp.height * s / 2f)
        c.scale(s, s)
        c.drawBitmap(bmp, 0f, 0f, null)
        c.restore()
    }

    private fun handleScreenRequests() {
        if (screens.requestNewGame) {
            screens.requestNewGame = false
            game.newGame(System.nanoTime())
            Save.write(context, game)
            screens.hasSave = true
        }
        if (screens.requestContinue) {
            screens.requestContinue = false
            if (!Save.read(context, game)) {
                game.newGame(System.nanoTime())
            }
        }
        if (screens.requestQuit) {
            screens.requestQuit = false
            Save.write(context, game)
            screens.hasSave = true
            game.mode = Mode.TITLE
        }
    }

    // ---------------------------------------------------------------- input

    private fun worldMode(): Boolean =
        game.mode == Mode.WORLD || game.mode == Mode.INTERIOR || game.mode == Mode.VORTEX

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val action = event.actionMasked
        val index = event.actionIndex
        val id = event.getPointerId(index)
        val x = event.getX(index)
        val y = event.getY(index)

        when (action) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                if (worldMode() && stickPointer < 0 && x < width * 0.45f && y > height * 0.28f) {
                    stickPointer = id
                    stickOriginX = x
                    stickOriginY = y
                    stickX = x
                    stickY = y
                } else if (uiPointer < 0) {
                    uiPointer = id
                    ui.input.downX = x
                    ui.input.downY = y
                    ui.input.x = x
                    ui.input.y = y
                    ui.input.down = true
                    ui.input.pressed = true
                    ui.input.moved = false
                    checkRunHold(x, y, true)
                }
                if (event.pointerCount == 2) {
                    pinchDist = pointerDistance(event)
                }
            }

            MotionEvent.ACTION_MOVE -> {
                for (i in 0 until event.pointerCount) {
                    val pid = event.getPointerId(i)
                    val px = event.getX(i)
                    val py = event.getY(i)
                    if (pid == stickPointer) {
                        stickX = px
                        stickY = py
                    } else if (pid == uiPointer) {
                        ui.input.dragX = px - ui.input.x
                        ui.input.dragY = py - ui.input.y
                        ui.input.x = px
                        ui.input.y = py
                        if (abs(px - ui.input.downX) > ui.dp(12f) || abs(py - ui.input.downY) > ui.dp(12f)) {
                            ui.input.moved = true
                        }
                    }
                }
                if (event.pointerCount >= 2 && worldMode()) {
                    val d = pointerDistance(event)
                    if (pinchDist > 1f) {
                        game.renderer.zoom = (game.renderer.zoom * (d / pinchDist)).coerceIn(0.55f, 1.9f)
                    }
                    pinchDist = d
                }
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_CANCEL -> {
                if (id == stickPointer) {
                    stickPointer = -1
                } else if (id == uiPointer) {
                    ui.input.x = x
                    ui.input.y = y
                    ui.input.down = false
                    ui.input.released = true
                    uiPointer = -1
                    runHeld = false
                }
                if (action == MotionEvent.ACTION_CANCEL) {
                    stickPointer = -1
                    uiPointer = -1
                    ui.input.down = false
                    runHeld = false
                }
                pinchDist = 0f
            }
        }
        return true
    }

    private fun pointerDistance(e: MotionEvent): Float {
        if (e.pointerCount < 2) return 0f
        return hypot(e.getX(0) - e.getX(1), e.getY(0) - e.getY(1))
    }

    /** RUN is a hold, not a tap, so it needs checking outside the UI toolkit. */
    private fun checkRunHold(x: Float, y: Float, down: Boolean) {
        if (game.mode != Mode.WORLD && game.mode != Mode.INTERIOR) return
        val bs = ui.dp(74f)
        val rx = width - bs - ui.dp(18f)
        val by = height - bs - ui.dp(18f) - bs - ui.dp(12f)
        val size = bs * 0.8f
        if (x >= rx && x <= rx + size && y >= by && y <= by + size) runHeld = down
    }
}
