package top.yogiczy.mytv.tv.ui.screensold.epg

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import top.yogiczy.mytv.core.data.entities.channel.ChannelLine
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import kotlinx.collections.immutable.toPersistentList
import top.yogiczy.mytv.core.data.entities.channel.Channel
import top.yogiczy.mytv.core.data.entities.epg.Epg
import top.yogiczy.mytv.core.data.entities.epg.EpgMatchDetails
import top.yogiczy.mytv.core.data.entities.epg.EpgProgramme
import top.yogiczy.mytv.core.data.entities.epg.EpgProgrammeList
import top.yogiczy.mytv.core.data.entities.epg.EpgProgrammeReserveList
import top.yogiczy.mytv.tv.ui.material.Drawer
import top.yogiczy.mytv.tv.ui.material.DrawerPosition
import top.yogiczy.mytv.tv.ui.screensold.components.rememberScreenAutoCloseState
import top.yogiczy.mytv.tv.ui.screensold.epg.components.EpgDayItemList
import top.yogiczy.mytv.tv.ui.screensold.epg.components.EpgProgrammeItemList
import top.yogiczy.mytv.tv.ui.theme.MyTvTheme
import top.yogiczy.mytv.tv.ui.tooling.PreviewWithLayoutGrids
import top.yogiczy.mytv.tv.ui.utils.backHandler
import top.yogiczy.mytv.tv.ui.utils.focusOnLaunched
import top.yogiczy.mytv.tv.ui.utils.gridColumns
import top.yogiczy.mytv.tv.ui.utils.ifElse
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun EpgScreen(
    modifier: Modifier = Modifier,
    epgProvider: () -> Epg = { Epg() },
    epgProgrammeReserveListProvider: () -> EpgProgrammeReserveList = { EpgProgrammeReserveList() },
    playbackLineProvider: () -> ChannelLine? = { null },
    currentPlaybackEpgProgrammeProvider: () -> EpgProgramme? = { null },
    onEpgProgrammePlayback: (EpgProgramme) -> Unit = {},
    onLive: () -> Unit = {},
    onEpgProgrammeReserve: (EpgProgramme) -> Unit = {},
    onClose: () -> Unit = {},
    focusOptimize: Boolean = true,
    matchDetailsProvider: (() -> EpgMatchDetails)? = null,
) {
    val inputModeManager = LocalInputModeManager.current
    val focusOnEntry = remember { focusOptimize || inputModeManager.inputMode == InputMode.Keyboard }
    val screenAutoCloseState = rememberScreenAutoCloseState(onTimeout = onClose)

    val dateFormat = SimpleDateFormat("E MM-dd", Locale.getDefault())
    val epg = epgProvider()
    val programDayGroup = epg.programmeList.groupBy { dateFormat.format(it.startAt) }
    val today = dateFormat.format(System.currentTimeMillis())
    var currentDay by remember { mutableStateOf(today) }
    val displayedDay = currentDay.takeIf { it in programDayGroup }
        ?: today.takeIf { it in programDayGroup }
        ?: programDayGroup.keys.firstOrNull().orEmpty()
    var focusOnInitialProgramme by remember { mutableStateOf(true) }

    Drawer(
        modifier = modifier
            .backHandler { onClose() }
            .ifElse(focusOnEntry, Modifier.focusOnLaunched()),
        onDismissRequest = onClose,
        position = DrawerPosition.Start,
        header = { Text("节目单") },
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            EpgProgrammeItemList(
                matchDetailsProvider = matchDetailsProvider,
                modifier = Modifier.width(6.gridColumns()),
                epgProgrammeListProvider = {
                    EpgProgrammeList(programDayGroup[displayedDay].orEmpty())
                },
                isLoading = epg.isLoading,
                epgProgrammeReserveListProvider = epgProgrammeReserveListProvider,
                playbackLineProvider = playbackLineProvider,
                currentPlaybackProvider = currentPlaybackEpgProgrammeProvider,
                focusOnInitialProgramme = focusOnEntry && focusOnInitialProgramme,
                awaitDirection = !focusOnEntry,
                onPlayback = onEpgProgrammePlayback,
                onLive = onLive,
                onReserve = onEpgProgrammeReserve,
                onUserAction = { screenAutoCloseState.active() },
            )

            if (programDayGroup.size > 1) {
                EpgDayItemList(
                    modifier = Modifier.width(80.dp),
                    dayListProvider = { programDayGroup.keys.toPersistentList() },
                    currentDayProvider = { displayedDay },
                    onDaySelected = {
                        focusOnInitialProgramme = false
                        currentDay = it
                    },
                    onUserAction = { screenAutoCloseState.active() },
                )
            }
        }
    }
}

@Preview(device = "id:Android TV (720p)")
@Composable
private fun EpgScreenPreview() {
    MyTvTheme {
        PreviewWithLayoutGrids {
            EpgScreen(
                epgProvider = { Epg.example(Channel.EXAMPLE) },
            )
        }
    }
}
