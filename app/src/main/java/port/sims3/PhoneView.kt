package port.sims3

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.util.SparseArray
import android.view.MotionEvent
import android.view.View
import kotlin.math.floor
import kotlin.math.roundToInt

/** The phone body with working keys and the live game screen. The game is always scaled by a whole number. */
class PhoneView(context: Context, private val game: Game, private val onMenu: () -> Unit) : View(context) {
    var skin: Skin? = null
        set(value) { releaseAll(); field = value; place(); invalidate() }
    var clickMs = Vibration.DEFAULT_CLICK_MS
    /** Where the game is shown by a surface under this view, which leaves a hole there; without one it draws the game itself. */
    var onPlace: ((Rect) -> Unit)? = null
        set(value) { field = value; place(); invalidate() }

    private val frame = IntArray(Game.W * Game.H)
    private val screen = Bitmap.createBitmap(Game.W, Game.H, Bitmap.Config.ARGB_8888).apply { setHasAlpha(false) }
    private val paint = Paint().apply { isFilterBitmap = false; isAntiAlias = false; isDither = false }
    private val framePaint = Paint()
    private val whole = Rect()
    private val src = Rect()
    private val dst = Rect()
    private var scale = 1f
    private var gameScale = 1
    private val gameRect = Rect()
    /** Smooth bodies are resized once for this display; pixel ones are drawn from their own pixels. */
    private var up: Bitmap? = null
    private var down: Bitmap? = null
    private var bodyLeft = 0
    private var bodyTop = 0

    /** What every finger holds: a key or the game screen. */
    private val held = SparseArray<Any>()
    private val repeat = object : Runnable {
        override fun run() {
            var any = false
            for (i in 0 until held.size()) (held.valueAt(i) as? Skin.Key)?.let { if (it.code != Skin.MENU) { any = true; game.keyRepeat(it.code) } }
            if (any) postDelayed(this, REPEAT_MS)
        }
    }

    init {
        contentDescription = context.getString(R.string.screen_description)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) { releaseAll(); place() }
    private fun place() {
        val s = skin ?: return
        if (width == 0 || height == 0) return
        scale = minOf(width.toFloat() / s.width, height.toFloat() / s.height)
        if (!s.smooth) scale = maxOf(1f, floor(scale))
        val w = (s.width * scale).roundToInt()
        val h = (s.height * scale).roundToInt()
        bodyLeft = (width - w) / 2
        bodyTop = (height - h) / 2
        gameScale = maxOf(1, minOf(s.screen.width() * scale / Game.W, s.screen.height() * scale / Game.H).toInt())
        target(s.screen)
        val left = dst.centerX() - Game.W * gameScale / 2
        val top = dst.centerY() - Game.H * gameScale / 2
        gameRect.set(left, top, left + Game.W * gameScale, top + Game.H * gameScale)
        onPlace?.invoke(gameRect)
        up = if (s.smooth) Bitmap.createScaledBitmap(s.up, w, h, true) else s.up
        down = if (s.smooth) Bitmap.createScaledBitmap(s.down, w, h, true) else s.down
    }
    private fun target(r: Rect) = dst.apply {
        set(bodyLeft + (r.left * scale).roundToInt(), bodyTop + (r.top * scale).roundToInt(), bodyLeft + (r.right * scale).roundToInt(), bodyTop + (r.bottom * scale).roundToInt())
    }
    private fun drawBody(canvas: Canvas, s: Skin, bitmap: Bitmap?, part: Rect) {
        target(part)
        if (s.smooth) src.set(dst.left - bodyLeft, dst.top - bodyTop, dst.right - bodyLeft, dst.bottom - bodyTop) else src.set(part)
        canvas.drawBitmap(bitmap ?: return, src, dst, paint)
    }

    override fun onDraw(canvas: Canvas) {
        val s = skin ?: return
        if (onPlace != null) canvas.clipOutRect(gameRect)
        canvas.drawColor(s.background)
        drawBody(canvas, s, up, whole.apply { set(0, 0, s.width, s.height) })
        for (i in 0 until held.size()) (held.valueAt(i) as? Skin.Key)?.let { drawBody(canvas, s, down, it.rect) }
        if (s.frame != 0) {
            val b = (2 * scale).roundToInt()
            framePaint.color = s.frame
            canvas.drawRect(gameRect.left - b.toFloat(), gameRect.top - b.toFloat(), gameRect.right + b.toFloat(), gameRect.bottom + b.toFloat(), framePaint)
        }
        if (onPlace != null) return
        game.copyFrame(frame)
        screen.setPixels(frame, 0, Game.W, 0, 0, Game.W, Game.H)
        canvas.drawBitmap(screen, null, gameRect, paint)
    }

    private object Screen

    @Suppress("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val s = skin ?: return false
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val i = e.actionIndex
                val x = bodyX(e.getX(i)); val y = bodyY(e.getY(i))
                if (gameRect.contains(e.getX(i).toInt(), e.getY(i).toInt())) {
                    if (held.indexOfValue(Screen) < 0) { held.put(e.getPointerId(i), Screen); pointer(Game.DOWN, e.getX(i), e.getY(i)) }
                } else s.keyAt(x, y)?.let { press(e.getPointerId(i), it) }
            }
            MotionEvent.ACTION_MOVE -> for (i in 0 until e.pointerCount) {
                val id = e.getPointerId(i)
                val x = bodyX(e.getX(i)); val y = bodyY(e.getY(i))
                when (val h = held.get(id)) {
                    Screen -> pointer(Game.MOVE, e.getX(i), e.getY(i))
                    // a finger may slide from key to key, e.g. around the joystick
                    is Skin.Key -> if (!h.rect.contains(x, y)) s.keys.find { it.rect.contains(x, y) && it.code != Skin.MENU }?.let { release(id); press(id, it) }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val i = e.actionIndex
                val id = e.getPointerId(i)
                val h = held.get(id)
                if (h === Screen) { held.remove(id); pointer(Game.UP, e.getX(i), e.getY(i)) } else if (h != null) {
                    release(id)
                    if ((h as Skin.Key).code == Skin.MENU) onMenu()
                }
            }
            MotionEvent.ACTION_CANCEL -> releaseAll()
        }
        return true
    }
    private fun bodyX(x: Float) = floor((x - bodyLeft) / scale).toInt()
    private fun bodyY(y: Float) = floor((y - bodyTop) / scale).toInt()
    private var lastX = 0
    private var lastY = 0
    private fun pointer(action: Int, x: Float, y: Float) {
        val px = Math.floorDiv(x.toInt() - gameRect.left, gameScale); val py = Math.floorDiv(y.toInt() - gameRect.top, gameScale)
        if (action == Game.MOVE && px == lastX && py == lastY) return
        lastX = px; lastY = py
        game.pointer(action, px, py)
    }
    private fun press(id: Int, key: Skin.Key) {
        held.put(id, key)
        game.vibration.click(clickMs)
        if (key.code != Skin.MENU) {
            game.key(key.code, true)
            removeCallbacks(repeat)
            postDelayed(repeat, REPEAT_DELAY_MS)
        }
        invalidate()
    }
    private fun release(id: Int) {
        val key = held.get(id) as? Skin.Key ?: return
        held.remove(id)
        if (key.code != Skin.MENU) game.key(key.code, false)
        invalidate()
    }
    fun releaseAll() {
        for (i in held.size() - 1 downTo 0) {
            if (held.valueAt(i) === Screen) { held.removeAt(i); game.pointer(Game.UP, lastX, lastY) } else release(held.keyAt(i))
        }
        removeCallbacks(repeat)
    }

    private companion object {
        const val REPEAT_DELAY_MS = 500L
        const val REPEAT_MS = 100L
    }
}
