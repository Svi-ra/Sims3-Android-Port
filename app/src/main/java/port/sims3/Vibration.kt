package port.sims3

import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator

/**
 * The vibration motor: clicks of the phone keys and vibration of the game itself.
 * It is marked as media, because the system setting "touch feedback" would otherwise silence it: the player has a switch in the application.
 */
class Vibration(context: Context) {
    @Suppress("DEPRECATION") private val motor = (context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator?)?.takeIf { it.hasVibrator() }
    /** The game vibrates until this time; a click must not cut it short. */
    @Volatile private var busyUntil = 0L

    /** Click of a key, 0 for none. */
    fun click(ms: Int) {
        if (ms <= 0 || SystemClock.uptimeMillis() < busyUntil) return
        play(ms.toLong(), if (motor?.hasAmplitudeControl() == true) CLICK_FORCE else VibrationEffect.DEFAULT_AMPLITUDE)
    }
    fun game(ms: Long) {
        if (ms <= 0) return
        busyUntil = SystemClock.uptimeMillis() + ms
        play(ms, VibrationEffect.DEFAULT_AMPLITUDE)
    }
    private fun play(ms: Long, force: Int) {
        val effect = VibrationEffect.createOneShot(ms, force)
        if (Build.VERSION.SDK_INT >= 33) motor?.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_MEDIA))
        else @Suppress("DEPRECATION") motor?.vibrate(effect, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).build())
    }

    companion object {
        /**
         * Length of a key click, ms. The player chooses it, because motors differ: a Redmi Note 12 turns 20 ms into 42 ms
         * but 32 ms into 34 ms, and 12 ms cannot be felt on it. Its owner found 25 ms best.
         */
        const val DEFAULT_CLICK_MS = 25
        const val MAX_CLICK_MS = 60
        /** Of 255, for motors that can change their force. */
        private const val CLICK_FORCE = 120
    }
}
