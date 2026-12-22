package port.sims3

import android.app.Activity
import android.graphics.Bitmap
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import j2me.Phone
import j2me.ScriptHost
import java.io.File

/** Plays an oracle script in virtual time and writes the same frames.txt as the PC. Used by tools/android-check.sh. */
class ScriptActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The system may recreate the activity, but a process can run only one game
        if (running) return
        running = true
        val out = File(getExternalFilesDir(null), "script").apply { deleteRecursively(); mkdirs() }
        val tokens = intent.getStringExtra("script")!!.trim().split(' ').toTypedArray()
        val started = SystemClock.elapsedRealtime()
        val host = object : ScriptHost() {
            private val files = GameFiles(assets)
            override fun resource(name: String) = files.open(name)
            override fun log(message: String) { Log.i("Script", "[${elapsed()}] $message") }
            override fun screenshot(name: String, pixels: IntArray) {
                val b = Bitmap.createBitmap(pixels, Phone.W, Phone.H, Bitmap.Config.ARGB_8888)
                File(out, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
            override fun finished(frames: String, summary: String, code: Int) {
                File(out, "frames.txt").writeText(frames)
                File(out, "done.txt").writeText("$summary\nms ${SystemClock.elapsedRealtime() - started} code $code\n")
                Runtime.getRuntime().halt(code)
            }
        }
        Thread { host.run(tokens) }.start()
    }

    private companion object { var running = false }
}
