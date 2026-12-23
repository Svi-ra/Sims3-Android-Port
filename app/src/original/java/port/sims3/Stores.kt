package port.sims3

import android.content.Context
import android.util.AtomicFile
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException

/** Files of the record stores. The game writes them, [LivesProvider] may read them at the same time from another thread. */
class Stores(context: Context) {
    private val folder = File(context.filesDir, "rms").apply { mkdirs() }
    private fun file(name: String) = AtomicFile(File(folder, name.replace(Regex("[^A-Za-z0-9_-]"), "_") + ".rms"))
    fun load(name: String): ByteArray? = synchronized(LOCK) { try { file(name).readFully() } catch (e: FileNotFoundException) { null } }
    fun save(name: String, data: ByteArray) = synchronized(LOCK) {
        val f = file(name)
        val out = f.startWrite()
        try { out.write(data); f.finishWrite(out) } catch (e: IOException) { f.failWrite(out); throw e }
    }
    private companion object { val LOCK = Any() }
}
