package port.sims3

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Rect
import android.util.Log
import j2me.Phone
import java.io.File
import java.io.InputStream
import org.json.JSONArray
import org.json.JSONObject

/**
 * A phone body described by skin.json. See docs/SKINS.md. Pixel bodies share the pixel grid of the game;
 * a [smooth] one is a high resolution picture that fills the display while the game keeps whole pixels.
 * [up] is the body with all keys released, [down] with all keys pressed: a pressed key is a piece of [down].
 */
class Skin private constructor(val id: String, json: JSONObject, open: (String) -> InputStream) {
    class Key(val code: Int, val rect: Rect)

    val name: String = json.getString("name")
    val width = json.getInt("width")
    val height = json.getInt("height")
    val smooth = json.optBoolean("smooth")
    /** The place for the game: the picture is centred here at the largest whole scale. */
    val screen = json.getJSONObject("screen").let { s ->
        val x = s.getInt("x"); val y = s.getInt("y")
        Rect(x, y, x + s.optInt("width", Phone.W), y + s.optInt("height", Phone.H))
    }
    /** Colour of the frame around the game, 0 for none. */
    val frame = json.getJSONObject("screen").optString("frame").let { if (it.isEmpty()) 0 else Color.parseColor(it) }
    val background = Color.parseColor(json.optString("background", "#000000"))
    val keys: List<Key>
    val up: Bitmap
    val down: Bitmap

    init {
        require(width in Phone.W..1000 && height in Phone.H..2000) { "size" }
        require(screen.width() >= Phone.W && screen.height() >= Phone.H && Rect(0, 0, width, height).contains(screen)) { "screen is outside the body" }
        val list = json.getJSONArray("keys").objects()
        keys = list.map { Key(if (it.get("code") == "menu") MENU else it.getInt("code"), it.getJSONArray("rect").rect()) }
        fun image(field: String) = json.optString(field).takeIf { it.isNotEmpty() }?.let { file ->
            requireNotNull(open(file).use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inScaled = false }) }) { file }
                .also { require(it.width % width == 0 && it.width / width * height == it.height) { "$file must be ${width}x$height or a whole number of times larger" } }
        }
        up = image("image") ?: draw(json, list, false)
        down = image("imagePressed") ?: draw(json, list, true)
    }

    private fun draw(json: JSONObject, keys: List<JSONObject>, pressed: Boolean): Bitmap {
        val p = PixelPainter(width, height)
        json.optJSONArray("shapes")?.objects()?.forEach { p.box(it.getJSONArray("rect").rect(), it.optInt("r"), it, false) }
        val styles = json.getJSONObject("styles")
        for (k in keys) {
            val style = styles.getJSONObject(k.getString("style"))
            val r = k.getJSONArray("rect").rect()
            p.box(r, k.optInt("r", style.optInt("r")), style, pressed)
            val dy = if (pressed) 1 else 0
            val label = k.optString("label")
            val sub = k.optString("sub")
            val ink = Color.parseColor(k.optString("ink", style.getString("ink")))
            val lw = PixelFont.width(label)
            val sw = if (sub.isEmpty()) 0 else PixelFont.width(sub) + 4
            val x = r.left + (r.width() - lw - sw + 1) / 2
            p.text(label, x, r.top + (r.height() - PixelFont.height(label)) / 2 + dy, ink)
            if (sw > 0) p.text(sub, x + lw + 4, r.top + (r.height() - PixelFont.height(sub)) / 2 + 1 + dy, Color.parseColor(style.optString("subInk", style.getString("ink"))))
        }
        return Bitmap.createBitmap(p.pixels, width, height, Bitmap.Config.ARGB_8888)
    }

    /** The key under a point of the body or the nearest one within the gap between keys. */
    fun keyAt(x: Int, y: Int): Key? {
        var best: Key? = null
        var bestDistance = 5
        for (k in keys) {
            val d = maxOf(k.rect.left - x, x - k.rect.right + 1, k.rect.top - y, y - k.rect.bottom + 1, 0)
            if (d < bestDistance) { best = k; bestDistance = d }
        }
        return best
    }

    companion object {
        /** Not a phone key: opens the application menu. */
        const val MENU = Int.MIN_VALUE

        private fun JSONArray.objects() = (0 until length()).map { getJSONObject(it) }
        private fun JSONArray.rect() = Rect(getInt(0), getInt(1), getInt(0) + getInt(2), getInt(1) + getInt(3))

        /** Built-in bodies, then the user's ones from Android/data/port.sims3/files/skins/<id>/skin.json. */
        fun list(context: Context): List<String> =
            context.assets.list("skins")!!.sorted() + (userDir(context)?.list()?.sorted()?.map { "user/$it" } ?: emptyList())
        private fun userDir(context: Context) = context.getExternalFilesDir("skins")

        fun load(context: Context, id: String): Skin? = try {
            val open: (String) -> InputStream =
                if (id.startsWith("user/")) { f -> File(File(userDir(context), id.removePrefix("user/")), f).inputStream() }
                else { f -> context.assets.open("skins/$id/$f") }
            Skin(id, JSONObject(open("skin.json").use { it.readBytes().decodeToString() }), open)
        } catch (e: Exception) {
            Log.w("Skin", id, e)
            null
        }
    }
}
