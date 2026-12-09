package com.example.winexplorer.ui.theme

import android.content.Context
import android.graphics.Typeface
import android.graphics.fonts.Font
import android.graphics.fonts.FontFamily as AndroidFontFamily
import android.graphics.fonts.FontStyle
import android.os.Build
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.content.res.ResourcesCompat
import com.example.winexplorer.R

@Volatile
private var cachedFontFamily: FontFamily? = null

fun getWinExplorerFontFamily(context: Context): FontFamily {
    cachedFontFamily?.let { return it }

    val built = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val res = context.resources
            val timesFamily = AndroidFontFamily.Builder(
                Font.Builder(res, R.font.times_regular)
                    .setWeight(FontStyle.FONT_WEIGHT_NORMAL)
                    .setSlant(FontStyle.FONT_SLANT_UPRIGHT)
                    .build()
            )
                .addFont(
                    Font.Builder(res, R.font.times_bold)
                        .setWeight(FontStyle.FONT_WEIGHT_BOLD)
                        .setSlant(FontStyle.FONT_SLANT_UPRIGHT)
                        .build()
                )
                .addFont(
                    Font.Builder(res, R.font.times_italic)
                        .setWeight(FontStyle.FONT_WEIGHT_NORMAL)
                        .setSlant(FontStyle.FONT_SLANT_ITALIC)
                        .build()
                )
                .addFont(
                    Font.Builder(res, R.font.times_bold_italic)
                        .setWeight(FontStyle.FONT_WEIGHT_BOLD)
                        .setSlant(FontStyle.FONT_SLANT_ITALIC)
                        .build()
                )
                .build()

            val kaitiFamily = AndroidFontFamily.Builder(
                Font.Builder(res, R.font.kaiti)
                    .setWeight(FontStyle.FONT_WEIGHT_NORMAL)
                    .setSlant(FontStyle.FONT_SLANT_UPRIGHT)
                    .build()
            ).build()

            val customTypeface = Typeface.CustomFallbackBuilder(timesFamily)
                .addCustomFallback(kaitiFamily)
                .build()
            FontFamily(customTypeface)
        } else {
            ResourcesCompat.getFont(context, R.font.kaiti)?.let { FontFamily(it) } ?: FontFamily.Serif
        }
    } catch (_: Throwable) {
        FontFamily.Serif
    }

    cachedFontFamily = built
    return built
}

@Composable
fun rememberWinExplorerFontFamily(): FontFamily {
    val context = LocalContext.current
    return remember(context) { getWinExplorerFontFamily(context) }
}

fun buildWinExplorerTypography(fontFamily: FontFamily): Typography {
    val defaults = Typography()
    return Typography(
        displayLarge = defaults.displayLarge.copy(fontFamily = fontFamily),
        displayMedium = defaults.displayMedium.copy(fontFamily = fontFamily),
        displaySmall = defaults.displaySmall.copy(fontFamily = fontFamily),
        headlineLarge = defaults.headlineLarge.copy(fontFamily = fontFamily),
        headlineMedium = defaults.headlineMedium.copy(fontFamily = fontFamily),
        headlineSmall = defaults.headlineSmall.copy(fontFamily = fontFamily),
        titleLarge = defaults.titleLarge.copy(fontFamily = fontFamily),
        titleMedium = defaults.titleMedium.copy(fontFamily = fontFamily),
        titleSmall = defaults.titleSmall.copy(fontFamily = fontFamily),
        bodyLarge = TextStyle(
            fontFamily = fontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 16.sp,
            lineHeight = 24.sp,
            letterSpacing = 0.2.sp
        ),
        bodyMedium = defaults.bodyMedium.copy(fontFamily = fontFamily),
        bodySmall = defaults.bodySmall.copy(fontFamily = fontFamily),
        labelLarge = defaults.labelLarge.copy(fontFamily = fontFamily),
        labelMedium = defaults.labelMedium.copy(fontFamily = fontFamily),
        labelSmall = defaults.labelSmall.copy(fontFamily = fontFamily)
    )
}

val Typography = buildWinExplorerTypography(FontFamily.Default)
