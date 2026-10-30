package com.cloudsound.music.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.cloudsound.music.R

// 参考稿配色：墨蓝、石板灰、雾灰、纸白
val Ink = Color(0xFF171C26)
val InkSoft = Color(0xFF2A3140)
val Slate = Color(0xFF6C7689)
val Mist = Color(0xFFA4AAB7)
val Paper = Color(0xFFF6F7FA)
val Hairline = Color(0xFFEBEDF2)
val SoftFill = Color(0xFFF1F3F7)
val PureWhite = Color(0xFFFFFFFF)

@OptIn(ExperimentalTextApi::class)
private fun inter(weight: Int) = Font(
    resId = R.font.inter,
    weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight))
)

val InterFamily = FontFamily(
    inter(400),
    inter(500),
    inter(600),
    inter(700),
    inter(800)
)

private val LightColors = lightColorScheme(
    primary = Ink,
    onPrimary = PureWhite,
    primaryContainer = SoftFill,
    onPrimaryContainer = Ink,
    secondary = Slate,
    onSecondary = PureWhite,
    secondaryContainer = Color(0xFFE7EBF1),
    onSecondaryContainer = Ink,
    tertiary = Color(0xFF5F7A73),
    onTertiary = PureWhite,
    tertiaryContainer = Color(0xFFE3EDE9),
    onTertiaryContainer = Color(0xFF24352F),
    background = Paper,
    onBackground = Ink,
    surface = PureWhite,
    onSurface = Ink,
    surfaceVariant = SoftFill,
    onSurfaceVariant = Slate,
    surfaceContainerLowest = PureWhite,
    surfaceContainerLow = Color(0xFFFAFBFC),
    surfaceContainer = PureWhite,
    surfaceContainerHigh = SoftFill,
    surfaceContainerHighest = Color(0xFFE9ECF1),
    outline = Hairline,
    outlineVariant = Color(0xFFF0F2F6),
    error = Color(0xFFC0392B),
    onError = PureWhite,
    errorContainer = Color(0xFFFBE9E7),
    onErrorContainer = Color(0xFF5C1A13)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFF2F4F8),
    onPrimary = Ink,
    primaryContainer = Color(0xFF2A3140),
    onPrimaryContainer = Color(0xFFEDEFF4),
    secondary = Color(0xFFA4AAB7),
    onSecondary = Ink,
    secondaryContainer = Color(0xFF2A3140),
    onSecondaryContainer = Color(0xFFE6E9EF),
    tertiary = Color(0xFF9DBBB2),
    onTertiary = Ink,
    tertiaryContainer = Color(0xFF31453F),
    onTertiaryContainer = Color(0xFFDCEBE6),
    background = Color(0xFF0E1218),
    onBackground = Color(0xFFF2F4F8),
    surface = Color(0xFF161B24),
    onSurface = Color(0xFFF2F4F8),
    surfaceVariant = Color(0xFF232A36),
    onSurfaceVariant = Color(0xFFA4AAB7),
    surfaceContainerLowest = Color(0xFF0B0E14),
    surfaceContainerLow = Color(0xFF141922),
    surfaceContainer = Color(0xFF171D27),
    surfaceContainerHigh = Color(0xFF1E2531),
    surfaceContainerHighest = Color(0xFF262E3B),
    outline = Color(0xFF2C3441),
    outlineVariant = Color(0xFF232A36),
    error = Color(0xFFFF8A80),
    onError = Color(0xFF3B0906),
    errorContainer = Color(0xFF5C1A13),
    onErrorContainer = Color(0xFFFFDAD5)
)

private val AppTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = InterFamily, fontSize = 32.sp, lineHeight = 38.sp,
        fontWeight = FontWeight.Bold, letterSpacing = (-0.8).sp
    ),
    headlineLarge = TextStyle(
        fontFamily = InterFamily, fontSize = 28.sp, lineHeight = 34.sp,
        fontWeight = FontWeight.Bold, letterSpacing = (-0.8).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = InterFamily, fontSize = 24.sp, lineHeight = 30.sp,
        fontWeight = FontWeight.Bold, letterSpacing = (-0.6).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = InterFamily, fontSize = 20.sp, lineHeight = 26.sp,
        fontWeight = FontWeight.SemiBold, letterSpacing = (-0.4).sp
    ),
    titleLarge = TextStyle(
        fontFamily = InterFamily, fontSize = 18.sp, lineHeight = 24.sp,
        fontWeight = FontWeight.SemiBold, letterSpacing = (-0.3).sp
    ),
    titleMedium = TextStyle(
        fontFamily = InterFamily, fontSize = 15.sp, lineHeight = 21.sp,
        fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp
    ),
    titleSmall = TextStyle(
        fontFamily = InterFamily, fontSize = 14.sp, lineHeight = 19.sp,
        fontWeight = FontWeight.Medium
    ),
    bodyLarge = TextStyle(
        fontFamily = InterFamily, fontSize = 15.sp, lineHeight = 22.sp,
        fontWeight = FontWeight.Normal
    ),
    bodyMedium = TextStyle(
        fontFamily = InterFamily, fontSize = 14.sp, lineHeight = 20.sp,
        fontWeight = FontWeight.Normal
    ),
    bodySmall = TextStyle(
        fontFamily = InterFamily, fontSize = 12.sp, lineHeight = 17.sp,
        fontWeight = FontWeight.Normal
    ),
    labelLarge = TextStyle(
        fontFamily = InterFamily, fontSize = 14.sp, lineHeight = 19.sp,
        fontWeight = FontWeight.SemiBold
    ),
    labelMedium = TextStyle(
        fontFamily = InterFamily, fontSize = 12.sp, lineHeight = 16.sp,
        fontWeight = FontWeight.Medium
    ),
    labelSmall = TextStyle(
        fontFamily = InterFamily, fontSize = 11.sp, lineHeight = 15.sp,
        fontWeight = FontWeight.Medium, letterSpacing = 0.2.sp
    )
)

@Composable
fun CloudSoundTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = AppTypography,
        content = content
    )
}
