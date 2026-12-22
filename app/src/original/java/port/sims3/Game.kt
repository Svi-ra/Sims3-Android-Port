package port.sims3

import android.content.Context
import android.os.SystemClock
import android.util.AtomicFile
import android.util.Log
import j2me.Host
import j2me.Phone
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.util.Properties
import javax.microedition.media.Player

/** The running game. One per process and never restarted: the original code keeps all its state in statics. */
class Game private constructor(private val app: Context) : Host {
    /** Called on the game thread when a new frame is ready. */
    @Volatile var onFrame: (() -> Unit)? = null
    /** Called on the game thread. */
    @Volatile var onExit: (() -> Unit)? = null
    @Volatile var startError: Throwable? = null
        private set

    private val front = IntArray(Phone.W * Phone.H)
    private val clockBase = System.currentTimeMillis() - SystemClock.elapsedRealtime()
    private val saves = File(app.filesDir, "rms").apply { mkdirs() }
    private val props = Properties()
    private val audio = Audio(app)
    private val files = GameFiles(app.assets)
    val vibration = Vibration(app)

    private fun start() {
        Phone.host = this
        Thread({
            try {
                resource("/MANIFEST.MF")!!.use { java.util.jar.Manifest(it).mainAttributes.forEach { (k, v) -> props[k.toString()] = v } }
                Phone.startGame()
            } catch (e: Exception) {
                Log.e(TAG, "start", e)
                startError = e
                onFrame?.invoke()
            }
        }, "game-start").start()
    }

    /** Copies the last finished frame. */
    fun copyFrame(out: IntArray) = synchronized(front) { front.copyInto(out) }

    /** Runs an input callback of the game; like a real phone, an error in it must not close the application. */
    private inline fun input(action: () -> Unit) {
        try { action() } catch (e: RuntimeException) { Log.w("Game", "input", e) }
    }
    fun key(code: Int, down: Boolean) = input { Phone.key(code, down) }
    fun keyRepeat(code: Int) = input { Phone.keyRepeat(code) }
    fun pointer(action: Int, x: Int, y: Int) = input { Phone.pointer(action, x, y) }
    fun pause() { input { Phone.pause() }; audio.pause() }
    fun resume() { audio.resume(); input { Phone.resume() } }

    // Monotonic, so that a change of the system time does not disturb the game
    override fun now() = clockBase + SystemClock.elapsedRealtime()
    override fun sleep(ms: Long) = Thread.sleep(ms)
    override fun resource(name: String): InputStream? = files.open(name)
    override fun appProperty(key: String): String? = props.getProperty(key)
    override fun present(pixels: IntArray) {
        synchronized(front) { pixels.copyInto(front) }
        onFrame?.invoke()
    }
    override fun createPlayer(data: ByteArray, type: String): Player? = audio.create(data, type)
    override fun vibrate(ms: Int) = vibration.game(ms.toLong())
    private fun file(name: String) = AtomicFile(File(saves, name.replace(Regex("[^A-Za-z0-9_-]"), "_") + ".rms"))
    override fun load(name: String): ByteArray? = try { file(name).readFully() } catch (e: FileNotFoundException) { null }
    override fun save(name: String, data: ByteArray) {
        val f = file(name)
        val out = f.startWrite()
        try { out.write(data); f.finishWrite(out) } catch (e: IOException) { f.failWrite(out); throw e }
    }
    override fun exit() { onExit?.invoke() }
    override fun log(message: String) { Log.i(TAG, message) }

    companion object {
        const val W = Phone.W; const val H = Phone.H
        const val DOWN = Phone.DOWN; const val MOVE = Phone.MOVE; const val UP = Phone.UP
        private const val TAG = "Game"
        private var instance: Game? = null
        /** Main thread only. */
        fun get(context: Context) = instance ?: Game(context.applicationContext).also { instance = it; it.start() }
    }
}
