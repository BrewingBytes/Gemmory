package com.brewingbytes.gemmory.render

import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.FontRasterizationSettings
import androidx.compose.ui.text.PlatformParagraphStyle
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak

/**
 * Simple breaks, with hyphens for German and Hungarian. Compose on iOS has no phrase breaks for Japanese, so a
 * Japanese title is glued into its phrases first ([TextWrap.layOut], [PhraseBreaks]); `GoldenIosTest` checks it
 * against Android's phrase breaks.
 */
internal actual fun wrapStyle(language: String): TextStyle = when (language) {
    "de", "hu" -> TextStyle(lineBreak = LineBreak.Simple, hyphens = Hyphens.Auto)
    else -> TextStyle(lineBreak = LineBreak.Simple, hyphens = Hyphens.None)
}

/**
 * Numbers placed on whole pixels, as Android places static text (no subpixel positioning; T65, docs/todos.md
 * "Cross-platform text at small cells"). Of every smoothing, hinting and positioning `GoldenIosTest`'s numbered zooms
 * were tried with, only this moved them: the worst case from SSIM 0.943 to 0.954, with 9 of 44 (18dp, empty saves)
 * still under 0.97. Hinting and smoothing changed nothing (the numbers are drawn scaled from a 64 px layout, which may
 * be why).
 */
@OptIn(ExperimentalTextApi::class)
internal actual fun numberPlatformStyle(): PlatformTextStyle? = NUMBERS

@OptIn(ExperimentalTextApi::class)
private val NUMBERS = PlatformTextStyle(
    spanStyle = null,
    paragraphStyle = PlatformParagraphStyle(
        fontRasterizationSettings = FontRasterizationSettings(
            smoothing = FontRasterizationSettings.PlatformDefault.smoothing,
            hinting = FontRasterizationSettings.PlatformDefault.hinting,
            subpixelPositioning = false,
            autoHintingForced = FontRasterizationSettings.PlatformDefault.autoHintingForced,
        ),
    ),
)

internal actual val nativePhraseBreaks: Boolean = false

/** iOS draws emoji with the system font already. */
internal actual fun drawnPlatformStyle(): PlatformTextStyle? = null
