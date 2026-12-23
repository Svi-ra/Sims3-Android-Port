package port.sims3

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import java.io.File
import java.io.IOException
import port.sims3.core.Sounds
import port.sims3.core.Speaker

/** The one voice of the game, on its own thread: a player takes some time to get ready, and the game must not wait for it. */
class Audio(context: Context, private val files: List<ByteArray>, private val vibration: Vibration) : Speaker {
    /** MediaPlayer reads MIDI only from files. */
    private val dir = File(context.cacheDir, "sound")
    private val hands = Handler(HandlerThread("sound").apply { start() }.looper)

    // only the thread of the sound touches these
    private var player: MediaPlayer? = null
    private var paused = false

    override fun play(number: Int, forever: Boolean) { hands.post { end(); begin(number, forever) } }
    override fun stop() { hands.post(::end) }
    override fun shake(ms: Int) = vibration.game(ms.toLong())

    /** The application went to the background; what was heard goes on when it comes back. */
    fun pause() { hands.post { if (!paused) { paused = true; attempt { if (it.isPlaying) it.pause() } } } }
    fun resume() { hands.post { if (paused) { paused = false; attempt { it.start() } } } }

    private fun begin(number: Int, forever: Boolean) {
        val m = MediaPlayer()
        try {
            m.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            m.setDataSource(file(number).path)
            m.prepare()
            m.isLooping = forever
            m.setOnCompletionListener { if (it === player) end() }
            m.setOnErrorListener { it, what, extra -> Log.w(TAG, "error $what $extra"); if (it === player) end(); true }
            player = m
            if (!paused) m.start()
            Log.d(TAG, "${Sounds.NAMES[number]}, ${m.duration} ms${if (forever) ", again and again" else ""}")
        } catch (e: IOException) { Log.w(TAG, Sounds.NAMES[number], e); m.release(); player = null }
        catch (e: IllegalStateException) { Log.w(TAG, Sounds.NAMES[number], e); m.release(); player = null }
    }
    private fun end() { player?.release(); player = null }
    private inline fun attempt(action: (MediaPlayer) -> Unit) { try { player?.let(action) } catch (e: IllegalStateException) { Log.w(TAG, e) } }

    private fun file(number: Int): File {
        val file = File(dir, Sounds.NAMES[number]); val data = files[number]
        if (file.length() != data.size.toLong()) { dir.mkdirs(); file.writeBytes(data) }
        return file
    }
    private companion object { const val TAG = "Audio" }
}
