package com.cuppasoup.tardis.ui

import android.graphics.Canvas
import android.graphics.Paint
import com.cuppasoup.tardis.GameState
import com.cuppasoup.tardis.Mode
import com.cuppasoup.tardis.core.Rng
import com.cuppasoup.tardis.render.Sprites
import com.cuppasoup.tardis.tardis.DesktopTheme
import com.cuppasoup.tardis.tardis.ExteriorShell
import com.cuppasoup.tardis.tardis.RoomKind
import com.cuppasoup.tardis.world.Catalogue
import com.cuppasoup.tardis.world.Destination
import com.cuppasoup.tardis.world.Era
import com.cuppasoup.tardis.world.Eras
import com.cuppasoup.tardis.world.Myths
import kotlin.math.max
import kotlin.math.min

/** Every full-screen page, plus the in-world HUD. */
class Screens(private val ui: Ui, private val g: GameState) {

    var w = 0f
    var h = 0f
    private var t = 0f

    // Scroll positions, one per list so they do not fight each other.
    private val scHints = Ui.ScrollState()
    private val scControls = Ui.ScrollState()
    private val scJournal = Ui.ScrollState()
    private val scPlaces = Ui.ScrollState()
    private val scEras = Ui.ScrollState()
    private val scBands = Ui.ScrollState()
    private val scRooms = Ui.ScrollState()
    private val scShells = Ui.ScrollState()
    private val scMyth = Ui.ScrollState()

    private var hintSection = 0
    private var controlSection = 0
    private var journalTab = 0
    private var bandSelected = 0
    private var pickerMode = 0   // 0 = list, 1 = keyboard search
    private var yearEntry = ""

    /** Set by the title screen so the view knows to start a game. */
    var requestNewGame = false
    var requestContinue = false
    var requestQuit = false
    var hasSave = false

    fun frame(canvas: Canvas, width: Float, height: Float, dt: Float) {
        w = width
        h = height
        t += dt
        when (g.mode) {
            Mode.TITLE -> title(canvas)
            Mode.HINTS -> hints(canvas, dt)
            Mode.CONTROLS -> controls(canvas, dt)
            Mode.JOURNAL -> journal(canvas, dt)
            Mode.SETTINGS -> settings(canvas)
            Mode.CONSOLE -> console(canvas)
            Mode.PLACE_PICKER -> placePicker(canvas, dt)
            Mode.TIME_PICKER -> timePicker(canvas, dt)
            Mode.ROOMS -> rooms(canvas, dt)
            Mode.SHELLS -> shells(canvas, dt)
            Mode.THEMES -> themes(canvas, dt)
            Mode.PAUSE -> pause(canvas)
            Mode.MYTH_DETAIL -> mythDetail(canvas, dt)
            Mode.VORTEX -> vortexHud(canvas)
            else -> hud(canvas)
        }
    }

    private fun dim(c: Canvas, amount: Int = 0xC0) {
        ui.fill(c, 0f, 0f, w, h, (amount shl 24) or 0x000A0C12)
    }

    private fun pad(): Float = ui.dp(16f)

    // ---------------------------------------------------------------- title

    private fun title(c: Canvas) {
        ui.fill(c, 0f, 0f, w, h, 0xFF0A0812.toInt())
        // A slow vortex behind the menu.
        g.renderer.drawVortex(c, w.toInt(), h.toInt(), t * 0.35f, 0.2f, 0f, 0f)
        ui.fill(c, 0f, 0f, w, h, 0x88000000.toInt())

        val cx = w / 2f
        ui.label(c, "CUPPA SOUP", cx, h * 0.20f, ui.sp(46f), ui.amber, Paint.Align.CENTER, true)
        ui.label(c, "V O R T E X", cx, h * 0.20f + ui.sp(40f), ui.sp(22f), ui.blue, Paint.Align.CENTER, true)
        ui.label(
            c, "${Catalogue.size} places   ${Eras.size} eras   ${RoomKind.entries.size} kinds of room",
            cx, h * 0.20f + ui.sp(72f), ui.sp(13f), ui.inkDim, Paint.Align.CENTER
        )

        // The ship, drawn with the same code the world uses.
        val bmp = Sprites.tardis(ExteriorShell.POLICE_BOX_MK1, ((t * 1.4f).toInt() % 2) == 0, 8)
        val s = (h * 0.32f) / bmp.height
        c.save()
        c.translate(cx - bmp.width * s / 2f, h * 0.36f)
        c.scale(s, s)
        c.drawBitmap(bmp, 0f, 0f, null)
        c.restore()

        val bw = ui.dp(230f)
        val bh = ui.dp(46f)
        var by = h * 0.68f
        if (hasSave) {
            if (ui.button(c, cx - bw / 2f, by, bw, bh, "CONTINUE", true, ui.amber)) requestContinue = true
            by += bh + ui.dp(10f)
        }
        if (ui.button(c, cx - bw / 2f, by, bw, bh, "NEW FLIGHT")) requestNewGame = true
        by += bh + ui.dp(10f)
        val half = (bw - ui.dp(8f)) / 2f
        if (ui.button(c, cx - bw / 2f, by, half, bh, "HINTS")) { g.previousMode = Mode.TITLE; g.mode = Mode.HINTS }
        if (ui.button(c, cx + ui.dp(4f), by, half, bh, "CONTROLS")) { g.previousMode = Mode.TITLE; g.mode = Mode.CONTROLS }

        ui.label(
            c, "Offline. No permissions. Everything drawn in code.",
            cx, h - ui.dp(14f), ui.sp(11f), ui.inkDim, Paint.Align.CENTER
        )
    }

    // ---------------------------------------------------------------- pause

    private fun pause(c: Canvas) {
        hud(c)
        dim(c)
        val pw = min(w * 0.5f, ui.dp(360f))
        val ph = ui.dp(400f)
        val px = (w - pw) / 2f
        val py = (h - ph) / 2f
        val top = ui.window(c, px, py, pw, ph, "PAUSED")
        val bw = pw - ui.dp(32f)
        val bh = ui.dp(44f)
        var by = top + ui.dp(6f)
        if (ui.button(c, px + ui.dp(16f), by, bw, bh, "RESUME")) g.mode = g.previousMode
        by += bh + ui.dp(8f)
        if (ui.button(c, px + ui.dp(16f), by, bw, bh, "HINTS")) g.mode = Mode.HINTS
        by += bh + ui.dp(8f)
        if (ui.button(c, px + ui.dp(16f), by, bw, bh, "CONTROLS")) g.mode = Mode.CONTROLS
        by += bh + ui.dp(8f)
        if (ui.button(c, px + ui.dp(16f), by, bw, bh, "JOURNAL")) g.mode = Mode.JOURNAL
        by += bh + ui.dp(8f)
        if (ui.button(c, px + ui.dp(16f), by, bw, bh, "SETTINGS")) g.mode = Mode.SETTINGS
        by += bh + ui.dp(8f)
        if (ui.button(c, px + ui.dp(16f), by, bw, bh, "SAVE AND QUIT", true, ui.bad)) requestQuit = true
    }

    // ---------------------------------------------------------------- hints

    private fun hints(c: Canvas, dt: Float) {
        pageBackdrop(c)
        val top = ui.window(c, pad(), pad(), w - pad() * 2, h - pad() * 2, "HINTS")
        val secs = Content.hints
        hintSection = ui.tabs(c, pad() + ui.dp(12f), top, w - pad() * 2 - ui.dp(24f), ui.dp(38f), secs.map { it.name }, hintSection)
        drawEntries(c, secs[hintSection].entries, scHints, top + ui.dp(46f), dt)
        backButton(c) { g.mode = g.previousMode }
    }

    private fun controls(c: Canvas, dt: Float) {
        pageBackdrop(c)
        val top = ui.window(c, pad(), pad(), w - pad() * 2, h - pad() * 2, "CONTROLS")
        val secs = Content.controls
        controlSection = ui.tabs(c, pad() + ui.dp(12f), top, w - pad() * 2 - ui.dp(24f), ui.dp(38f), secs.map { it.name }, controlSection)
        drawEntries(c, secs[controlSection].entries, scControls, top + ui.dp(46f), dt)
        backButton(c) { g.mode = g.previousMode }
    }

    private fun drawEntries(c: Canvas, entries: List<Content.Entry>, sc: Ui.ScrollState, top: Float, dt: Float) {
        val x = pad() + ui.dp(20f)
        val cw = w - pad() * 2 - ui.dp(52f)
        val listH = h - top - pad() - ui.dp(56f)

        // Measure first so the scrollbar is right.
        var contentH = ui.dp(8f)
        for (e in entries) {
            contentH += ui.sp(17f) + ui.dp(12f) + ui.sp(18f)
            contentH += ui.paragraph(null, e.body, 0f, 0f, cw, ui.sp(14f), 0)
            contentH += ui.dp(20f)
        }

        ui.beginScroll(c, sc, x - ui.dp(8f), top, cw + ui.dp(24f), listH, contentH, dt)
        var y = top + ui.dp(20f)
        for (e in entries) {
            ui.label(c, e.title, x, y, ui.sp(17f), ui.amber, bold = true)
            y += ui.dp(12f)
            ui.fill(c, x, y, ui.dp(46f), ui.dp(2f), ui.amberDim)
            // Paragraph draws from a baseline, so it needs a full line of
            // clearance or the first row of text sits on the rule.
            y += ui.sp(18f)
            y += ui.paragraph(c, e.body, x, y, cw, ui.sp(14f), ui.ink)
            y += ui.dp(20f)
        }
        ui.endScroll(c, sc, x - ui.dp(8f), top, cw + ui.dp(24f), listH)
    }

    private fun pageBackdrop(c: Canvas) {
        ui.fill(c, 0f, 0f, w, h, 0xFF0B0D14.toInt())
        // Faint roundels, so even the menus feel like they are inside the ship.
        val r = Rng(4242L)
        val p = ui.dp(46f)
        var y = p
        var row = 0
        while (y < h) {
            var x = p + (if (row % 2 == 0) 0f else p)
            while (x < w) {
                ui.fill(c, x, y, ui.dp(26f), ui.dp(26f), 0x10FFFFFF, ui.dp(13f))
                x += p * 2
            }
            y += p * 1.6f
            row++
        }
    }

    private inline fun backButton(c: Canvas, onBack: () -> Unit) {
        val bw = ui.dp(120f)
        val bh = ui.dp(40f)
        if (ui.button(c, w - pad() - bw - ui.dp(12f), h - pad() - bh - ui.dp(8f), bw, bh, "BACK", true, ui.amber)) onBack()
    }

    // -------------------------------------------------------------- journal

    private fun journal(c: Canvas, dt: Float) {
        pageBackdrop(c)
        val top = ui.window(c, pad(), pad(), w - pad() * 2, h - pad() * 2, "JOURNAL")
        val tabs = listOf("PLACES", "TIMES", "WITNESSED", "MYTHS", "FINDS", "SHIP", "LOG")
        journalTab = ui.tabs(c, pad() + ui.dp(12f), top, w - pad() * 2 - ui.dp(24f), ui.dp(38f), tabs, journalTab)

        val lx = pad() + ui.dp(20f)
        val ly = top + ui.dp(48f)
        val lw = w - pad() * 2 - ui.dp(52f)
        val lh = h - ly - pad() - ui.dp(56f)

        val rows = ArrayList<Pair<String, String>>()
        var header = ""

        when (journalTab) {
            0 -> {
                header = "${g.journal.visitedPlaces.size} of ${Catalogue.size} places visited"
                for ((id, year) in g.journal.visitedPlaces.entries.reversed()) {
                    val d = Catalogue.byId(id)
                    rows.add(d.name to "${d.kind.label} · ${d.system} · first seen ${Era.formatYear(year)}")
                }
            }
            1 -> {
                header = "${g.journal.visitedBands.size} of ${Eras.bandNames.size} eras entered"
                for (b in Eras.bandNames) {
                    if (g.journal.visitedBands.contains(b)) rows.add(b to "visited")
                }
                if (rows.isEmpty()) rows.add("Nowhere yet" to "Set a time on the console and go.")
            }
            2 -> {
                header = "${g.journal.witnessed.size} events witnessed"
                for (e in g.journal.witnessed.reversed()) rows.add(e to "witnessed in person")
                if (rows.isEmpty()) rows.add("Nothing yet" to "Events are marked on the ground while they happen.")
            }
            3 -> {
                val started = Myths.startedCount(g.myths.values)
                header = "$started legends started · ${Myths.totalSightings(g.myths.values)} sightings"
                for ((id, rec) in g.myths) {
                    if (rec.sightings <= 0) continue
                    val d = Catalogue.byId(id)
                    val strand = Myths.STRANDS[rec.strand.coerceIn(0, Myths.STRANDS.size - 1)]
                    rows.add(
                        d.name to "${strand.name} · ${rec.sightings} sighting(s) · from ${Era.formatYear(rec.firstSeenYear)}"
                    )
                }
                if (rows.isEmpty()) rows.add("Nobody has seen you" to "Land somewhere with people in it and step outside.")
            }
            4 -> {
                header = "${g.journal.artefacts.values.sum()} artefacts · ${g.journal.loreRead.size} records read"
                for ((name, count) in g.journal.artefacts) rows.add(name to "×$count")
                for (l in g.journal.loreRead.reversed().take(40)) rows.add("Record" to l)
                if (rows.isEmpty()) rows.add("Nothing found" to "Use the sonic to find artefacts through walls.")
            }
            5 -> {
                header = "${g.journal.roomsSeen.size} of ${RoomKind.entries.size} rooms seen · wing ${(g.interior?.wing ?: 0) + 1}"
                for (r in RoomKind.entries) {
                    if (g.journal.roomsSeen.contains(r.label)) rows.add(r.label to r.blurb)
                }
                rows.add("Shells unlocked" to "${g.tardis.unlockedShells.size} of ${ExteriorShell.entries.size}")
                rows.add("Themes unlocked" to "${g.tardis.unlockedThemes.size} of ${DesktopTheme.entries.size}")
                rows.add("Rooms jettisoned" to "${g.tardis.roomsJettisoned}")
                rows.add("Flights made" to "${g.tardis.flightsMade}")
            }
            else -> {
                header = "${g.journal.log.size} entries"
                for (l in g.journal.log.reversed()) rows.add("" to l)
            }
        }

        ui.label(c, header, lx, ly - ui.dp(6f), ui.sp(12f), ui.inkDim)

        val rowH = ui.dp(50f)
        val contentH = rows.size * rowH + ui.dp(16f)
        ui.beginScroll(c, scJournal, lx - ui.dp(8f), ly + ui.dp(4f), lw + ui.dp(24f), lh, contentH, dt)
        var y = ly + ui.dp(10f)
        for ((title, sub) in rows) {
            ui.fill(c, lx, y, lw, rowH - ui.dp(6f), 0x14FFFFFF, ui.dp(4f))
            if (title.isNotEmpty()) {
                ui.label(c, title, lx + ui.dp(12f), y + ui.sp(17f), ui.sp(14f), ui.amber, bold = true)
                ui.label(c, clip(sub, lw - ui.dp(24f), ui.sp(12f)), lx + ui.dp(12f), y + ui.sp(34f), ui.sp(12f), ui.inkDim)
            } else {
                ui.label(c, clip(sub, lw - ui.dp(24f), ui.sp(12.5f)), lx + ui.dp(12f), y + ui.sp(26f), ui.sp(12.5f), ui.ink)
            }
            y += rowH
        }
        ui.endScroll(c, scJournal, lx - ui.dp(8f), ly + ui.dp(4f), lw + ui.dp(24f), lh)
        backButton(c) { g.mode = g.previousMode }
    }

    private fun clip(s: String, maxW: Float, size: Float): String {
        if (ui.measure(s, size) <= maxW) return s
        var cut = s
        while (cut.length > 4 && ui.measure("$cut…", size) > maxW) cut = cut.substring(0, cut.length - 1)
        return "$cut…"
    }

    // ------------------------------------------------------------- settings

    private fun settings(c: Canvas) {
        pageBackdrop(c)
        val top = ui.window(c, pad(), pad(), w - pad() * 2, h - pad() * 2, "SETTINGS")
        val x = pad() + ui.dp(24f)
        val cw = min(w - pad() * 2 - ui.dp(48f), ui.dp(520f))
        var y = top + ui.dp(14f)
        val rh = ui.dp(48f)

        if (ui.toggle(c, x, y, cw, rh, "Event markers on the ground", g.showEventMarkers)) {
            g.showEventMarkers = !g.showEventMarkers
        }
        y += rh + ui.dp(10f)
        if (ui.toggle(c, x, y, cw, rh, "Allow running", g.runningEnabled)) g.runningEnabled = !g.runningEnabled
        y += rh + ui.dp(10f)

        g.uiScale = ui.slider(c, x, y, cw, ui.dp(52f), "Interface size", (g.uiScale - 0.75f) / 0.75f) * 0.75f + 0.75f
        ui.scale = g.uiScale
        y += ui.dp(64f)

        ui.readout(c, x, y, cw, ui.dp(58f), "CATALOGUE",
            "${Catalogue.size} places · ${Eras.size} era presets · ${RoomKind.entries.size} room types")
        y += ui.dp(66f)
        ui.readout(c, x, y, cw, ui.dp(58f), "SHIP",
            "${ExteriorShell.entries.size} exterior shells · ${DesktopTheme.entries.size} desktop themes")
        y += ui.dp(66f)
        ui.paragraph(
            c,
            "An unofficial, offline fan project. No network access, no accounts, no advertising. " +
                "Every graphic is generated at runtime from the biome palette.",
            x, y + ui.sp(14f), cw, ui.sp(12f), ui.inkDim
        )

        backButton(c) { g.mode = g.previousMode }
    }

    // -------------------------------------------------------------- console

    private fun console(c: Canvas) {
        pageBackdrop(c)
        val top = ui.window(c, pad(), pad(), w - pad() * 2, h - pad() * 2, "FLIGHT CONTROLS")
        val colW = (w - pad() * 2 - ui.dp(48f)) / 2f
        val lx = pad() + ui.dp(20f)
        val rx = lx + colW + ui.dp(16f)
        var y = top + ui.dp(10f)

        val target = if (g.tardis.targetDest >= 0) Catalogue.byId(g.tardis.targetDest) else null
        val here = g.currentDestination

        // Left column: coordinates.
        ui.readout(c, lx, y, colW, ui.dp(56f), "CURRENT POSITION",
            if (here != null) "${here.name} · ${Era.formatYear(g.tardis.currentYear)}" else "In the vortex")
        y += ui.dp(64f)

        val bh = ui.dp(50f)
        if (ui.button(c, lx, y, colW, bh, "SPACE: ${target?.name ?: "NOT SET"}", true, if (target != null) ui.blue else ui.amber)) {
            g.pendingDest = g.tardis.targetDest
            pickerMode = 0
            g.mode = Mode.PLACE_PICKER
        }
        y += bh + ui.dp(8f)
        if (ui.button(c, lx, y, colW, bh, "TIME: ${Era.formatYear(g.tardis.targetYear)}", true, ui.blue)) {
            yearEntry = ""
            g.mode = Mode.TIME_PICKER
        }
        y += bh + ui.dp(10f)

        if (target != null) {
            val exists = target.existsAt(g.tardis.targetYear)
            ui.paragraph(
                c,
                if (exists) "${target.kind.label} · ${target.biome.label} · ${target.faction}\n${target.blurb}"
                else "${target.kind.label} · ${target.biome.label}\nAt this date there is nothing here. You will arrive on bare ground.",
                lx, y + ui.sp(13f), colW, ui.sp(12f), if (exists) ui.ink else ui.bad
            )
        }

        // Fuel and the lever.
        val cost = g.flightCost()
        val gy = h - pad() - ui.dp(150f)
        ui.bar(c, lx, gy, colW, ui.dp(24f), g.tardis.artron / g.tardis.maxArtron, ui.good,
            "ARTRON ${g.tardis.artron.toInt()} / ${g.tardis.maxArtron.toInt()}")
        ui.label(c, "This flight costs ${cost.toInt()}", lx, gy + ui.dp(42f), ui.sp(13f),
            if (g.tardis.canAfford(cost)) ui.inkDim else ui.bad)

        val leverEnabled = g.canFly() && g.tardis.canAfford(cost)
        if (ui.button(c, lx, gy + ui.dp(54f), colW, ui.dp(56f), "DEMATERIALISE", leverEnabled, ui.amber)) {
            g.dematerialise()
        }

        // Right column: the switches. Eight rows sized to whatever height the
        // phone actually has, rather than fixed heights that fall off the
        // bottom of a short screen.
        var ry = top + ui.dp(10f)
        val rowGap = ui.dp(6f)
        val rows = 8
        val avail = (h - pad() - ui.dp(58f)) - ry
        val sh = ((avail - rowGap * (rows - 1)) / rows).coerceIn(ui.dp(20f), ui.dp(46f))

        if (ui.toggle(c, rx, ry, colW, sh, "Handbrake (the noise)", g.tardis.handbrakeOn)) {
            g.tardis.handbrakeOn = !g.tardis.handbrakeOn
        }
        ry += sh + rowGap
        if (ui.toggle(c, rx, ry, colW, sh, "Randomiser", g.tardis.randomiserOn)) {
            g.tardis.randomiserOn = !g.tardis.randomiserOn
        }
        ry += sh + rowGap
        if (ui.toggle(c, rx, ry, colW, sh, "Directional stabilisers", g.tardis.stabiliserOn)) {
            g.tardis.stabiliserOn = !g.tardis.stabiliserOn
        }
        ry += sh + rowGap
        if (ui.toggle(c, rx, ry, colW, sh, "Zig-zag plotter", g.tardis.zigzagPlotter)) {
            g.tardis.zigzagPlotter = !g.tardis.zigzagPlotter
        }
        ry += sh + rowGap
        ui.readout(c, rx, ry, colW, sh, "CHAMELEON CIRCUIT",
            if (g.tardis.chameleonWorking) "Working — shell may be chosen" else "Broken (as usual)",
            if (g.tardis.chameleonWorking) ui.good else ui.bad)
        ry += sh + rowGap

        val halfW = (colW - ui.dp(8f)) / 2f
        if (ui.button(c, rx, ry, halfW, sh, "FAST RETURN", g.tardis.hasFastReturn)) g.fastReturn()
        if (ui.button(c, rx + halfW + ui.dp(8f), ry, halfW, sh, "JETTISON ROOM", true, ui.bad)) g.jettisonRoom()
        ry += sh + rowGap
        if (ui.button(c, rx, ry, halfW, sh, "EXTERIOR")) g.mode = Mode.SHELLS
        if (ui.button(c, rx + halfW + ui.dp(8f), ry, halfW, sh, "DESKTOP")) g.mode = Mode.THEMES
        ry += sh + rowGap
        if (ui.button(c, rx, ry, halfW, sh, "SHIP ROOMS")) g.mode = Mode.ROOMS
        if (ui.button(c, rx + halfW + ui.dp(8f), ry, halfW, sh, "JOURNAL")) {
            g.previousMode = Mode.CONSOLE; g.mode = Mode.JOURNAL
        }

        backButton(c) { g.mode = Mode.INTERIOR }
    }

    // -------------------------------------------------------------- pickers

    private fun placePicker(c: Canvas, dt: Float) {
        pageBackdrop(c)
        val top = ui.window(c, pad(), pad(), w - pad() * 2, h - pad() * 2,
            "SPATIAL COORDINATES — ${Catalogue.size} DESTINATIONS")
        val lx = pad() + ui.dp(20f)
        val lw = w - pad() * 2 - ui.dp(52f)
        var y = top + ui.dp(8f)

        val fieldW = lw - ui.dp(210f)
        ui.field(c, lx, y, fieldW, ui.dp(44f), g.pickerQuery, "search name, system or faction", ((t * 2).toInt() % 2) == 0)
        if (ui.button(c, lx + fieldW + ui.dp(8f), y, ui.dp(96f), ui.dp(44f),
                if (pickerMode == 0) "TYPE" else "LIST")) {
            pickerMode = 1 - pickerMode
        }
        if (ui.button(c, lx + fieldW + ui.dp(110f), y, ui.dp(92f), ui.dp(44f), "SURPRISE", true, ui.amber)) {
            val d = Catalogue.random(Rng(System.nanoTime()))
            g.tardis.targetDest = d.id
            g.mode = Mode.CONSOLE
        }
        y += ui.dp(52f)

        val results = Catalogue.search(g.pickerQuery, 300)
        val listH = if (pickerMode == 1) h - y - pad() - ui.dp(230f) else h - y - pad() - ui.dp(56f)
        val rowH = ui.dp(52f)
        ui.label(c, "${results.size} shown", lx, y - ui.dp(4f), ui.sp(11f), ui.inkDim)

        ui.beginScroll(c, scPlaces, lx - ui.dp(8f), y + ui.dp(2f), lw + ui.dp(24f), listH, results.size * rowH + ui.dp(10f), dt)
        var ry = y + ui.dp(6f)
        for (d in results) {
            val selected = d.id == g.tardis.targetDest
            ui.fill(c, lx, ry, lw, rowH - ui.dp(6f), if (selected) 0x2E6EA8D8 else 0x14FFFFFF, ui.dp(4f))
            if (d.canonical) ui.fill(c, lx, ry, ui.dp(3f), rowH - ui.dp(6f), ui.amber)
            ui.label(c, d.name, lx + ui.dp(14f), ry + ui.sp(18f), ui.sp(15f), if (selected) ui.blue else ui.ink, bold = true)
            ui.label(
                c, clip("${d.kind.label} · ${d.biome.label} · ${d.system} · ${d.faction}", lw - ui.dp(180f), ui.sp(11.5f)),
                lx + ui.dp(14f), ry + ui.sp(35f), ui.sp(11.5f), ui.inkDim
            )
            ui.label(c, d.coords, lx + lw - ui.dp(14f), ry + ui.sp(20f), ui.sp(12f), ui.amberDim, Paint.Align.RIGHT)
            ui.label(
                c, "${Era.formatYear(d.fromYear)} – ${Era.formatYear(d.toYear)}",
                lx + lw - ui.dp(14f), ry + ui.sp(35f), ui.sp(10.5f), ui.inkDim, Paint.Align.RIGHT
            )
            if (ui.rowTapped(lx, ry, lw, rowH - ui.dp(6f), scPlaces.offset)) {
                g.tardis.targetDest = d.id
            }
            ry += rowH
        }
        ui.endScroll(c, scPlaces, lx - ui.dp(8f), y + ui.dp(2f), lw + ui.dp(24f), listH)

        if (pickerMode == 1) {
            val ky = h - pad() - ui.dp(224f)
            g.pickerQuery = ui.keyboard(c, lx, ky, lw, ui.dp(176f), g.pickerQuery, false)
        }

        val bw = ui.dp(120f)
        val bh = ui.dp(40f)
        if (ui.button(c, w - pad() - bw - ui.dp(12f), h - pad() - bh - ui.dp(8f), bw, bh, "CONFIRM", true, ui.amber)) {
            g.mode = Mode.CONSOLE
        }
        if (ui.button(c, w - pad() - bw * 2 - ui.dp(22f), h - pad() - bh - ui.dp(8f), bw, bh, "CANCEL")) {
            g.mode = Mode.CONSOLE
        }
    }

    private fun timePicker(c: Canvas, dt: Float) {
        pageBackdrop(c)
        val top = ui.window(c, pad(), pad(), w - pad() * 2, h - pad() * 2,
            "TEMPORAL COORDINATES — ${Eras.size} PRESETS, ANY YEAR")
        val lw = (w - pad() * 2 - ui.dp(60f)) * 0.42f
        val rw = (w - pad() * 2 - ui.dp(60f)) * 0.58f
        val lx = pad() + ui.dp(20f)
        val rx = lx + lw + ui.dp(16f)
        val y = top + ui.dp(16f)
        // Reserve the bottom of the page for direct year entry and the keypad,
        // then give the two lists whatever is left. Fixed heights put the pad
        // on top of the lists on a short screen.
        val bottomBar = h - pad() - ui.dp(52f)
        val keyH = ((bottomBar - y) * 0.22f).coerceIn(ui.dp(64f), ui.dp(96f))
        val ky = bottomBar - keyH - ui.dp(46f)
        val listH = (ky - y - ui.dp(22f)).coerceAtLeast(ui.dp(60f))
        val rowH = ui.dp(44f)

        // Bands.
        ui.label(c, "ERA", lx, y - ui.dp(4f), ui.sp(11f), ui.inkDim)
        val bands = Eras.bandNames
        ui.beginScroll(c, scBands, lx - ui.dp(8f), y + ui.dp(2f), lw + ui.dp(16f), listH, bands.size * rowH + ui.dp(10f), dt)
        var by = y + ui.dp(6f)
        for ((i, b) in bands.withIndex()) {
            val sel = i == bandSelected
            ui.fill(c, lx, by, lw, rowH - ui.dp(6f), if (sel) 0x2E6EA8D8 else 0x14FFFFFF, ui.dp(4f))
            ui.label(c, clip(b, lw - ui.dp(24f), ui.sp(13f)), lx + ui.dp(12f), by + ui.sp(24f), ui.sp(13f), if (sel) ui.blue else ui.ink)
            if (ui.rowTapped(lx, by, lw, rowH - ui.dp(6f), scBands.offset)) {
                bandSelected = i
                scEras.offset = 0f
            }
            by += rowH
        }
        ui.endScroll(c, scBands, lx - ui.dp(8f), y + ui.dp(2f), lw + ui.dp(16f), listH)

        // Years within the band.
        val eras = Eras.erasInBand(bands[bandSelected])
        ui.label(c, "${eras.size} points in this era", rx, y - ui.dp(4f), ui.sp(11f), ui.inkDim)
        ui.beginScroll(c, scEras, rx - ui.dp(8f), y + ui.dp(2f), rw + ui.dp(16f), listH, eras.size * rowH + ui.dp(10f), dt)
        var ey = y + ui.dp(6f)
        for (e in eras) {
            val sel = e.year == g.tardis.targetYear
            ui.fill(c, rx, ey, rw, rowH - ui.dp(6f), if (sel) 0x2E6EA8D8 else 0x14FFFFFF, ui.dp(4f))
            ui.label(c, e.shortLabel, rx + ui.dp(12f), ey + ui.sp(24f), ui.sp(13.5f), if (sel) ui.blue else ui.ink, bold = sel)
            ui.label(c, "tech ${e.tech}", rx + rw - ui.dp(12f), ey + ui.sp(24f), ui.sp(11f), ui.inkDim, Paint.Align.RIGHT)
            if (ui.rowTapped(rx, ey, rw, rowH - ui.dp(6f), scEras.offset)) {
                g.tardis.targetYear = e.year
            }
            ey += rowH
        }
        ui.endScroll(c, scEras, rx - ui.dp(8f), y + ui.dp(2f), rw + ui.dp(16f), listH)

        // Direct year entry, bottom left. The keypad stays inside the left
        // column so it cannot overlap the readout on the right.
        val fieldH = ui.dp(38f)
        ui.label(c, "OR SET A YEAR DIRECTLY  (negative is BC)", lx, ky - ui.dp(7f), ui.sp(11f), ui.inkDim)
        val setW = ui.dp(84f)
        ui.field(c, lx, ky, lw - setW - ui.dp(8f), fieldH, yearEntry, "-79, 1969, 5e9…", ((t * 2).toInt() % 2) == 0)
        if (ui.button(c, lx + lw - setW, ky, setW, fieldH, "SET", yearEntry.toLongOrNull() != null, ui.amber)) {
            yearEntry.toLongOrNull()?.let {
                g.tardis.targetYear = it
                val band = Eras.bandFor(it)
                g.ticker.say("Temporal coordinates: ${Era.formatYear(it)} — ${band.band}", ui.blue)
            }
        }
        yearEntry = ui.keyboard(c, lx, ky + fieldH + ui.dp(6f), lw, keyH, yearEntry, true)

        // Right of the keypad: what is currently dialled in, and what it was like.
        val info = Eras.bandFor(g.tardis.targetYear)
        ui.readout(c, rx, ky, rw, ui.dp(52f), "SELECTED", "${Era.formatYear(g.tardis.targetYear)} — ${info.band}")
        ui.paragraph(c, info.mood, rx, ky + ui.dp(74f), rw - ui.dp(140f), ui.sp(13f), ui.ink)

        val bw = ui.dp(120f)
        val bh = ui.dp(40f)
        if (ui.button(c, w - pad() - bw - ui.dp(12f), h - pad() - bh - ui.dp(8f), bw, bh, "CONFIRM", true, ui.amber)) {
            g.mode = Mode.CONSOLE
        }
    }

    // ----------------------------------------------------------- ship pages

    private fun rooms(c: Canvas, dt: Float) {
        pageBackdrop(c)
        val i = g.interior
        val top = ui.window(c, pad(), pad(), w - pad() * 2, h - pad() * 2,
            "SHIP ROOMS — WING ${(i?.wing ?: 0) + 1}")
        val lx = pad() + ui.dp(20f)
        val lw = w - pad() * 2 - ui.dp(52f)
        val y = top + ui.dp(10f)
        val listH = h - y - pad() - ui.dp(56f)
        val list = i?.rooms?.filter { it.kind != RoomKind.CORRIDOR_JUNCTION } ?: emptyList()
        val rowH = ui.dp(56f)

        ui.label(
            c, "${list.size} in this wing · ${g.journal.roomsSeen.size} of ${RoomKind.entries.size} kinds seen overall",
            lx, y - ui.dp(4f), ui.sp(11f), ui.inkDim
        )
        ui.beginScroll(c, scRooms, lx - ui.dp(8f), y + ui.dp(4f), lw + ui.dp(24f), listH, list.size * rowH + ui.dp(10f), dt)
        var ry = y + ui.dp(10f)
        for (r in list) {
            ui.fill(c, lx, ry, lw, rowH - ui.dp(6f), 0x14FFFFFF, ui.dp(4f))
            ui.fill(c, lx, ry, ui.dp(4f), rowH - ui.dp(6f), r.kind.accent)
            ui.label(c, r.kind.label, lx + ui.dp(14f), ry + ui.sp(19f), ui.sp(15f), ui.amber, bold = true)
            ui.label(c, clip(r.kind.blurb, lw - ui.dp(30f), ui.sp(12f)), lx + ui.dp(14f), ry + ui.sp(37f), ui.sp(12f), ui.inkDim)
            ry += rowH
        }
        ui.endScroll(c, scRooms, lx - ui.dp(8f), y + ui.dp(4f), lw + ui.dp(24f), listH)
        backButton(c) { g.mode = Mode.CONSOLE }
    }

    private fun shells(c: Canvas, dt: Float) {
        pageBackdrop(c)
        val top = ui.window(c, pad(), pad(), w - pad() * 2, h - pad() * 2, "EXTERIOR SHELL")
        val lx = pad() + ui.dp(20f)
        val lw = w - pad() * 2 - ui.dp(52f)
        val y = top + ui.dp(10f)
        val listH = h - y - pad() - ui.dp(56f)
        val list = ExteriorShell.entries
        val rowH = ui.dp(74f)

        ui.label(
            c,
            if (g.tardis.chameleonWorking) "Chameleon circuit working — pick a shape."
            else "Chameleon circuit broken. Repair it on a rift to change shape.",
            lx, y - ui.dp(4f), ui.sp(11.5f), if (g.tardis.chameleonWorking) ui.good else ui.bad
        )
        ui.beginScroll(c, scShells, lx - ui.dp(8f), y + ui.dp(4f), lw + ui.dp(24f), listH, list.size * rowH + ui.dp(10f), dt)
        var ry = y + ui.dp(10f)
        for (s in list) {
            val unlocked = g.tardis.unlockedShells.contains(s.name)
            val active = g.tardis.shell == s
            ui.fill(c, lx, ry, lw, rowH - ui.dp(8f), if (active) 0x2E6EA8D8 else 0x14FFFFFF, ui.dp(4f))
            val bmp = Sprites.tardis(s, true, 8)
            val sc = (rowH - ui.dp(16f)) / bmp.height
            c.save()
            c.translate(lx + ui.dp(10f), ry + ui.dp(4f))
            c.scale(sc, sc)
            c.drawBitmap(bmp, 0f, 0f, null)
            c.restore()
            val tx = lx + ui.dp(20f) + bmp.width * sc
            ui.label(c, s.label, tx, ry + ui.sp(22f), ui.sp(15f), if (unlocked) ui.amber else ui.inkDim, bold = true)
            ui.label(c, clip(s.blurb, lw - (tx - lx) - ui.dp(90f), ui.sp(11.5f)), tx, ry + ui.sp(40f), ui.sp(11.5f), ui.inkDim)
            ui.label(
                c, if (!unlocked) "LOCKED" else if (active) "FITTED" else "",
                lx + lw - ui.dp(14f), ry + ui.sp(26f), ui.sp(11f), if (unlocked) ui.good else ui.bad, Paint.Align.RIGHT
            )
            if (unlocked && ui.rowTapped(lx, ry, lw, rowH - ui.dp(8f), scShells.offset)) g.setShell(s)
            ry += rowH
        }
        ui.endScroll(c, scShells, lx - ui.dp(8f), y + ui.dp(4f), lw + ui.dp(24f), listH)
        backButton(c) { g.mode = Mode.CONSOLE }
    }

    private fun themes(c: Canvas, dt: Float) {
        pageBackdrop(c)
        val top = ui.window(c, pad(), pad(), w - pad() * 2, h - pad() * 2, "DESKTOP THEME")
        val lx = pad() + ui.dp(20f)
        val lw = w - pad() * 2 - ui.dp(52f)
        val y = top + ui.dp(10f)
        val listH = h - y - pad() - ui.dp(56f)
        val list = DesktopTheme.entries
        val rowH = ui.dp(62f)

        ui.beginScroll(c, scShells, lx - ui.dp(8f), y + ui.dp(4f), lw + ui.dp(24f), listH, list.size * rowH + ui.dp(10f), dt)
        var ry = y + ui.dp(10f)
        for (th in list) {
            val unlocked = g.tardis.unlockedThemes.contains(th.name)
            val active = g.tardis.theme == th
            ui.fill(c, lx, ry, lw, rowH - ui.dp(8f), if (active) 0x2E6EA8D8 else 0x14FFFFFF, ui.dp(4f))
            // Swatch.
            val sw = ui.dp(46f)
            ui.fill(c, lx + ui.dp(10f), ry + ui.dp(8f), sw, rowH - ui.dp(24f), th.floor, ui.dp(3f))
            ui.fill(c, lx + ui.dp(10f), ry + ui.dp(8f), sw / 3f, rowH - ui.dp(24f), th.wall, ui.dp(3f))
            ui.fill(c, lx + ui.dp(10f) + sw * 0.7f, ry + ui.dp(14f), sw * 0.24f, rowH - ui.dp(36f), th.rotor, ui.dp(2f))
            val tx = lx + ui.dp(68f)
            ui.label(c, th.label, tx, ry + ui.sp(22f), ui.sp(15f), if (unlocked) ui.amber else ui.inkDim, bold = true)
            ui.label(c, clip(th.blurb, lw - ui.dp(160f), ui.sp(11.5f)), tx, ry + ui.sp(38f), ui.sp(11.5f), ui.inkDim)
            ui.label(
                c, if (!unlocked) "LOCKED" else if (active) "IN USE" else "",
                lx + lw - ui.dp(14f), ry + ui.sp(26f), ui.sp(11f), if (unlocked) ui.good else ui.bad, Paint.Align.RIGHT
            )
            if (unlocked && ui.rowTapped(lx, ry, lw, rowH - ui.dp(8f), scShells.offset)) {
                g.setTheme(th)
                g.mode = Mode.INTERIOR
            }
            ry += rowH
        }
        ui.endScroll(c, scShells, lx - ui.dp(8f), y + ui.dp(4f), lw + ui.dp(24f), listH)
        backButton(c) { g.mode = Mode.CONSOLE }
    }

    private fun mythDetail(c: Canvas, dt: Float) {
        pageBackdrop(c)
        val d = if (g.mythDetailDest >= 0) Catalogue.byId(g.mythDetailDest) else null
        val top = ui.window(c, pad(), pad(), w - pad() * 2, h - pad() * 2, "WHAT THEY SAY HERE")
        if (d != null) {
            val lx = pad() + ui.dp(24f)
            val cw = w - pad() * 2 - ui.dp(56f)
            val rec = g.mythRecordFor(d.id)
            val year = g.scene?.year ?: g.tardis.currentYear
            val tech = Eras.techAt(year)
            val body = Myths.describe(rec, d, year, tech, Rng(d.seed))
            val level = Myths.levelAt(rec, year, tech)

            ui.label(c, "${d.name} · ${Era.formatYear(year)}", lx, top + ui.sp(20f), ui.sp(17f), ui.amber, bold = true)
            ui.bar(c, lx, top + ui.dp(34f), min(cw, ui.dp(400f)), ui.dp(20f), level / 60f, ui.amberDim, "LEGEND STRENGTH $level")

            val ty = top + ui.dp(66f)
            val listH = h - ty - pad() - ui.dp(56f)
            val contentH = ui.paragraph(null, body, 0f, 0f, cw, ui.sp(15f), 0) + ui.dp(20f)
            ui.beginScroll(c, scMyth, lx - ui.dp(8f), ty, cw + ui.dp(24f), listH, contentH, dt)
            ui.paragraph(c, body, lx, ty + ui.sp(16f), cw, ui.sp(15f), ui.ink)
            ui.endScroll(c, scMyth, lx - ui.dp(8f), ty, cw + ui.dp(24f), listH)
        }
        backButton(c) { g.mode = g.previousMode }
    }

    // ------------------------------------------------------------------ hud

    private fun vortexHud(c: Canvas) {
        val cx = w / 2f
        ui.fill(c, cx - ui.dp(150f), ui.dp(20f), ui.dp(300f), ui.dp(52f), 0xB0121620.toInt(), ui.dp(6f))
        ui.label(c, "IN THE VORTEX", cx, ui.dp(44f), ui.sp(17f), ui.amber, Paint.Align.CENTER, true)
        ui.label(
            c, "hold the ship on centre with the left stick",
            cx, ui.dp(64f), ui.sp(11f), ui.inkDim, Paint.Align.CENTER
        )
        val driftPct = (g.vortexDrift * 60f).coerceIn(0f, 100f)
        ui.bar(c, cx - ui.dp(140f), h - ui.dp(56f), ui.dp(280f), ui.dp(22f), driftPct / 100f,
            if (driftPct > 55f) ui.bad else ui.good, "DRIFT ${driftPct.toInt()}%")
        if (g.tardis.handbrakeOn) {
            ui.label(c, "VWORP", cx, h * 0.5f + ui.sp(60f), ui.sp(28f), (0x40FFFFFF or 0x00E8C070),
                Paint.Align.CENTER, true)
        }
    }

    /** The in-world overlay: status, ticker, and the action cluster. */
    fun hud(c: Canvas) {
        val s = g.scene
        val inWorld = g.mode == Mode.WORLD

        // Top bar.
        val barH = ui.dp(44f)
        ui.fill(c, 0f, 0f, w, barH, 0xA0101420.toInt())
        val here = g.currentDestination
        val where = when {
            g.mode == Mode.INTERIOR -> "ABOARD · ${g.currentRoomName.ifEmpty { "Corridor" }} · wing ${(g.interior?.wing ?: 0) + 1}"
            here != null -> "${here.name} · ${here.biome.label}"
            else -> "In the vortex"
        }
        ui.label(c, where, ui.dp(14f), barH * 0.66f, ui.sp(14f), ui.amber, bold = true)
        val whenTxt = if (g.landed || inWorld) Era.formatYear(g.tardis.currentYear) else "—"
        ui.label(c, whenTxt, w / 2f, barH * 0.66f, ui.sp(14f), ui.blue, Paint.Align.CENTER, true)

        ui.bar(c, w - ui.dp(180f), ui.dp(11f), ui.dp(120f), ui.dp(20f),
            g.tardis.artron / g.tardis.maxArtron, ui.good, "ARTRON ${g.tardis.artron.toInt()}")
        if (ui.button(c, w - ui.dp(54f), ui.dp(5f), ui.dp(48f), ui.dp(34f), "≡", true, 0, true)) {
            g.previousMode = g.mode
            g.mode = Mode.PAUSE
        }

        if (inWorld && s != null) {
            ui.label(
                c, "${s.weather.label} · ${timeName(s.timeOfDay)} · ${s.era.band}",
                ui.dp(14f), barH + ui.sp(16f), ui.sp(11.5f), ui.inkDim
            )
            val remaining = s.events.count { !it.witnessed }
            if (remaining > 0) {
                ui.label(
                    c, "$remaining event${if (remaining > 1) "s" else ""} still to see here",
                    ui.dp(14f), barH + ui.sp(32f), ui.sp(11.5f), ui.amberDim
                )
            }
        }

        // Ticker, bottom left, above the stick area.
        var ty = h - ui.dp(150f)
        for (m in g.ticker.msgs.asReversed()) {
            val alpha = (min(1f, m.life / 1.2f) * 255).toInt().coerceIn(0, 255)
            val col = (alpha shl 24) or (m.colour and 0x00FFFFFF)
            val used = ui.paragraph(c, m.text, ui.dp(14f), ty, w * 0.5f, ui.sp(13f), col)
            ty -= used + ui.dp(6f)
            if (ty < barH + ui.dp(40f)) break
        }

        // Right-hand action cluster.
        val bs = ui.dp(74f)
        val rx = w - bs - ui.dp(18f)
        val by = h - bs - ui.dp(18f)

        val label = g.interactLabel
        if (label != null) {
            ui.fill(c, rx - ui.dp(6f), by - ui.dp(30f), bs + ui.dp(12f), ui.dp(24f), 0xC0121620.toInt(), ui.dp(4f))
            ui.label(
                c, clip(label, bs + ui.dp(6f), ui.sp(9.5f)), rx + bs / 2f, by - ui.dp(13f),
                ui.sp(9.5f), ui.amber, Paint.Align.CENTER, true
            )
        }
        if (roundButton(c, rx, by, bs, "USE", label != null, ui.amber)) g.doInteract()
        if (roundButton(c, rx - bs - ui.dp(12f), by, bs * 0.8f, "SONIC", true, ui.blue)) g.sonicScan()
        if (roundButton(c, rx, by - bs - ui.dp(12f), bs * 0.8f, "RUN", g.runningEnabled, ui.ink)) { /* held, see view */ }

        // Camera controls, top right under the bar.
        val cbW = ui.dp(74f)
        val cbH = ui.dp(34f)
        if (ui.button(c, w - cbW - ui.dp(12f), barH + ui.dp(10f), cbW, cbH, "ROTATE", true, 0, true)) {
            g.renderer.rotation = (g.renderer.rotation + 1) and 3
        }
        if (ui.button(c, w - cbW - ui.dp(12f), barH + ui.dp(50f), cbW, cbH, "ZOOM", true, 0, true)) {
            g.renderer.zoom = when {
                g.renderer.zoom < 0.85f -> 1.0f
                g.renderer.zoom < 1.15f -> 1.45f
                else -> 0.72f
            }
        }
    }

    private fun roundButton(c: Canvas, x: Float, y: Float, size: Float, label: String, enabled: Boolean, colour: Int): Boolean {
        val clicked = ui.tapped(x, y, size, size, enabled)
        val held = ui.heldOn(x, y, size, size)
        ui.fill(c, x, y, size, size, if (!enabled) 0x14FFFFFF else if (held) 0x50FFFFFF else 0x30FFFFFF, size / 2f)
        ui.stroke(c, x, y, size, size, if (enabled) colour else 0xFF3A3E48.toInt(), ui.dp(2f), size / 2f)
        ui.label(
            c, label, x + size / 2f, y + size / 2f + ui.sp(5f), ui.sp(12f),
            if (enabled) colour else 0xFF565C68.toInt(), Paint.Align.CENTER, true
        )
        return clicked
    }

    private fun timeName(t: Float): String = when {
        t < 0.1f || t > 0.92f -> "Deep night"
        t < 0.22f -> "Before dawn"
        t < 0.32f -> "Dawn"
        t < 0.45f -> "Morning"
        t < 0.56f -> "Midday"
        t < 0.68f -> "Afternoon"
        t < 0.78f -> "Evening"
        t < 0.88f -> "Dusk"
        else -> "Night"
    }

    /** The floating stick, drawn where the thumb actually is. */
    fun drawStick(c: Canvas, originX: Float, originY: Float, curX: Float, curY: Float, active: Boolean) {
        if (!active) return
        ui.fill(c, originX - ui.dp(58f), originY - ui.dp(58f), ui.dp(116f), ui.dp(116f), 0x28FFFFFF, ui.dp(58f))
        ui.stroke(c, originX - ui.dp(58f), originY - ui.dp(58f), ui.dp(116f), ui.dp(116f), 0x50E8C070, ui.dp(2f), ui.dp(58f))
        val dx = (curX - originX).coerceIn(-ui.dp(58f), ui.dp(58f))
        val dy = (curY - originY).coerceIn(-ui.dp(58f), ui.dp(58f))
        ui.fill(c, originX + dx - ui.dp(26f), originY + dy - ui.dp(26f), ui.dp(52f), ui.dp(52f), 0x80E8C070.toInt(), ui.dp(26f))
    }
}
