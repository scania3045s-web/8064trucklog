package com.byeonghun.vehiclelog.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// 브랜드 색상 (짙은 남색 + 호박색 포인트)
val BrandNavy = Color(0xFF1B3A63)
val BrandNavyDark = Color(0xFF0F2545)
val BrandSky = Color(0xFFD6E6F8)
val BrandBlueLight = Color(0xFF9FC4EF)
val BrandNavyContainerDark = Color(0xFF254A78)

val BrandAmber = Color(0xFFF2A93B)
val BrandAmberDark = Color(0xFF8A4B00)
val BrandAmberContainer = Color(0xFFFFE7C2)

// 밝은 테마
val BackgroundLight = Color(0xFFF4F7FB)
val SurfaceLight = Color(0xFFFFFFFF)
val OnSurfaceLight = Color(0xFF111C2B)
val OnSurfaceVariantLight = Color(0xFF4A5B6E)
val SurfaceVariantLight = Color(0xFFE8EEF5)
val OutlineLight = Color(0xFFB7C4D3)
val OutlineVariantLight = Color(0xFFD5DEE8)

// 어두운 테마
val BackgroundDark = Color(0xFF0F1722)
val SurfaceDark = Color(0xFF16212F)
val OnSurfaceDark = Color(0xFFE7EDF5)
val OnSurfaceVariantDark = Color(0xFFB5C3D3)
val SurfaceVariantDark = Color(0xFF223044)
val OutlineDark = Color(0xFF4A5B70)
val OutlineVariantDark = Color(0xFF33435A)

val NegativeRed = Color(0xFFDC2626)
val NegativeRedContainer = Color(0xFFFEE2E2)

private val LightColors = lightColorScheme(
    primary = BrandNavy,
    onPrimary = Color.White,
    primaryContainer = BrandSky,
    onPrimaryContainer = BrandNavyDark,
    secondary = BrandAmber,
    onSecondary = Color(0xFF1F1400),
    secondaryContainer = BrandAmberContainer,
    onSecondaryContainer = BrandAmberDark,
    error = NegativeRed,
    onError = Color.White,
    errorContainer = NegativeRedContainer,
    onErrorContainer = Color(0xFF7F1D1D),
    background = BackgroundLight,
    onBackground = OnSurfaceLight,
    surface = SurfaceLight,
    onSurface = OnSurfaceLight,
    surfaceVariant = SurfaceVariantLight,
    onSurfaceVariant = OnSurfaceVariantLight,
    outline = OutlineLight,
    outlineVariant = OutlineVariantLight,
    inverseSurface = Color(0xFF2B3644),
    inverseOnSurface = Color(0xFFF0F4F8),
    inversePrimary = BrandBlueLight,
)

private val DarkColors = darkColorScheme(
    primary = BrandBlueLight,
    onPrimary = BrandNavyDark,
    primaryContainer = BrandNavyContainerDark,
    onPrimaryContainer = BrandSky,
    secondary = Color(0xFFF6C177),
    onSecondary = Color(0xFF3A2500),
    secondaryContainer = Color(0xFF5C3D00),
    onSecondaryContainer = BrandAmberContainer,
    error = Color(0xFFFCA5A5),
    onError = Color(0xFF5F1313),
    errorContainer = Color(0xFF7F1D1D),
    onErrorContainer = NegativeRedContainer,
    background = BackgroundDark,
    onBackground = OnSurfaceDark,
    surface = SurfaceDark,
    onSurface = OnSurfaceDark,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = OnSurfaceVariantDark,
    outline = OutlineDark,
    outlineVariant = OutlineVariantDark,
    inverseSurface = OnSurfaceDark,
    inverseOnSurface = SurfaceDark,
    inversePrimary = BrandNavy,
)

/** 운전자가 야외에서도 읽기 쉽도록 기본 Material3보다 조금 큰 글자 크기를 사용합니다. */
val AppTypography = Typography(
    headlineSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 32.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 30.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 26.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 17.sp,
        lineHeight = 25.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 21.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
)

@Composable
fun VehicleLogTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = AppTypography,
        content = content,
    )
}
