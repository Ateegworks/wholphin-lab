package com.github.damontecres.wholphin.ui.theme

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.tv.material3.Typography
import com.github.damontecres.wholphin.R

/** Readex Pro: one typeface for Latin and Arabic (SIL Open Font License, see licenses/ReadexPro-OFL.txt) */
val ReadexPro =
    FontFamily(
        Font(R.font.readex_pro_regular, FontWeight.Normal),
        Font(R.font.readex_pro_medium, FontWeight.Medium),
        Font(R.font.readex_pro_semibold, FontWeight.SemiBold),
        Font(R.font.readex_pro_bold, FontWeight.Bold),
    )

private fun TextStyle.readex() = copy(fontFamily = ReadexPro, letterSpacing = TextStyle.Default.letterSpacing)

val AppTypography =
    Typography().run {
        Typography(
            displayLarge = displayLarge.readex(),
            displayMedium = displayMedium.readex(),
            displaySmall = displaySmall.readex(),
            headlineLarge = headlineLarge.readex(),
            headlineMedium = headlineMedium.readex(),
            headlineSmall = headlineSmall.readex(),
            titleLarge = titleLarge.readex(),
            titleMedium = titleMedium.readex(),
            titleSmall = titleSmall.readex(),
            bodyLarge = bodyLarge.readex(),
            bodyMedium = bodyMedium.readex(),
            bodySmall = bodySmall.readex(),
            labelLarge = labelLarge.readex(),
            labelMedium = labelMedium.readex(),
            labelSmall = labelSmall.readex(),
        )
    }

val AppMaterialTypography =
    androidx.compose.material3.Typography().run {
        copy(
            displayLarge = displayLarge.readex(),
            displayMedium = displayMedium.readex(),
            displaySmall = displaySmall.readex(),
            headlineLarge = headlineLarge.readex(),
            headlineMedium = headlineMedium.readex(),
            headlineSmall = headlineSmall.readex(),
            titleLarge = titleLarge.readex(),
            titleMedium = titleMedium.readex(),
            titleSmall = titleSmall.readex(),
            bodyLarge = bodyLarge.readex(),
            bodyMedium = bodyMedium.readex(),
            bodySmall = bodySmall.readex(),
            labelLarge = labelLarge.readex(),
            labelMedium = labelMedium.readex(),
            labelSmall = labelSmall.readex(),
        )
    }
