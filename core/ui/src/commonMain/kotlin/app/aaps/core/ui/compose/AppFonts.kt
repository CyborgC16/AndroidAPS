package app.aaps.core.ui.compose

import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.FontFamily

/** Font for normal text. Only Android ships its own font, other platforms use the system one. */
expect val AppTextFontFamily: FontFamily

/** Font for big numbers and titles. Only Android ships its own font, other platforms use the system one. */
expect val AppDisplayFontFamily: FontFamily

/** Returns a [Typography] with the fonts of the app: [AppDisplayFontFamily] for big styles, [AppTextFontFamily] for the rest. */
fun Typography.withAppFonts(): Typography = copy(
    displayLarge = displayLarge.copy(fontFamily = AppDisplayFontFamily),
    displayMedium = displayMedium.copy(fontFamily = AppDisplayFontFamily),
    displaySmall = displaySmall.copy(fontFamily = AppDisplayFontFamily),
    headlineLarge = headlineLarge.copy(fontFamily = AppDisplayFontFamily),
    headlineMedium = headlineMedium.copy(fontFamily = AppDisplayFontFamily),
    headlineSmall = headlineSmall.copy(fontFamily = AppDisplayFontFamily),
    titleLarge = titleLarge.copy(fontFamily = AppDisplayFontFamily),
    titleMedium = titleMedium.copy(fontFamily = AppTextFontFamily),
    titleSmall = titleSmall.copy(fontFamily = AppTextFontFamily),
    bodyLarge = bodyLarge.copy(fontFamily = AppTextFontFamily),
    bodyMedium = bodyMedium.copy(fontFamily = AppTextFontFamily),
    bodySmall = bodySmall.copy(fontFamily = AppTextFontFamily),
    labelLarge = labelLarge.copy(fontFamily = AppTextFontFamily),
    labelMedium = labelMedium.copy(fontFamily = AppTextFontFamily),
    labelSmall = labelSmall.copy(fontFamily = AppTextFontFamily),
)
