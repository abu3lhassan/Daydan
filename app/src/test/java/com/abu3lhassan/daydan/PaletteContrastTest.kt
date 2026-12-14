package com.abu3lhassan.daydan

import com.abu3lhassan.daydan.ui.theme.DaydanPalette as P
import com.abu3lhassan.daydan.ui.theme.contrastRatio
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PaletteContrastTest {

    private val white = 0xFFFFFFFF

    @Test
    fun blackOnWhiteIs21() = assertEquals(21.0, contrastRatio(0xFF000000, white), 0.01)

    @Test
    fun everyTextPairPassesAA() {
        val pairs = listOf(
            "ink/paper" to (P.ink to P.paper),
            "ink/white" to (P.ink to white),
            "goldText/paper" to (P.goldText to P.paper),
            "goldText/white" to (P.goldText to white),
            "secondaryLight/paper" to (P.textSecondaryLight to P.paper),
            "secondaryLight/white" to (P.textSecondaryLight to white),
            "red/paper" to (P.red to P.paper),
            "paper/ink" to (P.paper to P.ink),
            "darkPrimary/darkBackground" to (P.darkPrimary to P.darkBackground),
            "darkPrimary/darkSurface" to (P.darkPrimary to P.darkSurface),
            "gold/darkBackground" to (P.gold to P.darkBackground),
            "gold/darkSurface" to (P.gold to P.darkSurface),
            "secondaryDark/darkSurface" to (P.textSecondaryDark to P.darkSurface),
            "redDark/darkSurface" to (P.redDark to P.darkSurface),
            "ink/gold" to (P.ink to P.gold),
            "secondaryLight/surfaceVariantLight" to (P.textSecondaryLight to P.surfaceVariantLight),
            "secondaryDark/surfaceVariantDark" to (P.textSecondaryDark to P.surfaceVariantDark),
            "ink/goldContainerLight" to (P.ink to P.goldContainerLight),
            "ink/surfaceVariantLight" to (P.ink to P.surfaceVariantLight),
            "darkPrimary/goldContainerDark" to (P.darkPrimary to P.goldContainerDark),
            "darkPrimary/surfaceVariantDark" to (P.darkPrimary to P.surfaceVariantDark),
            "paper/goldText (gold buttons by day)" to (P.paper to P.goldText),
            "darkPrimary/sheetDark" to (P.darkPrimary to P.sheetDark),
            "ink/sheetLight" to (P.ink to P.sheetLight),
            "goldText/sheetLight" to (P.goldText to P.sheetLight),
            "gold/sheetDark" to (P.gold to P.sheetDark)
        )
        val failing = pairs.filter { (_, c) -> contrastRatio(c.first, c.second) < 4.5 }
            .map { (n, c) -> "$n = %.2f".format(contrastRatio(c.first, c.second)) }
        assertTrue("below 4.5:1: $failing", failing.isEmpty())
    }

    /** Field and control outlines are UI components: 3:1 against every ground they sit on. */
    @Test
    fun outlinesMeetNonTextContrast() {
        val pairs = listOf(P.outlineLight to P.paper, P.outlineLight to white, P.outlineLight to P.sheetLight,
            P.outlineDark to P.darkSurface, P.outlineDark to P.sheetDark, P.outlineDark to P.darkBackground)
        pairs.forEach { (fg, bg) -> assertTrue("%x on %x".format(fg, bg), contrastRatio(fg, bg) >= 3.0) }
    }
}
