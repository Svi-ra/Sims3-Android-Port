package port.sims3

import android.content.res.AssetManager
import java.io.ByteArrayInputStream
import java.io.FileNotFoundException
import java.io.InputStream
import java.util.concurrent.ConcurrentHashMap

/** Files of the original jar. All of them take about a megabyte, and the game reopens its archives all the time. */
class GameFiles(private val assets: AssetManager) {
    private val cache = ConcurrentHashMap<String, ByteArray>()

    fun open(name: String): InputStream? {
        val data = cache[name] ?: try { assets.open("game$name").use { it.readBytes() } } catch (e: FileNotFoundException) { return null }
        cache[name] = data
        return ByteArrayInputStream(data)
    }
}
