package port.sims3

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.util.Log
import java.io.File
import java.util.zip.CRC32
import javax.microedition.media.MediaException
import javax.microedition.media.Player

/** MIDP players on top of MediaPlayer, which plays both MIDI and WAV but reads MIDI only from files. */
class Audio(context: Context) {
    private val dir = File(context.cacheDir, "sound").apply { mkdirs() }
    private val players = HashSet<GamePlayer>()
    private var paused = false

    fun create(data: ByteArray, type: String): Player? {
        val name = CRC32().apply { update(data) }.value.toString(16) + if (type.contains("mid")) ".mid" else ".wav"
        val file = File(dir, name)
        try { if (file.length() != data.size.toLong()) file.writeBytes(data) } catch (e: java.io.IOException) {
            Log.w("Audio", "cache", e)
            return null
        }
        return GamePlayer(file)
    }

    /** The application went to the background: silence everything, remember what was playing. */
    @Synchronized fun pause() { paused = true; players.forEach { it.suspend() } }
    @Synchronized fun resume() { paused = false; players.forEach { it.unsuspend() } }

    private inner class GamePlayer(private val file: File) : Player {
        private var mp: MediaPlayer? = null
        private var state = Player.UNREALIZED
        private var loops = 1
        private var left = 0

        private inline fun <T> locked(action: () -> T): T = synchronized(this@Audio) {
            try { action() } catch (e: IllegalStateException) { throw MediaException(e.toString()) } catch (e: java.io.IOException) { throw MediaException(e.toString()) }
        }
        override fun realize() = locked { if (state == Player.UNREALIZED) state = Player.REALIZED }
        override fun prefetch() = locked {
            if (state >= Player.PREFETCHED) return@locked
            if (state == Player.CLOSED) throw IllegalStateException("closed")
            val m = MediaPlayer()
            mp = m
            m.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            m.setDataSource(file.path)
            m.prepare()
            m.setOnCompletionListener { ended(it) }
            m.setOnErrorListener { _, what, extra -> Log.w("Audio", "error $what $extra"); deallocate(); true }
            players += this
            state = Player.PREFETCHED
        }
        private fun ended(m: MediaPlayer) = synchronized(this@Audio) {
            if (m !== mp || state != Player.STARTED) return@synchronized
            if (--left > 0 && !paused) m.start() else state = Player.PREFETCHED
        }
        override fun start() {
            prefetch()
            locked {
                if (state == Player.STARTED) return@locked
                mp!!.isLooping = loops < 0
                left = loops
                state = Player.STARTED
                if (!paused) mp!!.start()
            }
        }
        override fun stop() = locked {
            if (state == Player.STARTED) { mp?.let { if (it.isPlaying) it.pause() }; state = Player.PREFETCHED }
        }
        override fun deallocate() = synchronized(this@Audio) {
            mp?.release()
            mp = null
            players -= this
            if (state > Player.REALIZED) state = Player.REALIZED
        }
        override fun close() { deallocate(); state = Player.CLOSED }
        override fun getState() = state
        override fun setLoopCount(count: Int) { loops = count }
        override fun setMediaTime(microseconds: Long): Long = locked { mp?.seekTo((microseconds / 1000).toInt()); microseconds }

        fun suspend() { try { mp?.let { if (it.isPlaying) it.pause() } } catch (e: IllegalStateException) { Log.w("Audio", e) } }
        fun unsuspend() { try { if (state == Player.STARTED) mp?.start() } catch (e: IllegalStateException) { Log.w("Audio", e) } }
    }
}
