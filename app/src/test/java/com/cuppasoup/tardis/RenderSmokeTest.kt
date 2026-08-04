package com.cuppasoup.tardis

import android.graphics.Bitmap
import android.graphics.Canvas
import com.cuppasoup.tardis.ui.Screens
import com.cuppasoup.tardis.ui.Ui
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Drives the real draw path against a real Canvas, headlessly.
 *
 * Generation being pure Kotlin is testable on its own, but the renderer is the
 * half most likely to throw — cache keys, bitmap sizes, clip/restore balance.
 * This walks every screen and writes PNGs out so the result can be looked at.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], manifest = Config.NONE)
class RenderSmokeTest {

    private val w = 1600
    private val h = 900

    private fun shot(name: String, block: (Canvas) -> Unit): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        block(c)
        val dir = File("build/screenshots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return bmp
    }

    private fun nonBlank(bmp: Bitmap): Boolean {
        val seen = HashSet<Int>()
        for (y in 0 until bmp.height step 17) {
            for (x in 0 until bmp.width step 17) seen.add(bmp.getPixel(x, y))
        }
        return seen.size > 12
    }

    private fun newGame(): Triple<GameState, Ui, Screens> {
        val g = GameState()
        val ui = Ui(2f)
        val s = Screens(ui, g)
        g.newGame(20240804L)
        return Triple(g, ui, s)
    }

    @Test
    fun titleScreenDraws() {
        val (g, _, screens) = newGame()
        g.mode = Mode.TITLE
        val bmp = shot("01-title") { c -> screens.frame(c, w.toFloat(), h.toFloat(), 0.016f) }
        assertTrue("title screen came out blank", nonBlank(bmp))
    }

    @Test
    fun consoleRoomDraws() {
        val (g, _, screens) = newGame()
        val i = g.interior!!
        g.renderer.centreOn(g.player.x, g.player.y, 0f, i.map.size, w, h)
        val bmp = shot("02-console-room") { c ->
            c.drawColor(0xFF101018.toInt())
            g.renderer.drawWorld(c, i.map, com.cuppasoup.tardis.world.Biome.STATION, w, h,
                g.sceneDrawables(), g.tardis.theme, 0.5f, true)
            screens.frame(c, w.toFloat(), h.toFloat(), 0.016f)
        }
        assertTrue("console room came out blank", nonBlank(bmp))
    }

    @Test
    fun landedWorldDraws() {
        val (g, _, screens) = newGame()
        // Victorian London, 1889 — people, fog and gaslight.
        val dest = com.cuppasoup.tardis.world.Catalogue.all.first { it.name == "Victorian London" }
        g.tardis.targetDest = dest.id
        g.tardis.targetYear = 1889L
        g.tardis.randomiserOn = false
        g.dematerialise()
        repeat(600) { g.update(0.016f, 0f, 0f, false) }   // fly the vortex out
        assertTrue("never landed", g.landed && g.scene != null)

        g.stepOutside()
        repeat(120) { g.update(0.016f, 0.4f, 0.2f, false) }

        val s = g.scene!!
        val bmp = shot("03-landed") { c ->
            g.renderer.drawSky(c, w, h, s.biome, s.timeOfDay, s.indoors)
            g.renderer.centreOn(g.player.x, g.player.y,
                s.map.elevAt(g.player.x.toInt(), g.player.y.toInt()).toFloat(), s.map.size, w, h)
            g.renderer.drawWorld(c, s.map, s.biome, w, h, g.sceneDrawables(), null, s.timeOfDay, s.indoors)
            g.renderer.drawAtmosphere(c, w, h, s.weather, s.timeOfDay, 1f, s.indoors)
            screens.frame(c, w.toFloat(), h.toFloat(), 0.016f)
        }
        assertTrue("landed world came out blank", nonBlank(bmp))
    }

    @Test
    fun vortexDraws() {
        val (g, _, screens) = newGame()
        g.tardis.randomiserOn = true
        g.dematerialise()
        repeat(120) { g.update(0.016f, 0.2f, 0f, false) }
        val bmp = shot("04-vortex") { c ->
            g.renderer.drawVortex(c, w, h, g.vortexT, 0.6f, g.vortexSteerX, g.vortexSteerY)
            screens.frame(c, w.toFloat(), h.toFloat(), 0.016f)
        }
        assertTrue("vortex came out blank", nonBlank(bmp))
    }

    @Test
    fun everyMenuPageDraws() {
        val (g, _, screens) = newGame()
        val pages = listOf(
            Mode.HINTS to "05-hints",
            Mode.CONTROLS to "06-controls",
            Mode.CONSOLE to "07-console",
            Mode.PLACE_PICKER to "08-places",
            Mode.TIME_PICKER to "09-times",
            Mode.JOURNAL to "10-journal",
            Mode.ROOMS to "11-rooms",
            Mode.SHELLS to "12-shells",
            Mode.THEMES to "13-themes",
            Mode.SETTINGS to "14-settings",
            Mode.MYTH_DETAIL to "15-myth",
            Mode.PAUSE to "16-pause"
        )
        for ((mode, name) in pages) {
            g.mode = mode
            g.previousMode = Mode.INTERIOR
            g.mythDetailDest = 0
            val bmp = shot(name) { c ->
                c.drawColor(0xFF0B0D14.toInt())
                // Two frames: scroll state and measurement settle on the second.
                screens.frame(c, w.toFloat(), h.toFloat(), 0.016f)
                screens.frame(c, w.toFloat(), h.toFloat(), 0.016f)
            }
            assertTrue("$name came out blank", nonBlank(bmp))
        }
    }

    @Test
    fun manyBiomesRenderWithoutThrowing() {
        val g = GameState()
        val ui = Ui(2f)
        val screens = Screens(ui, g)
        g.newGame(7L)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val rng = com.cuppasoup.tardis.core.Rng(31337L)
        // One landing per biome, so every palette and prop set gets drawn once.
        for (biome in com.cuppasoup.tardis.world.Biome.entries) {
            val dest = com.cuppasoup.tardis.world.Catalogue.all.firstOrNull { it.biome == biome } ?: continue
            val year = dest.fromYear + (dest.toYear - dest.fromYear) / 2
            val scene = com.cuppasoup.tardis.world.WorldGen.generate(dest, year, rng.nextInt(40))
            g.scene = scene
            g.mode = Mode.WORLD
            g.player.x = scene.landingX + 0.5f
            g.player.y = scene.landingY + 0.5f
            for (rot in 0 until 4) {
                g.renderer.rotation = rot
                g.renderer.drawSky(c, w, h, biome, 0.3f, scene.indoors)
                g.renderer.centreOn(g.player.x, g.player.y, 0f, scene.map.size, w, h)
                g.renderer.drawWorld(c, scene.map, biome, w, h, g.sceneDrawables(), null, 0.3f, scene.indoors)
                g.renderer.drawAtmosphere(c, w, h, scene.weather, 0.3f, 1f, scene.indoors)
                screens.frame(c, w.toFloat(), h.toFloat(), 0.016f)
            }
        }
        assertTrue(nonBlank(bmp))
    }
}
