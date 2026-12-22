package app.aaps.core.ui.compose

import androidx.annotation.FontRes
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import app.aaps.core.ui.R

private val WEIGHTS = listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold, FontWeight.ExtraBold)

/** One font file holds every weight, so each weight is the same file with another setting. */
@OptIn(ExperimentalTextApi::class)
private fun variableFontFamily(@FontRes font: Int): FontFamily = FontFamily(
    WEIGHTS.map { weight ->
        Font(resId = font, weight = weight, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))
    }
)

actual val AppTextFontFamily: FontFamily = variableFontFamily(R.font.figtree)

actual val AppDisplayFontFamily: FontFamily = variableFontFamily(R.font.bricolage_grotesque)
