package com.cuppasoup.tardis

import com.cuppasoup.tardis.core.Names
import com.cuppasoup.tardis.core.Rng
import com.cuppasoup.tardis.render.Renderer
import com.cuppasoup.tardis.tardis.DesktopTheme
import com.cuppasoup.tardis.tardis.ExteriorShell
import com.cuppasoup.tardis.tardis.Interior
import com.cuppasoup.tardis.tardis.InteriorGen
import com.cuppasoup.tardis.tardis.RoomKind
import com.cuppasoup.tardis.tardis.Tardis
import com.cuppasoup.tardis.world.Actor
import com.cuppasoup.tardis.world.Catalogue
import com.cuppasoup.tardis.world.Destination
import com.cuppasoup.tardis.world.Era
import com.cuppasoup.tardis.world.Eras
import com.cuppasoup.tardis.world.Ground
import com.cuppasoup.tardis.world.MythRecord
import com.cuppasoup.tardis.world.Myths
import com.cuppasoup.tardis.world.Prop
import com.cuppasoup.tardis.world.Scene
import com.cuppasoup.tardis.world.SceneEvent
import com.cuppasoup.tardis.world.TileMap
import com.cuppasoup.tardis.world.WorldGen
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

enum class Mode {
    TITLE, INTERIOR, WORLD, CONSOLE, VORTEX, HINTS, CONTROLS, JOURNAL, SETTINGS,
    PLACE_PICKER, TIME_PICKER, ROOMS, SHELLS, THEMES, PAUSE, MYTH_DETAIL
}

class Player {
    var x = 0f
    var y = 0f
    var facing = 0
    var moving = false
    var running = false
    var bob = 0f
}

/** Everything the player has seen, done and started. */
class Journal {
    val visitedPlaces = LinkedHashMap<Int, Long>()
    val visitedBands = LinkedHashSet<String>()
    val witnessed = LinkedHashSet<String>()
    val artefacts = LinkedHashMap<String, Int>()
    val loreRead = LinkedHashSet<String>()
    val roomsSeen = LinkedHashSet<String>()
    val shellsSeen = LinkedHashSet<String>()
    val log = ArrayList<String>()

    fun note(s: String) {
        log.add(s)
        while (log.size > 400) log.removeAt(0)
    }
}

class Ticker {
    class Msg(val text: String, var life: Float, val colour: Int)

    val msgs = ArrayList<Msg>()

    fun say(text: String, colour: Int = 0xFFD8DCE4.toInt(), life: Float = 5.5f) {
        if (msgs.isNotEmpty() && msgs.last().text == text) return
        msgs.add(Msg(text, life, colour))
        while (msgs.size > 6) msgs.removeAt(0)
    }

    fun update(dt: Float) {
        var i = 0
        while (i < msgs.size) {
            msgs[i].life -= dt
            if (msgs[i].life <= 0f) msgs.removeAt(i) else i++
        }
    }
}

class GameState {

    var mode = Mode.TITLE
    var previousMode = Mode.INTERIOR

    val tardis = Tardis()
    val player = Player()
    val renderer = Renderer()
    val journal = Journal()
    val ticker = Ticker()
    val myths = HashMap<Int, MythRecord>()

    var interior: Interior? = null
    var scene: Scene? = null
    var saveSeed: Long = 0L

    /** Set when the ship is sitting somewhere the player can step out into. */
    var landed = false

    var time = 0f
    var vortexT = 0f
    var vortexSteerX = 0f
    var vortexSteerY = 0f
    var vortexDrift = 0f
    var materialise = 8

    /** What USE will do where the player is standing. */
    var interactLabel: String? = null
    private var interactAction: (() -> Unit)? = null

    var currentRoomName: String = ""
    var lastRoomName: String = ""

    // Picker state, shared by the two catalogue browsers.
    var pickerQuery = ""
    var pickerTypingYear = false
    var pendingDest: Int = -1
    var pendingYear: Long = 2024L
    var mythDetailDest: Int = -1

    var showEventMarkers = true
    var runningEnabled = true
    var uiScale = 1f

    private val rng = Rng(System.nanoTime())

    // ---------------------------------------------------------------- setup

    fun newGame(seed: Long) {
        saveSeed = seed
        myths.clear()
        journal.visitedPlaces.clear()
        journal.witnessed.clear()
        journal.artefacts.clear()
        journal.loreRead.clear()
        journal.roomsSeen.clear()
        journal.log.clear()
        tardis.artron = 100f
        tardis.maxArtron = 100f
        tardis.flightsMade = 0
        tardis.currentDest = -1
        tardis.currentYear = 2024L
        tardis.targetDest = -1
        tardis.targetYear = 2024L
        landed = false
        scene = null
        enterInterior(0)
        journal.note("Stepped aboard. The rotor is still. Nothing has happened yet.")
        ticker.say("The console room. Walk to the column and press USE.")
    }

    fun enterInterior(wing: Int) {
        val i = InteriorGen.generate(tardis.theme, wing, saveSeed)
        interior = i
        tardis.wingsExplored = max(tardis.wingsExplored, wing + 1)
        val wantY = if (wing > 0) i.consoleY else i.consoleY + 5
        placeAt(i.map, i.consoleX, wantY)
        mode = Mode.INTERIOR
        renderer.rotation = 0
        for (r in i.rooms) journal.roomsSeen.add(r.kind.label)
    }

    /**
     * Never drop the player inside geometry. Furnishing is random, so the
     * nominal spawn tile is not guaranteed clear — spiral out to the nearest
     * one that is.
     */
    private fun placeAt(map: TileMap, wx: Int, wy: Int) {
        if (map.walkable(wx, wy)) {
            player.x = wx + 0.5f
            player.y = wy + 0.5f
            return
        }
        for (r in 1..12) {
            for (oy in -r..r) for (ox in -r..r) {
                if (kotlin.math.max(abs(ox), abs(oy)) != r) continue
                if (map.walkable(wx + ox, wy + oy)) {
                    player.x = wx + ox + 0.5f
                    player.y = wy + oy + 0.5f
                    return
                }
            }
        }
        player.x = wx + 0.5f
        player.y = wy + 0.5f
    }

    // --------------------------------------------------------------- update

    fun update(dt: Float, moveX: Float, moveY: Float, run: Boolean) {
        time += dt
        ticker.update(dt)

        when (mode) {
            Mode.INTERIOR -> {
                // A save that failed to rebuild leaves no ship to walk around in.
                val i = interior ?: return
                updateWalk(dt, moveX, moveY, run, i.map)
                updateRoomName()
                resolveInteriorInteraction()
            }
            Mode.WORLD -> {
                val s = scene ?: run { mode = Mode.INTERIOR; return }
                updateWalk(dt, moveX, moveY, run, s.map)
                s.elapsed += dt
                updateActors(dt, s)
                updateEvents(s)
                resolveWorldInteraction()
            }
            Mode.VORTEX -> updateVortex(dt, moveX, moveY)
            else -> {}
        }
    }

    private fun updateWalk(dt: Float, mx: Float, my: Float, run: Boolean, map: TileMap) {
        val mag = sqrt((mx * mx + my * my).toDouble()).toFloat()
        player.running = run && runningEnabled && mag > 0.35f
        if (mag < 0.08f) {
            player.moving = false
            return
        }
        val dir = com.cuppasoup.tardis.render.Iso.inputToWorld(mx, my, renderer.rotation)
        var dx = dir[0]
        var dy = dir[1]
        val dm = sqrt((dx * dx + dy * dy).toDouble()).toFloat()
        if (dm > 0.0001f) { dx /= dm; dy /= dm }

        var speed = if (player.running) 5.4f else 3.2f
        if (map.slow(player.x.toInt(), player.y.toInt())) speed *= 0.55f
        speed *= mag.coerceAtMost(1f)

        val nx = player.x + dx * speed * dt
        val ny = player.y + dy * speed * dt

        // Axis-separated so you slide along walls rather than sticking to them.
        if (canStand(map, nx, player.y)) player.x = nx
        if (canStand(map, player.x, ny)) player.y = ny

        player.moving = true
        player.bob += dt * (if (player.running) 14f else 9f)
        player.facing = facingFrom(dx, dy)
    }

    private fun canStand(map: TileMap, x: Float, y: Float): Boolean {
        val r = 0.28f
        for (ox in intArrayOf(-1, 1)) for (oy in intArrayOf(-1, 1)) {
            if (!map.walkable((x + ox * r).toInt(), (y + oy * r).toInt())) return false
        }
        return true
    }

    private fun facingFrom(dx: Float, dy: Float): Int {
        // Four facings in view space, so the sprite turns with the camera.
        val n = interiorOrSceneSize()
        val vx = com.cuppasoup.tardis.render.Iso.viewXf(dx, dy, 0, renderer.rotation)
        val vy = com.cuppasoup.tardis.render.Iso.viewYf(dx, dy, 0, renderer.rotation)
        return if (abs(vx) > abs(vy)) (if (vx > 0) 0 else 2) else (if (vy > 0) 1 else 3)
    }

    private fun interiorOrSceneSize(): Int = scene?.map?.size ?: (interior?.map?.size ?: 1)

    private fun updateRoomName() {
        val i = interior ?: return
        val r = i.roomAt(player.x, player.y)
        val name = r?.kind?.label ?: "Corridor"
        if (name != currentRoomName) {
            lastRoomName = currentRoomName
            currentRoomName = name
            if (r != null && r.kind != RoomKind.CORRIDOR_JUNCTION) {
                if (journal.roomsSeen.add(r.kind.label)) {
                    journal.note("Found a room aboard: ${r.kind.label}.")
                }
                ticker.say(r.kind.label, 0xFFE8C070.toInt(), 3.5f)
            }
        }
    }

    private fun updateActors(dt: Float, s: Scene) {
        for (a in s.actors) {
            a.sayTimer = max(0f, a.sayTimer - dt)
            a.wanderTimer -= dt
            if (a.wanderTimer <= 0f) {
                a.wanderTimer = rng.nextFloat(1.4f, 5f)
                if (rng.chance(0.45f)) {
                    a.dx = 0f; a.dy = 0f
                } else {
                    val ang = rng.nextFloat(0f, 6.283f)
                    a.dx = kotlin.math.cos(ang.toDouble()).toFloat()
                    a.dy = kotlin.math.sin(ang.toDouble()).toFloat()
                }
            }
            if (a.dx != 0f || a.dy != 0f) {
                val sp = if (a.kind == com.cuppasoup.tardis.world.ActorKind.BEAST) 1.9f else 1.3f
                val nx = a.x + a.dx * sp * dt
                val ny = a.y + a.dy * sp * dt
                // Stay near home, and out of walls.
                if (abs(nx - a.homeX) < 18f && s.map.walkable(nx.toInt(), a.y.toInt())) a.x = nx else a.dx = -a.dx
                if (abs(ny - a.homeY) < 18f && s.map.walkable(a.x.toInt(), ny.toInt())) a.y = ny else a.dy = -a.dy
                a.facing = facingFrom(a.dx, a.dy)
            }
        }
    }

    private fun updateEvents(s: Scene) {
        for (e in s.events) {
            if (!e.announced && e.active(s.elapsed)) {
                e.announced = true
                ticker.say(
                    if (e.fixedPoint) "FIXED POINT — ${e.title}" else "Something is happening: ${e.title}",
                    if (e.fixedPoint) 0xFFE0A050.toInt() else 0xFF9AD0E8.toInt(), 7f
                )
            }
            if (e.active(s.elapsed) && !e.witnessed) {
                val d = abs(player.x - e.x) + abs(player.y - e.y)
                if (d < 4.5f) {
                    e.witnessed = true
                    journal.witnessed.add(e.title)
                    journal.note(
                        "Witnessed \"${e.title}\" on ${s.destination.name}, ${Era.formatYear(s.year)}."
                    )
                    ticker.say("Witnessed: ${e.title}", 0xFF7EC08A.toInt(), 6f)
                }
            }
        }
    }

    // ---------------------------------------------------------- interaction

    private fun resolveInteriorInteraction() {
        val i = interior ?: return
        interactLabel = null
        interactAction = null
        val px = player.x.toInt()
        val py = player.y.toInt()

        if (i.wing == 0 && dist(px, py, i.consoleX, i.consoleY) <= 4.5f) {
            interactLabel = "FLIGHT CONTROLS"
            interactAction = { previousMode = Mode.INTERIOR; mode = Mode.CONSOLE }
            return
        }
        if (i.doorX >= 0 && dist(px, py, i.doorX, i.doorY) <= 2.2f) {
            if (landed) {
                interactLabel = "STEP OUTSIDE"
                interactAction = { stepOutside() }
            } else {
                interactLabel = "DOORS (IN FLIGHT)"
                interactAction = { ticker.say("Not while she is in the vortex. Set coordinates and land first.", 0xFFD07A6A.toInt()) }
            }
            return
        }
        if (dist(px, py, i.deeperX, i.deeperY) <= 1.8f) {
            interactLabel = "DEEPER INTO THE SHIP"
            interactAction = {
                val next = i.wing + 1
                enterInterior(next)
                ticker.say("Wing $next. She keeps making them.", 0xFFE8C070.toInt())
                journal.note("Went deeper into the ship — wing $next.")
            }
            return
        }
        checkPropInteract(i.map, px, py)
    }

    private fun resolveWorldInteraction() {
        val s = scene ?: return
        interactLabel = null
        interactAction = null
        val px = player.x.toInt()
        val py = player.y.toInt()

        if (dist(px, py, s.landingX, s.landingY) <= 2.4f) {
            interactLabel = "ENTER THE SHIP"
            interactAction = { stepInside() }
            return
        }
        // An event you are standing next to.
        for (e in s.events) {
            if (e.active(s.elapsed) && dist(px, py, e.x, e.y) <= 5f) {
                interactLabel = "WATCH: ${e.title.uppercase()}"
                interactAction = {
                    ticker.say(e.detail, 0xFF9AD0E8.toInt(), 9f)
                    if (!e.witnessed) {
                        e.witnessed = true
                        journal.witnessed.add(e.title)
                        journal.note("Witnessed \"${e.title}\" on ${s.destination.name}, ${Era.formatYear(s.year)}.")
                    }
                }
                return
            }
        }
        // Somebody to talk to.
        var nearest: Actor? = null
        var nd = 3f
        for (a in s.actors) {
            if (a.kind == com.cuppasoup.tardis.world.ActorKind.BEAST) continue
            val d = abs(a.x - player.x) + abs(a.y - player.y)
            if (d < nd) { nd = d; nearest = a }
        }
        if (nearest != null) {
            val a = nearest
            interactLabel = "SPEAK TO ${a.name.uppercase()}"
            interactAction = { speakTo(a, s) }
            return
        }
        checkPropInteract(s.map, px, py)
    }

    private fun checkPropInteract(map: TileMap, px: Int, py: Int) {
        for (oy in -1..1) for (ox in -1..1) {
            val x = px + ox
            val y = py + oy
            when (map.propAt(x, y)) {
                Prop.ARTEFACT -> {
                    interactLabel = "TAKE ARTEFACT"
                    interactAction = { takeArtefact(map, x, y) }
                    return
                }
                Prop.LORE_SLATE -> {
                    interactLabel = "READ"
                    interactAction = { readSlate(map, x, y) }
                    return
                }
                Prop.SUPPLY_CACHE -> {
                    interactLabel = "SEARCH CACHE"
                    interactAction = { searchCache(map, x, y) }
                    return
                }
                Prop.RIFT_VENT -> {
                    interactLabel = "TAP THE RIFT"
                    interactAction = { tapRift(map, x, y) }
                    return
                }
                Prop.MYTH_SHRINE, Prop.MYTH_STATUE, Prop.MYTH_MARK, Prop.MYTH_BANNER -> {
                    interactLabel = "EXAMINE"
                    interactAction = { examineMyth() }
                    return
                }
                else -> {}
            }
        }
    }

    fun doInteract() {
        interactAction?.invoke()
    }

    private fun takeArtefact(map: TileMap, x: Int, y: Int) {
        map.setProp(x, y, Prop.NONE)
        val where = scene?.destination?.name ?: "the ship"
        val name = artefactName()
        journal.artefacts[name] = (journal.artefacts[name] ?: 0) + 1
        journal.note("Picked up $name on $where.")
        ticker.say("Took: $name", 0xFF7EC08A.toInt())
        // Occasionally the ship learns a new shape or a new interior from it.
        if (rng.chance(0.16f)) {
            val s = ExteriorShell.entries[rng.nextInt(ExteriorShell.entries.size)]
            if (tardis.unlockedShells.add(s.name)) {
                ticker.say("The chameleon circuit has remembered a shape: ${s.label}", 0xFFE8C070.toInt(), 7f)
                journal.note("The ship remembered an old shell: ${s.label}.")
            }
        } else if (rng.chance(0.16f)) {
            val t = DesktopTheme.entries[rng.nextInt(DesktopTheme.entries.size)]
            if (tardis.unlockedThemes.add(t.name)) {
                ticker.say("A desktop theme surfaced in the archive: ${t.label}", 0xFFE8C070.toInt(), 7f)
                journal.note("Recovered a desktop theme: ${t.label}.")
            }
        }
    }

    private fun artefactName(): String {
        val r = Rng(rng.nextLong())
        val material = r.pick(arrayOf("Brass", "Bone", "Glass", "Obsidian", "Copper", "Ceramic", "Jade", "Iron", "Resin", "Crystal", "Wooden", "Silvered"))
        val thing = r.pick(arrayOf("token", "seal", "dial", "figurine", "key", "tablet", "bead", "ring", "coin", "lens", "whistle", "comb", "buckle", "spindle"))
        val qual = r.pick(arrayOf("", "", "", ", cracked", ", unmarked", ", still warm", ", inscribed", ", worn smooth", ", far too heavy"))
        return "$material $thing$qual"
    }

    private fun readSlate(map: TileMap, x: Int, y: Int) {
        map.setProp(x, y, Prop.NONE)
        val s = scene
        val text = if (s != null) slateText(s) else shipSlateText()
        journal.loreRead.add(text)
        journal.note(text)
        ticker.say(text, 0xFFE8C070.toInt(), 10f)
    }

    private fun slateText(s: Scene): String {
        val r = Rng(rng.nextLong())
        val who = Names.person(r)
        return when (r.nextInt(7)) {
            0 -> "\"$who kept the tally here. ${r.range(3, 900)} days, and then the entries stop.\" — ${s.destination.name}, ${Era.formatYear(s.year)}"
            1 -> "\"The ${s.destination.faction} came, took the census, and left. Nothing else happened that year.\""
            2 -> "\"We do not go past the ridge after dark. That is not superstition. It is a rule.\""
            3 -> "\"Water at the second bell. Rations at the fourth. $who is not to be trusted with either.\""
            4 -> "\"If you are reading this, the relay held. Tell them the relay held.\""
            5 -> "\"Everything here was named twice. The second names are the ones we use.\""
            else -> "\"$who, of ${s.destination.system}. Came a long way. Stayed.\""
        }
    }

    private fun shipSlateText(): String {
        val r = Rng(rng.nextLong())
        return r.pick(arrayOf(
            "A note in the ship's hand: \"Do not open the third door on the left. Not yet.\"",
            "A maintenance log: \"Chameleon circuit — fragment link fused. Left it. She prefers it.\"",
            "A slate in the archive: \"Room count is not a fixed number. Stop trying to make it one.\"",
            "A shopping list, nine hundred years old, in four alphabets. The last item is 'milk'.",
            "\"The cloister bell was tested today. Everyone aboard came running. Good.\"",
            "\"Jettisoned the second library to make Saturday. Worth it.\""
        ))
    }

    private fun searchCache(map: TileMap, x: Int, y: Int) {
        map.setProp(x, y, Prop.NONE)
        val gain = rng.nextFloat(4f, 14f)
        tardis.refuel(gain)
        ticker.say("Salvaged something with a charge in it. +${gain.toInt()} artron.", 0xFF7EC08A.toInt())
        journal.note("Salvaged artron energy from a cache (+${gain.toInt()}).")
    }

    private fun tapRift(map: TileMap, x: Int, y: Int) {
        val gain = rng.nextFloat(30f, 60f)
        tardis.refuel(gain)
        ticker.say("Tapped the rift. +${gain.toInt()} artron.", 0xFF7EC08A.toInt(), 7f)
        journal.note("Refuelled on a rift (+${gain.toInt()} artron).")
        if (!tardis.chameleonWorking && rng.chance(0.5f)) {
            tardis.chameleonWorking = true
            ticker.say("The chameleon circuit has come back on. It will not last.", 0xFFE8C070.toInt(), 8f)
            journal.note("The chameleon circuit repaired itself on a rift.")
        }
        map.setProp(x, y, Prop.NONE)
    }

    private fun examineMyth() {
        val s = scene ?: return
        mythDetailDest = s.destination.id
        previousMode = Mode.WORLD
        mode = Mode.MYTH_DETAIL
    }

    private fun speakTo(a: Actor, s: Scene) {
        val rec = myths[s.destination.id]
        val tech = Eras.techAt(s.year)
        val rumour = Myths.rumour(rec, s.year, tech, rng)
        val line = if (rumour != null && rng.chance(0.55f)) rumour else smallTalk(s, a)
        a.said = line
        a.sayTimer = 6f
        ticker.say("${a.name}: \"$line\"", 0xFFD8DCE4.toInt(), 7f)
    }

    private fun smallTalk(s: Scene, a: Actor): String {
        val r = Rng(a.seed xor s.year)
        return r.pick(arrayOf(
            "You're not from the ${s.destination.system} side, are you.",
            "It's ${Era.formatYear(s.year)}. Same as it was yesterday.",
            "Nothing's grown properly here in two seasons.",
            "If you're looking for work, you're too late and too early.",
            "Mind the ${s.biome.label.lowercase()}. It gets into everything.",
            "The ${s.destination.faction} say it'll be settled by winter. They said that last winter.",
            "You've got the look of someone who's about to cause trouble.",
            "Don't stand there. Nobody stands there.",
            "Weather's ${s.weather.label.lowercase()}. It'll turn.",
            "My family's been on ${s.destination.name} nine generations. Nine.",
            "You want the old road. Everyone wants the old road.",
            "There's nothing out past the markers. That's not an invitation."
        ))
    }

    // ------------------------------------------------------- door in and out

    fun stepOutside() {
        val s = scene ?: return
        mode = Mode.WORLD
        placeAt(s.map, s.landingX, s.landingY + 2)
        renderer.rotation = 0
        val tech = Eras.techAt(s.year)
        val occ = s.destination.occupancyAt(s.year)

        // Being seen is the whole engine of the myth system.
        val chance = Myths.witnessChance(occ, tech)
        if (chance > 0f && rng.chance(chance)) {
            val rec = myths.getOrPut(s.destination.id) { MythRecord(s.destination.id) }
            val before = Myths.levelAt(rec, s.year + 1000, tech)
            rec.record(s.year, rng)
            val strand = Myths.STRANDS[rec.strand.coerceIn(0, Myths.STRANDS.size - 1)]
            ticker.say(
                "You were seen. On ${s.destination.name}, that becomes \"${strand.name}\".",
                0xFFE0A050.toInt(), 8f
            )
            journal.note(
                "Seen on ${s.destination.name} in ${Era.formatYear(s.year)}. " +
                    "Sighting ${rec.sightings}. The story here is \"${strand.name}\"."
            )
            if (before == 0) {
                ticker.say("Come back to this place later and see what they made of it.", 0xFFE8C070.toInt(), 8f)
            }
        } else if (occ <= 0.02f) {
            ticker.say("Nobody here to see the ship arrive.", 0xFF8A90A0.toInt())
        }

        val myth = Myths.levelAt(myths[s.destination.id], s.year, tech)
        if (myth > 0) {
            ticker.say("They know this shape here. There are marks on things.", 0xFFE0A050.toInt(), 7f)
        }
    }

    fun stepInside() {
        val i = interior ?: return
        mode = Mode.INTERIOR
        placeAt(i.map, i.doorX, i.doorY - 2)
        renderer.rotation = 0
    }

    // ---------------------------------------------------------------- flight

    fun canFly(): Boolean {
        if (tardis.randomiserOn) return true
        return tardis.targetDest >= 0
    }

    fun flightCost(): Float {
        val sameDest = tardis.targetDest == tardis.currentDest
        return tardis.costOf(tardis.currentYear, tardis.targetYear, sameDest)
    }

    fun dematerialise() {
        val cost = flightCost()
        if (!tardis.canAfford(cost)) {
            ticker.say("Not enough artron energy. Jettison a room, or find a rift.", 0xFFD07A6A.toInt(), 8f)
            return
        }
        if (!canFly()) {
            ticker.say("No coordinates set. Pick a place, or switch on the randomiser.", 0xFFD07A6A.toInt(), 7f)
            return
        }
        tardis.spend(cost)
        landed = false
        mode = Mode.VORTEX
        vortexT = 0f
        vortexDrift = 0f
        vortexSteerX = 0f
        vortexSteerY = 0f
        materialise = 0
        ticker.say(
            if (tardis.handbrakeOn) "Handbrake engaged. She is going to make the noise." else "Brakes off. Silent running.",
            0xFF9AD0E8.toInt(), 5f
        )
    }

    private fun updateVortex(dt: Float, mx: Float, my: Float) {
        vortexT += dt
        // Steering: the helmic regulator, flown by hand.
        vortexSteerX += mx * dt * 220f
        vortexSteerY += my * dt * 220f
        vortexSteerX *= 0.97f
        vortexSteerY *= 0.97f
        // Turbulence pushes you off centre and you have to correct for it.
        val push = kotlin.math.sin((vortexT * 1.7f).toDouble()).toFloat() * 60f +
            kotlin.math.sin((vortexT * 0.9f + 2f).toDouble()).toFloat() * 40f
        vortexSteerX += push * dt * (if (tardis.stabiliserOn) 0.4f else 1f)
        val off = sqrt((vortexSteerX * vortexSteerX + vortexSteerY * vortexSteerY).toDouble()).toFloat()
        vortexDrift += (off / 300f) * dt
        if (vortexT > 7.5f) land()
    }

    private fun land() {
        val flightRng = Rng(rng.nextLong())
        var destId = tardis.targetDest
        var year = tardis.targetYear

        val drift = (tardis.landingDrift(flightRng) + vortexDrift * 0.35f).coerceIn(0f, 1.6f)

        if (tardis.randomiserOn) {
            val d = Catalogue.randomAlive(flightRng, year)
            destId = d.id
            year = jitterYear(flightRng, year, 1.4f)
            ticker.say("Randomiser engaged. She has picked somewhere.", 0xFFE8C070.toInt(), 6f)
        } else {
            if (destId < 0) destId = Catalogue.random(flightRng).id
            // A bad enough landing puts you somewhere else entirely.
            if (drift > 0.62f && flightRng.chance((drift - 0.5f).coerceIn(0f, 0.8f))) {
                val d = Catalogue.random(flightRng)
                destId = d.id
                ticker.say("Off course. That is not where you set.", 0xFFD07A6A.toInt(), 7f)
            }
            year = jitterYear(flightRng, year, drift)
        }

        val dest = Catalogue.byId(destId)
        tardis.lastLandingDest = tardis.currentDest
        tardis.lastLandingYear = tardis.currentYear
        tardis.hasFastReturn = tardis.lastLandingDest >= 0
        tardis.currentDest = destId
        tardis.currentYear = year
        tardis.flightsMade++
        landed = true

        val tech = Eras.techAt(year)
        val mythLevel = Myths.levelAt(myths[destId], year, tech)
        scene = WorldGen.generate(dest, year, mythLevel, flightRng.nextLong())

        journal.visitedPlaces.putIfAbsent(destId, year)
        journal.visitedBands.add(Eras.bandFor(year).band)
        journal.note("Landed on ${dest.name}, ${Era.formatYear(year)}. ${dest.kind.label}, ${dest.biome.label}.")

        mode = Mode.INTERIOR
        materialise = 8
        val i = interior
        if (i != null && i.doorX >= 0) placeAt(i.map, i.doorX, i.doorY - 3)
        ticker.say("Landed. ${dest.name}, ${Era.formatYear(year)}.", 0xFF7EC08A.toInt(), 8f)
        ticker.say("Scanner: ${dest.blurb}", 0xFFD8DCE4.toInt(), 10f)
        if (i != null && i.wing != 0) enterInterior(0)
    }

    private fun jitterYear(r: Rng, year: Long, drift: Float): Long {
        if (drift <= 0.02f) return year
        // The error scales with how far out you already are in time.
        val magnitude = max(4.0, abs(year).toDouble() * 0.00002 + 30.0)
        val off = (r.gaussian() * drift * magnitude).toLong()
        return year + off
    }

    fun fastReturn() {
        if (!tardis.hasFastReturn) {
            ticker.say("Nowhere to go back to yet.", 0xFFD07A6A.toInt())
            return
        }
        tardis.targetDest = tardis.lastLandingDest
        tardis.targetYear = tardis.lastLandingYear
        ticker.say("Fast return set: ${Catalogue.byId(tardis.targetDest).name}.", 0xFF9AD0E8.toInt())
        dematerialise()
    }

    fun jettisonRoom() {
        val i = interior ?: return
        val candidates = i.rooms.filter { it.kind != RoomKind.CONSOLE_ROOM && it.kind != RoomKind.CORRIDOR_JUNCTION }
        if (candidates.isEmpty()) {
            ticker.say("Nothing left in this wing to throw away.", 0xFFD07A6A.toInt())
            return
        }
        val victim = candidates[rng.nextInt(candidates.size)]
        val gain = tardis.jettison()
        tardis.refuel(gain)
        ticker.say("Jettisoned the ${victim.kind.label}. +${gain.toInt()} artron. It is not coming back.", 0xFFE0A050.toInt(), 9f)
        journal.note("Jettisoned the ${victim.kind.label} for thrust.")
        // Regenerate the wing without it.
        val newI = InteriorGen.generate(tardis.theme, i.wing, saveSeed + tardis.roomsJettisoned * 7919L)
        interior = newI
        placeAt(newI.map, newI.consoleX, newI.consoleY + 4)
    }

    fun setTheme(t: DesktopTheme) {
        tardis.theme = t
        val i = interior ?: return
        val newI = InteriorGen.generate(t, i.wing, saveSeed)
        interior = newI
        placeAt(newI.map, newI.consoleX, newI.consoleY + 4)
        ticker.say("Desktop theme: ${t.label}.", 0xFFE8C070.toInt())
        journal.note("Changed the desktop theme to ${t.label}.")
    }

    fun setShell(s: ExteriorShell) {
        if (!tardis.chameleonWorking && s != ExteriorShell.POLICE_BOX_MK1) {
            ticker.say("The chameleon circuit is broken. She stays a police box.", 0xFFD07A6A.toInt(), 7f)
            return
        }
        tardis.shell = s
        journal.shellsSeen.add(s.label)
        ticker.say("Exterior: ${s.label}.", 0xFFE8C070.toInt())
    }

    // -------------------------------------------------------------- helpers

    private fun dist(ax: Int, ay: Int, bx: Int, by: Int): Float {
        val dx = (ax - bx).toFloat()
        val dy = (ay - by).toFloat()
        return sqrt((dx * dx + dy * dy).toDouble()).toFloat()
    }

    fun sonicScan() {
        val map = if (mode == Mode.WORLD) scene?.map else interior?.map
        if (map == null) return
        var artefacts = 0
        var slates = 0
        var caches = 0
        var rifts = 0
        val px = player.x.toInt()
        val py = player.y.toInt()
        for (oy in -9..9) for (ox in -9..9) {
            when (map.propAt(px + ox, py + oy)) {
                Prop.ARTEFACT -> artefacts++
                Prop.LORE_SLATE -> slates++
                Prop.SUPPLY_CACHE -> caches++
                Prop.RIFT_VENT -> rifts++
                else -> {}
            }
        }
        val bits = ArrayList<String>()
        if (artefacts > 0) bits.add("$artefacts artefact${if (artefacts > 1) "s" else ""}")
        if (slates > 0) bits.add("$slates record${if (slates > 1) "s" else ""}")
        if (caches > 0) bits.add("$caches cache${if (caches > 1) "s" else ""}")
        if (rifts > 0) bits.add("$rifts rift vent${if (rifts > 1) "s" else ""}")
        if (bits.isEmpty()) {
            ticker.say("Sonic: nothing within range worth the battery.", 0xFF8A90A0.toInt())
        } else {
            ticker.say("Sonic: ${bits.joinToString(", ")} nearby.", 0xFF9AD0E8.toInt(), 7f)
        }
        val s = scene
        if (s != null && mode == Mode.WORLD) {
            ticker.say(
                "Atmosphere ${if (s.biome.indoors) "regulated" else "breathable"}. " +
                    "Local era: ${s.era.band}.", 0xFF8A90A0.toInt(), 6f
            )
        }
    }

    /** Everything that needs sorting with the terrain this frame. */
    fun sceneDrawables(): List<Renderer.Drawable> {
        val out = ArrayList<Renderer.Drawable>()
        val s = scene
        if (mode == Mode.WORLD && s != null) {
            for (a in s.actors) {
                out.add(Renderer.Drawable(Renderer.KIND_ACTOR, a.x, a.y, a, a.tint, a.facing))
            }
            out.add(
                Renderer.Drawable(
                    Renderer.KIND_TARDIS, s.landingX + 0.5f, s.landingY + 0.5f,
                    tardis.shell, 0, 8
                )
            )
            if (showEventMarkers) {
                for (e in s.events) {
                    if (e.active(s.elapsed) && !e.witnessed) {
                        out.add(Renderer.Drawable(Renderer.KIND_MARKER, e.x + 0.5f, e.y + 0.5f, e, (time * 40).toInt(), 0))
                    }
                }
            }
        }
        out.add(Renderer.Drawable(Renderer.KIND_PLAYER, player.x, player.y, player, 0xFF3E5A78.toInt(), player.facing))
        return out
    }

    val currentDestination: Destination? get() = if (tardis.currentDest >= 0) Catalogue.byId(tardis.currentDest) else null

    fun mythRecordFor(id: Int): MythRecord? = myths[id]
}
