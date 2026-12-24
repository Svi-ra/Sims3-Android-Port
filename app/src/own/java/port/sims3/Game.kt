package port.sims3

import android.content.Context
import android.os.SystemClock
import android.util.AtomicFile
import android.util.Log
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.util.concurrent.ConcurrentLinkedQueue
import port.sims3.core.Content
import port.sims3.core.Random
import port.sims3.core.Session
import port.sims3.importer.AddonResult
import port.sims3.importer.addonsIn
import port.sims3.importer.readContent
import port.sims3.importer.with

/** The game over the own core, on its own thread. The same members as in the "original" build. */
class Game private constructor(private val app: Context) {
    /** Called on the game thread when a new frame is ready. */
    @Volatile var onFrame: (() -> Unit)? = null
    /** Called on the game thread. */
    @Volatile var onExit: (() -> Unit)? = null
    @Volatile var startError: Throwable? = null
        private set
    val vibration = Vibration(app)

    private val front = Shot()
    private val people = AtomicFile(File(app.filesDir, "people.txt"))
    private val events = ConcurrentLinkedQueue<(Session) -> Unit>()
    @Volatile private var content: Content? = null
    /** Set on the game thread when the people must be written down at once. */
    private var changed = false
    private val lock = Object()
    private var paused = true
    private var audio: Audio? = null

    private fun run() {
        try {
            var stored = try { people.readFully().toString(Charsets.UTF_8) } catch (e: FileNotFoundException) { null }
            val started = SystemClock.elapsedRealtime()
            val content = withAddons(readContent(::finish) { name -> app.assets.open("game/$name").use { it.readBytes() } })
            this.content = content
            val sound = Audio(app, content.sounds, vibration)
            synchronized(lock) { audio = sound; if (paused) sound.pause() }
            val session = Session(content, Random(System.currentTimeMillis()), version(), stored, sound)
            session.lighting()
            Log.i(TAG, "loaded in ${SystemClock.elapsedRealtime() - started} ms")
            var last = SystemClock.elapsedRealtime(); var sinceStored = 0L; var steps = 0; var work = 0L; var longest = 0L
            while (!session.quit) {
                val stopped = synchronized(lock) { paused }
                if (stopped || changed || sinceStored > SAVE) {
                    sinceStored = 0; changed = false
                    val now = session.store()
                    if (now != stored) { save(now); stored = now }
                }
                if (stopped) {
                    synchronized(lock) { while (paused) lock.wait() }
                    last = SystemClock.elapsedRealtime()
                }
                while (true) (events.poll() ?: break)(session)
                val begin = SystemClock.elapsedRealtime()
                val ms = begin - last; last = begin; sinceStored += ms
                session.step(ms.toInt().coerceIn(1, 1000))
                synchronized(front) { take(session) }
                onFrame?.invoke()
                val spent = SystemClock.elapsedRealtime() - begin
                work += spent; longest = maxOf(longest, spent)
                if (++steps == 1000) { Log.i(TAG, "1000 steps: $work ms, the longest $longest ms"); steps = 0; work = 0; longest = 0 }
                if (spent < STEP) Thread.sleep(STEP - spent)
            }
            save(session.store())
            onExit?.invoke()
        } catch (e: Exception) {
            Log.e(TAG, "the game stopped", e)
            startError = e
            onFrame?.invoke()
        }
    }
    private fun version() = app.packageManager.getPackageInfo(app.packageName, 0).versionName.orEmpty().substringBefore('-')
    private fun finish(name: String): ByteArray? = try { app.assets.open("finish/$name").use { it.readBytes() } } catch (e: IOException) { null }
    /** Add-ons are folders in Android/data/port.sims3.core/files/addons; what became of each is written beside them. */
    private fun withAddons(content: Content): Content {
        val dir = app.getExternalFilesDir("addons") ?: return content
        val results = ArrayList<AddonResult>()
        val all = try { content.with(addonsIn(dir), results) } catch (e: Exception) { Log.e(TAG, "add-ons", e); return content }
        for (r in results) Log.i(TAG, "add-on $r")
        try { File(dir, "report.txt").writeText(results.joinToString("\n", postfix = "\n")) } catch (e: IOException) { Log.w(TAG, "add-ons", e) }
        return all
    }
    private fun save(text: String) {
        val out = try { people.startWrite() } catch (e: IOException) { Log.w(TAG, "save", e); return }
        try { out.write(text.toByteArray()); people.finishWrite(out) } catch (e: IOException) { people.failWrite(out); Log.w(TAG, "save", e) }
    }

    /** Copies the last finished frame. */
    fun copyFrame(out: IntArray) = synchronized(front) { front.pixels.copyInto(out) }
    fun copyShot(out: Shot) = synchronized(front) { out.set(front) }
    /** On when there is no OpenGL: then the light is put on the frame here. */
    @Volatile var shades = false
    private fun take(session: Session) {
        val light = session.light; val planes = session.frame.planes
        front.lit = false; front.expected = null
        if (light == null || planes == null) { session.frame.pixels.copyInto(front.pixels); return }
        if (shades) return light.shade(session.frame, front.pixels)
        session.frame.pixels.copyInto(front.pixels)
        if (GameSurface.checks) front.expected = IntArray(W * H).also { light.shade(session.frame, it) }
        front.lit = true; planes.foot.copyInto(front.foot); planes.glass.copyInto(front.glass)
        front.size(light.width, light.height); light.ground.copyInto(front.ground); light.sky.copyInto(front.sky)
        front.toU[0] = light.ux; front.toU[1] = light.uy; front.toU[2] = light.u0 + light.left * light.ux + light.top * light.uy
        front.toV[0] = light.vx; front.toV[1] = light.vy; front.toV[2] = light.v0 + light.left * light.vx + light.top * light.vy
        front.night = light.night; front.windows = light.windows; front.halosCount = light.halosCount; light.halos.copyInto(front.halos)
    }

    fun key(code: Int, down: Boolean) { val mask = mask(code); if (mask != 0) events += { it.key(mask, down) } }
    /** The core counts the time of held keys itself. */
    fun keyRepeat(code: Int) {}
    fun pointer(action: Int, x: Int, y: Int) {
        val px = x.coerceIn(0, W - 1); val py = y.coerceIn(0, H - 1)
        events += { when (action) { DOWN -> it.press(px, py); MOVE -> it.drag(px, py); else -> it.release(px, py) } }
    }
    /** Runs [action] on the game thread, when all is loaded. */
    fun ask(action: (Session, Content) -> Unit) { events += { action(it, content!!) } }
    /** Only from [ask]. */
    fun storeSoon() { changed = true }
    fun pause() = synchronized(lock) { paused = true; audio?.pause() }
    fun resume() = synchronized(lock) { paused = false; audio?.resume(); lock.notifyAll() }

    /** Codes of the phone keys to the keys of the core. */
    private fun mask(code: Int) = when (code) {
        -1, '2'.code -> 32
        -2, '8'.code -> 64
        -3, '4'.code -> 8
        -4, '6'.code -> 16
        -5, '5'.code -> 1
        -6 -> 2048
        -7 -> 4096
        '1'.code -> 128
        '3'.code -> 256
        '7'.code -> 512
        '9'.code -> 1024
        '*'.code -> 8192
        else -> 0
    }

    companion object {
        const val W = 240; const val H = 320
        const val DOWN = 0; const val MOVE = 1; const val UP = 2
        private const val TAG = "Game"
        /** About 40 steps in a second, as the original on a fast phone. */
        private const val STEP = 25L
        /** How often the life is written down while the player plays, ms; it is also written whenever the game is left. */
        private const val SAVE = 20000L
        private var instance: Game? = null
        /** Main thread only. */
        fun get(context: Context) = instance ?: Game(context.applicationContext).also { instance = it; Thread(it::run, "game").start() }
    }
}
