package top.yogiczy.mytv.tv.ui.mobile

import top.yogiczy.mytv.core.designsystem.theme.withTabularFigures
import top.yukonga.miuix.kmp.theme.TextStyles
import top.yukonga.miuix.kmp.theme.defaultTextStyles

internal fun tabularMiuixTextStyles(base: TextStyles = defaultTextStyles()): TextStyles =
    base.copy(
        main = base.main.withTabularFigures(),
        paragraph = base.paragraph.withTabularFigures(),
        body1 = base.body1.withTabularFigures(),
        body2 = base.body2.withTabularFigures(),
        button = base.button.withTabularFigures(),
        footnote1 = base.footnote1.withTabularFigures(),
        footnote2 = base.footnote2.withTabularFigures(),
        headline1 = base.headline1.withTabularFigures(),
        headline2 = base.headline2.withTabularFigures(),
        subtitle = base.subtitle.withTabularFigures(),
        title1 = base.title1.withTabularFigures(),
        title2 = base.title2.withTabularFigures(),
        title3 = base.title3.withTabularFigures(),
        title4 = base.title4.withTabularFigures(),
    )
