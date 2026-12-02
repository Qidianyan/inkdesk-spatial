package com.elidot.inkdesk.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.elidot.inkdesk.model.AmbientLightingTheme
import com.pico.spatial.ui.design.PicoTheme

/**
 * SpatialUI Design Token adapter mapping InkDesk's semantic palette onto PICO OS 6's
 * native systemColorScheme / Vibrant roles with zero hardcoded Color(0x...) literals (R1b/R5).
 */
data class InkDeskPalette(
    val cardSurface: Color,
    val elevatedSurface: Color,
    val primaryText: Color,
    val secondaryText: Color,
    val subtleText: Color,
    val dividerColor: Color,
    val primaryAccent: Color,
    val focalAccent: Color,
    val secondaryAccent: Color,
    val accentForeground: Color
)

object InkDeskThemeTokens {
    @Composable
    fun paletteFor(@Suppress("UNUSED_PARAMETER") theme: AmbientLightingTheme): InkDeskPalette {
        val scheme = PicoTheme.colorScheme
        return InkDeskPalette(
            cardSurface = scheme.fillTertiary,
            elevatedSurface = scheme.fillSecondary,
            primaryText = scheme.labelPrimary,
            secondaryText = scheme.labelSecondary,
            subtleText = scheme.labelTertiary,
            dividerColor = scheme.dividerLine,
            primaryAccent = scheme.interaction,
            focalAccent = scheme.alert,
            secondaryAccent = scheme.passable,
            accentForeground = scheme.labelPrimaryLight
        )
    }
}
