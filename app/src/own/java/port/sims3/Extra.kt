package port.sims3

import android.app.Activity
import android.app.AlertDialog
import android.content.pm.PackageManager
import android.net.Uri
import android.util.Log
import java.io.IOException
import port.sims3.core.Game.Companion.DAY
import port.sims3.core.Session
import port.sims3.core.Settings
import port.sims3.core.Slot
import port.sims3.importer.OriginalSave

/** The line that this build adds to the menu of the phone: it brings a life from the "original" build, where nothing changes. */
object Extra {
    val title: Int? = R.string.bring_title

    fun show(activity: Activity, game: Game) {
        fun tell(text: String) = dialog(activity) { setMessage(text).setPositiveButton(R.string.done, null) }
        try { activity.packageManager.getPackageInfo(ORIGINAL, 0) } catch (e: PackageManager.NameNotFoundException) { return tell(activity.getString(R.string.bring_absent)) }
        // the store is read and tried away from the main thread: another application may have to start for it
        game.ask { session, content ->
            if (session.play != null) return@ask tell(activity.getString(R.string.bring_playing))
            val found = try {
                val file = activity.contentResolver.call(Uri.parse("content://port.sims3.lives"), "read", null, null)
                if (file == null) return@ask tell(activity.getString(R.string.bring_old))
                file.getByteArray("sdk")?.let { bytes -> OriginalSave(content.data, content.items.size).run { open(records(bytes)) } }
            } catch (e: IllegalArgumentException) { // also when there is no such provider
                Log.w(TAG, "bring", e); return@ask tell(activity.getString(R.string.bring_old))
            } catch (e: SecurityException) { Log.w(TAG, "bring", e); return@ask tell(activity.getString(R.string.bring_old))
            } catch (e: IOException) { Log.w(TAG, "bring", e); return@ask tell(activity.getString(R.string.bring_damaged)) }
            val good = found?.people.orEmpty().filter { it.used && it.life?.let(session::whole) == true }
            val bad = found?.people.orEmpty().filter { it.used && it !in good }
            if (good.isEmpty()) return@ask tell(activity.getString(if (bad.isEmpty()) R.string.bring_none else R.string.bring_damaged))
            val here = session.people()
            dialog(activity) {
                setTitle(if (bad.isEmpty()) activity.getString(R.string.bring_who) else activity.getString(R.string.bring_who_lost, bad.joinToString { it.name }))
                setItems(good.map { line(activity, it) }.toTypedArray()) { _, i -> choosePlace(activity, game, good[i], here, found!!.settings) }
            }
        }
    }
    private fun choosePlace(activity: Activity, game: Game, person: Slot, here: List<Slot>, from: Settings) = dialog(activity) {
        setTitle(activity.getString(R.string.bring_where, person.name))
        setItems(here.mapIndexed { i, s -> "${i + 1}. " + if (s.used) line(activity, s) else activity.getString(R.string.bring_free) }.toTypedArray()) { _, i ->
            if (!here[i].used) bring(activity, game, person, i, from)
            else dialog(activity) {
                setMessage(activity.getString(R.string.bring_replace, here[i].name, person.name))
                setPositiveButton(R.string.bring_replace_yes) { _, _ -> bring(activity, game, person, i, from) }.setNegativeButton(R.string.cancel, null)
            }
        }
    }
    private fun bring(activity: Activity, game: Game, person: Slot, at: Int, from: Settings) = game.ask { session: Session, _ ->
        val done = session.adopt(person, at, from)
        if (done) game.storeSoon()
        dialog(activity) { setMessage(if (done) activity.getString(R.string.bring_done, person.name, at + 1) else activity.getString(R.string.bring_playing)).setPositiveButton(R.string.done, null) }
    }
    private fun line(activity: Activity, s: Slot): String {
        val day = s.life?.number("minutes", 0)?.let { it / DAY + 1 }
        return if (day == null) activity.getString(R.string.bring_new, s.name) else activity.getString(R.string.bring_line, s.name, s.money, day)
    }
    private fun dialog(activity: Activity, fill: AlertDialog.Builder.() -> Unit) = activity.runOnUiThread { if (!activity.isFinishing && !activity.isDestroyed) AlertDialog.Builder(activity).apply(fill).show() }

    private const val ORIGINAL = "port.sims3"; private const val TAG = "Bring"
}
