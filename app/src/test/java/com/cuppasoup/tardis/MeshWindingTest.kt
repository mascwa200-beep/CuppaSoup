package com.cuppasoup.tardis

import com.cuppasoup.tardis.math.PI
import com.cuppasoup.tardis.math.Vec3
import com.cuppasoup.tardis.mesh.MeshBuilder
import com.cuppasoup.tardis.mesh.MeshData
import com.cuppasoup.tardis.mesh.ProfilePoint
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

/**
 * Every primitive must face the way it says it does.
 *
 * The renderer culls back faces. A triangle's front is decided by its winding;
 * its shading is decided by its vertex normals. If the two disagree the
 * surface that survives culling is the far inside wall of the object, shaded
 * as though it were the outside — which in a still image of a small symmetric
 * thing looks almost right, and is how most of the curved primitives in this
 * project came to be inside out without anyone noticing.
 *
 * So two properties are held here for everything [MeshBuilder] can make: the
 * winding agrees with the normals, and on a closed convex shape both point
 * away from the middle.
 */
class MeshWindingTest {

    private class Stats(var triangles: Int = 0, var disagree: Int = 0, var inward: Int = 0, var degenerate: Int = 0)

    private fun examine(md: MeshData, convex: Boolean): Stats {
        val st = Stats()
        var cx = 0f; var cy = 0f; var cz = 0f
        for (i in 0 until md.vertexCount) {
            cx += md.positions[i * 3]; cy += md.positions[i * 3 + 1]; cz += md.positions[i * 3 + 2]
        }
        cx /= md.vertexCount; cy /= md.vertexCount; cz /= md.vertexCount

        var t = 0
        while (t < md.indices.size) {
            val i0 = md.indices[t]; val i1 = md.indices[t + 1]; val i2 = md.indices[t + 2]
            t += 3
            fun p(i: Int) = Vec3(md.positions[i * 3], md.positions[i * 3 + 1], md.positions[i * 3 + 2])
            fun n(i: Int) = Vec3(md.normals[i * 3], md.normals[i * 3 + 1], md.normals[i * 3 + 2])
            val a = p(i0); val b = p(i1); val c = p(i2)
            val g = (b - a).cross(c - a)
            val area = g.length()
            if (area < 1e-10f) { st.degenerate++; continue }
            st.triangles++
            val vn = n(i0) + n(i1) + n(i2)
            if (g.dot(vn) <= 0f) st.disagree++
            if (convex) {
                val mid = Vec3((a.x + b.x + c.x) / 3f - cx, (a.y + b.y + c.y) / 3f - cy, (a.z + b.z + c.z) / 3f - cz)
                // A face through the middle of a symmetric shape has no outward
                // side to speak of; only judge those that are clearly off-centre.
                val l = mid.length()
                if (l > 1e-5f && g.dot(mid) / (area * l) < -1e-3f) st.inward++
            }
        }
        return st
    }

    private fun check(name: String, convex: Boolean = true, make: MeshBuilder.() -> Unit) {
        val b = MeshBuilder()
        b.make()
        val md = b.build()
        val st = examine(md, convex)
        assertTrue("$name produced no triangles", st.triangles > 0)
        assertTrue("$name: ${st.disagree} of ${st.triangles} triangles are wound against their normals", st.disagree == 0)
        if (convex) {
            assertTrue("$name: ${st.inward} of ${st.triangles} triangles face inward", st.inward == 0)
        }
    }

    private fun square(h: Float) = listOf(
        floatArrayOf(h, h), floatArrayOf(-h, h), floatArrayOf(-h, -h), floatArrayOf(h, -h)
    )

    @Test fun box() = check("box") { box(0.3f, 0.2f, 0.5f) }

    @Test fun roundedBox() = check("roundedBox") { roundedBox(0.3f, 0.2f, 0.5f, 0.03f, 3) }

    @Test fun roundedBoxWithOneSegment() = check("roundedBox(1)") { roundedBox(0.3f, 0.2f, 0.5f, 0.03f, 1) }

    @Test fun sphere() = check("sphere") { sphere(0.2f, 12, 16) }

    @Test fun torus() = check("torus", convex = false) { torus(0.3f, 0.05f, 24, 10) }

    @Test fun cylinder() = check("cylinder") { cylinder(0.2f, 0.4f, 20) }

    @Test fun cone() = check("cone") { cone(0.2f, 0.1f, 0.4f, 20) }

    @Test fun latheRunningUpward() = check("lathe") {
        lathe(
            listOf(
                ProfilePoint(0.20f, 0f, true), ProfilePoint(0.22f, 0.05f),
                ProfilePoint(0.18f, 0.15f, true), ProfilePoint(0.10f, 0.20f)
            ), 20
        )
    }

    @Test fun latheOverPartOfATurn() = check("lathe arc", convex = false) {
        lathe(listOf(ProfilePoint(0.20f, 0f), ProfilePoint(0.20f, 0.3f)), 12, 0f, PI)
    }

    @Test fun discFacingUp() = check("disc up", convex = false) { disc(0.2f, 0f, 16, true) }

    @Test fun discFacingDown() = check("disc down", convex = false) { disc(0.2f, 0f, 16, false) }

    @Test fun annulusFacingUp() = check("annulus up", convex = false) { disc(0.2f, 0f, 16, true, 0.1f) }

    @Test fun annulusFacingDown() = check("annulus down", convex = false) { disc(0.2f, 0f, 16, false, 0.1f) }

    @Test fun prismOfASquare() = check("prism square") { prism(square(0.2f), 0.3f) }

    @Test fun prismWithChamfers() = check("prism chamfered") { prism(square(0.2f), 0.3f, 0.02f, 0.02f) }

    @Test fun prismTapered() = check("prism tapered") { prism(square(0.2f), 0.3f, 0.01f, 0.01f, taper = 0.8f) }

    @Test fun prismOfAHexagon() = check("prism hexagon") { prism(regularPolygon(6, 0.3f), 0.2f, 0.01f, 0.01f) }

    @Test fun plate() = check("plate") { plate(0.3f, 0.2f, 0.02f, 0.02f, 4) }

    @Test fun ringBetweenTwoSquares() = check("ring", convex = false) { ring(square(0.3f), square(0.2f), 0f, 0.05f) }

    @Test fun tube() = check("tube", convex = false) {
        tube(listOf(Vec3(0f, 0f, 0f), Vec3(0f, 0.2f, 0f), Vec3(0.1f, 0.35f, 0f), Vec3(0.3f, 0.4f, 0f)), 0.02f, 10)
    }

    @Test
    fun aPrismOfASquareIsShadedFlat() {
        // A square post must not be lit like a cylinder: each wall carries its
        // own normal, not one averaged round the corner.
        val md = MeshBuilder().prism(square(0.2f), 0.3f).build()
        var t = 0
        var worst = 1f
        while (t < md.indices.size) {
            val i0 = md.indices[t]; val i1 = md.indices[t + 1]; val i2 = md.indices[t + 2]
            t += 3
            fun p(i: Int) = Vec3(md.positions[i * 3], md.positions[i * 3 + 1], md.positions[i * 3 + 2])
            val g = (p(i1) - p(i0)).cross(p(i2) - p(i0))
            val l = g.length()
            if (l < 1e-10f) continue
            for (i in intArrayOf(i0, i1, i2)) {
                val d = (g.x * md.normals[i * 3] + g.y * md.normals[i * 3 + 1] + g.z * md.normals[i * 3 + 2]) / l
                worst = minOf(worst, d)
            }
        }
        assertTrue("a wall's vertex normals lean ${Math.toDegrees(kotlin.math.acos(worst.toDouble())).toInt()} degrees off its face", worst > 0.98f)
    }

    @Test
    fun aRoundedBoxKeepsItsSize() {
        // The faces must sit at the nominal half-extents, not short of them.
        val md = MeshBuilder().roundedBox(0.3f, 0.2f, 0.5f, 0.03f, 3).build()
        var mx = 0f; var my = 0f; var mz = 0f
        for (i in 0 until md.vertexCount) {
            mx = maxOf(mx, kotlin.math.abs(md.positions[i * 3]))
            my = maxOf(my, kotlin.math.abs(md.positions[i * 3 + 1]))
            mz = maxOf(mz, kotlin.math.abs(md.positions[i * 3 + 2]))
        }
        assertTrue("x extent $mx", kotlin.math.abs(mx - 0.15f) < 1e-4f)
        assertTrue("y extent $my", kotlin.math.abs(my - 0.10f) < 1e-4f)
        assertTrue("z extent $mz", kotlin.math.abs(mz - 0.25f) < 1e-4f)
        // And a flat face must be flat: the +Y face has four vertices at full
        // height whose normals point straight up.
        var flatUp = 0
        for (i in 0 until md.vertexCount) {
            if (kotlin.math.abs(md.positions[i * 3 + 1] - 0.10f) < 1e-5f && md.normals[i * 3 + 1] > 0.999f) flatUp++
        }
        assertTrue("the top face has no flat vertices", flatUp >= 4)
        // Guard against NaNs from a degenerate sample.
        for (v in md.normals) assertTrue(!v.isNaN())
        val len = sqrt(md.normals[0] * md.normals[0] + md.normals[1] * md.normals[1] + md.normals[2] * md.normals[2])
        assertTrue(kotlin.math.abs(len - 1f) < 1e-3f)
    }
}
