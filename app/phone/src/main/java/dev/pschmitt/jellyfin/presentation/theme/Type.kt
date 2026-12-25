package dev.pschmitt.jellyfin.presentation.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.pschmitt.jellyfin.R

@OptIn(ExperimentalTextApi::class)
private fun redHatDisplay(weight: FontWeight) =
    Font(
        R.font.red_hat_display,
        weight = weight,
        variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)),
    )

/** Red Hat Display, SIL Open Font License 1.1 - see assets/licenses/red-hat-display-OFL.txt. */
val RedHatDisplay =
    FontFamily(
        redHatDisplay(FontWeight.Normal),
        redHatDisplay(FontWeight.Medium),
        redHatDisplay(FontWeight.SemiBold),
        redHatDisplay(FontWeight.Bold),
        redHatDisplay(FontWeight.ExtraBold),
    )

private fun TextStyle.redHat(weight: FontWeight = FontWeight.Medium) =
    copy(fontFamily = RedHatDisplay, fontWeight = weight)

val typography =
    Typography().run {
        copy(
            // The title of the film on the Watch page.
            displayMedium =
                displayMedium
                    .redHat(FontWeight.ExtraBold)
                    .copy(fontSize = 42.sp, lineHeight = 42.sp, letterSpacing = (-0.02).em),
            displaySmall =
                displaySmall
                    .redHat(FontWeight.ExtraBold)
                    .copy(fontSize = 32.sp, lineHeight = 34.sp, letterSpacing = (-0.02).em),
            displayLarge = displayLarge.redHat(FontWeight.ExtraBold),
            headlineLarge = headlineLarge.redHat(FontWeight.ExtraBold),
            // Page headings.
            headlineMedium =
                headlineMedium
                    .redHat(FontWeight.ExtraBold)
                    .copy(fontSize = 30.sp, lineHeight = 36.sp, letterSpacing = (-0.01).em),
            headlineSmall = headlineSmall.redHat(FontWeight.ExtraBold),
            // Section headings.
            titleLarge =
                titleLarge.redHat(FontWeight.Bold).copy(fontSize = 19.sp, lineHeight = 26.sp),
            // Titles in rows.
            titleMedium =
                titleMedium
                    .redHat(FontWeight.Bold)
                    .copy(fontSize = 17.sp, lineHeight = 22.sp, letterSpacing = 0.sp),
            titleSmall = titleSmall.redHat(FontWeight.Bold),
            bodyLarge =
                bodyLarge.redHat().copy(fontSize = 16.sp, lineHeight = 22.sp, letterSpacing = 0.sp),
            bodyMedium =
                bodyMedium
                    .redHat()
                    .copy(fontSize = 15.sp, lineHeight = 20.sp, letterSpacing = 0.sp),
            bodySmall = bodySmall.redHat(),
            labelLarge = labelLarge.redHat(FontWeight.Bold).copy(fontSize = 15.sp),
            labelMedium = labelMedium.redHat(FontWeight.SemiBold),
            labelSmall = labelSmall.redHat(FontWeight.SemiBold),
        )
    }
