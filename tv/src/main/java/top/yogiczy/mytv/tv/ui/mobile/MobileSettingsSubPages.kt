package top.yogiczy.mytv.tv.ui.mobile

import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.plus
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.mlkit.nl.translate.TranslateLanguage
import java.text.Collator
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import top.yogiczy.mytv.core.data.network.ChatSubtitleTranslator
import top.yogiczy.mytv.core.data.repositories.epg.EpgHistoryRetention
import top.yogiczy.mytv.core.data.utils.ChannelAlias
import top.yogiczy.mytv.core.data.utils.Constants
import top.yogiczy.mytv.core.data.utils.Globals
import top.yogiczy.mytv.core.data.utils.Logger
import top.yogiczy.mytv.core.data.utils.SP
import top.yogiczy.mytv.core.util.utils.compareVersion
import top.yogiczy.mytv.core.util.utils.headersValid
import top.yogiczy.mytv.core.util.utils.humanizeMs
import top.yogiczy.mytv.tv.BuildConfig
import top.yogiczy.mytv.tv.sync.CloudSync
import top.yogiczy.mytv.tv.sync.CloudSyncData
import top.yogiczy.mytv.tv.sync.CloudSyncProvider
import top.yogiczy.mytv.tv.ui.material.Snackbar
import top.yogiczy.mytv.tv.ui.material.SnackbarType
import top.yogiczy.mytv.tv.ui.screen.settings.SettingsViewModel
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.translation.OfflineSubtitleModel
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.translation.SIMPLIFIED_CHINESE
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.translation.SubtitleTranslationConfig
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.translation.SubtitleTranslationProvider
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.translation.SubtitleTranslationSettings
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.translation.TRADITIONAL_CHINESE
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.translation.offlineLanguages
import top.yogiczy.mytv.tv.ui.utils.Configs
import top.yogiczy.mytv.tv.ui.utils.rememberCanRequestPackageInstallsPermission
import top.yogiczy.mytv.tv.ui.utils.rememberReadExternalStoragePermission
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.squircle.squircleBorder
import top.yukonga.miuix.kmp.squircle.squircleClip
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.Colors
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeColorSpec
import top.yukonga.miuix.kmp.theme.ThemeController
import top.yukonga.miuix.kmp.theme.ThemePaletteStyle
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

internal enum class MobileSettingsSubPage(val title: String) {
    THEME("主题设置"),
    SOURCE_ADVANCED("高级来源设置"),
    SUBTITLE_TRANSLATION("字幕翻译"),
    PLAYER_NETWORK("高级解码与网络"),
    CLOUD_SYNC("云同步"),
    LOGS("运行日志"),
    DEBUG("调试选项"),
    PERMISSIONS_RESET("权限与重置"),
    ABOUT("关于流光 TV"),
}

private val LocalMobileSubPageBlurEnabled = compositionLocalOf { true }
private val LocalMobileSubPageScrollEndHaptic = compositionLocalOf { true }

private val MiuixBackChevronIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "MiuixBackChevron",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = null,
            stroke = SolidColor(Color.White),
            strokeLineWidth = 1.9f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(15.2f, 4.5f)
            lineTo(7.8f, 12f)
            lineTo(15.2f, 19.5f)
        }
    }.build()
}

@Composable
internal fun MobileSettingsSubPageHost(
    page: MobileSettingsSubPage,
    settingsViewModel: SettingsViewModel,
    onReload: () -> Unit,
    onBack: () -> Unit,
) {
    CompositionLocalProvider(
        LocalMobileSubPageBlurEnabled provides settingsViewModel.uiMobileBlurEnabled,
        LocalMobileSubPageScrollEndHaptic provides settingsViewModel.uiMobileScrollEndHaptic,
    ) {
        when (page) {
            MobileSettingsSubPage.THEME -> MobileThemePage(
                settingsViewModel = settingsViewModel,
                onBack = onBack,
            )
            MobileSettingsSubPage.SOURCE_ADVANCED -> MobileSourceAdvancedPage(
                settingsViewModel = settingsViewModel,
                onReload = onReload,
                onBack = onBack,
            )
            MobileSettingsSubPage.SUBTITLE_TRANSLATION -> MobileSubtitleTranslationPage(
                onBack = onBack,
            )
            MobileSettingsSubPage.PLAYER_NETWORK -> MobilePlayerNetworkPage(
                settingsViewModel = settingsViewModel,
                onBack = onBack,
            )
            MobileSettingsSubPage.CLOUD_SYNC -> MobileCloudSyncPage(
                settingsViewModel = settingsViewModel,
                onReload = onReload,
                onBack = onBack,
            )
            MobileSettingsSubPage.LOGS -> MobileLogsPage(
                onBack = onBack,
            )
            MobileSettingsSubPage.DEBUG -> MobileDebugPage(
                settingsViewModel = settingsViewModel,
                onBack = onBack,
            )
            MobileSettingsSubPage.PERMISSIONS_RESET -> MobilePermissionsResetPage(
                settingsViewModel = settingsViewModel,
                onReload = onReload,
                onBack = onBack,
            )
            MobileSettingsSubPage.ABOUT -> MobileAboutPage(
                onBack = onBack,
            )
        }
    }
}

@Composable
private fun MobileSettingsSubPageScaffold(
    title: String,
    backEnabled: Boolean = true,
    backPreviewEnabled: Boolean = true,
    onBack: () -> Unit,
    overlays: @Composable () -> Unit = {},
    content: LazyListScope.() -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val blurEnabled = LocalMobileSubPageBlurEnabled.current
    val scrollEndHaptic = LocalMobileSubPageScrollEndHaptic.current
    val layoutDirection = LocalLayoutDirection.current
    val back = rememberMobileBackPreview(
        enabled = backEnabled,
        previewEnabled = backPreviewEnabled,
        onBack = onBack,
    )
    val backdrop = if (blurEnabled && isRuntimeShaderSupported()) {
        rememberLayerBackdrop(backgroundColor = colors.surface)
    } else null
    val scene = remember(backdrop) { backdrop?.let(::MobileGlassScene) }
    val scroll = MiuixScrollBehavior()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    CompositionLocalProvider(LocalMobileGlassScene provides scene) {
        Box(
            Modifier
                .fillMaxSize()
                .mobileBackPreview(back)
                .pointerInput(Unit) { /* Consume background touches over home tabs. */ },
        ) {
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                topBar = {
                    val navIcon: @Composable () -> Unit = {
                        IconButton(onClick = onBack) {
                            Icon(
                                imageVector = MiuixBackChevronIcon,
                                contentDescription = "返回",
                                tint = colors.onSurface,
                                modifier = Modifier
                                    .size(24.dp)
                                    .graphicsLayer {
                                        if (layoutDirection == LayoutDirection.Rtl) scaleX = -1f
                                    },
                            )
                        }
                    }
                    val barModifier = Modifier.semantics { heading() }
                    if (backdrop != null) {
                        GlassTopAppBar(
                            title = title,
                            modifier = barModifier,
                            scrollBehavior = scroll,
                            backdrop = backdrop,
                            progressiveBlur = true,
                            navigationIcon = navIcon,
                        )
                    } else {
                        TopAppBar(
                            title = title,
                            modifier = barModifier,
                            scrollBehavior = scroll,
                            navigationIcon = navIcon,
                        )
                    }
                },
            ) { innerPadding ->
                Box(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier) {
                    val listState = rememberLazyListState()
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .mobileScrollBar(
                                state = listState,
                                topInset = innerPadding.calculateTopPadding(),
                                bottomInset = innerPadding.calculateBottomPadding() + navBottom,
                            )
                            .then(if (scrollEndHaptic) Modifier.scrollEndHaptic() else Modifier)
                            .overScrollVertical(onOffsetChanged = { scroll.state.overscrollOffset = it })
                            .nestedScroll(scroll.nestedScrollConnection),
                        overscrollEffect = null,
                        contentPadding = innerPadding + PaddingValues(
                            start = 12.dp,
                            end = 12.dp,
                            top = 12.dp,
                            bottom = navBottom + 24.dp,
                        ),
                        content = content,
                    )
                }
            }
            overlays()
        }
    }
}

private fun LazyListScope.subPageGroup(
    title: String? = null,
    content: @Composable () -> Unit,
) {
    item {
        if (title != null) {
            SmallTitle(
                text = title,
                modifier = Modifier.semantics { heading() },
                insideMargin = PaddingValues(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 8.dp),
            )
        } else {
            Spacer(Modifier.height(8.dp))
        }
        Card(modifier = Modifier.fillMaxWidth()) { content() }
    }
}

private val mobileMonetKeyColors: List<Pair<Int, String>> = listOf(
    0xFF3482FF.toInt() to "蓝色 (Blue)",
    0xFF36D167.toInt() to "绿色 (Green)",
    0xFF7C4DFF.toInt() to "紫色 (Purple)",
    0xFFFFB21D.toInt() to "黄色 (Yellow)",
    0xFFFF5722.toInt() to "橙色 (Orange)",
    0xFFE91E63.toInt() to "粉色 (Pink)",
    0xFF00BCD4.toInt() to "青色 (Teal)",
)

private val mobileMonetPaletteOptions: List<Pair<ThemePaletteStyle, String>> = listOf(
    ThemePaletteStyle.TonalSpot to "柔和色调 (TonalSpot)",
    ThemePaletteStyle.Neutral to "自然中性 (Neutral)",
    ThemePaletteStyle.Vibrant to "鲜艳活力 (Vibrant)",
    ThemePaletteStyle.Expressive to "灵动表现 (Expressive)",
    ThemePaletteStyle.Rainbow to "彩虹渐变 (Rainbow)",
    ThemePaletteStyle.FruitSalad to "缤纷果盘 (FruitSalad)",
    ThemePaletteStyle.Monochrome to "黑白单色 (Monochrome)",
    ThemePaletteStyle.Fidelity to "忠实还原 (Fidelity)",
    ThemePaletteStyle.Content to "纯粹内容 (Content)",
    ThemePaletteStyle.Cmf to "CMF 风格 (Cmf)",
)

private val spec2025SupportedPaletteStyles = setOf(
    ThemePaletteStyle.TonalSpot,
    ThemePaletteStyle.Neutral,
    ThemePaletteStyle.Vibrant,
    ThemePaletteStyle.Expressive,
)

private val mobileMonetSpecOptions: List<Pair<ThemeColorSpec, String>> = listOf(
    ThemeColorSpec.Spec2021 to "Spec2021",
    ThemeColorSpec.Spec2025 to "Spec2025",
)

private val ThemeIllustrationGradientColors = listOf(Color(0xFF406EFF), Color(0xFF55B9FA))
private val ThemeIllustrationLightPanelColor = Color.White.copy(alpha = 0.2f)
private val ThemeIllustrationDarkPanelColor = Color.Black.copy(alpha = 0.2f)
private val ThemeIllustrationLightLineColor = Color(0xFF285ABC).copy(alpha = 0.6f)
private val ThemeIllustrationDarkLineColor = Color.White.copy(alpha = 0.35f)
private val ThemeIllustrationRowTops = floatArrayOf(148f, 356f)
private val ThemeIllustrationLineOffsets = floatArrayOf(52f, 100f)
private val ThemeIllustrationLineWidths = floatArrayOf(460f, 312f)

@Composable
private fun MobileThemePage(
    settingsViewModel: SettingsViewModel,
    onBack: () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val isMonet = settingsViewModel.uiMobileMonetEnabled
    val isSystem = settingsViewModel.uiMobileDarkMode == Configs.MobileDarkMode.SYSTEM
    val isDark = when (settingsViewModel.uiMobileDarkMode) {
        Configs.MobileDarkMode.DARK -> true
        Configs.MobileDarkMode.LIGHT -> false
        Configs.MobileDarkMode.SYSTEM -> systemDark
    }
    val supportsSystemMonet = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val supportsRuntimeShader = isRuntimeShaderSupported()
    val supportsPredictiveBack = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
    val isWideScreen = LocalConfiguration.current.screenWidthDp >= 600

    val currentKeyColor = settingsViewModel.uiMobileMonetKeyColor
    val keyColorItems = remember(supportsSystemMonet) {
        val defaultLabel = if (supportsSystemMonet) "默认（系统壁纸）" else "默认"
        listOf(0 to defaultLabel) + mobileMonetKeyColors
    }
    val selectedKeyColorIndex = keyColorItems
        .indexOfFirst { it.first == currentKeyColor }
        .let { if (it >= 0) it else 0 }
    val resolvedPreviewKeyColor = when {
        currentKeyColor != 0 -> Color(currentKeyColor)
        supportsSystemMonet -> null
        else -> Color(0xFF3482FF)
    }

    val currentStyle = remember(settingsViewModel.uiMobileMonetPaletteStyle) {
        ThemePaletteStyle.entries.firstOrNull { it.name == settingsViewModel.uiMobileMonetPaletteStyle }
            ?: ThemePaletteStyle.TonalSpot
    }
    val currentSpec = remember(settingsViewModel.uiMobileMonetColorSpec) {
        ThemeColorSpec.entries.firstOrNull { it.name == settingsViewModel.uiMobileMonetColorSpec }
            ?: ThemeColorSpec.Spec2021
    }

    LaunchedEffect(currentStyle) {
        if (currentStyle != ThemePaletteStyle.Cmf &&
            currentStyle !in spec2025SupportedPaletteStyles &&
            settingsViewModel.uiMobileMonetColorSpec != ThemeColorSpec.Spec2021.name
        ) {
            settingsViewModel.uiMobileMonetColorSpec = ThemeColorSpec.Spec2021.name
        }
    }

    MobileSettingsSubPageScaffold(
        title = MobileSettingsSubPage.THEME.title,
        onBack = onBack,
    ) {
        item(key = "themePreview") {
            val lightPreviewColors = if (isMonet) {
                rememberMonetPreviewColors(
                    keyColor = resolvedPreviewKeyColor,
                    spec = currentSpec,
                    style = currentStyle,
                    dark = false,
                )
            } else null
            val darkPreviewColors = if (isMonet) {
                rememberMonetPreviewColors(
                    keyColor = resolvedPreviewKeyColor,
                    spec = currentSpec,
                    style = currentStyle,
                    dark = true,
                )
            } else null

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp)
                    .selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                ThemeModePreview(
                    title = "浅色模式",
                    dark = false,
                    wide = isWideScreen,
                    monetColors = lightPreviewColors,
                    isSelected = !isDark,
                    onClick = {
                        settingsViewModel.uiMobileDarkMode = Configs.MobileDarkMode.LIGHT
                    },
                    modifier = Modifier.weight(1f),
                )
                ThemeModePreview(
                    title = "深色模式",
                    dark = true,
                    wide = isWideScreen,
                    monetColors = darkPreviewColors,
                    isSelected = isDark,
                    onClick = {
                        settingsViewModel.uiMobileDarkMode = Configs.MobileDarkMode.DARK
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        item(key = "followSystem") {
            Card(modifier = Modifier.fillMaxWidth()) {
                SwitchPreference(
                    title = "跟随系统",
                    checked = isSystem,
                    onCheckedChange = { followSystem ->
                        settingsViewModel.uiMobileDarkMode = when {
                            followSystem -> Configs.MobileDarkMode.SYSTEM
                            isDark -> Configs.MobileDarkMode.DARK
                            else -> Configs.MobileDarkMode.LIGHT
                        }
                    },
                )
            }
        }

        subPageGroup("动态取色") {
            SwitchPreference(
                title = "Monet 动态取色",
                checked = isMonet,
                onCheckedChange = { enabled ->
                    settingsViewModel.uiMobileMonetEnabled = enabled
                },
            )
            if (isMonet) {
                MobileGlassDropdown(
                    title = "主题主色",
                    items = keyColorItems.map { it.second },
                    selectedIndex = selectedKeyColorIndex,
                    onSelectedIndexChange = { idx ->
                        settingsViewModel.uiMobileMonetKeyColor = keyColorItems[idx].first
                    },
                )
                val showCustomPaletteControls = currentKeyColor != 0 || !supportsSystemMonet
                if (showCustomPaletteControls) {
                    val selectedPaletteIdx = mobileMonetPaletteOptions
                        .indexOfFirst { it.first == currentStyle }
                        .coerceAtLeast(0)
                    MobileGlassDropdown(
                        title = "调色板风格",
                        items = mobileMonetPaletteOptions.map { it.second },
                        selectedIndex = selectedPaletteIdx,
                        onSelectedIndexChange = { idx ->
                            settingsViewModel.uiMobileMonetPaletteStyle = mobileMonetPaletteOptions[idx].first.name
                        },
                    )

                    val isCmf = currentStyle == ThemePaletteStyle.Cmf
                    val isSpec2025Supported = currentStyle in spec2025SupportedPaletteStyles
                    val (specItems, specIndex, specEnabled) = when {
                        isCmf -> Triple(listOf("Spec2026"), 0, false)
                        !isSpec2025Supported -> Triple(listOf("Spec2021"), 0, false)
                        else -> Triple(
                            mobileMonetSpecOptions.map { it.second },
                            mobileMonetSpecOptions.indexOfFirst { it.first == currentSpec }.coerceAtLeast(0),
                            true,
                        )
                    }
                    MobileGlassDropdown(
                        title = "色彩规范",
                        items = specItems,
                        selectedIndex = specIndex,
                        enabled = specEnabled,
                        onSelectedIndexChange = { idx ->
                            if (specEnabled) {
                                settingsViewModel.uiMobileMonetColorSpec = mobileMonetSpecOptions[idx].first.name
                            }
                        },
                    )
                }
            }
        }

        subPageGroup("外观与交互") {
            if (supportsRuntimeShader) {
                SwitchPreference(
                    title = "平滑超椭圆圆角",
                    checked = settingsViewModel.uiMobileSquircleEnabled,
                    onCheckedChange = { settingsViewModel.uiMobileSquircleEnabled = it },
                )
                SwitchPreference(
                    title = "启用毛玻璃模糊",
                    checked = settingsViewModel.uiMobileBlurEnabled,
                    onCheckedChange = { settingsViewModel.uiMobileBlurEnabled = it },
                )
            }
            SwitchPreference(
                title = "滚动触底震动反馈",
                checked = settingsViewModel.uiMobileScrollEndHaptic,
                onCheckedChange = { settingsViewModel.uiMobileScrollEndHaptic = it },
            )
            SwitchPreference(
                title = "预测性返回",
                summary = if (supportsPredictiveBack) {
                    "启用预测性返回手势过渡动画"
                } else {
                    "需要 Android 14 或更高版本"
                },
                enabled = supportsPredictiveBack,
                checked = supportsPredictiveBack && settingsViewModel.uiMobilePredictiveBack,
                onCheckedChange = { settingsViewModel.uiMobilePredictiveBack = it },
            )
        }
    }
}

@Composable
private fun ThemeModePreview(
    title: String,
    dark: Boolean,
    wide: Boolean,
    monetColors: Colors?,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.semantics(mergeDescendants = true) {
            role = Role.RadioButton
            selected = isSelected
        },
        cornerRadius = 26.dp,
        insideMargin = PaddingValues(vertical = 6.dp),
        colors = CardDefaults.defaultColors(color = Color.Transparent),
        onClick = onClick,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .squircleBorder(
                    width = 3.dp,
                    color = if (isSelected) MiuixTheme.colorScheme.primary else Color.Transparent,
                    cornerRadius = 26.dp,
                )
                .padding(6.dp),
        ) {
            ThemeModeIllustration(dark = dark, wide = wide, monetColors = monetColors)
        }
        Text(
            text = title,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            color = if (isSelected) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurfaceSecondary,
            style = MiuixTheme.textStyles.body2,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ThemeModeIllustration(
    dark: Boolean,
    wide: Boolean,
    monetColors: Colors?,
    modifier: Modifier = Modifier,
) {
    Spacer(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(if (wide) 2f else 1f)
            .squircleClip(20.dp)
            .drawWithCache {
                val bgBrush = if (monetColors == null) Brush.verticalGradient(ThemeIllustrationGradientColors) else null
                val bgColor = monetColors?.background ?: Color.Unspecified
                val defaultPanelColor = if (dark) ThemeIllustrationDarkPanelColor else ThemeIllustrationLightPanelColor
                val defaultLineColor = if (dark) ThemeIllustrationDarkLineColor else ThemeIllustrationLightLineColor
                val accentPanelColor = monetColors?.secondaryContainerVariant ?: defaultPanelColor
                val accentLineColor = monetColors?.onSecondaryContainerVariant ?: defaultLineColor
                val panelColor = monetColors?.surfaceContainer ?: defaultPanelColor
                val lineColor = monetColors?.onSurfaceContainer ?: defaultLineColor
                onDrawBehind {
                    if (bgBrush != null) drawRect(brush = bgBrush) else drawRect(color = bgColor)
                    val illustrationWidth = size.width * if (wide) 0.7f else 1f
                    val start = (size.width - illustrationWidth) / 2f
                    val unitX = illustrationWidth / 680f
                    val unitY = size.height / 680f
                    val cornerUnit = minOf(unitX, unitY)
                    val panelSize = Size(584f * unitX, 176f * unitY)
                    val panelCorner = CornerRadius(44f * cornerUnit)
                    val lineCorner = CornerRadius(12f * cornerUnit)
                    val lineX = start + 112f * unitX
                    val lineH = 24f * unitY
                    for (i in ThemeIllustrationRowTops.indices) {
                        val top = ThemeIllustrationRowTops[i]
                        val rowLineColor = if (i == 0) accentLineColor else lineColor
                        drawRoundRect(
                            color = if (i == 0) accentPanelColor else panelColor,
                            topLeft = Offset(start + 48f * unitX, top * unitY),
                            size = panelSize,
                            cornerRadius = panelCorner,
                        )
                        for (j in ThemeIllustrationLineOffsets.indices) {
                            drawRoundRect(
                                color = rowLineColor,
                                topLeft = Offset(lineX, (top + ThemeIllustrationLineOffsets[j]) * unitY),
                                size = Size(ThemeIllustrationLineWidths[j] * unitX, lineH),
                                cornerRadius = lineCorner,
                            )
                        }
                    }
                }
            },
    )
}

@Composable
private fun rememberMonetPreviewColors(
    keyColor: Color?,
    spec: ThemeColorSpec,
    style: ThemePaletteStyle,
    dark: Boolean,
): Colors {
    val controller = remember(keyColor, spec, style, dark) {
        ThemeController(
            colorSchemeMode = if (dark) ColorSchemeMode.MonetDark else ColorSchemeMode.MonetLight,
            keyColor = keyColor,
            colorSpec = spec,
            paletteStyle = style,
        )
    }
    return controller.currentColors()
}

@Composable
private fun MobileSourceAdvancedPage(
    settingsViewModel: SettingsViewModel,
    onReload: () -> Unit,
    onBack: () -> Unit,
) {
    val showLogoUrlDialog = remember { mutableStateOf(false) }
    val showCacheTimeSheet = remember { mutableStateOf(false) }

    val cacheTimeOptions = remember {
        (0..<24).map { it * 1000L * 60 * 60 } +
            (1..15).map { it * 1000L * 60 * 60 * 24 } +
            Long.MAX_VALUE
    }
    fun formatCacheTime(ms: Long): String = when (ms) {
        0L -> "不缓存"
        Long.MAX_VALUE -> "永久"
        else -> ms.humanizeMs()
    }

    val hybridModes = Configs.IptvHybridMode.entries
    val thresholdHours = remember { (0..<13).toList() }
    val historyDays = remember { EpgHistoryRetention.DAYS.toList() }

    MobileSettingsSubPageScaffold(
        title = MobileSettingsSubPage.SOURCE_ADVANCED.title,
        backEnabled = !showLogoUrlDialog.value && !showCacheTimeSheet.value,
        onBack = onBack,
        overlays = {
            MobileTextEditDialog(
                show = showLogoUrlDialog,
                title = "频道图标提供地址",
                description = "支持使用 {name} 或 {name|lowercase} 等占位符拼接台标 URL；留空恢复默认。",
                initialValue = settingsViewModel.iptvChannelLogoProvider,
                multiline = false,
                validate = { null },
                onSave = { raw ->
                    settingsViewModel.iptvChannelLogoProvider =
                        raw.trim().ifBlank { Constants.CHANNEL_LOGO_PROVIDER }
                    Snackbar.show("频道图标提供地址已更新")
                },
            )

            val cacheListState = rememberLazyListState()
            val cacheSheetMaxHeight = LocalConfiguration.current.screenHeightDp.dp * 0.72f
            MobileGlassBottomSheet(
                show = showCacheTimeSheet.value,
                title = "订阅源缓存时间",
                scrollOffset = cacheListState::sheetScrollOffset,
                onDismissRequest = { showCacheTimeSheet.value = false },
            ) { headerPadding ->
                LazyColumn(
                    state = cacheListState,
                    modifier = Modifier.fillMaxWidth().heightIn(max = cacheSheetMaxHeight)
                        .mobileSheetScrollBar(cacheListState, headerPadding),
                    contentPadding = mobileSheetContentPadding(headerPadding),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(cacheTimeOptions, key = { it }) { ms ->
                        val selected = ms == settingsViewModel.iptvSourceCacheTime
                        MobileSheetOptionRow(
                            label = formatCacheTime(ms),
                            selected = selected,
                            onClick = {
                                settingsViewModel.iptvSourceCacheTime = ms
                                showCacheTimeSheet.value = false
                            },
                        )
                    }
                }
            }
        },
    ) {
        subPageGroup("订阅源与台标") {
            ArrowPreference(
                title = "订阅源缓存时间",
                endActions = { MobileSettingValue(formatCacheTime(settingsViewModel.iptvSourceCacheTime)) },
                onClick = { showCacheTimeSheet.value = true },
            )
            MobileGlassDropdown(
                title = "混合模式",
                summary = "订阅源线路与内置混合 WebView 线路的回退策略",
                items = hybridModes.map { it.label },
                selectedIndex = hybridModes.indexOf(settingsViewModel.iptvHybridMode).coerceAtLeast(0),
                onSelectedIndexChange = { idx ->
                    settingsViewModel.iptvHybridMode = hybridModes[idx]
                    onReload()
                },
            )
            SwitchPreference(
                title = "频道图标覆盖",
                summary = "优先使用下方台标库覆盖订阅源自带的台标",
                checked = settingsViewModel.iptvChannelLogoOverride,
                onCheckedChange = { settingsViewModel.iptvChannelLogoOverride = it },
            )
            ArrowPreference(
                title = "频道图标提供地址",
                endActions = {
                    MobileSettingValue(
                        if (settingsViewModel.iptvChannelLogoProvider == Constants.CHANNEL_LOGO_PROVIDER) "默认"
                        else "自定义"
                    )
                },
                onClick = { showLogoUrlDialog.value = true },
            )
            val aliasMap = ChannelAlias.aliasMap
            ArrowPreference(
                title = "内置频道别名规则",
                summary = "用于相似频道合并与节目单匹配",
                endActions = {
                    MobileSettingValue("${aliasMap.size} 频道 / ${aliasMap.values.sumOf { it.size }} 别名")
                },
            )
        }

        subPageGroup("节目单缓存与保留") {
            MobileGlassDropdown(
                title = "每日刷新时间阈值",
                summary = "支持条件请求的来源每次冷启动检查，其余在此时间后刷新",
                items = thresholdHours.map { "$it:00" },
                selectedIndex = thresholdHours.indexOf(settingsViewModel.epgRefreshTimeThreshold).coerceAtLeast(0),
                onSelectedIndexChange = { idx ->
                    settingsViewModel.epgRefreshTimeThreshold = thresholdHours[idx]
                },
            )
            MobileGlassDropdown(
                title = "保存往期节目单天数",
                summary = "保留已获取的历史节目单以便回看",
                items = historyDays.map { if (it == 0) "仅今天" else "$it 天" },
                selectedIndex = historyDays.indexOf(settingsViewModel.epgPastDays).coerceAtLeast(0),
                onSelectedIndexChange = { idx ->
                    settingsViewModel.epgPastDays = historyDays[idx]
                },
            )
        }
    }
}

private const val FOLLOW_TRACK_LABEL = "跟随字幕轨"

private val mobileSubtitleLanguageOptions: List<Pair<String, String>> by lazy {
    val common = listOf("zh", "en", "ja", "ko")
    val collator = Collator.getInstance(Locale.SIMPLIFIED_CHINESE)
    val additional = TranslateLanguage.getAllLanguages()
        .filterNot { it in common }
        .sortedWith(compareBy(collator, ::mobileLanguageName))
    (common + additional).map { it to mobileLanguageName(it) }
}

private val mobileTargetLanguageOptions: List<Pair<String, String>> by lazy {
    mobileSubtitleLanguageOptions.flatMap { (code, label) ->
        if (code == SIMPLIFIED_CHINESE) {
            listOf(SIMPLIFIED_CHINESE to "中文简体", TRADITIONAL_CHINESE to "中文繁体")
        } else {
            listOf(code to label)
        }
    }
}

private fun mobileLanguageName(tag: String): String =
    Locale.forLanguageTag(tag).getDisplayLanguage(Locale.SIMPLIFIED_CHINESE)

@Composable
private fun MobileSubtitleTranslationPage(
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val translationSettings = remember(context) { SubtitleTranslationSettings.get(context) }
    val offlineModel = remember(context) { OfflineSubtitleModel.get(context) }
    val config = translationSettings.config

    fun save(updated: SubtitleTranslationConfig) {
        runCatching { translationSettings.save(updated) }
            .onFailure { Snackbar.show("无法保存字幕翻译设置", type = SnackbarType.ERROR) }
    }

    val showSourceLangSheet = remember { mutableStateOf(false) }
    val showTargetLangSheet = remember { mutableStateOf(false) }
    val showApiAddressDialog = remember { mutableStateOf(false) }
    val showApiKeyDialog = remember { mutableStateOf(false) }
    val showModelDialog = remember { mutableStateOf(false) }

    val availableProviders = remember(offlineModel) {
        SubtitleTranslationProvider.entries.filter {
            it != SubtitleTranslationProvider.ML_KIT || offlineModel != null
        }
    }

    val anyOverlay = showSourceLangSheet.value || showTargetLangSheet.value ||
        showApiAddressDialog.value || showApiKeyDialog.value || showModelDialog.value

    MobileSettingsSubPageScaffold(
        title = MobileSettingsSubPage.SUBTITLE_TRANSLATION.title,
        backEnabled = !anyOverlay,
        onBack = onBack,
        overlays = {
            MobileLanguagePickerSheet(
                show = showSourceLangSheet,
                title = "选择源语言",
                options = listOf("" to FOLLOW_TRACK_LABEL) + mobileSubtitleLanguageOptions,
                selectedCode = config.sourceLanguage.orEmpty(),
                onSelect = { code -> save(config.copy(sourceLanguage = code.ifEmpty { null })) },
            )
            MobileLanguagePickerSheet(
                show = showTargetLangSheet,
                title = "选择目标语言",
                options = mobileTargetLanguageOptions,
                selectedCode = config.targetLanguage,
                onSelect = { code -> save(config.copy(targetLanguage = code)) },
            )
            MobileTextEditDialog(
                show = showApiAddressDialog,
                title = "字幕翻译 API 地址",
                description = "填写 OpenAI 兼容接口的基础地址（如 https://example.com/v1）或完整 /chat/completions 地址。",
                initialValue = config.address,
                multiline = false,
                validate = { v ->
                    if (v.isBlank() || ChatSubtitleTranslator.isValidAddress(v.trim())) null
                    else "请输入有效的 HTTP 或 HTTPS 地址"
                },
                onSave = { v ->
                    save(config.copy(address = v.trim()))
                    Snackbar.show("翻译 API 地址已保存")
                },
            )
            MobileTextEditDialog(
                show = showApiKeyDialog,
                title = "字幕翻译 API 密钥",
                description = "仅保存在本机（不纳入云同步与导出），留空可清除。",
                initialValue = config.apiKey,
                multiline = false,
                validate = { v ->
                    if (v.isBlank() || ChatSubtitleTranslator.isValidKey(v.trim())) null
                    else "密钥中不能包含空格或换行"
                },
                onSave = { v ->
                    save(config.copy(apiKey = v.trim()))
                    Snackbar.show("翻译 API 密钥已保存")
                },
            )
            MobileTextEditDialog(
                show = showModelDialog,
                title = "字幕翻译模型",
                description = "填写服务提供方的模型 ID；保存后在播放页字幕菜单开启「仅译文」或「双语」。",
                initialValue = config.model,
                multiline = false,
                validate = { null },
                onSave = { v ->
                    save(config.copy(model = v.trim()))
                    Snackbar.show("翻译模型已保存")
                },
            )
        },
    ) {
        subPageGroup("翻译引擎与语言") {
            MobileGlassDropdown(
                title = "字幕翻译服务",
                summary = if (config.provider == SubtitleTranslationProvider.ML_KIT) {
                    "离线模型下载后在手机本地翻译"
                } else {
                    "中文简繁转换优先在本机完成"
                },
                items = availableProviders.map { it.title },
                selectedIndex = availableProviders.indexOf(config.provider).coerceAtLeast(0),
                onSelectedIndexChange = { idx -> save(config.copy(provider = availableProviders[idx])) },
            )
            val sourceCode = config.sourceLanguage.orEmpty()
            ArrowPreference(
                title = "源语言",
                summary = if (config.provider == SubtitleTranslationProvider.ML_KIT) {
                    "跟随字幕轨时，未标注语言的字幕按英语处理"
                } else {
                    "跟随字幕轨时，未标注语言的字幕由服务自动识别"
                },
                endActions = {
                    MobileSettingValue(
                        if (sourceCode.isEmpty()) FOLLOW_TRACK_LABEL else mobileLanguageName(sourceCode)
                    )
                },
                onClick = { showSourceLangSheet.value = true },
            )
            val targetLabel = mobileTargetLanguageOptions.firstOrNull { it.first == config.targetLanguage }?.second
                ?: mobileLanguageName(config.targetLanguage)
            ArrowPreference(
                title = "目标语言",
                endActions = { MobileSettingValue(targetLabel) },
                onClick = { showTargetLangSheet.value = true },
            )
            SwitchPreference(
                title = "滚动字幕按句翻译",
                summary = "合并逐字刷新的滚动字幕，新译文就绪后整段替换",
                checked = config.translateRollingBySentence,
                onCheckedChange = { save(config.copy(translateRollingBySentence = it)) },
            )
        }

        if (config.provider == SubtitleTranslationProvider.ML_KIT && offlineModel != null) {
            subPageGroup("离线语言模型") {
                val languages = config.offlineLanguages(null)
                LaunchedEffect(offlineModel, languages) { languages?.let(offlineModel::refresh) }
                val status = languages?.let(offlineModel::status)
                val canDownload = status == OfflineSubtitleModel.Status.NOT_DOWNLOADED ||
                    status == OfflineSubtitleModel.Status.FAILED
                val statusLabel = when (status) {
                    null -> "不可用"
                    OfflineSubtitleModel.Status.CHECKING -> "检查中…"
                    OfflineSubtitleModel.Status.NOT_DOWNLOADED -> "点击下载"
                    OfflineSubtitleModel.Status.DOWNLOADING -> "下载中…"
                    OfflineSubtitleModel.Status.READY -> if (languages.models.isEmpty()) "无需下载" else "已就绪"
                    OfflineSubtitleModel.Status.FAILED -> "点击重试"
                }
                ArrowPreference(
                    title = "离线语言模型状态",
                    summary = when {
                        status == null -> "当前语言组合暂不支持离线翻译"
                        status == OfflineSubtitleModel.Status.FAILED -> "下载失败，请连接网络后点击重试"
                        config.sourceLanguage == null -> "播放时将按字幕轨语言在 Wi-Fi 下自动补齐模型"
                        else -> "模型下载期间先显示原字幕"
                    },
                    endActions = { MobileSettingValue(statusLabel) },
                    onClick = if (canDownload && languages != null) {
                        { offlineModel.download(languages) }
                    } else null,
                )
                Text(
                    text = "离线译文由 Google 自动生成。Google 对译文的准确性、可靠性、适销性、特定用途适用性和不侵权均不作明示或默示保证。",
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }
        }

        if (config.provider == SubtitleTranslationProvider.CHAT) {
            subPageGroup("大模型接口配置") {
                ArrowPreference(
                    title = "API 地址",
                    endActions = { MobileSettingValue(config.address.ifBlank { "未设置" }) },
                    onClick = { showApiAddressDialog.value = true },
                )
                ArrowPreference(
                    title = "API 密钥",
                    endActions = { MobileSettingValue(if (config.apiKey.isBlank()) "未设置" else "已设置") },
                    onClick = { showApiKeyDialog.value = true },
                )
                ArrowPreference(
                    title = "模型 ID",
                    endActions = { MobileSettingValue(config.model.ifBlank { "未设置" }) },
                    onClick = { showModelDialog.value = true },
                )
            }
        }
    }
}

@Composable
private fun MobileLanguagePickerSheet(
    show: androidx.compose.runtime.MutableState<Boolean>,
    title: String,
    options: List<Pair<String, String>>,
    selectedCode: String,
    onSelect: (String) -> Unit,
) {
    var query by remember(show.value) { mutableStateOf("") }
    val listState = rememberLazyListState()
    val maxSheetHeight = LocalConfiguration.current.screenHeightDp.dp * 0.72f
    val filtered = remember(options, query) {
        val q = query.trim()
        if (q.isEmpty()) options
        else options.filter { (code, name) ->
            name.contains(q, ignoreCase = true) || code.contains(q, ignoreCase = true)
        }
    }
    MobileGlassBottomSheet(
        show = show.value,
        title = title,
        headerBottomContent = {
            Box(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                MobileSearchField(
                    query = query,
                    onQueryChange = { query = it },
                    label = "搜索语言",
                )
            }
        },
        scrollOffset = listState::sheetScrollOffset,
        onDismissRequest = { show.value = false },
    ) { headerPadding ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxWidth().heightIn(max = maxSheetHeight)
                .mobileSheetScrollBar(listState, headerPadding),
            contentPadding = mobileSheetContentPadding(headerPadding),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(filtered, key = { it.first.ifEmpty { "__follow__" } }) { (code, label) ->
                MobileSheetOptionRow(
                    label = label,
                    selected = code == selectedCode,
                    onClick = {
                        onSelect(code)
                        show.value = false
                    },
                )
            }
        }
    }
}

@Composable
private fun MobilePlayerNetworkPage(
    settingsViewModel: SettingsViewModel,
    onBack: () -> Unit,
) {
    val showUaDialog = remember { mutableStateOf(false) }
    val showHeadersDialog = remember { mutableStateOf(false) }
    val renderModes = Configs.VideoPlayerRenderMode.entries
    val timeoutSeconds = remember { listOf(3, 5, 10, 15, 20, 25, 30, 60) }
    val timeoutValues = remember { timeoutSeconds.map { it * 1000L } }

    MobileSettingsSubPageScaffold(
        title = MobileSettingsSubPage.PLAYER_NETWORK.title,
        backEnabled = !showUaDialog.value && !showHeadersDialog.value,
        onBack = onBack,
        overlays = {
            MobileTextEditDialog(
                show = showUaDialog,
                title = "编辑 User-Agent",
                description = "留空保存将恢复默认 User-Agent；重新切台播放后生效。",
                initialValue = settingsViewModel.videoPlayerUserAgent,
                multiline = false,
                validate = { null },
                onSave = { raw ->
                    settingsViewModel.videoPlayerUserAgent =
                        raw.trim().ifBlank { Constants.VIDEO_PLAYER_USER_AGENT }
                    Snackbar.show("User-Agent 已更新")
                },
            )
            MobileTextEditDialog(
                show = showHeadersDialog,
                title = "编辑自定义请求头",
                description = "每行一个“键: 值”，如 Referer: https://example.com/；留空可清空。",
                initialValue = settingsViewModel.videoPlayerHeaders,
                multiline = true,
                validate = { input ->
                    if (input.trim().headersValid()) null else "格式有误，请每行按“键: 值”填写且不要留空行"
                },
                onSave = { raw ->
                    settingsViewModel.videoPlayerHeaders = raw.trim()
                    Snackbar.show("自定义请求头已更新")
                },
            )
        },
    ) {
        subPageGroup("渲染与解码") {
            MobileGlassDropdown(
                title = "视频渲染视图",
                items = renderModes.map { it.label },
                selectedIndex = renderModes.indexOf(settingsViewModel.videoPlayerRenderMode).coerceAtLeast(0),
                onSelectedIndexChange = { idx ->
                    settingsViewModel.videoPlayerRenderMode = renderModes[idx]
                },
            )
            SwitchPreference(
                title = "强制音频软解",
                checked = settingsViewModel.videoPlayerForceAudioSoftDecode,
                onCheckedChange = { settingsViewModel.videoPlayerForceAudioSoftDecode = it },
            )
            SwitchPreference(
                title = "切台前先停止上一媒体项",
                checked = settingsViewModel.videoPlayerStopPreviousMediaItem,
                onCheckedChange = { settingsViewModel.videoPlayerStopPreviousMediaItem = it },
            )
        }

        subPageGroup("网络与协议") {
            MobileGlassDropdown(
                title = "加载超时",
                summary = "影响超时自动换源与断线重连",
                items = timeoutValues.map { it.humanizeMs() },
                selectedIndex = timeoutValues.indexOf(settingsViewModel.videoPlayerLoadTimeout).coerceAtLeast(0),
                onSelectedIndexChange = { idx ->
                    settingsViewModel.videoPlayerLoadTimeout = timeoutValues[idx]
                },
            )
            SwitchPreference(
                title = "多线路自动测速",
                checked = settingsViewModel.videoPlayerLineProbeEnabled,
                onCheckedChange = { settingsViewModel.videoPlayerLineProbeEnabled = it },
            )
            SwitchPreference(
                title = "RTSP 强制使用 TCP",
                checked = settingsViewModel.videoPlayerRtspTcp,
                onCheckedChange = { settingsViewModel.videoPlayerRtspTcp = it },
            )
            ArrowPreference(
                title = "User-Agent",
                endActions = {
                    MobileSettingValue(
                        if (settingsViewModel.videoPlayerUserAgent.isBlank() ||
                            settingsViewModel.videoPlayerUserAgent == Constants.VIDEO_PLAYER_USER_AGENT
                        ) "默认" else "自定义"
                    )
                },
                onClick = { showUaDialog.value = true },
            )
            ArrowPreference(
                title = "自定义请求头",
                endActions = {
                    MobileSettingValue(if (settingsViewModel.videoPlayerHeaders.isBlank()) "未设置" else "已设置")
                },
                onClick = { showHeadersDialog.value = true },
            )
        }
    }
}

private data class CloudFieldSpec(
    val title: String,
    val description: String,
    val currentValue: String,
    val secret: Boolean = false,
    val onSave: (String) -> Unit,
)

@Composable
private fun MobileCloudSyncPage(
    settingsViewModel: SettingsViewModel,
    onReload: () -> Unit,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val providers = CloudSyncProvider.entries
    val provider = settingsViewModel.cloudSyncProvider
    var syncData by remember { mutableStateOf<CloudSyncData?>(null) }
    var checking by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var editingField by remember { mutableStateOf<CloudFieldSpec?>(null) }
    val showFieldDialog = remember { mutableStateOf(false) }

    suspend fun refreshPreview() {
        if (!settingsViewModel.cloudSyncProvider.supportPull) {
            syncData = CloudSyncData.EMPTY
            return
        }
        checking = true
        try {
            syncData = runCatching { CloudSync.pull() }.getOrDefault(CloudSyncData.EMPTY)
        } finally {
            checking = false
        }
    }

    LaunchedEffect(provider) { refreshPreview() }

    fun openField(spec: CloudFieldSpec) {
        editingField = spec
        showFieldDialog.value = true
    }

    MobileSettingsSubPageScaffold(
        title = MobileSettingsSubPage.CLOUD_SYNC.title,
        backEnabled = !showFieldDialog.value,
        onBack = onBack,
        overlays = {
            val spec = editingField
            if (spec != null) {
                MobileTextEditDialog(
                    show = showFieldDialog,
                    title = spec.title,
                    description = spec.description,
                    initialValue = spec.currentValue,
                    multiline = false,
                    validate = { null },
                    onSave = { raw ->
                        spec.onSave(raw.trim())
                        Snackbar.show("${spec.title} 已保存")
                        scope.launch { refreshPreview() }
                    },
                )
            }
        },
    ) {
        subPageGroup("同步策略") {
            MobileGlassDropdown(
                title = "云同步服务商",
                items = providers.map { it.label },
                selectedIndex = providers.indexOf(provider).coerceAtLeast(0),
                onSelectedIndexChange = { idx ->
                    settingsViewModel.cloudSyncProvider = providers[idx]
                },
            )
            SwitchPreference(
                title = "启动时自动拉取",
                summary = "应用启动时自动从云端获取并应用最新配置",
                checked = settingsViewModel.cloudSyncAutoPull,
                onCheckedChange = { settingsViewModel.cloudSyncAutoPull = it },
            )
        }

        subPageGroup("${provider.label} 参数") {
            when (provider) {
                CloudSyncProvider.GITHUB_GIST -> {
                    ArrowPreference(
                        title = "GitHub Gist ID",
                        endActions = { MobileSettingValue(settingsViewModel.cloudSyncGithubGistId.ifBlank { "未设置" }) },
                        onClick = {
                            openField(
                                CloudFieldSpec(
                                    title = "GitHub Gist ID",
                                    description = "填写 GitHub Gist 的 ID（链接末尾字符串）。",
                                    currentValue = settingsViewModel.cloudSyncGithubGistId,
                                    onSave = { settingsViewModel.cloudSyncGithubGistId = it },
                                )
                            )
                        },
                    )
                    ArrowPreference(
                        title = "GitHub Gist Token",
                        endActions = {
                            MobileSettingValue(if (settingsViewModel.cloudSyncGithubGistToken.isBlank()) "未设置" else "已设置")
                        },
                        onClick = {
                            openField(
                                CloudFieldSpec(
                                    title = "GitHub Gist Token",
                                    description = "推送配置需要具备 gist 权限的 Personal Access Token。",
                                    currentValue = settingsViewModel.cloudSyncGithubGistToken,
                                    secret = true,
                                    onSave = { settingsViewModel.cloudSyncGithubGistToken = it },
                                )
                            )
                        },
                    )
                }

                CloudSyncProvider.GITEE_GIST -> {
                    ArrowPreference(
                        title = "Gitee 代码片段 ID",
                        endActions = { MobileSettingValue(settingsViewModel.cloudSyncGiteeGistId.ifBlank { "未设置" }) },
                        onClick = {
                            openField(
                                CloudFieldSpec(
                                    title = "Gitee 代码片段 ID",
                                    description = "填写 Gitee 代码片段 ID。",
                                    currentValue = settingsViewModel.cloudSyncGiteeGistId,
                                    onSave = { settingsViewModel.cloudSyncGiteeGistId = it },
                                )
                            )
                        },
                    )
                    ArrowPreference(
                        title = "Gitee 访问令牌",
                        endActions = {
                            MobileSettingValue(if (settingsViewModel.cloudSyncGiteeGistToken.isBlank()) "未设置" else "已设置")
                        },
                        onClick = {
                            openField(
                                CloudFieldSpec(
                                    title = "Gitee 访问令牌",
                                    description = "填写具备 gists 权限的 Gitee 私人令牌。",
                                    currentValue = settingsViewModel.cloudSyncGiteeGistToken,
                                    secret = true,
                                    onSave = { settingsViewModel.cloudSyncGiteeGistToken = it },
                                )
                            )
                        },
                    )
                }

                CloudSyncProvider.NETWORK_URL -> {
                    ArrowPreference(
                        title = "网络链接",
                        summary = "仅支持拉取；可填 HTTP(S) 链接或 base64:// 同步数据",
                        endActions = { MobileSettingValue(settingsViewModel.cloudSyncNetworkUrl.ifBlank { "未设置" }) },
                        onClick = {
                            openField(
                                CloudFieldSpec(
                                    title = "云同步网络链接",
                                    description = "填写配置文件直链，或 base64:// 后接 UTF-8 JSON 的 Base64 编码。",
                                    currentValue = settingsViewModel.cloudSyncNetworkUrl,
                                    onSave = { settingsViewModel.cloudSyncNetworkUrl = it },
                                )
                            )
                        },
                    )
                }

                CloudSyncProvider.LOCAL_FILE -> {
                    ArrowPreference(
                        title = "本地文件路径",
                        endActions = { MobileSettingValue(settingsViewModel.cloudSyncLocalFilePath.ifBlank { "未设置" }) },
                        onClick = {
                            openField(
                                CloudFieldSpec(
                                    title = "云同步本地文件路径",
                                    description = "填写用于读写同步 JSON 的本地路径。",
                                    currentValue = settingsViewModel.cloudSyncLocalFilePath,
                                    onSave = { settingsViewModel.cloudSyncLocalFilePath = it },
                                )
                            )
                        },
                    )
                }

                CloudSyncProvider.WEBDAV -> {
                    ArrowPreference(
                        title = "WebDAV 地址",
                        endActions = { MobileSettingValue(settingsViewModel.cloudSyncWebDavUrl.ifBlank { "未设置" }) },
                        onClick = {
                            openField(
                                CloudFieldSpec(
                                    title = "WebDAV 地址",
                                    description = "填写 WebDAV 目录或同步文件完整 URL。",
                                    currentValue = settingsViewModel.cloudSyncWebDavUrl,
                                    onSave = { settingsViewModel.cloudSyncWebDavUrl = it },
                                )
                            )
                        },
                    )
                    ArrowPreference(
                        title = "WebDAV 用户名",
                        endActions = { MobileSettingValue(settingsViewModel.cloudSyncWebDavUsername.ifBlank { "未设置" }) },
                        onClick = {
                            openField(
                                CloudFieldSpec(
                                    title = "WebDAV 用户名",
                                    description = "填写 WebDAV 登录用户名。",
                                    currentValue = settingsViewModel.cloudSyncWebDavUsername,
                                    onSave = { settingsViewModel.cloudSyncWebDavUsername = it },
                                )
                            )
                        },
                    )
                    ArrowPreference(
                        title = "WebDAV 密码",
                        endActions = {
                            MobileSettingValue(if (settingsViewModel.cloudSyncWebDavPassword.isBlank()) "未设置" else "已设置")
                        },
                        onClick = {
                            openField(
                                CloudFieldSpec(
                                    title = "WebDAV 密码",
                                    description = "填写 WebDAV 登录密码或应用专用密码。",
                                    currentValue = settingsViewModel.cloudSyncWebDavPassword,
                                    secret = true,
                                    onSave = { settingsViewModel.cloudSyncWebDavPassword = it },
                                )
                            )
                        },
                    )
                }
            }
        }

        subPageGroup("云端数据与操作") {
            val snapshotSummary = when {
                checking -> "正在读取云端信息…"
                syncData == null || syncData == CloudSyncData.EMPTY -> "暂未读取到云端数据"
                else -> {
                    val data = syncData!!
                    val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
                    buildString {
                        append("版本 ${data.version} · ${fmt.format(Date(data.syncAt))} · 来自 ${data.syncFrom}")
                        if (!data.description.isNullOrBlank()) append("\n备注：${data.description}")
                    }
                }
            }
            ArrowPreference(
                title = "刷新云端快照信息",
                summary = snapshotSummary,
                onClick = if (!checking && !busy) {
                    { scope.launch { refreshPreview() } }
                } else null,
            )

            if (provider.supportPull) {
                ArrowPreference(
                    title = "从云端拉取并应用配置",
                    summary = "保留本机界面模式，更新订阅源与偏好设置",
                    onClick = if (!busy) {
                        {
                            scope.launch {
                                busy = true
                                try {
                                    val data = CloudSync.pull()
                                    if (data != CloudSyncData.EMPTY) {
                                        syncData = data
                                        data.apply()
                                        settingsViewModel.refresh()
                                        onReload()
                                        Snackbar.show("云端配置拉取成功")
                                    } else {
                                        Snackbar.show("未获取到有效云端配置", type = SnackbarType.ERROR)
                                    }
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    Snackbar.show("拉取失败：${e.message ?: "请检查云同步参数"}", type = SnackbarType.ERROR)
                                } finally {
                                    busy = false
                                }
                            }
                        }
                    } else null,
                )
            }

            if (provider.supportPush) {
                ArrowPreference(
                    title = "推送当前配置到云端",
                    summary = "上传脱敏后的当前配置至 ${provider.label}",
                    onClick = if (!busy) {
                        {
                            scope.launch {
                                busy = true
                                try {
                                    val ok = CloudSync.push()
                                    if (ok) {
                                        Snackbar.show("配置已推送到云端")
                                        refreshPreview()
                                    } else {
                                        Snackbar.show("推送失败，请检查云同步令牌与地址", type = SnackbarType.ERROR)
                                    }
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    Snackbar.show("推送失败：${e.message ?: "未知错误"}", type = SnackbarType.ERROR)
                                } finally {
                                    busy = false
                                }
                            }
                        }
                    } else null,
                )
            }
        }
    }
}

@Composable
private fun MobileLogsPage(
    onBack: () -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    val logs = remember { Logger.history.reversed() }
    val timeFormat = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    MobileSettingsSubPageScaffold(
        title = MobileSettingsSubPage.LOGS.title,
        onBack = onBack,
    ) {
        if (logs.isEmpty()) {
            item {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("暂无运行日志记录", color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                }
            }
        } else {
            items(logs) { item ->
                val colors = MiuixTheme.colorScheme
                val dark = colors.background.luminance() < 0.5f
                val badgeColor = when (item.level) {
                    Logger.LevelType.ERROR -> if (dark) Color(0xFFFFB4AB) else Color(0xFFC62828)
                    Logger.LevelType.WARN -> if (dark) Color(0xFFFFD54F) else Color(0xFFEF6C00)
                    else -> colors.primary
                }
                val fullMessage = buildString {
                    append(item.message)
                    if (!item.cause.isNullOrBlank()) append("\n").append(item.cause)
                }
                Card(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    insideMargin = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    onClick = {
                        clipboard.setText(AnnotatedString("[${timeFormat.format(Date(item.time))}] [${item.level}] ${item.tag}: $fullMessage"))
                        Snackbar.show("已复制日志条目")
                    },
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = item.level.name,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = badgeColor,
                                )
                                Text(
                                    text = item.tag,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.onSurface,
                                )
                            }
                            Text(
                                text = timeFormat.format(Date(item.time)),
                                fontSize = 12.sp,
                                color = colors.onSurfaceVariantSummary,
                            )
                        }
                        Text(
                            text = fullMessage,
                            fontSize = 13.sp,
                            color = colors.onSurfaceVariantSummary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MobileDebugPage(
    settingsViewModel: SettingsViewModel,
    onBack: () -> Unit,
) {
    MobileSettingsSubPageScaffold(
        title = MobileSettingsSubPage.DEBUG.title,
        onBack = onBack,
    ) {
        subPageGroup("监控与诊断") {
            SwitchPreference(
                title = "显示 FPS 帧率浮窗",
                summary = "在界面右上角叠加实时帧率与历史波动柱状图",
                checked = settingsViewModel.debugShowFps,
                onCheckedChange = { settingsViewModel.debugShowFps = it },
            )
            SwitchPreference(
                title = "显示实时播放参数",
                summary = "横屏全屏播放时在画面左上角叠加分辨率、码率、帧率与解码器信息",
                checked = settingsViewModel.debugShowVideoPlayerMetadata,
                onCheckedChange = { settingsViewModel.debugShowVideoPlayerMetadata = it },
            )
        }
    }
}

@Composable
private fun MobilePermissionsResetPage(
    settingsViewModel: SettingsViewModel,
    onReload: () -> Unit,
    onBack: () -> Unit,
) {
    val (canInstall, requestInstall) = rememberCanRequestPackageInstallsPermission()
    val (canReadStorage, requestReadStorage) = rememberReadExternalStoragePermission()
    val showResetConfirm = remember { mutableStateOf(false) }

    MobileSettingsSubPageScaffold(
        title = MobileSettingsSubPage.PERMISSIONS_RESET.title,
        backEnabled = !showResetConfirm.value,
        onBack = onBack,
        overlays = {
            MobileGlassDialog(
                show = showResetConfirm.value,
                title = "恢复初始化",
                summary = "确定清空所有本地设置、收藏与订阅源记录吗？此操作不可撤销。",
                onDismissRequest = { showResetConfirm.value = false },
            ) {
                MobileDialogButtonRow(
                    dismissText = "取消",
                    onDismiss = { showResetConfirm.value = false },
                    confirmText = "确认重置",
                    onConfirm = {
                        showResetConfirm.value = false
                        SP.clear()
                        Configs.appAgreementAgreed = true
                        settingsViewModel.refresh()
                        Snackbar.show("已恢复初始化配置")
                        onReload()
                    },
                )
            }
        },
    ) {
        subPageGroup("系统权限") {
            ArrowPreference(
                title = "应用内安装更新包权限",
                summary = "用于下载新版本 APK 后调起系统安装器",
                endActions = { MobileSettingValue(if (canInstall) "已授权" else "去开启") },
                onClick = { requestInstall() },
            )
            ArrowPreference(
                title = "读取外部存储权限",
                summary = "使用本地订阅源文件或本地云同步文件时需要",
                endActions = { MobileSettingValue(if (canReadStorage) "已授权" else "去开启") },
                onClick = { requestReadStorage() },
            )
        }

        subPageGroup("重置") {
            ArrowPreference(
                title = "恢复初始化",
                summary = "清空所有偏好配置、收藏与自定义来源",
                onClick = { showResetConfirm.value = true },
            )
        }
    }
}

@Composable
private fun MobileAboutPage(
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val assets = context.assets
    val releaseVersions = remember(assets) {
        assets.list("release-notes").orEmpty()
            .filter { it.endsWith(".md") }
            .map { it.removeSuffix(".md") }
            .sortedWith { left, right -> right.compareVersion(left) }
    }
    var viewingRelease by rememberSaveable { mutableStateOf<String?>(null) }
    val showReleaseSheet = remember { mutableStateOf(false) }

    fun openUrlOrCopy(label: String, url: String) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure {
            clipboard.setText(AnnotatedString(url))
            Snackbar.show("已复制$label：$url")
        }
    }

    MobileSettingsSubPageScaffold(
        title = MobileSettingsSubPage.ABOUT.title,
        backEnabled = !showReleaseSheet.value,
        onBack = onBack,
        overlays = {
            val ver = viewingRelease
            val notes = remember(assets, ver) {
                if (ver == null) ""
                else runCatching { assets.open("release-notes/$ver.md").bufferedReader().use { it.readText() } }
                    .getOrDefault("无法读取此版本的更新日志。")
            }
            val notesListState = rememberLazyListState()
            val notesMaxHeight = LocalConfiguration.current.screenHeightDp.dp * 0.75f
            MobileGlassBottomSheet(
                show = showReleaseSheet.value && ver != null,
                title = "流光 TV ${ver.orEmpty()}",
                scrollOffset = notesListState::sheetScrollOffset,
                onDismissRequest = { showReleaseSheet.value = false },
            ) { headerPadding ->
                val lines = remember(notes) {
                    notes.lineSequence().filter { it.isNotBlank() && !it.startsWith("# ") }.toList()
                }
                LazyColumn(
                    state = notesListState,
                    modifier = Modifier.fillMaxWidth().heightIn(max = notesMaxHeight)
                        .mobileSheetScrollBar(notesListState, headerPadding, interactive = false),
                    contentPadding = mobileSheetContentPadding(headerPadding),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(lines) { line ->
                        val isHeading = line.startsWith("## ") || line.startsWith("### ")
                        Text(
                            text = line.removePrefix("## ").removePrefix("### ").replaceFirst(Regex("^- "), "• "),
                            fontSize = if (isHeading) 15.sp else 13.sp,
                            fontWeight = if (isHeading) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (isHeading) MiuixTheme.colorScheme.onSurface
                            else MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }
            }
        },
    ) {
        if (releaseVersions.isNotEmpty()) {
            subPageGroup("更新日志") {
                releaseVersions.forEach { ver ->
                    ArrowPreference(
                        title = "流光 TV $ver",
                        onClick = {
                            viewingRelease = ver
                            showReleaseSheet.value = true
                        },
                    )
                }
            }
        }

        subPageGroup("版本与设备信息") {
            val appIdentity = remember {
                listOf(
                    BuildConfig.APPLICATION_ID,
                    BuildConfig.FLAVOR,
                    BuildConfig.BUILD_TYPE,
                    "${BuildConfig.VERSION_NAME}(${BuildConfig.VERSION_CODE})",
                ).joinToString("_")
            }
            val primaryAbi = remember { Build.SUPPORTED_ABIS.firstOrNull() ?: "未知" }
            val deviceName = remember { "${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE})" }
            val systemInfo = remember { "Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT}, ABI $primaryAbi)" }

            ArrowPreference(
                title = "应用标识",
                summary = appIdentity,
                onClick = {
                    clipboard.setText(AnnotatedString(appIdentity))
                    Snackbar.show("已复制应用标识")
                },
            )
            ArrowPreference(
                title = "设备名称",
                endActions = { MobileSettingValue(deviceName) },
                onClick = {
                    clipboard.setText(AnnotatedString(deviceName))
                    Snackbar.show("已复制设备名称")
                },
            )
            ArrowPreference(
                title = "系统信息",
                summary = systemInfo,
            )
            ArrowPreference(
                title = "设备标识",
                endActions = { MobileSettingValue(Globals.deviceId) },
                onClick = {
                    clipboard.setText(AnnotatedString(Globals.deviceId))
                    Snackbar.show("已复制设备标识")
                },
            )
        }

        subPageGroup("开源与反馈") {
            ArrowPreference(
                title = "代码仓库",
                summary = Constants.APP_REPO,
                onClick = { openUrlOrCopy("代码仓库地址", Constants.APP_REPO) },
            )
            ArrowPreference(
                title = "问题反馈",
                summary = Constants.APP_ISSUES,
                onClick = { openUrlOrCopy("问题反馈地址", Constants.APP_ISSUES) },
            )
            Text(
                text = "基于天光云影 3.3.10 开发，保留原作者及第三方开源许可。",
                fontSize = 12.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            )
        }
    }
}

@Composable
internal fun MobileSheetOptionRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (selected) MiuixTheme.colorScheme.primary.copy(alpha = 0.14f)
                else MiuixTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            MobileMiniBadge(text = "当前", highlight = true)
        }
    }
}
