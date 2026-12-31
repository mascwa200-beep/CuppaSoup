package com.cuppasoup.tardis.world

/**
 * The police box, as measured.
 *
 * Every number here is read from one set of plans: "Exterior TARDIS, Richmond /
 * Thomas Mark III, Doctor Who: Season 5 (2010)", four A2 sheets at 1:10 drawn
 * by Vyacheslav Talanov in 2021 from the BBC's own plans as shown at the
 * Doctor Who Experience, Bill Rudloff's measurements of the 2005 prop, and
 * photogrammetry of the 2010 one. They describe the particular box built in
 * the summer of 2009 and used through Series 5 and 6.
 *
 * The values were taken from the drawing's vector geometry rather than from
 * its printed labels, so they agree with the drawing to a tenth of a
 * millimetre and add up without rounding: the height chain below sums to the
 * 2829 mm the sheet gives as the overall height of the woodwork.
 *
 * Nothing in this file is a judgement. If a render disagrees with a photograph,
 * the fix belongs in how the geometry is built, or in the things the plans do
 * not cover (lamp, lettering, badge, handles, glass, paint) — not here.
 *
 * Conventions: metres. `Y` is height above the ground the box stands on. `X` is
 * measured across a face from its centreline. `D` is the distance from the
 * box's vertical axis out to a surface, so a larger `D` is further out. All
 * four faces share one layout; only the front has doors that open.
 */
object BoxPlan {

    // ------------------------------------------------------------- base

    /** Half-width of the base. It is 1524 mm square. */
    const val BASE_HALF = 0.7622f

    /** Top of the base's vertical face. */
    const val BASE_FACE_TOP = 0.1200f

    /** Top of the base, where its bevel meets the body: 50 in, 30 up. */
    const val BASE_TOP = 0.1499f

    // ------------------------------------------------------------- body

    /** Outer face of the corner posts. The body is 1424 mm over them. */
    const val D_POST = 0.7122f

    /** The posts' inner edges, across a face. */
    const val X_POST_INNER = 0.5573f

    /** A post is 155 mm square. */
    const val POST = D_POST - X_POST_INNER

    /** The chamfer on a post's outer corner. */
    const val POST_CHAMFER = 0.005f

    /**
     * A shallow rebate along the inner edge of each outer post face: 12 wide,
     * 3 deep. It is what draws the fine line you see beside the corner bead.
     */
    const val POST_REBATE_WIDTH = 0.012f
    const val POST_REBATE_DEPTH = 0.003f

    /** Top of the corner posts. They stand 2324 mm off the base. */
    const val Y_POST_TOP = 2.4741f

    /** Outer face of the doors and of the three fixed walls: 58 behind the posts. */
    const val D_WALL = 0.6543f

    /** Doors and walls are 45 thick: a 5 mm sheet between two 20 mm frames. */
    const val WALL_THICKNESS = 0.045f
    const val D_WALL_INNER = D_WALL - WALL_THICKNESS

    /** How far a panel sits behind the frame around it. */
    const val PANEL_RECESS = 0.020f

    /** The sheet the panels are cut from. */
    const val PANEL_SHEET = 0.005f

    /** Every frame edge is chamfered 8 mm at 45 degrees into its panel. */
    const val CHAMFER = 0.008f

    // ----------------------------------------------- one leaf, across (X)

    /** Half the width of the strip that covers the meeting of the two leaves. */
    const val X_STRIP = 0.0225f

    /** The strip stands this far off the door face, with its front corners rounded. */
    const val STRIP_PROUD = 0.015f
    const val STRIP_RADIUS = 0.005f

    /** Panel opening: the flat of the panel itself, inside the chamfers. */
    const val X_PANEL_NEAR = 0.0925f
    const val X_PANEL_FAR = 0.4573f

    /** Where the hinge stile disappears under the corner bead. */
    const val X_BEAD = 0.5273f

    /** The true edge of a leaf, hidden behind the bead. */
    const val X_LEAF_EDGE = 0.5473f

    /** The corner bead between wall and post: 30 wide, 20 proud, a quadrant. */
    const val BEAD_PROUD = 0.020f
    const val BEAD_FLAT = 0.012f

    // ------------------------------------------------- one leaf, up (Y)

    /** Bottom of each of the four panel openings, lowest first. */
    val Y_PANEL = floatArrayOf(0.2449f, 0.7547f, 1.2645f, 1.7743f)

    /** Every panel opening is 415 tall and 365 wide. */
    const val PANEL_HEIGHT = 0.4149f
    const val PANEL_WIDTH = X_PANEL_FAR - X_PANEL_NEAR

    /** Which opening carries what, counting up from the ground. */
    const val PANEL_WINDOW = 3
    const val PANEL_NOTICE = 2

    /** Top of the doors and of the walls' joinery. */
    const val Y_DOOR_TOP = 2.2541f

    // ---------------------------------------------------------- windows

    /** Six panes: three across, two up. */
    val X_PANE = floatArrayOf(0.1045f, 0.2221f, 0.3397f)
    val Y_PANE = floatArrayOf(1.7863f, 1.9878f)
    const val PANE_WIDTH = 0.1056f
    const val PANE_HEIGHT = 0.1894f

    /** Glazing bars: 12 on the face, 10 deep, their face 2 behind the frame's. */
    const val MUNTIN = 0.012f
    const val MUNTIN_DEPTH = 0.010f
    const val MUNTIN_SETBACK = 0.002f

    // ------------------------------------------------ notice and badge

    /** The telephone notice: a little door, 295 x 345, in a 35 mm frame. */
    const val NOTICE_WIDTH = 0.295f
    const val NOTICE_HEIGHT = 0.345f
    const val NOTICE_FRAME = 0.035f
    const val NOTICE_INSET = 0.005f

    /** The St John Ambulance badge on the right leaf. */
    const val BADGE_DIAMETER = 0.130f

    // ------------------------------------------------------- sign boxes

    /** The lintel between the top of the doors and the underside of the sign box. */
    const val Y_SIGN_BOTTOM = 2.2841f
    const val Y_SIGN_TOP = 2.4541f

    /** A sign box runs 1225 long and stands 37 proud of the posts. */
    const val X_SIGN_END = 0.6123f
    const val D_SIGN = 0.7492f

    /** A 20 mm frame all round, the sign itself set 10 behind it. */
    const val SIGN_FRAME = 0.020f
    const val SIGN_INSET = 0.010f

    /** The lettered panel: 1185 x 130. */
    const val SIGN_PANEL_HALF = X_SIGN_END - SIGN_FRAME
    const val SIGN_PANEL_HEIGHT = Y_SIGN_TOP - Y_SIGN_BOTTOM - SIGN_FRAME * 2f

    // -------------------------------------------------------------- roof

    /** The fascia above the sign boxes, level with the tops of the posts. */
    const val D_FASCIA = 0.6623f

    /** Corner post caps: 85 square, standing on the inner corner of each post. */
    const val X_CAP_OUTER = 0.6423f
    const val Y_CAP_TOP = 2.5590f

    /** Lower tier. */
    const val D_TIER_LOWER = 0.6223f
    const val Y_TIER_LOWER_TOP = 2.5690f

    /** Upper tier. */
    const val D_TIER_UPPER = 0.5823f
    const val Y_TIER_UPPER_TOP = 2.6790f

    /** The pitched roof rises 110 over a run of 500: twelve and a half degrees. */
    const val Y_PITCH_TOP = 2.7889f

    /** The block the lamp stands on: 165 square, 40 tall. */
    const val LAMP_BOX_HALF = 0.0825f
    const val Y_LAMP_BOX_TOP = 2.8289f

    // --------------------------------------------------------- derived

    /** Clear opening between the corner beads, which is what you walk through. */
    const val OPENING_WIDTH = X_BEAD * 2f
    const val OPENING_HEIGHT = Y_DOOR_TOP - BASE_TOP

    /** Overall footprint over the posts, and over the base. */
    const val BODY_WIDTH = D_POST * 2f
    const val BASE_WIDTH = BASE_HALF * 2f
}
