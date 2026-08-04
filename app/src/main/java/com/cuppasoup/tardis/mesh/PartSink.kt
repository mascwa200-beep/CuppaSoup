package com.cuppasoup.tardis.mesh

import com.cuppasoup.tardis.math.Mat4
import com.cuppasoup.tardis.math.Vec3
import com.cuppasoup.tardis.render.Material

/** One drawable chunk: geometry with a single material. */
class Part(val name: String, val mesh: MeshData, val material: Material)

/**
 * Authoring surface for composing an object out of many materials.
 *
 * Holds one transform stack shared by every material bucket, so you can walk a
 * hierarchy — "out to panel three, up onto its face, over to the third
 * control" — and emit brass, glass and bakelite along the way without the
 * transforms ever drifting apart. Geometry is merged per material at the end,
 * which is what keeps the console down to a handful of draw calls despite
 * having several hundred separate pieces on it.
 */
class PartSink(val namePrefix: String = "") {

    private val xf = Mat4()
    private val stack = ArrayList<Mat4>()
    private val buckets = LinkedHashMap<Material, MeshBuilder>()

    fun push(): PartSink { stack.add(xf.copy()); return this }

    fun pop(): PartSink {
        if (stack.isNotEmpty()) xf.set(stack.removeAt(stack.size - 1))
        return this
    }

    fun translate(x: Float, y: Float, z: Float): PartSink { xf.translate(x, y, z); return this }
    fun translate(v: Vec3): PartSink { xf.translate(v.x, v.y, v.z); return this }
    fun rotateX(a: Float): PartSink { xf.rotateX(a); return this }
    fun rotateY(a: Float): PartSink { xf.rotateY(a); return this }
    fun rotateZ(a: Float): PartSink { xf.rotateZ(a); return this }
    fun rotateAxis(x: Float, y: Float, z: Float, a: Float): PartSink { xf.rotateAxis(x, y, z, a); return this }
    fun scale(s: Float): PartSink { xf.scale(s, s, s); return this }
    fun scale(x: Float, y: Float, z: Float): PartSink { xf.scale(x, y, z); return this }
    fun mul(m: Mat4): PartSink { xf.mul(m); return this }

    /** The transform as it stands, for recording a control's pivot in object space. */
    fun transform(): Mat4 = xf.copy()

    fun pointHere(local: Vec3 = Vec3(0f, 0f, 0f)): Vec3 = xf.transformPoint(local, Vec3())

    fun directionHere(local: Vec3): Vec3 = xf.transformDirection(local, Vec3()).normalise()

    /** Returns the builder for a material, synced to the current transform. */
    fun m(material: Material): MeshBuilder {
        val b = buckets.getOrPut(material) { MeshBuilder() }
        b.setTransform(xf)
        return b
    }

    fun isEmpty(): Boolean = buckets.values.all { it.isEmpty() }

    fun build(): List<Part> {
        val out = ArrayList<Part>(buckets.size)
        for ((mat, b) in buckets) {
            if (b.isEmpty()) continue
            out.add(Part("$namePrefix${mat.name}", b.build(), mat))
        }
        return out
    }

    fun triangleCount(): Int = build().sumOf { it.mesh.triangleCount }
}
