package top.yogiczy.mytv.tv.ui.screen.settings.components

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Button
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import top.yogiczy.mytv.tv.ui.utils.clickableNoIndication
import top.yogiczy.mytv.tv.ui.utils.handleKeyEvents
import top.yogiczy.mytv.tv.ui.utils.saveRequestFocus

@Composable
internal fun SettingsTextEditor(
    title: String,
    initial: String,
    multiline: Boolean = false,
    uri: Boolean = false,
    description: String? = null,
    secret: Boolean = false,
    allowPaste: Boolean = false,
    clipboardTextProvider: (() -> String?)? = null,
    onScanQrCode: (() -> Unit)? = null,
    validationError: (String) -> String? = { null },
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    val initialValue = {
        mutableStateOf(TextFieldValue(text = initial, selection = TextRange(initial.length)))
    }
    var fieldValue by if (secret) remember(initialValue) else rememberSaveable(
        stateSaver = TextFieldValue.Saver, init = initialValue,
    )
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    val textFieldRequester = remember { FocusRequester() }
    val confirmRequester = remember { FocusRequester() }
    val confirm = {
        error = validationError(fieldValue.text)
        if (error == null) {
            keyboard?.hide()
            onConfirm(fieldValue.text)
        }
    }
    val pasteFromClipboard: () -> Unit = {
        val pasted = if (clipboardTextProvider != null) {
            normalizeClipboardEditorText(clipboardTextProvider(), multiline = multiline)
        } else {
            readClipboardEditorText(context, multiline = multiline)
        }
        if (pasted == null) {
            error = "剪贴板为空"
        } else {
            fieldValue = TextFieldValue(text = pasted, selection = TextRange(pasted.length))
            error = null
            keyboard?.hide()
            confirmRequester.saveRequestFocus()
        }
    }
    LaunchedEffect(Unit) {
        textFieldRequester.saveRequestFocus()
    }
    val activity = context as? Activity
    DisposableEffect(activity) {
        val window = activity?.window
        val previous = window?.attributes?.softInputMode
        if (window != null && previous != null) {
            // Insets position the editor; system panning would move it a second time.
            window.setSoftInputMode((previous and WindowManager.LayoutParams.SOFT_INPUT_MASK_ADJUST.inv()) or WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING)
        }
        onDispose { if (window != null && previous != null) window.setSoftInputMode(previous) }
    }
    val color = MaterialTheme.colorScheme.onSurface
    Box(Modifier.fillMaxSize().imePadding().padding(12.dp), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface, MaterialTheme.shapes.large)
                .clickableNoIndication { }.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            description?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            BasicTextField(
                value = fieldValue,
                onValueChange = { fieldValue = it; error = null },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 40.dp, max = 100.dp)
                    .border(1.dp, color.copy(alpha = 0.6f), MaterialTheme.shapes.small)
                    .padding(8.dp)
                    .focusRequester(textFieldRequester)
                    .onPreviewKeyEvent { event ->
                        when {
                            event.type == KeyEventType.KeyDown && event.key == Key.DirectionDown -> {
                                val cursorEnd = fieldValue.selection.max.coerceIn(0, fieldValue.text.length)
                                val onLastLine = !multiline || !fieldValue.text.substring(cursorEnd).contains('\n')
                                if (onLastLine) {
                                    keyboard?.hide()
                                    confirmRequester.saveRequestFocus()
                                    true
                                } else {
                                    false
                                }
                            }

                            event.type == KeyEventType.KeyUp && event.key == Key.DirectionCenter -> {
                                keyboard?.show()
                                true
                            }

                            else -> false
                        }
                    },
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = color),
                cursorBrush = SolidColor(color), singleLine = !multiline,
                visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
                keyboardOptions = KeyboardOptions(
                    keyboardType = when {
                        secret -> KeyboardType.Password
                        uri -> KeyboardType.Uri
                        else -> KeyboardType.Text
                    },
                    imeAction = if (multiline) ImeAction.Default else ImeAction.Done,
                    autoCorrectEnabled = if (secret) false else null,
                ),
                keyboardActions = KeyboardActions(onDone = { confirm() }),
            )
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            Row(
                modifier = Modifier.onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionUp) {
                        textFieldRequester.saveRequestFocus()
                        true
                    } else {
                        false
                    }
                },
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                EditorButton("确定", modifier = Modifier.focusRequester(confirmRequester), onClick = confirm)
                EditorButton("取消", onClick = { keyboard?.hide(); onDismiss() })
                if (allowPaste) {
                    EditorButton("粘贴自剪贴板", onClick = pasteFromClipboard)
                }
                onScanQrCode?.let { scan ->
                    EditorButton("扫码修改", onClick = { keyboard?.hide(); scan() })
                }
            }
        }
    }
}

internal fun normalizeClipboardEditorText(raw: CharSequence?, multiline: Boolean): String? {
    val text = raw?.toString() ?: return null
    val normalized = if (multiline) {
        text.trim()
    } else {
        text.trim().replace(Regex("\\s*[\\r\\n]+\\s*"), " ")
    }
    return normalized.takeIf { it.isNotEmpty() }
}

internal fun extractClipDataEditorText(clip: ClipData?, multiline: Boolean): String? {
    if (clip == null) return null
    for (i in 0 until clip.itemCount) {
        val item = clip.getItemAt(i) ?: continue
        val normalized = normalizeClipboardEditorText(
            raw = item.text ?: item.uri?.toString(),
            multiline = multiline,
        )
        if (normalized != null) return normalized
    }
    return null
}

internal fun readClipboardEditorText(context: Context, multiline: Boolean): String? {
    val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return null
    val clip = runCatching { clipboard.primaryClip }.getOrNull() ?: return null
    return extractClipDataEditorText(clip, multiline = multiline)
}

@Composable
private fun EditorButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Button(onClick = onClick, modifier = modifier.handleKeyEvents(onSelect = onClick)) { Text(text) }
}
