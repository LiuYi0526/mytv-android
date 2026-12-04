package top.yogiczy.mytv.tv.ui.screensold.videoplayer.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.ColorInfo
import androidx.media3.common.util.UnstableApi

@OptIn(UnstableApi::class)
internal fun ColorInfo.toVideoColor(): VideoPlayer.Metadata.Video.Color = VideoPlayer.Metadata.Video.Color(
    space = when (colorSpace) {
        C.COLOR_SPACE_BT601 -> "BT.601"
        C.COLOR_SPACE_BT709 -> "BT.709"
        C.COLOR_SPACE_BT2020 -> "BT.2020"
        else -> null
    },
    range = when (colorRange) {
        C.COLOR_RANGE_LIMITED -> "有限范围"
        C.COLOR_RANGE_FULL -> "全范围"
        else -> null
    },
    transfer = colorTransfer.toVideoTransferLabel(),
    lumaBitDepth = lumaBitdepth.takeIf { it > 0 },
    chromaBitDepth = chromaBitdepth.takeIf { it > 0 },
    hasHdrStaticMetadata = hdrStaticInfo?.isNotEmpty() == true,
)

@OptIn(UnstableApi::class)
internal fun Int.toVideoTransferLabel(): String? = when (this) {
    C.COLOR_TRANSFER_LINEAR -> "线性"
    C.COLOR_TRANSFER_SDR -> "SDR (SMPTE 170M)"
    C.COLOR_TRANSFER_SRGB -> "sRGB"
    C.COLOR_TRANSFER_GAMMA_2_2 -> "Gamma 2.2"
    C.COLOR_TRANSFER_ST2084 -> "PQ (ST 2084)"
    C.COLOR_TRANSFER_HLG -> "HLG"
    else -> null
}
