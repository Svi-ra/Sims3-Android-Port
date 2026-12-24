package port.sims3

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var game: Game
    private lateinit var view: PhoneView
    /** Null where there is no OpenGL ES 3: then the view draws the game. */
    private var surface: GameSurface? = null
    private val prefs by lazy { getSharedPreferences("app", MODE_PRIVATE) }
    private var errorShown = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        game = Game.get(this)
        view = PhoneView(this, game, ::showMenu)
        view.clickMs = prefs.getInt("clickMs", Vibration.DEFAULT_CLICK_MS)
        val saved = prefs.getString(SKIN, null)
        view.skin = saved?.let { Skin.load(this, it) } ?: Skin.load(this, DEFAULT_SKIN)
        val both = FrameLayout(this)
        if (GameSurface.isPossible(this)) surface = GameSurface(this, game, ::withoutSurface).also { s ->
            both.addView(s, FrameLayout.LayoutParams(1, 1))
            // the view is being laid out itself when it tells the place
            view.onPlace = { r -> val at = Rect(r); s.post { s.layoutParams = FrameLayout.LayoutParams(at.width(), at.height()).apply { leftMargin = at.left; topMargin = at.top } } }
        } else game.shades = true
        both.addView(view, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        setContentView(both)
        @Suppress("DEPRECATION")
        if (Build.VERSION.SDK_INT >= 33) onBackInvokedDispatcher.registerOnBackInvokedCallback(0) { showMenu() }
    }

    private fun withoutSurface() {
        val s = surface ?: return
        surface = null; game.shades = true; view.onPlace = null; (s.parent as FrameLayout).removeView(s)
    }

    override fun onStart() {
        super.onStart()
        surface?.onResume()
        game.onFrame = { if (game.startError == null) surface?.requestRender() ?: view.postInvalidateOnAnimation() else runOnUiThread(::showError) }
        game.onExit = { runOnUiThread(::quit) }
        game.resume()
        if (game.startError != null) showError()
    }
    override fun onStop() {
        view.releaseAll()
        game.onFrame = null
        game.pause()
        surface?.onPause()
        super.onStop()
    }
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideBars() else view.releaseAll()
    }
    private fun hideBars() {
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false)
            window.insetsController?.apply {
                hide(WindowInsets.Type.systemBars())
                systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else @Suppress("DEPRECATION") {
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        }
    }

    private fun showMenu() {
        val vibration = getString(R.string.menu_vibration, clickLength(view.clickMs))
        AlertDialog.Builder(this).setTitle(R.string.menu_title)
            .setItems(listOfNotNull(getString(R.string.menu_skin), vibration, Extra.title?.let(::getString), getString(R.string.menu_exit)).toTypedArray()) { _, i ->
                when {
                    i == 0 -> chooseSkin()
                    i == 1 -> chooseClick()
                    i == 2 && Extra.title != null -> Extra.show(this, game)
                    else -> AlertDialog.Builder(this).setMessage(R.string.exit_message)
                        .setPositiveButton(R.string.menu_exit) { _, _ -> quit() }.setNegativeButton(R.string.stay, null).show()
                }
            }.show()
    }
    private fun chooseSkin() {
        val skins = Skin.list(this).mapNotNull { Skin.load(this, it) }
        AlertDialog.Builder(this).setTitle(R.string.menu_skin)
            .setSingleChoiceItems(skins.map { it.name }.toTypedArray(), skins.indexOfFirst { it.id == view.skin?.id }) { d, i ->
                view.skin = skins[i]
                prefs.edit().putString(SKIN, skins[i].id).apply()
                d.dismiss()
            }.show()
    }
    private fun clickLength(ms: Int) = if (ms == 0) getString(R.string.click_off) else getString(R.string.click_ms, ms)
    private fun chooseClick() {
        val pad = (24 * resources.displayMetrics.density).toInt()
        val label = TextView(this).apply { textSize = 20f; gravity = Gravity.CENTER; text = clickLength(view.clickMs) }
        val slider = SeekBar(this).apply {
            max = Vibration.MAX_CLICK_MS
            progress = view.clickMs
            contentDescription = getString(R.string.vibration_title)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar, ms: Int, fromUser: Boolean) {
                    view.clickMs = ms
                    label.text = clickLength(ms)
                    prefs.edit().putInt("clickMs", ms).apply()
                }
                override fun onStartTrackingTouch(bar: SeekBar) {}
                override fun onStopTrackingTouch(bar: SeekBar) = game.vibration.click(bar.progress)
            })
        }
        /** Moves by one millisecond, or by none to try the same length again. */
        fun button(title: Int, step: Int) = Button(this).apply {
            setText(title)
            setOnClickListener { slider.progress += step; game.vibration.click(slider.progress) }
        }
        val row = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            addView(button(R.string.click_shorter, -1)); addView(button(R.string.click_try, 0)); addView(button(R.string.click_longer, 1))
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad / 2, pad, 0)
            addView(label); addView(slider, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, pad * 2)); addView(row)
        }
        AlertDialog.Builder(this).setTitle(R.string.vibration_title).setView(content).setPositiveButton(R.string.done, null).show()
    }
    private fun showError() {
        if (errorShown || isFinishing) return
        errorShown = true
        AlertDialog.Builder(this).setTitle(R.string.start_failed).setMessage(game.startError.toString())
            .setPositiveButton(R.string.menu_exit) { _, _ -> quit() }.setCancelable(false).show()
    }
    /** The original game cannot be started twice in one process, so the process ends with it. */
    private fun quit() {
        finishAndRemoveTask()
        view.postDelayed({ Process.killProcess(Process.myPid()) }, 300)
    }

    // Keyboards and gamepads
    private fun gameKey(code: Int) = when (code) {
        KeyEvent.KEYCODE_DPAD_UP -> -1
        KeyEvent.KEYCODE_DPAD_DOWN -> -2
        KeyEvent.KEYCODE_DPAD_LEFT -> -3
        KeyEvent.KEYCODE_DPAD_RIGHT -> -4
        KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_BUTTON_A -> -5
        KeyEvent.KEYCODE_SOFT_LEFT, KeyEvent.KEYCODE_F1, KeyEvent.KEYCODE_BUTTON_X -> -6
        KeyEvent.KEYCODE_SOFT_RIGHT, KeyEvent.KEYCODE_F2, KeyEvent.KEYCODE_BUTTON_B -> -7
        in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> '0'.code + code - KeyEvent.KEYCODE_0
        KeyEvent.KEYCODE_STAR -> '*'.code
        KeyEvent.KEYCODE_POUND -> '#'.code
        else -> 0
    }
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val k = gameKey(keyCode)
        if (k == 0) return super.onKeyDown(keyCode, event)
        if (event.repeatCount == 0) game.key(k, true) else game.keyRepeat(k)
        return true
    }
    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        val k = gameKey(keyCode)
        if (k == 0) return super.onKeyUp(keyCode, event)
        game.key(k, false)
        return true
    }
    @Deprecated("Used before Android 13") override fun onBackPressed() = showMenu()

    private companion object {
        const val DEFAULT_SKIN = "0-nokia"
        /** Renamed in 0.3: the choice made before the Nokia body appeared must not hide it. */
        const val SKIN = "body"
    }
}
