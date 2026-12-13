package top.yogiczy.mytv.tv.ui.mobile

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.InputField
import top.yukonga.miuix.kmp.basic.SearchClearButton

@Composable
internal fun MobileSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    InputField(
        query = query,
        onQueryChange = onQueryChange,
        onSearch = { keyboard?.hide() },
        expanded = expanded,
        onExpandedChange = { expanded = it },
        modifier = modifier.fillMaxWidth().onFocusChanged {
            if (!it.hasFocus) expanded = false
        },
        label = label,
        textStyle = TextStyle(fontSize = 15.sp),
        trailingIcon = {
            AnimatedVisibility(visible = query.isNotEmpty()) {
                SearchClearButton(
                    onClick = { onQueryChange("") },
                    modifier = Modifier.padding(start = 8.dp, end = 12.dp),
                    contentDescription = "清除搜索",
                )
            }
        },
    )
}
