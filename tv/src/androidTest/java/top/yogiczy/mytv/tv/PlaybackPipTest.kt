package top.yogiczy.mytv.tv

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackPipTest {
    private val live = PlaybackPip(
        enabled = true, onPlayer = true, playerReady = true,
        locked = false, background = false, playRequested = true,
    )

    @Test fun gesturesUseSystemAutoEntryWithoutDuplicateRequests() {
        for (sdk in listOf(31, 37)) {
            assertTrue(live.autoEnter(sdk))
            assertFalse(live.enterOnLeave(sdk, autoRegistered = true, inPip = false))
            assertFalse(live.enterOnLeave(sdk, autoRegistered = false, inPip = true))
            assertTrue(live.enterOnLeave(sdk, autoRegistered = false, inPip = false))
        }
    }

    @Test fun legacyHomeCallbackOnlyRequestsPipOnSupportedVersions() {
        for (sdk in 24..30) {
            assertFalse(live.autoEnter(sdk))
            val manual = live.enterOnLeave(sdk, autoRegistered = false, inPip = false)
            if (sdk >= 26) assertTrue(manual) else assertFalse(manual)
            assertFalse(live.enterOnLeave(sdk, autoRegistered = false, inPip = true))
        }
    }

    @Test fun leavingPlaybackPausingLockingOrBackgroundAudioDisarmsBothPaths() {
        for (state in listOf(
            live.copy(enabled = false),
            live.copy(onPlayer = false),
            live.copy(locked = true),
            live.copy(background = true),
            live.copy(playRequested = false),
            live.copy(playerReady = false),
        )) {
            assertFalse(state.autoEnter(37))
            assertFalse(state.enterOnLeave(30, autoRegistered = false, inPip = false))
            assertFalse(state.enterOnLeave(37, autoRegistered = false, inPip = false))
        }
    }
}
