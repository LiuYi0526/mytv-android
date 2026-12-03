package top.yogiczy.mytv.tv.ui.screen.settings.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.ListItem
import androidx.tv.material3.ListItemDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import top.yogiczy.mytv.tv.ui.material.Drawer
import top.yogiczy.mytv.tv.ui.material.DrawerPosition
import top.yogiczy.mytv.tv.ui.material.LocalPopupManager
import top.yogiczy.mytv.tv.ui.material.PaddedLazyVerticalGrid
import top.yogiczy.mytv.tv.ui.material.SimplePopup
import top.yogiczy.mytv.tv.ui.utils.focusOnLaunchedSaveable
import top.yogiczy.mytv.tv.ui.utils.handleKeyEvents
import top.yogiczy.mytv.tv.ui.utils.ifElse
import top.yogiczy.mytv.tv.ui.utils.saveRequestFocus

internal data class SettingsPickerOption<T>(
    val value: T,
    val label: String,
    val supportingText: String? = null,
)

@Composable
internal fun <T> SettingsOptionPickerItem(
    modifier: Modifier = Modifier,
    title: String,
    supportingContent: String? = null,
    valueText: String,
    options: List<SettingsPickerOption<T>>,
    isSelected: (T) -> Boolean,
    columns: GridCells = GridCells.Adaptive(116.dp),
    maxDialogWidth: Dp = 560.dp,
    maxGridHeight: Dp = 276.dp,
    initialOpen: Boolean = false,
    onInitialOpenConsumed: () -> Unit = {},
    headerAction: @Composable (() -> Unit)? = null,
    onSelected: (T) -> Unit,
) {
    var picking by remember { mutableStateOf(false) }
    var wasPicking by remember { mutableStateOf(false) }
    val returnFocus = remember { FocusRequester() }
    val popupManager = LocalPopupManager.current

    LaunchedEffect(initialOpen) {
        if (initialOpen) {
            onInitialOpenConsumed()
            popupManager.push(returnFocus, emitter = true)
            picking = true
        }
    }

    LaunchedEffect(picking) {
        if (picking) {
            wasPicking = true
        } else if (wasPicking) {
            wasPicking = false
            returnFocus.saveRequestFocus()
        }
    }

    SettingsListItem(
        modifier = modifier.focusRequester(returnFocus),
        headlineContent = title,
        supportingContent = supportingContent,
        trailingContent = { Text(valueText) },
        trailingIcon = Icons.Default.ChevronRight,
        onSelect = {
            popupManager.push(returnFocus, emitter = true)
            picking = true
        },
    )

    SimplePopup(
        visibleProvider = { picking },
        onDismissRequest = { picking = false },
    ) {
        Drawer(
            modifier = Modifier
                .widthIn(max = maxDialogWidth)
                .fillMaxWidth(),
            position = DrawerPosition.Center,
            header = {
                if (headerAction == null) Text(title)
                else Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(title)
                    headerAction()
                }
            },
            onDismissRequest = { picking = false },
        ) {
            val selectedIndex = options.indexOfFirst { isSelected(it.value) }.coerceAtLeast(0)
            PaddedLazyVerticalGrid(
                columns = columns,
                modifier = Modifier.heightIn(max = maxGridHeight),
                state = rememberLazyGridState(initialFirstVisibleItemIndex = selectedIndex),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                itemsIndexed(options, key = { index, option -> "$index:${option.label}" }) { index, option ->
                    val selected = index == selectedIndex && isSelected(option.value)
                    ListItem(
                        modifier = Modifier
                            .ifElse(index == selectedIndex, Modifier.focusOnLaunchedSaveable())
                            .handleKeyEvents(
                                onSelect = {
                                    onSelected(option.value)
                                    picking = false
                                }
                            ),
                        selected = selected,
                        onClick = {},
                        shape = ListItemDefaults.shape(shape = RoundedCornerShape(10.dp)),
                        scale = ListItemDefaults.scale(focusedScale = 1.01f),
                        colors = ListItemDefaults.colors(
                            containerColor = MaterialTheme.colorScheme.onSurface.copy(
                                alpha = if (selected) 0.16f else 0.08f,
                            ),
                            focusedContainerColor = MaterialTheme.colorScheme.onSurface,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            focusedContentColor = MaterialTheme.colorScheme.surface,
                        ),
                        headlineContent = {
                            Text(option.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        },
                        supportingContent = option.supportingText
                            ?.takeIf { it.isNotBlank() }
                            ?.let { desc ->
                                { Text(desc, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                            },
                        trailingContent = {
                            if (selected) {
                                Icon(Icons.Default.Check, contentDescription = null)
                            }
                        },
                    )
                }
            }
        }
    }
}
