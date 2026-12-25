package top.yogiczy.mytv.tv.ui.screen.settings.categories

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DoNotDisturb
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.LocalTextStyle
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import top.yogiczy.mytv.core.data.utils.Globals
import top.yogiczy.mytv.tv.R
import top.yogiczy.mytv.tv.ui.material.LazyRow
import top.yogiczy.mytv.tv.ui.material.PaddedLazyColumn
import top.yogiczy.mytv.tv.ui.rememberChildPadding
import top.yogiczy.mytv.tv.ui.screen.components.AppScaffoldHeaderBtn
import top.yogiczy.mytv.tv.ui.screen.components.AppScreen
import top.yogiczy.mytv.tv.ui.screen.components.AppThemeDef
import top.yogiczy.mytv.tv.ui.screen.components.AppThemeWrapper
import top.yogiczy.mytv.tv.ui.screen.settings.SettingsViewModel
import top.yogiczy.mytv.tv.ui.screen.settings.components.LocalSettingsRightPaneEnterRegistrar
import top.yogiczy.mytv.tv.ui.screen.settings.components.LocalSettingsSplitPane
import top.yogiczy.mytv.tv.ui.screen.settings.components.LocalSettingsSubPageBackRegistrar
import top.yogiczy.mytv.tv.ui.screen.settings.components.SettingsSplitRightHeader
import top.yogiczy.mytv.tv.ui.screen.settings.settingsVM
import top.yogiczy.mytv.tv.ui.theme.MyTvTheme
import top.yogiczy.mytv.tv.ui.utils.gridColumns
import top.yogiczy.mytv.tv.ui.utils.handleKeyEvents
import top.yogiczy.mytv.tv.ui.utils.saveRequestFocus

@Composable
fun SettingsThemeScreen(
    modifier: Modifier = Modifier,
    settingsViewModel: SettingsViewModel = settingsVM,
    onBackPressed: () -> Unit = {},
) {
    val context = LocalContext.current
    val resources = context.resources
    val childPadding = rememberChildPadding()
    val inSplitPane = LocalSettingsSplitPane.current
    val enterRegistrar = LocalSettingsRightPaneEnterRegistrar.current
    val subPageBackRegistrar = LocalSettingsSubPageBackRegistrar.current

    val allAppThemeDefGroup = remember { mutableStateListOf<AppThemeDefGroup>() }

    LaunchedEffect(Unit) {
        allAppThemeDefGroup.clear()
        withContext(Dispatchers.IO) {
            allAppThemeDefGroup.addAll(
                resources.openRawResource(R.raw.app_themes).bufferedReader().use {
                    Globals.json.decodeFromString<List<AppThemeDefGroup>>(it.readText())
                }
            )
        }
    }

    if (inSplitPane) {
        val columnListState = rememberLazyListState()
        val rowStates = remember { mutableStateMapOf<Int, LazyListState>() }
        val cardRequesters = remember { mutableMapOf<Pair<Int, Int>, FocusRequester>() }
        val restoreDefaultRequester = remember { FocusRequester() }
        var hasFocusedCard by rememberSaveable { mutableStateOf(false) }
        var lastGroupIndex by rememberSaveable { mutableIntStateOf(0) }
        var lastItemIndex by rememberSaveable { mutableIntStateOf(0) }
        val scope = rememberCoroutineScope()
        val focusOptimize = settingsViewModel.uiFocusOptimize

        val focusTargetCard: () -> Unit = focus@{
            if (allAppThemeDefGroup.isEmpty()) {
                restoreDefaultRequester.saveRequestFocus()
                return@focus
            }
            val targetGroup = if (focusOptimize && hasFocusedCard) {
                lastGroupIndex.coerceIn(0, allAppThemeDefGroup.lastIndex)
            } else {
                0
            }
            val groupItems = allAppThemeDefGroup[targetGroup].list
            if (groupItems.isEmpty()) {
                restoreDefaultRequester.saveRequestFocus()
                return@focus
            }
            val targetItem = if (focusOptimize && hasFocusedCard) {
                lastItemIndex.coerceIn(0, groupItems.lastIndex)
            } else {
                0
            }
            val existingRequester = cardRequesters[targetGroup to targetItem]
            if (existingRequester?.saveRequestFocus()?.getOrDefault(false) == true) {
                return@focus
            }
            scope.launch {
                columnListState.scrollToItem(targetGroup)
                rowStates[targetGroup]?.scrollToItem(targetItem)
                withFrameNanos { }
                cardRequesters[targetGroup to targetItem]?.saveRequestFocus()
            }
        }

        SideEffect {
            enterRegistrar?.invoke(focusTargetCard)
            subPageBackRegistrar?.invoke(onBackPressed)
        }
        DisposableEffect(enterRegistrar, subPageBackRegistrar) {
            onDispose {
                enterRegistrar?.invoke(null)
                subPageBackRegistrar?.invoke(null)
            }
        }
        LaunchedEffect(allAppThemeDefGroup.isEmpty(), focusOptimize) {
            if (focusOptimize && allAppThemeDefGroup.isNotEmpty()) {
                withFrameNanos { }
                focusTargetCard()
            }
        }
        BackHandler(onBack = onBackPressed)

        Column(modifier = modifier.fillMaxSize()) {
            SettingsSplitRightHeader(
                title = "界面 / 应用主题",
                headerExtra = {
                    AppScaffoldHeaderBtn(
                        modifier = Modifier
                            .focusRequester(restoreDefaultRequester)
                            .onPreviewKeyEvent { event ->
                                event.type == KeyEventType.KeyDown && event.key == Key.DirectionRight
                            },
                        title = "恢复默认",
                        imageVector = Icons.Default.DoNotDisturb,
                        onSelect = { settingsViewModel.themeAppCurrent = null },
                    )
                },
            )

            PaddedLazyColumn(
                modifier = Modifier.weight(1f),
                state = columnListState,
                contentPadding = PaddingValues(
                    start = 8.dp,
                    top = 6.dp,
                    end = childPadding.end,
                    bottom = childPadding.bottom,
                ),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                itemsIndexed(allAppThemeDefGroup) { groupIndex, group ->
                    val rowState = rowStates.getOrPut(groupIndex) { LazyListState() }
                    AppThemeDefList(
                        title = group.name,
                        description = group.description,
                        appThemeDefList = group.list,
                        rowState = rowState,
                        cardRequesterFor = { itemIndex ->
                            cardRequesters.getOrPut(groupIndex to itemIndex) { FocusRequester() }
                        },
                        onCardFocused = { itemIndex ->
                            hasFocusedCard = true
                            lastGroupIndex = groupIndex
                            lastItemIndex = itemIndex
                        },
                        blockRightAtEnd = true,
                        onSelected = { settingsViewModel.themeAppCurrent = it },
                    )
                }
            }
        }
        return
    }

    AppScreen(
        modifier = modifier.padding(top = 10.dp),
        header = { Text("设置 / 主题") },
        headerExtra = {
            AppScaffoldHeaderBtn(
                title = "恢复默认",
                imageVector = Icons.Default.DoNotDisturb,
                onSelect = { settingsViewModel.themeAppCurrent = null },
            )
        },
        canBack = true,
        onBackPressed = onBackPressed,
    ) {
        PaddedLazyColumn(
            contentPadding = PaddingValues(38.dp, 10.dp, 38.dp, 24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            itemsIndexed(allAppThemeDefGroup) { _, group ->
                AppThemeDefList(
                    title = group.name,
                    description = group.description,
                    appThemeDefList = group.list,
                    onSelected = { settingsViewModel.themeAppCurrent = it },
                )
            }
        }
    }
}

@Composable
private fun AppThemeDefItem(
    modifier: Modifier = Modifier,
    appThemeDef: AppThemeDef,
    onSelected: () -> Unit = {},
) {
    Surface(
        modifier = modifier
            .size(2.4f.gridColumns(), 100.dp)
            .handleKeyEvents(onSelect = onSelected),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(BorderStroke(2.dp, MaterialTheme.colorScheme.onSurface))
        ),
        onClick = {},
    ) {
        AppThemeWrapper(appThemeDef) {
            Box(modifier = Modifier.fillMaxSize()) {
                Text(
                    appThemeDef.name,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 10.dp),
                )
            }
        }
    }
}

@Composable
private fun AppThemeDefList(
    modifier: Modifier = Modifier,
    title: String,
    description: String,
    appThemeDefList: List<AppThemeDef>,
    rowState: LazyListState = rememberLazyListState(),
    cardRequesterFor: ((Int) -> FocusRequester)? = null,
    onCardFocused: ((Int) -> Unit)? = null,
    blockRightAtEnd: Boolean = false,
    onSelected: (AppThemeDef) -> Unit = {},
) {
    Surface(
        modifier = modifier,
        colors = SurfaceDefaults.colors(
            containerColor = MaterialTheme.colorScheme.onSurface.copy(0.1f)
        ),
        shape = MaterialTheme.shapes.medium,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.padding(start = 20.dp, top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                Text(title, style = MaterialTheme.typography.titleLarge)
                Text(
                    description,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.alpha(0.8f),
                )
            }

            LazyRow(
                state = rowState,
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                contentPadding = PaddingValues(20.dp),
                preservePaddingOnFocus = true,
                restoreFocus = false,
            ) {
                itemsIndexed(appThemeDefList) { index, def ->
                    val isLast = index == appThemeDefList.lastIndex
                    AppThemeDefItem(
                        modifier = Modifier
                            .let { base ->
                                val requester = cardRequesterFor?.invoke(index)
                                if (requester != null) base.focusRequester(requester) else base
                            }
                            .let { base ->
                                if (onCardFocused != null) {
                                    base.onFocusChanged { if (it.isFocused) onCardFocused(index) }
                                } else {
                                    base
                                }
                            }
                            .let { base ->
                                if (blockRightAtEnd && isLast) {
                                    base.onPreviewKeyEvent { event ->
                                        event.type == KeyEventType.KeyDown && event.key == Key.DirectionRight
                                    }
                                } else {
                                    base
                                }
                            },
                        appThemeDef = def,
                        onSelected = { onSelected(def) },
                    )
                }
            }
        }
    }
}

@Serializable
private data class AppThemeDefGroup(
    val name: String,
    val description: String,
    val list: List<AppThemeDef>,
)

@Preview(device = "id:Android TV (720p)")
@Composable
private fun SettingsThemePreview() {
    MyTvTheme {
        SettingsThemeScreen()
    }
}
