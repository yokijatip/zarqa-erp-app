@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package com.yoki.zarqaproduction.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.yoki.zarqaproduction.R

// Public Sans variable, sama dengan web.
private val PublicSans = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).map { weight ->
        Font(R.font.public_sans, weight, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))
    }
)

/** Angka tabular supaya rupiah dan pcs sejajar. */
private fun TextStyle.zq() = copy(fontFamily = PublicSans, fontFeatureSettings = "tnum")

private val Base = Typography()

val Typography = Typography(
    displayLarge = Base.displayLarge.zq(),
    displayMedium = Base.displayMedium.zq(),
    displaySmall = Base.displaySmall.zq(),
    headlineLarge = Base.headlineLarge.zq(),
    headlineMedium = Base.headlineMedium.zq(),
    headlineSmall = Base.headlineSmall.zq(),
    titleLarge = Base.titleLarge.zq(),
    titleMedium = Base.titleMedium.zq(),
    titleSmall = Base.titleSmall.zq(),
    bodyLarge = Base.bodyLarge.zq(),
    bodyMedium = Base.bodyMedium.zq(),
    bodySmall = Base.bodySmall.zq(),
    labelLarge = Base.labelLarge.zq(),
    labelMedium = Base.labelMedium.zq(),
    labelSmall = Base.labelSmall.zq(),
)
