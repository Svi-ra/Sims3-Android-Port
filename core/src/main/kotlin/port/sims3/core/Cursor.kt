package port.sims3.core

import kotlin.math.abs

/** The pointer of the player on a place. It jumps from object to object, or moves freely where there is none. All positions are 16.16 pixels of the map. */
class Cursor(private val graphics: Graphics) {
    var x = 0; private set
    var y = 0; private set
    /** Where it goes; the camera follows this point. */
    var goalX = 0; private set
    var goalY = 0; private set
    /** The object it stands on or glides to. */
    var target: SceneObject? = null; private set
    var arrived = true; private set
    /** On its way to the target. */
    var gliding = false; private set
    /** Objects with one of these flags can be chosen. */
    var mask = 0; private set
    private var rest = 0
    private var timeOver = 0
    private var right = false; private var left = false; private var down = false; private var up = false
    private val player = AnimationPlayer(graphics)

    fun place(x: Int, y: Int) { this.x = x; this.y = y; attach(null); rest = 0; player.play(OVER, true, true) }
    /** The camera has moved by itself and takes the cursor along. */
    fun shift(dx: Int, dy: Int) { x += dx; y += dy }
    /** [also]: types that can be chosen without such a flag. */
    fun choose(mask: Int, also: Set<Int> = emptySet()) { this.mask = mask; this.also = also; if (target?.let(::can) != true) attach(null) }
    private var also = emptySet<Int>()
    private fun can(o: SceneObject) = o.has(mask) || o.type in also

    fun attach(o: SceneObject?) {
        target = o
        gliding = o != null
        if (o != null) { aim(o); timeOver = 0 } else { goalX = x; goalY = y }
    }
    /** Goes to a point where no object is (any more). */
    fun glideTo(x: Int, y: Int) { target = null; goalX = x; goalY = y; gliding = true }
    /** Is at the object at once. */
    fun jump(o: SceneObject) { attach(o); x = goalX; y = goalY }
    /** Is put somewhere else on its way to its object. */
    fun shiftTo(x: Int, y: Int) { this.x = x; this.y = y; goalX = x; goalY = y; }
    /** Forgets its target but stays on the way to where that was. */
    fun loosen() { target = null }
    private fun aim(o: SceneObject) { goalX = o.pointX(); goalY = o.pointY() }

    /** With [sticky] the cursor rests a little on every object it comes to. */
    fun steer(keys: Keys, sticky: Boolean) {
        val still = sticky && rest > 0
        left = !still && keys.held(LEFT); right = !still && keys.held(RIGHT); up = !still && keys.held(UP); down = !still && keys.held(DOWN)
    }
    fun stop() { left = false; right = false; up = false; down = false }

    /** [active]: some action can be done at this place even without an object. */
    fun advance(ms: Int, scene: Scene, active: Boolean = false) {
        val sx = (if (right) 1 else 0) - (if (left) 1 else 0); val sy = (if (down) 1 else 0) - (if (up) 1 else 0)
        if (!gliding && (sx != 0 || sy != 0)) nearest(scene, Fixed.angle(sx * Fixed.ONE, sy * Fixed.ONE))?.let { attach(it); rest = REST }
        if (gliding) {
            target?.let { aim(it) }
            val dx = goalX - x shr 8; val dy = goalY - y shr 8
            val way = Fixed.length(dx, dy); val step = ms * GLIDE
            if (step >= way shl 8) { x = goalX; y = goalY }
            else { val part = Fixed.div(step, way); x += Fixed.mul(dx, part); y += Fixed.mul(dy, part) }
            arrived = x == goalX && y == goalY
            gliding = !arrived
        } else if (rest <= 0) {
            if (sx != 0 && ms != 0 || sy != 0 && ms != 0) {
                target = null; rest = 0
                x += ms * WALK * sx; y += ms * WALK * sy
                stay(scene)
                goalX = x; goalY = y
                arrived = true; timeOver = 0
            } else target?.let { if (arrived) { aim(it); x = goalX; y = goalY } }
        }
        timeOver = if (arrived) timeOver + ms else 0
        if (target != null && rest > 0) rest -= ms
        player.play(if (arrived && target != null || active || held && nearest(scene, null) != null) OVER else FREE, true)
        player.advance(ms)
    }

    /** The nearest object that is in the given direction, or in any one. */
    private fun nearest(scene: Scene, direction: Int?): SceneObject? {
        val reach = if (direction != null) 0x2D0000 else 0x190000
        var best = (reach shr 8).toLong() * (reach shr 8)
        var found: SceneObject? = null
        for (o in scene.arranged()) {
            if (o === target || !can(o)) continue
            val ox = o.pointX(); val oy = o.pointY()
            if (abs(x - ox) > VIEW_WIDTH || abs(y - oy) > VIEW_HEIGHT || x == ox && y == oy) continue
            if (direction != null && abs(Fixed.turn(Fixed.turn(direction) - Fixed.angle(ox - x, oy - y))) >= CONE) continue
            val dx = (x - ox shr 8).toLong(); val dy = (y - oy shr 8).toLong()
            val d = dx * dx + dy * dy
            if (d < best) { found = o; best = d }
        }
        return found
    }
    /** Takes the nearest object of the whole place. */
    fun attachNearest(scene: Scene) {
        var best = Int.MAX_VALUE; var found: SceneObject? = null
        for (o in scene.arranged()) {
            if (o === target || !can(o)) continue
            val d = Fixed.length(x - o.pointX() shr 8, y - o.pointY() shr 8)
            if (d < best) { found = o; best = d }
        }
        if (found != null) { attach(found); rest = REST }
    }

    // Where the picture was drawn last, on the screen.
    private var shownX = 0; private var shownY = 0
    /** A finger holds it; then its picture tells whether there is something to take. */
    var held = false
    /** Whether a finger at this point of the screen touches the picture of the cursor. */
    fun under(px: Int, py: Int) = px - shownX in -4..32 && py - shownY in -4..32
    /** A finger holds the cursor at this point of the map. */
    fun hold(scene: Scene, toX: Int, toY: Int) { x = toX; y = toY; stay(scene) }
    /** The finger lets it go: it takes the nearest object. */
    fun letGo(scene: Scene) { attach(null); arrived = true; nearest(scene, null)?.let { attach(it); rest = REST } }
    private fun stay(scene: Scene) {
        val ground = scene.layers[0]
        x = Fixed.clamp(x, EDGE, (ground.width shl 16) - EDGE); y = Fixed.clamp(y, EDGE_TOP, (ground.height shl 16) - EDGE)
    }
    /** left and top: where the map begins on the screen. [name] is the text for the target, null when it has none. */
    fun draw(ui: Ui, out: Frame, left: Int, top: Int, name: CharSequence?) {
        val px = (x shr 16) + left; val py = (y shr 16) + top
        shownX = px; shownY = py
        player.draw(out, px, py)
        if (!arrived || target == null || timeOver >= NAME_TIME || name == null) return
        val text = ui.width(name, Ui.PLAIN)
        val w = text + 6; val h = ui.lineHeight + 2
        val bx = maxOf(0, px - 5 - w); val by = py - 5 - h
        out.color(graphics.colors[48]); out.drawRect(bx, by, w, h)
        out.color(graphics.colors[47]); out.fillRect(bx + 1, by + 1, w - 1, h - 1)
        ui.text(out, name, Ui.PLAIN, bx + 3 + (text shr 1), by + 2, Align.CENTER)
    }

    private companion object {
        /** The digits in the corners of the keyboard move aslant. */
        const val LEFT = 8 or 128 or 512; const val RIGHT = 16 or 256 or 1024; const val UP = 32 or 128 or 256; const val DOWN = 64 or 512 or 1024
        const val GLIDE = 19660; const val WALK = 13107
        const val REST = 200; const val NAME_TIME = 1000
        const val CONE = 51472
        const val EDGE = 983040; const val EDGE_TOP = 982980
        const val VIEW_WIDTH = 240 shl 16; const val VIEW_HEIGHT = 265 shl 16
        const val FREE = 683; const val OVER = 684
    }
}
