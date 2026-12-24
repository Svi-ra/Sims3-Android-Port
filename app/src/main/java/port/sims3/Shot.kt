package port.sims3

/** A finished frame with all that the shader needs. The game fills it, the thread of OpenGL shows it; [Game.copyShot] copies it from one to the other. */
class Shot {
    val pixels = IntArray(Game.W * Game.H)
    /** Off: the pixels are shown as they are and nothing else here counts. */
    var lit = false
    val foot = ByteArray(Game.W * Game.H); val glass = ByteArray(Game.W * Game.H)
    /** The light on the ground: a picture of three bytes for each point, and how to come to it from a point of the frame. */
    var width = 0; var height = 0; var ground = ByteArray(0)
    val toU = FloatArray(3); val toV = FloatArray(3)
    val sky = FloatArray(3)
    var night = 0f; var windows = 0f
    /** What the core itself makes of this frame, for the check in [GameSurface]; null when nobody checks. */
    var expected: IntArray? = null
    var halosCount = 0; val halos = FloatArray(MOST * 8)

    fun set(o: Shot) {
        o.pixels.copyInto(pixels); lit = o.lit
        expected = o.expected
        if (!lit) return
        o.foot.copyInto(foot); o.glass.copyInto(glass); size(o.width, o.height); o.ground.copyInto(ground)
        o.toU.copyInto(toU); o.toV.copyInto(toV); o.sky.copyInto(sky); night = o.night; windows = o.windows; halosCount = o.halosCount; o.halos.copyInto(halos)
    }
    fun size(w: Int, h: Int) { if (w != width || h != height) { width = w; height = h; ground = ByteArray(w * h * 3) } }
    companion object { const val MOST = 24 }
}
