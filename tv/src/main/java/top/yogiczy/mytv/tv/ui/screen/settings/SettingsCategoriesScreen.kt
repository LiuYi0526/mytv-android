package top.yogiczy.mytv.tv.ui.screen.settings

import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.automirrored.outlined.LibraryBooks
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.ColorLens
import androidx.compose.material.icons.outlined.ControlCamera
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.DisplaySettings
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.SmartDisplay
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import top.yogiczy.mytv.tv.ui.material.PaddedLazyColumn
import top.yogiczy.mytv.tv.ui.rememberChildPadding
import top.yogiczy.mytv.tv.ui.utils.clickableNoIndication
import top.yogiczy.mytv.tv.ui.utils.handleKeyEvents
import top.yogiczy.mytv.tv.ui.utils.saveFocusRestorer
import top.yogiczy.mytv.tv.ui.utils.saveRequestFocus

@Composable
internal fun SettingsSidebar(
    selectedCategory: SettingsCategories,
    otherAreaHasFocus: Boolean,
    categoryRequesters: Map<SettingsCategories, FocusRequester>,
    listState: LazyListState = rememberLazyListState(),
    onSelectCategory: (SettingsCategories) -> Unit,
    onEnterRightPane: () -> Unit,
    onMoveUpFromFirst: () -> Boolean = { false },
    modifier: Modifier = Modifier,
) {
    val childPadding = rememberChildPadding()
    val selectedRequester = categoryRequesters[selectedCategory] ?: FocusRequester.Default

    PaddedLazyColumn(
        modifier = modifier
            .width(236.dp)
            .fillMaxHeight()
            .saveFocusRestorer { selectedRequester }
            .focusGroup(),
        state = listState,
        contentPadding = PaddingValues(
            start = childPadding.start,
            top = 2.dp,
            end = 12.dp,
            bottom = childPadding.bottom,
        ),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        itemsIndexed(SettingsCategories.entries, key = { _, it -> it.name }) { index, category ->
            val requester = categoryRequesters.getValue(category)
            SettingsSidebarItem(
                category = category,
                isFirst = index == 0,
                isSelected = category == selectedCategory,
                otherAreaHasFocus = otherAreaHasFocus,
                requester = requester,
                onFocus = { onSelectCategory(category) },
                onTouchClick = {
                    onSelectCategory(category)
                    requester.saveRequestFocus()
                },
                onEnterRightPane = {
                    onSelectCategory(category)
                    onEnterRightPane()
                },
                onMoveUpFromFirst = onMoveUpFromFirst,
            )
        }
    }
}

@Composable
private fun SettingsSidebarItem(
    category: SettingsCategories,
    isFirst: Boolean,
    isSelected: Boolean,
    otherAreaHasFocus: Boolean,
    requester: FocusRequester,
    onFocus: () -> Unit,
    onTouchClick: () -> Unit,
    onEnterRightPane: () -> Unit,
    onMoveUpFromFirst: () -> Boolean,
) {
    val colorScheme = MaterialTheme.colorScheme

    val containerColor = when {
        isSelected && !otherAreaHasFocus -> colorScheme.onSurface
        isSelected && otherAreaHasFocus -> colorScheme.onSurface.copy(alpha = 0.14f)
        else -> Color.Transparent
    }
    val contentColor = when {
        isSelected && !otherAreaHasFocus -> colorScheme.surface
        isSelected && otherAreaHasFocus -> colorScheme.onSurface
        else -> colorScheme.onSurface.copy(alpha = 0.72f)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 46.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(containerColor)
            .focusRequester(requester)
            .onFocusChanged { state ->
                if (state.isFocused || state.hasFocus) {
                    onFocus()
                }
            }
            .focusable()
            .onPreviewKeyEvent { event ->
                when {
                    event.type == KeyEventType.KeyDown && event.key == Key.DirectionRight -> {
                        onEnterRightPane()
                        true
                    }
                    isFirst && event.type == KeyEventType.KeyDown && event.key == Key.DirectionUp -> {
                        onMoveUpFromFirst()
                    }
                    else -> false
                }
            }
            .handleKeyEvents(
                onKeyTap = mapOf(
                    KeyEvent.KEYCODE_DPAD_CENTER to onEnterRightPane,
                    KeyEvent.KEYCODE_ENTER to onEnterRightPane,
                    KeyEvent.KEYCODE_NUMPAD_ENTER to onEnterRightPane,
                ),
            )
            .clickableNoIndication(onClick = onTouchClick)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = category.icon,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = contentColor,
        )
        Spacer(modifier = Modifier.width(14.dp))
        Text(
            text = category.title,
            style = MaterialTheme.typography.titleMedium,
            color = contentColor,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        if (isSelected) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = contentColor,
            )
        }
    }
}

enum class SettingsCategories(
    val icon: ImageVector,
    val title: String,
) {
    APP(Icons.Outlined.Devices, "应用"),
    IPTV(Icons.Outlined.LiveTv, "订阅源"),
    EPG(Icons.AutoMirrored.Outlined.LibraryBooks, "节目单"),
    UI(Icons.Outlined.DisplaySettings, "界面"),
    CONTROL(Icons.Outlined.ControlCamera, "控制"),
    VIDEO_PLAYER(Icons.Outlined.SmartDisplay, "播放器"),

    // FAVORITE(Icons.Outlined.FavoriteBorder, "收藏"),
    // EPG_RESERVE(Icons.Default.BookmarkBorder, "预约"),
    NETWORK(Icons.Outlined.Wifi, "网络"),
    THEME(Icons.Outlined.ColorLens, "主题"),
    CLOUD_SYNC(Icons.Outlined.CloudSync, "云同步"),
    DEBUG(Icons.Outlined.BugReport, "调试"),
    LOG(Icons.AutoMirrored.Outlined.FormatListBulleted, "日志"),
    PERMISSIONS(Icons.Outlined.Shield, "权限"),
    ABOUT(Icons.Outlined.Info, "关于");

    companion object {
        fun fromRoute(name: String?): SettingsCategories = when (name) {
            "UPDATE", "UPDATE_CHANNEL" -> ABOUT
            else -> entries.firstOrNull { it.name == name } ?: APP
        }
    }
}

enum class SettingsSubCategories {
    CONTROL_KEY_ACTIONS,
    IPTV_SOURCE,
    IPTV_SOURCE_CACHE_TIME,
    CHANNEL_GROUP_VISIBILITY,
    IPTV_HYBRID_MODE,
    EPG_SOURCE,
    EPG_REFRESH_TIME_THRESHOLD,
    UI_TIME_SHOW_MODE,
    UI_SCREEN_AUTO_CLOSE_DELAY,
    UI_DENSITY_SCALE_RATIO,
    UI_FONT_SCALE_RATIO,
    VIDEO_PLAYER_CORE,
    VIDEO_PLAYER_RENDER_MODE,
    VIDEO_PLAYER_DISPLAY_MODE,
    VIDEO_PLAYER_LOAD_TIMEOUT,
    SUBTITLE_TRANSLATION,
    CLOUD_SYNC_PROVIDER,
}
