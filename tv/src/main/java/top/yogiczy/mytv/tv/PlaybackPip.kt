package top.yogiczy.mytv.tv

import android.os.Build

/** Eligibility is shared by gesture auto-entry and the legacy Home callback. */
internal data class PlaybackPip(
    val enabled: Boolean,
    val onPlayer: Boolean,
    val playerReady: Boolean,
    val locked: Boolean,
    val background: Boolean,
    val playRequested: Boolean,
) {
    private val eligible get() = enabled && onPlayer && playerReady && playRequested && !locked && !background

    fun autoEnter(sdk: Int) = sdk >= Build.VERSION_CODES.S && eligible

    // If registering auto-entry failed or playback just became ready, the old callback can still help.
    fun enterOnLeave(sdk: Int, autoRegistered: Boolean, inPip: Boolean): Boolean =
        sdk >= Build.VERSION_CODES.O && eligible && !inPip && !(autoEnter(sdk) && autoRegistered)
}
