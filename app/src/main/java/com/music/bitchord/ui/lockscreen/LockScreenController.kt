package com.music.bitchord.ui.lockscreen

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.util.Log
import com.music.bitchord.data.settings.AppSettings

/**
 * When the lock screen player comes up, driven by the playback service's
 * screen receiver.
 *
 * Android has no API for replacing the keyguard, so the player is an activity
 * that stands *over* it ([LockScreenActivity], `showWhenLocked`): the system
 * lock screen is still there underneath, still holding the PIN, the pattern and
 * the fingerprint, and swiping the player away hands over to it.
 *
 * Started on screen-off rather than screen-on so the player is already drawn
 * by the time the screen lights up, with no frame of the system lock screen
 * first. Screen-on covers the cases screen-off missed: a keyguard that locks a
 * few seconds after the screen goes dark, or a start the system deferred.
 */
internal object LockScreenController {

    /** The player is on screen. */
    @Volatile
    var isVisible: Boolean = false

    /**
     * The listener swiped the player away to the system lock screen and has
     * not unlocked since. Holds it down for the rest of this lock, so waking
     * the screen again doesn't put back what they just put away.
     */
    @Volatile
    var dismissedWhileLocked: Boolean = false

    /** The lock screen player's lyrics were up when it last closed; they come back up with it. */
    @Volatile
    var lyricsOpen: Boolean = false

    private fun wanted(context: Context): Boolean =
        AppSettings.lockScreenPlayer.value && LockScreenAccess.granted(context)

    fun onScreenOff(context: Context, playing: Boolean) {
        dismissedWhileLocked = false
        if (!playing) {
            Log.d(TAG, "screen off: not playing, no lock screen player")
            return
        }
        if (!AppSettings.lockScreenPlayer.value) return
        if (!LockScreenAccess.granted(context)) {
            Log.d(TAG, "screen off: access not granted (display over other apps)")
            return
        }
        launch(context, "screen off")
    }

    fun onScreenOn(context: Context, playing: Boolean) {
        if (!playing || dismissedWhileLocked || isVisible || !wanted(context)) return
        val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (keyguard?.isKeyguardLocked != true) return
        launch(context, "screen on")
    }

    /** When [LockScreenActivity] last came up (created or brought back), elapsed-realtime ms. */
    @Volatile
    private var shownAt = 0L

    /** Called by the activity whenever it is created or brought to the front. */
    fun onShown(context: Context) {
        shownAt = android.os.SystemClock.elapsedRealtime()
        LockScreenFallback.cancel(context)
    }

    fun onUserPresent() {
        dismissedWhileLocked = false
    }

    /**
     * Starts the player. A start from the background can be refused without an error (Android's
     * background-start rules, and OEM ROMs such as ColorOS and MIUI on top of them), which made
     * the player appear only some of the time. So if it hasn't come up shortly after, the same
     * activity is asked for through a full-screen notification, the way alarm apps reach the
     * lock screen; it is cancelled the moment the player shows.
     */
    private fun launch(context: Context, why: String) {
        val app = context.applicationContext
        val intent = Intent(app, LockScreenActivity::class.java).addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_NO_ANIMATION or
                Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS or
                Intent.FLAG_ACTIVITY_SINGLE_TOP,
        )
        val asked = android.os.SystemClock.elapsedRealtime()
        runCatching { app.startActivity(intent) }
            .onSuccess { Log.d(TAG, "$why: lock screen player started") }
            .onFailure { Log.d(TAG, "$why: lock screen player start refused", it) }
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            if (shownAt >= asked || isVisible) return@postDelayed
            val posted = LockScreenFallback.post(app, intent)
            Log.d(TAG, "$why: player didn't come up; full-screen fallback ${if (posted) "posted" else "unavailable (not allowed)"}")
        }, FALLBACK_AFTER_MS)
    }

    /** Long enough for a start that was allowed to reach onCreate, short enough to be up by the next wake. */
    private const val FALLBACK_AFTER_MS = 900L

    private const val TAG = "LockScreenPlayer"
}
