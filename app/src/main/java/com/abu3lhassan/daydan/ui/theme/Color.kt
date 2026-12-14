package com.abu3lhassan.daydan.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/** Daydan "ink and gold". Gold (0xFFD2B271) is decorative on light backgrounds; text there uses goldText. */
object DaydanPalette {
    const val ink = 0xFF14182BL
    const val gold = 0xFFD2B271L
    const val goldText = 0xFF7A5C1EL
    const val paper = 0xFFF7F2E7L
    const val red = 0xFF8A3B3BL
    const val textSecondaryLight = 0xFF5E5A6EL
    const val surfaceVariantLight = 0xFFEFE8D8L
    const val goldContainerLight = 0xFFF3E6C4L
    /** Field and control outlines: gold that still meets 3:1 against paper and white. */
    const val outlineLight = 0xFF9C8350L
    const val outlineVariantLight = 0xFFE6D9BCL
    /** The ground editor sheets sit on (the backdrop's top tone). */
    const val sheetLight = 0xFFFFF8EAL

    const val darkBackground = 0xFF10131FL
    const val darkSurface = 0xFF232842L
    const val darkPrimary = 0xFFF1EADBL
    const val redDark = 0xFFE08A8AL
    const val textSecondaryDark = 0xFFA9A3B5L
    const val surfaceVariantDark = 0xFF2C3252L
    const val goldContainerDark = 0xFF4A3F26L
    const val outlineDark = 0xFF8C7A55L
    const val outlineVariantDark = 0xFF3A3A55L
    const val sheetDark = 0xFF161C3AL
}

fun daydanLightScheme(): ColorScheme = with(DaydanPalette) {
    lightColorScheme(
        // gold is the one accent: buttons, focus, switches, ticks and selection all take it
        primary = Color(goldText), onPrimary = Color(paper),
        secondary = Color(goldText), onSecondary = Color(paper),
        outline = Color(outlineLight), outlineVariant = Color(outlineVariantLight),
        tertiary = Color(gold), onTertiary = Color(ink),
        background = Color(paper), onBackground = Color(ink),
        surface = Color.White, onSurface = Color(ink),
        surfaceVariant = Color(surfaceVariantLight), onSurfaceVariant = Color(textSecondaryLight),
        error = Color(red), onError = Color(paper),
        // containers stay in the palette (no Material default purple on buttons, sheets, bars)
        primaryContainer = Color(goldContainerLight), onPrimaryContainer = Color(ink),
        secondaryContainer = Color(goldContainerLight), onSecondaryContainer = Color(ink),
        tertiaryContainer = Color(goldContainerLight), onTertiaryContainer = Color(ink),
        surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White, surfaceContainer = Color(paper),
        surfaceContainerHigh = Color(surfaceVariantLight), surfaceContainerHighest = Color(surfaceVariantLight)
    )
}

fun daydanDarkScheme(): ColorScheme = with(DaydanPalette) {
    darkColorScheme(
        primary = Color(gold), onPrimary = Color(ink),
        outline = Color(outlineDark), outlineVariant = Color(outlineVariantDark),
        secondary = Color(gold), onSecondary = Color(ink),
        tertiary = Color(gold), onTertiary = Color(ink),
        background = Color(darkBackground), onBackground = Color(darkPrimary),
        surface = Color(darkSurface), onSurface = Color(darkPrimary),
        surfaceVariant = Color(surfaceVariantDark), onSurfaceVariant = Color(textSecondaryDark),
        error = Color(redDark), onError = Color(ink),
        primaryContainer = Color(goldContainerDark), onPrimaryContainer = Color(darkPrimary),
        secondaryContainer = Color(goldContainerDark), onSecondaryContainer = Color(darkPrimary),
        tertiaryContainer = Color(goldContainerDark), onTertiaryContainer = Color(darkPrimary),
        surfaceContainerLowest = Color(darkBackground), surfaceContainerLow = Color(darkSurface), surfaceContainer = Color(darkSurface),
        surfaceContainerHigh = Color(surfaceVariantDark), surfaceContainerHighest = Color(surfaceVariantDark)
    )
}

/** Soft, even rounding for every Material control (fields and chips 14, menus 16, dialogs and sheets 28). */
val DaydanShapes = Shapes(
    extraSmall = RoundedCornerShape(14.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/** Amiri (OFL, bundled in res/font): a classical Naskh for titles; body text stays in the system face for small sizes. */
val Amiri = androidx.compose.ui.text.font.FontFamily(
    androidx.compose.ui.text.font.Font(com.abu3lhassan.daydan.R.font.amiri_regular, androidx.compose.ui.text.font.FontWeight.Normal),
    androidx.compose.ui.text.font.Font(com.abu3lhassan.daydan.R.font.amiri_bold, androidx.compose.ui.text.font.FontWeight.Bold),
)

/**
 * Titles in Amiri, everything at title-small size and below in the system face. Amiri sits tall, so its lines get
 * extra height to keep marks above and below the letters clear. displayLarge (the day numeral) keeps the system face.
 */
val DaydanTypography: androidx.compose.material3.Typography = androidx.compose.material3.Typography().let { t ->
    fun androidx.compose.ui.text.TextStyle.amiri() = copy(fontFamily = Amiri, lineHeight = fontSize * 1.45f)
    t.copy(
        displayMedium = t.displayMedium.amiri(), displaySmall = t.displaySmall.amiri(),
        headlineLarge = t.headlineLarge.amiri(), headlineMedium = t.headlineMedium.amiri(), headlineSmall = t.headlineSmall.amiri(),
        titleLarge = t.titleLarge.amiri().copy(fontSize = t.titleLarge.fontSize * 1.08f, lineHeight = t.titleLarge.fontSize * 1.6f),
        titleMedium = t.titleMedium.amiri().copy(fontSize = t.titleMedium.fontSize * 1.1f, lineHeight = t.titleMedium.fontSize * 1.6f),
    )
}
