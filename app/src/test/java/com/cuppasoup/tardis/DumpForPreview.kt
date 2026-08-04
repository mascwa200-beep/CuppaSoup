package com.cuppasoup.tardis

import com.cuppasoup.tardis.console.ConsoleBuilder
import com.cuppasoup.tardis.gl.Shaders
import com.cuppasoup.tardis.mesh.Part
import com.cuppasoup.tardis.room.ConsoleRoomBuilder
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.DataOutputStream
import java.io.File

/**
 * Writes the console's geometry and the real shader sources to disk.
 *
 * The offline preview renderer and glslangValidator both consume this, which is
 * what lets the look be iterated on — and every shader be proven to compile for
 * mobile — without an Android device anywhere in the loop.
 */
class DumpForPreview {

    private fun outDir(): File = File("build/preview").apply { mkdirs() }

    @Test
    fun dumpShaders() {
        val d = outDir()
        File(d, "pbr.vert.es").writeText(Shaders.pbrVertex(Shaders.HEADER_ES))
        File(d, "pbr.frag.es").writeText(Shaders.pbrFragment(Shaders.HEADER_ES))
        File(d, "depth.vert.es").writeText(Shaders.HEADER_ES + Shaders.DEPTH_VERT)
        File(d, "depth.frag.es").writeText(Shaders.HEADER_ES + Shaders.DEPTH_FRAG)
        File(d, "pbr.vert.gl").writeText(Shaders.pbrVertex(Shaders.HEADER_DESKTOP))
        File(d, "pbr.frag.gl").writeText(Shaders.pbrFragment(Shaders.HEADER_DESKTOP))
        assertTrue(File(d, "pbr.frag.es").length() > 2000)
    }

    @Test
    fun dumpConsole() {
        val console = ConsoleBuilder.build()
        val room = ConsoleRoomBuilder.build()
        val parts = ArrayList<Pair<String, Part>>()
        for (p in room.parts) parts.add("room" to p)
        for (p in console.staticParts) parts.add("static" to p)
        for (p in console.rotorParts) parts.add("rotor" to p)
        for (c in console.controls) for (p in c.parts) parts.add("ctl:${c.id}" to p)

        val f = File(outDir(), "console.bin")
        DataOutputStream(f.outputStream().buffered(1 shl 20)).use { o ->
            o.writeInt(0x54445331) // "TDS1"
            o.writeInt(parts.size)
            for ((group, p) in parts) {
                o.writeUTF(group)
                o.writeUTF(p.material.name)
                val m = p.material
                o.writeFloat(m.albedo.x); o.writeFloat(m.albedo.y); o.writeFloat(m.albedo.z)
                o.writeFloat(m.metallic); o.writeFloat(m.roughness); o.writeFloat(m.reflectance)
                o.writeFloat(m.emissive.x); o.writeFloat(m.emissive.y); o.writeFloat(m.emissive.z)
                o.writeFloat(m.alpha); o.writeFloat(m.transmission)
                o.writeFloat(m.clearCoat); o.writeFloat(m.clearCoatRoughness)
                o.writeFloat(m.anisotropy); o.writeFloat(m.normalStrength); o.writeFloat(m.tiling)
                o.writeInt(Shaders.patternId(m.pattern))
                val md = p.mesh
                o.writeInt(md.vertexCount)
                o.writeInt(md.indices.size)
                for (v in md.positions) o.writeFloat(v)
                for (v in md.normals) o.writeFloat(v)
                for (v in md.tangents) o.writeFloat(v)
                for (v in md.uvs) o.writeFloat(v)
                for (v in md.indices) o.writeInt(v)
            }
        }

        // The room's practical lights travel with the geometry so the preview
        // lights the scene the way the game will.
        File(outDir(), "lights.txt").printWriter().use { w ->
            for (l in room.lights) {
                val dir = if (l.directional) 0 else 1
                w.println(
                    "${l.position.x} ${l.position.y} ${l.position.z} ${l.range} " +
                        "${l.colour.x} ${l.colour.y} ${l.colour.z} $dir"
                )
            }
        }
        println("ROOM parts=${room.parts.size} triangles=${room.triangleCount} lights=${room.lights.size}")
        val tris = console.triangleCount + room.triangleCount
        println("CONSOLE parts=${parts.size} triangles=$tris file=${f.length() / 1024}KB")
        println("CONSOLE controls=${console.controls.size}")
        for (c in console.controls.take(60)) {
            println("  - ${c.panel.padEnd(15)} ${c.kind.toString().padEnd(8)} ${c.label}")
        }
        assertTrue("console produced no geometry", tris > 20000)
        assertTrue("expected a lot of controls, got ${console.controls.size}", console.controls.size >= 30)
    }
}
