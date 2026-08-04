package com.cuppasoup.tardis.core

import android.content.Context
import com.cuppasoup.tardis.GameState
import com.cuppasoup.tardis.Mode
import com.cuppasoup.tardis.tardis.DesktopTheme
import com.cuppasoup.tardis.tardis.ExteriorShell
import com.cuppasoup.tardis.world.Catalogue
import com.cuppasoup.tardis.world.Eras
import com.cuppasoup.tardis.world.MythRecord
import com.cuppasoup.tardis.world.Myths
import com.cuppasoup.tardis.world.WorldGen
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * One save slot, written as JSON.
 *
 * The world itself is never stored — it is regenerated from the seed, which is
 * the whole reason generation is deterministic. What gets written is the small
 * set of things the player actually changed: where they are, what they have
 * found, and, most importantly, which places remember them.
 */
object Save {

    private const val FILE = "vortex.save"
    private const val VERSION = 1

    fun file(ctx: Context): File = File(ctx.filesDir, FILE)

    fun exists(ctx: Context): Boolean = file(ctx).let { it.exists() && it.length() > 8 }

    fun delete(ctx: Context) {
        runCatching { file(ctx).delete() }
    }

    fun write(ctx: Context, g: GameState) {
        runCatching {
            val root = JSONObject()
            root.put("v", VERSION)
            root.put("seed", g.saveSeed)
            root.put("landed", g.landed)
            root.put("mode", if (g.mode == Mode.WORLD) "world" else "interior")
            root.put("px", g.player.x.toDouble())
            root.put("py", g.player.y.toDouble())
            root.put("uiScale", g.uiScale.toDouble())
            root.put("markers", g.showEventMarkers)
            root.put("runOk", g.runningEnabled)

            val t = JSONObject()
            val td = g.tardis
            t.put("shell", td.shell.name)
            t.put("theme", td.theme.name)
            t.put("artron", td.artron.toDouble())
            t.put("maxArtron", td.maxArtron.toDouble())
            t.put("handbrake", td.handbrakeOn)
            t.put("randomiser", td.randomiserOn)
            t.put("stabiliser", td.stabiliserOn)
            t.put("zigzag", td.zigzagPlotter)
            t.put("chameleon", td.chameleonWorking)
            t.put("currentDest", td.currentDest)
            t.put("currentYear", td.currentYear)
            t.put("targetDest", td.targetDest)
            t.put("targetYear", td.targetYear)
            t.put("lastDest", td.lastLandingDest)
            t.put("lastYear", td.lastLandingYear)
            t.put("hasFastReturn", td.hasFastReturn)
            t.put("flights", td.flightsMade)
            t.put("jettisoned", td.roomsJettisoned)
            t.put("wings", td.wingsExplored)
            t.put("wing", g.interior?.wing ?: 0)
            t.put("shells", JSONArray(td.unlockedShells.toList()))
            t.put("themes", JSONArray(td.unlockedThemes.toList()))
            root.put("tardis", t)

            val m = JSONArray()
            for ((id, rec) in g.myths) {
                if (rec.sightings <= 0) continue
                val o = JSONObject()
                o.put("id", id)
                o.put("n", rec.sightings)
                o.put("first", rec.firstSeenYear)
                o.put("last", rec.lastSeenYear)
                o.put("strand", rec.strand)
                o.put("years", JSONArray(rec.seenYears))
                m.put(o)
            }
            root.put("myths", m)

            val j = JSONObject()
            val places = JSONArray()
            for ((id, year) in g.journal.visitedPlaces) {
                places.put(JSONObject().put("id", id).put("y", year))
            }
            j.put("places", places)
            j.put("bands", JSONArray(g.journal.visitedBands.toList()))
            j.put("witnessed", JSONArray(g.journal.witnessed.toList()))
            j.put("lore", JSONArray(g.journal.loreRead.toList()))
            j.put("rooms", JSONArray(g.journal.roomsSeen.toList()))
            j.put("log", JSONArray(g.journal.log.takeLast(200)))
            val arts = JSONObject()
            for ((k, v) in g.journal.artefacts) arts.put(k, v)
            j.put("artefacts", arts)
            root.put("journal", j)

            file(ctx).writeText(root.toString())
        }
    }

    /** Returns true if a save was loaded and the state is usable. */
    fun read(ctx: Context, g: GameState): Boolean {
        return runCatching {
            val f = file(ctx)
            if (!f.exists()) return false
            val root = JSONObject(f.readText())

            g.saveSeed = root.optLong("seed", System.nanoTime())
            g.uiScale = root.optDouble("uiScale", 1.0).toFloat()
            g.showEventMarkers = root.optBoolean("markers", true)
            g.runningEnabled = root.optBoolean("runOk", true)

            val td = g.tardis
            val t = root.optJSONObject("tardis") ?: JSONObject()
            td.shell = ExteriorShell.byName(t.optString("shell", ExteriorShell.POLICE_BOX_MK1.name))
            td.theme = DesktopTheme.byName(t.optString("theme", DesktopTheme.CORAL.name))
            td.artron = t.optDouble("artron", 100.0).toFloat()
            td.maxArtron = t.optDouble("maxArtron", 100.0).toFloat()
            td.handbrakeOn = t.optBoolean("handbrake", true)
            td.randomiserOn = t.optBoolean("randomiser", false)
            td.stabiliserOn = t.optBoolean("stabiliser", true)
            td.zigzagPlotter = t.optBoolean("zigzag", false)
            td.chameleonWorking = t.optBoolean("chameleon", false)
            td.currentDest = t.optInt("currentDest", -1)
            td.currentYear = t.optLong("currentYear", 2024L)
            td.targetDest = t.optInt("targetDest", -1)
            td.targetYear = t.optLong("targetYear", 2024L)
            td.lastLandingDest = t.optInt("lastDest", -1)
            td.lastLandingYear = t.optLong("lastYear", 0L)
            td.hasFastReturn = t.optBoolean("hasFastReturn", false)
            td.flightsMade = t.optInt("flights", 0)
            td.roomsJettisoned = t.optInt("jettisoned", 0)
            td.wingsExplored = t.optInt("wings", 1)

            td.unlockedShells.clear()
            val sh = t.optJSONArray("shells")
            if (sh != null) for (i in 0 until sh.length()) td.unlockedShells.add(sh.getString(i))
            if (td.unlockedShells.isEmpty()) td.unlockedShells.add(ExteriorShell.POLICE_BOX_MK1.name)

            td.unlockedThemes.clear()
            val th = t.optJSONArray("themes")
            if (th != null) for (i in 0 until th.length()) td.unlockedThemes.add(th.getString(i))
            if (td.unlockedThemes.isEmpty()) td.unlockedThemes.add(DesktopTheme.CORAL.name)

            g.myths.clear()
            val m = root.optJSONArray("myths")
            if (m != null) for (i in 0 until m.length()) {
                val o = m.getJSONObject(i)
                val rec = MythRecord(
                    destId = o.optInt("id"),
                    sightings = o.optInt("n"),
                    firstSeenYear = o.optLong("first", Long.MAX_VALUE),
                    lastSeenYear = o.optLong("last", Long.MIN_VALUE),
                    strand = o.optInt("strand", 0)
                )
                val ys = o.optJSONArray("years")
                if (ys != null) for (k in 0 until ys.length()) rec.seenYears.add(ys.getLong(k))
                g.myths[rec.destId] = rec
            }

            val j = root.optJSONObject("journal") ?: JSONObject()
            g.journal.visitedPlaces.clear()
            j.optJSONArray("places")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    g.journal.visitedPlaces[o.optInt("id")] = o.optLong("y")
                }
            }
            g.journal.visitedBands.clear()
            j.optJSONArray("bands")?.let { for (i in 0 until it.length()) g.journal.visitedBands.add(it.getString(i)) }
            g.journal.witnessed.clear()
            j.optJSONArray("witnessed")?.let { for (i in 0 until it.length()) g.journal.witnessed.add(it.getString(i)) }
            g.journal.loreRead.clear()
            j.optJSONArray("lore")?.let { for (i in 0 until it.length()) g.journal.loreRead.add(it.getString(i)) }
            g.journal.roomsSeen.clear()
            j.optJSONArray("rooms")?.let { for (i in 0 until it.length()) g.journal.roomsSeen.add(it.getString(i)) }
            g.journal.log.clear()
            j.optJSONArray("log")?.let { for (i in 0 until it.length()) g.journal.log.add(it.getString(i)) }
            g.journal.artefacts.clear()
            j.optJSONObject("artefacts")?.let { obj ->
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    g.journal.artefacts[k] = obj.optInt(k)
                }
            }

            // Rebuild the ship, then the world under it, from seeds.
            g.enterInterior(t.optInt("wing", 0))
            g.landed = root.optBoolean("landed", false)
            if (g.landed && td.currentDest >= 0) {
                val dest = Catalogue.byId(td.currentDest)
                val tech = Eras.techAt(td.currentYear)
                val myth = Myths.levelAt(g.myths[dest.id], td.currentYear, tech)
                g.scene = WorldGen.generate(dest, td.currentYear, myth, td.currentDest.toLong())
            }
            if (root.optString("mode") == "world" && g.scene != null) {
                g.mode = Mode.WORLD
                g.player.x = root.optDouble("px", g.scene!!.landingX.toDouble()).toFloat()
                g.player.y = root.optDouble("py", g.scene!!.landingY + 2.0).toFloat()
            } else {
                g.mode = Mode.INTERIOR
            }
            true
        }.getOrDefault(false)
    }
}
