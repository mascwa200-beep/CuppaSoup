package com.cuppasoup.tardis.render

import com.cuppasoup.tardis.math.Mat4
import com.cuppasoup.tardis.math.Vec3
import kotlin.math.abs
import kotlin.math.sign

/**
 * A doorway joining two genuinely separate places.
 *
 * This is how the ship is bigger on the inside, and the point is that there is
 * no trick to catch: the console room and the police box exterior are hundreds
 * of metres apart in world space, both at their true size. The portal maps one
 * aperture onto the other, so looking through the doors shows the far space
 * from exactly the position and angle it would be seen from if you were
 * standing there — and walking through moves you by the same transform.
 *
 * No scaling, no forced perspective, no camera cheat. Walk all the way around
 * the box and it stays a box.
 */
class Portal(
    val name: String,
    /** Centre of the aperture, in world space. */
    val position: Vec3,
    /**
     * Direction of travel *through* the portal — it points out of the space
     * this portal belongs to. For the console room's doorway that is outward
     * through the doors; for the police box's it is out into the destination.
     *
     * Each Portal represents one side, so only travel along +normal counts as
     * going through it; the reverse traversal belongs to [linked].
     */
    val normal: Vec3,
    val width: Float,
    val height: Float
) {
    /** The far side. Set once both ends exist. */
    var linked: Portal? = null

    val up = Vec3(0f, 1f, 0f)

    private val basis = Mat4()
    private val inverseBasis = Mat4()

    init {
        normal.normalise()
        rebuild()
    }

    private fun rebuild() {
        val f = normal.normalised()
        val r = up.cross(f).normalise()
        if (r.lengthSq() < 1e-6f) r.set(1f, 0f, 0f)
        val u = f.cross(r).normalise()
        basis.identity()
        basis.m[0] = r.x; basis.m[1] = r.y; basis.m[2] = r.z
        basis.m[4] = u.x; basis.m[5] = u.y; basis.m[6] = u.z
        basis.m[8] = f.x; basis.m[9] = f.y; basis.m[10] = f.z
        basis.m[12] = position.x; basis.m[13] = position.y; basis.m[14] = position.z
        inverseBasis.set(basis).invert()
    }

    /** Links two portals so each is the other's far side. */
    fun link(other: Portal) {
        linked = other
        other.linked = this
    }

    /**
     * Maps a point or direction from this portal's space to its partner's.
     *
     * Because both normals point along the direction of travel, this is a
     * straight change of basis with no half turn: someone walking out through
     * this doorway emerges walking out through the far one, which is what a
     * door does. (The half turn belongs to the convention where normals face
     * the approaching viewer instead — mixing the two is how you end up
     * emerging into a wall.)
     */
    fun transform(out: Mat4 = Mat4()): Mat4 {
        val other = linked ?: return out.identity()
        out.set(other.basis)
        out.mul(inverseBasis)
        return out
    }

    fun transformPoint(p: Vec3, out: Vec3 = Vec3()): Vec3 = transform(TMP).transformPoint(p, out)

    fun transformDirection(d: Vec3, out: Vec3 = Vec3()): Vec3 =
        transform(TMP).transformDirection(d, out).normalise()

    /** Signed distance from the portal plane; negative behind it, positive once through. */
    fun signedDistance(p: Vec3): Float =
        (p.x - position.x) * normal.x + (p.y - position.y) * normal.y + (p.z - position.z) * normal.z

    /** True when [p] lies within the aperture rectangle, ignoring the plane distance. */
    fun withinAperture(p: Vec3): Boolean {
        val local = inverseBasis.transformPoint(p, TMP_V)
        return abs(local.x) <= width * 0.5f && abs(local.y) <= height * 0.5f
    }

    /**
     * Did a movement from [from] to [to] pass through the aperture?
     *
     * Tested against the plane crossing rather than the endpoints, so a fast
     * step cannot tunnel through the doorway without registering.
     */
    fun crossed(from: Vec3, to: Vec3): Boolean {
        val d0 = signedDistance(from)
        val d1 = signedDistance(to)
        if (sign(d0) == sign(d1) || (d0 == 0f && d1 == 0f)) return false
        // Only travel along +normal goes through this side; the opposite
        // direction is the linked portal's traversal, not this one's.
        if (d0 >= 0f) return false
        val t = d0 / (d0 - d1)
        val hit = Vec3(
            from.x + (to.x - from.x) * t,
            from.y + (to.y - from.y) * t,
            from.z + (to.z - from.z) * t
        )
        return withinAperture(hit)
    }

    /**
     * Clamps a projection matrix's near plane to the portal plane.
     *
     * Without this, geometry between the virtual camera and the far portal —
     * the back of the police box, the ground in front of it — draws over the
     * view through the doorway and the illusion dies instantly. The oblique
     * clip replaces the near plane with the portal's own plane, so nothing in
     * front of it can ever be shaded.
     *
     * Lengyel's method: modify the third row of the projection so the near
     * plane coincides with the supplied clip plane in view space.
     */
    fun applyObliqueNearClip(proj: Mat4, view: Mat4, planePoint: Vec3, planeNormal: Vec3) {
        // Plane into view space. Normals need the inverse transpose, but a view
        // matrix is rigid, so its upper 3x3 is orthonormal and the plain
        // rotation is correct here.
        val n = view.transformDirection(planeNormal, TMP_V).normalise()
        val p = view.transformPoint(planePoint, TMP_V2)
        val d = -(n.x * p.x + n.y * p.y + n.z * p.z)
        // Everything behind the portal must survive, so face the plane away.
        var cx = n.x; var cy = n.y; var cz = n.z; var cw = d
        if (cz > 0f) { cx = -cx; cy = -cy; cz = -cz; cw = -cw }

        val m = proj.m
        // Q is the far corner of the frustum in the direction of the clip plane.
        val qx = (sign(cx) - m[8]) / m[0]
        val qy = (sign(cy) - m[9]) / m[5]
        val qz = -1f
        val qw = (1f + m[10]) / m[14]
        val dot = cx * qx + cy * qy + cz * qz + cw * qw
        if (abs(dot) < 1e-9f) return
        val s = 2f / dot
        m[2] = cx * s
        m[6] = cy * s
        m[10] = cz * s + 1f
        m[14] = cw * s
    }

    /** Corner positions of the aperture, for building the stencil mask quad. */
    fun corners(out: Array<Vec3>) {
        val hw = width * 0.5f
        val hh = height * 0.5f
        basis.transformPoint(Vec3(-hw, -hh, 0f), out[0])
        basis.transformPoint(Vec3(hw, -hh, 0f), out[1])
        basis.transformPoint(Vec3(hw, hh, 0f), out[2])
        basis.transformPoint(Vec3(-hw, hh, 0f), out[3])
    }

    companion object {
        private val TMP = Mat4()
        private val TMP_V = Vec3()
        private val TMP_V2 = Vec3()
    }
}
