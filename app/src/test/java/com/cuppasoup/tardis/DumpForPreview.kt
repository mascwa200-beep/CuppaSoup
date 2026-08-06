package com.cuppasoup.tardis

import com.cuppasoup.tardis.console.ConsoleBuilder
import com.cuppasoup.tardis.gl.PostShaders
import com.cuppasoup.tardis.gl.Shaders
import com.cuppasoup.tardis.char.Doctor
import com.cuppasoup.tardis.char.Locomotion
import com.cuppasoup.tardis.mesh.MeshData
import com.cuppasoup.tardis.mesh.Part
import com.cuppasoup.tardis.room.ConsoleRoomBuilder
import com.cuppasoup.tardis.room.RoomLight
import com.cuppasoup.tardis.world.Destination
import com.cuppasoup.tardis.world.Doorway
import com.cuppasoup.tardis.world.PoliceBox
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

    /** Applies a bone transform to a mesh, so a posed figure can be dumped flat. */
    private fun bake(md: MeshData, m: com.cuppasoup.tardis.math.Mat4): MeshData {
        val pos = FloatArray(md.positions.size)
        val nrm = FloatArray(md.normals.size)
        val tan = FloatArray(md.tangents.size)
        val v = com.cuppasoup.tardis.math.Vec3()
        val o = com.cuppasoup.tardis.math.Vec3()
        for (i in 0 until md.vertexCount) {
            v.set(md.positions[i * 3], md.positions[i * 3 + 1], md.positions[i * 3 + 2])
            m.transformPoint(v, o)
            pos[i * 3] = o.x; pos[i * 3 + 1] = o.y; pos[i * 3 + 2] = o.z
            v.set(md.normals[i * 3], md.normals[i * 3 + 1], md.normals[i * 3 + 2])
            m.transformDirection(v, o).normalise()
            nrm[i * 3] = o.x; nrm[i * 3 + 1] = o.y; nrm[i * 3 + 2] = o.z
            v.set(md.tangents[i * 4], md.tangents[i * 4 + 1], md.tangents[i * 4 + 2])
            m.transformDirection(v, o).normalise()
            tan[i * 4] = o.x; tan[i * 4 + 1] = o.y; tan[i * 4 + 2] = o.z
            tan[i * 4 + 3] = md.tangents[i * 4 + 3]
        }
        return MeshData(pos, nrm, tan, md.uvs.copyOf(), md.indices.copyOf())
    }

    @Test
    fun dumpShaders() {
        val d = outDir()
        File(d, "pbr.vert.es").writeText(Shaders.pbrVertex(Shaders.HEADER_ES))
        File(d, "pbr.frag.es").writeText(Shaders.pbrFragment(Shaders.HEADER_ES))
        File(d, "depth.vert.es").writeText(Shaders.HEADER_ES + Shaders.DEPTH_VERT)
        File(d, "depth.frag.es").writeText(Shaders.HEADER_ES + Shaders.DEPTH_FRAG)
        File(d, "fardepth.vert.es").writeText(Shaders.HEADER_ES + PostShaders.FAR_DEPTH_VERT)
        File(d, "fardepth.frag.es").writeText(Shaders.HEADER_ES + PostShaders.FAR_DEPTH_FRAG)
        File(d, "bright.frag.es").writeText(Shaders.HEADER_ES + PostShaders.BRIGHT_FRAG)
        File(d, "blur.frag.es").writeText(Shaders.HEADER_ES + PostShaders.BLUR_FRAG)
        File(d, "composite.frag.es").writeText(Shaders.HEADER_ES + PostShaders.COMPOSITE_FRAG)
        File(d, "fullscreen.vert.es").writeText(Shaders.HEADER_ES + PostShaders.FULLSCREEN_VERT)
        File(d, "pbr.vert.gl").writeText(Shaders.pbrVertex(Shaders.HEADER_DESKTOP))
        File(d, "pbr.frag.gl").writeText(Shaders.pbrFragment(Shaders.HEADER_DESKTOP))
        assertTrue(File(d, "pbr.frag.es").length() > 2000)
    }

    @Test
    fun dumpConsole() {
        val console = ConsoleBuilder.build()
        val room = ConsoleRoomBuilder.build()
        val box = PoliceBox.build()
        val dest = Destination.build()
        val parts = ArrayList<Pair<String, Part>>()
        for (p in room.parts) parts.add("room" to p)
        for (p in console.staticParts) parts.add("static" to p)
        for (p in console.rotorParts) parts.add("rotor" to p)
        for (c in console.controls) for (p in c.parts) parts.add("ctl:${c.id}" to p)
        // The exterior travels in the same file under its own group prefix, so
        // the preview can render both spaces and the doorway between them.
        for (p in dest.parts) parts.add("ext:dest" to p)
        for (p in box.shell) parts.add("ext:box" to p)
        // The leaves are console room geometry — they hang on the interior
        // doorway and swing into the room, so they belong to the near space.
        for (p in box.leftLeaf) parts.add("leafL" to p)
        for (p in box.rightLeaf) parts.add("leafR" to p)

        // The Doctor, posed and baked into world space. The preview renders a
        // static dump, so the pose has to be chosen here rather than animated —
        // mid-stride with a hand on the console, which is the shot worth
        // judging.
        run {
            val skel = Doctor.skeleton()
            val loco = Locomotion()
            // Ramp the gait and settle on a phase first — that simulation walks
            // him several metres — then put him where the shot wants him.
            repeat(200) { loco.update(1f / 60f, true, 0f) }
            while (loco.phase < 0.62f || loco.phase > 0.68f) loco.update(1f / 60f, true, 0f)
            loco.position.set(0f, 0f, -1.42f)
            loco.apply(skel, reachR = com.cuppasoup.tardis.math.Vec3(0.30f, 1.06f, -0.66f))
            for (bp in Doctor.build()) {
                val m = Doctor.transformOf(skel, bp)
                parts.add("doctor" to Part(bp.part.name, bake(bp.part.mesh, m), bp.part.material))
            }
        }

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

        // The practical lights travel with the geometry so the preview lights
        // each space the way the game will.
        fun writeLights(name: String, lights: List<RoomLight>) {
            File(outDir(), name).printWriter().use { w ->
                for (l in lights) {
                    val dir = if (l.directional) 0 else 1
                    w.println(
                        "${l.position.x} ${l.position.y} ${l.position.z} ${l.range} " +
                            "${l.colour.x} ${l.colour.y} ${l.colour.z} $dir"
                    )
                }
            }
        }
        writeLights("lights.txt", room.lights)
        writeLights("lights_exterior.txt", dest.lights + box.lights)

        // Hinges and swing, so the preview opens the doors the same way the
        // renderer does instead of always drawing them shut.
        File(outDir(), "doors.txt").printWriter().use { w ->
            w.println(
                "leafL ${box.leftHinge.x} ${box.leftHinge.y} ${box.leftHinge.z} " +
                    "${PoliceBox.LEFT_LEAF_SIGN} ${PoliceBox.DOOR_SWING}"
            )
            w.println(
                "leafR ${box.rightHinge.x} ${box.rightHinge.y} ${box.rightHinge.z} " +
                    "${PoliceBox.RIGHT_LEAF_SIGN} ${PoliceBox.DOOR_SWING}"
            )
        }

        // Both ends of the doorway, so the preview can build the same portal
        // the renderer does rather than a hand-typed copy that can drift.
        File(outDir(), "portal.txt").printWriter().use { w ->
            for (p in listOf(Doorway.interiorPortal(), Doorway.exteriorPortal())) {
                w.println(
                    "${p.name} ${p.position.x} ${p.position.y} ${p.position.z} " +
                        "${p.normal.x} ${p.normal.y} ${p.normal.z} ${p.width} ${p.height}"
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
