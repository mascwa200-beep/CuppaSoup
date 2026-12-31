package com.cuppasoup.tardis

import com.cuppasoup.tardis.math.Mat4
import com.cuppasoup.tardis.math.Vec3
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The matrix that carries normals has to turn them the same way the model
 * matrix turns the surface. For a rotation that means it *is* the rotation;
 * for a stretch it must lean normals the opposite way to the stretch.
 *
 * The offline renderer builds its own normal matrix, so it could never show
 * a mistake here. Only the phone would have, by lighting every turned control
 * and both door leaves from the wrong side.
 */
class NormalMatrixTest {

    /** Applies a column-major 3x3 to a vector, as the vertex shader does. */
    private fun apply(n: FloatArray, v: Vec3) = Vec3(
        n[0] * v.x + n[3] * v.y + n[6] * v.z,
        n[1] * v.x + n[4] * v.y + n[7] * v.z,
        n[2] * v.x + n[5] * v.y + n[8] * v.z
    )

    private fun assertClose(expected: Vec3, actual: Vec3) {
        assertEquals(expected.x.toDouble(), actual.x.toDouble(), 1e-5)
        assertEquals(expected.y.toDouble(), actual.y.toDouble(), 1e-5)
        assertEquals(expected.z.toDouble(), actual.z.toDouble(), 1e-5)
    }

    @Test
    fun aRotationCarriesNormalsWithTheSurface() {
        val m = Mat4().identity()
        m.rotateY(Math.toRadians(90.0).toFloat())
        m.rotateX(Math.toRadians(35.0).toFloat())
        val n = FloatArray(9)
        m.normalMatrix(n)
        for (v in listOf(Vec3(1f, 0f, 0f), Vec3(0f, 1f, 0f), Vec3(0f, 0f, 1f), Vec3(0.6f, 0f, 0.8f))) {
            assertClose(m.transformDirection(v, Vec3()), apply(n, v))
        }
    }

    @Test
    fun translationDoesNotTouchNormals() {
        val m = Mat4().identity()
        m.translate(3f, -2f, 7f)
        val n = FloatArray(9)
        m.normalMatrix(n)
        assertClose(Vec3(0f, 1f, 0f), apply(n, Vec3(0f, 1f, 0f)))
    }

    @Test
    fun aStretchLeansNormalsTheOtherWay() {
        // A plane tilted at 45 degrees, stretched to twice its height, becomes
        // steeper; its normal must flatten, not steepen.
        val m = Mat4().identity()
        m.scale(1f, 2f, 1f)
        val n = FloatArray(9)
        m.normalMatrix(n)
        val out = apply(n, Vec3(0.70710677f, 0.70710677f, 0f)).normalise()
        // The surface direction (1, -1, 0) maps to (1, -2, 0); the normal must
        // stay square to it.
        assertEquals(0.0, (out.x * 1f + out.y * -2f).toDouble(), 1e-5)
        assert(out.x > out.y) { "the normal steepened instead of flattening" }
    }
}
