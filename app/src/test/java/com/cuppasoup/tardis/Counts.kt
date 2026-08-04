package com.cuppasoup.tardis

import com.cuppasoup.tardis.tardis.DesktopTheme
import com.cuppasoup.tardis.tardis.ExteriorShell
import com.cuppasoup.tardis.tardis.RoomKind
import com.cuppasoup.tardis.world.Biome
import com.cuppasoup.tardis.world.Catalogue
import com.cuppasoup.tardis.world.Eras
import com.cuppasoup.tardis.world.Events
import com.cuppasoup.tardis.world.Myths
import com.cuppasoup.tardis.world.Prop
import org.junit.Assert.assertTrue
import org.junit.Test

/** Guards the headline content counts so a refactor cannot quietly shrink the game. */
class Counts {

    @Test
    fun thereIsEnoughOfEverything() {
        val report = buildString {
            appendLine("destinations : ${Catalogue.size} (${Catalogue.canonical.size} hand-written)")
            appendLine("era presets  : ${Eras.size} across ${Eras.bandNames.size} bands")
            appendLine("year range   : ${Eras.all.minOf { it.year }} .. ${Eras.all.maxOf { it.year }}")
            appendLine("room types   : ${RoomKind.entries.size}")
            appendLine("shells       : ${ExteriorShell.entries.size}")
            appendLine("themes       : ${DesktopTheme.entries.size}")
            appendLine("biomes       : ${Biome.entries.size}")
            appendLine("props        : ${Prop.entries.size}")
            appendLine("events       : ${Events.archetypeCount}")
            appendLine("myth strands : ${Myths.STRANDS.size}")
        }
        println(report)

        assertTrue(report, Catalogue.size >= 1000)
        assertTrue(report, Eras.size >= 2000)
        assertTrue(report, RoomKind.entries.size >= 100)
        assertTrue(report, ExteriorShell.entries.size >= 30)
        assertTrue(report, DesktopTheme.entries.size >= 15)
        assertTrue(report, Biome.entries.size >= 30)
        assertTrue(report, Events.archetypeCount >= 50)
        assertTrue(report, Myths.STRANDS.size >= 10)
        assertTrue(report, Eras.all.minOf { it.year } <= -13_000_000_000L)
        assertTrue(report, Eras.all.maxOf { it.year } >= 10_000_000_000_000L)
    }
}
