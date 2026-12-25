package com.imate.recite.core.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val light = lightColorScheme(
    primary = Color(0xFF4F46E5), onPrimary = Color.White,
    primaryContainer = Color(0xFFEEF2FF), onPrimaryContainer = Color(0xFF3730A3),
    secondary = Color(0xFF475569), onSecondary = Color.White,
    secondaryContainer = Color(0xFFF1F5F9), onSecondaryContainer = Color(0xFF334155),
    tertiary = Color(0xFF92400E), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFF4DE), onTertiaryContainer = Color(0xFF78350F),
    background = Color(0xFFF8FAFC), onBackground = Color(0xFF1E293B),
    surface = Color.White, onSurface = Color(0xFF1E293B),
    surfaceVariant = Color(0xFFF1F5F9), onSurfaceVariant = Color(0xFF64748B),
    surfaceDim = Color(0xFFE2E8F0), surfaceBright = Color.White,
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF8FAFC),
    surfaceContainer = Color(0xFFF1F5F9), surfaceContainerHigh = Color(0xFFEBF0F6),
    surfaceContainerHighest = Color(0xFFE2E8F0),
    outline = Color(0xFF7C8DA4), outlineVariant = Color(0xFFE2E8F0),
    error = Color(0xFFB91C1C), onError = Color.White,
    errorContainer = Color(0xFFFEE2E2), onErrorContainer = Color(0xFF991B1B),
    inverseSurface = Color(0xFF1E293B), inverseOnSurface = Color(0xFFF8FAFC),
    inversePrimary = Color(0xFFBFC5FF)
)

private val dark = darkColorScheme(
    primary = Color(0xFFADB5FF), onPrimary = Color(0xFF241B7A),
    primaryContainer = Color(0xFF25275A), onPrimaryContainer = Color(0xFFDDE1FF),
    secondary = Color(0xFFBAC7DC), onSecondary = Color(0xFF233147),
    secondaryContainer = Color(0xFF28354B), onSecondaryContainer = Color(0xFFDDE6F4),
    tertiary = Color(0xFFF9CA83), onTertiary = Color(0xFF431D00),
    tertiaryContainer = Color(0xFF3C2A16), onTertiaryContainer = Color(0xFFFFDDB2),
    background = Color(0xFF0F172A), onBackground = Color(0xFFE8EEF8),
    surface = Color(0xFF182235), onSurface = Color(0xFFE8EEF8),
    surfaceVariant = Color(0xFF233147), onSurfaceVariant = Color(0xFFABBAD0),
    surfaceDim = Color(0xFF0F172A), surfaceBright = Color(0xFF2C3950),
    surfaceContainerLowest = Color(0xFF0B1220), surfaceContainerLow = Color(0xFF141E30),
    surfaceContainer = Color(0xFF1C283D), surfaceContainerHigh = Color(0xFF233147),
    surfaceContainerHighest = Color(0xFF2A3950),
    outline = Color(0xFF899BB5), outlineVariant = Color(0xFF33435A),
    error = Color(0xFFFCA5A5), onError = Color(0xFF650909),
    errorContainer = Color(0xFF461D27), onErrorContainer = Color(0xFFFECACA),
    inverseSurface = Color(0xFFE8EEF8), inverseOnSurface = Color(0xFF172135),
    inversePrimary = Color(0xFF4F46E5)
)

private fun type(size: Int, line: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontSize = size.sp, lineHeight = line.sp, fontWeight = weight)

private val typography = Typography(
    displaySmall = type(40, 48, FontWeight.Bold),
    headlineMedium = type(28, 38, FontWeight.Bold),
    headlineSmall = type(24, 34, FontWeight.Bold),
    titleLarge = type(21, 30, FontWeight.Bold),
    titleMedium = type(16, 24, FontWeight.SemiBold),
    titleSmall = type(14, 22, FontWeight.SemiBold),
    bodyLarge = type(16, 26), bodyMedium = type(14, 22), bodySmall = type(12, 18),
    labelLarge = type(14, 20, FontWeight.SemiBold),
    labelMedium = type(12, 18, FontWeight.Medium), labelSmall = type(11, 16, FontWeight.Medium)
)

private val shapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp), small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(14.dp), large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(16.dp)
)

@Composable
fun IMateTheme(darkMode: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (darkMode) dark else light, typography = typography, shapes = shapes, content = content)
}

@Composable
fun successColor(): Color = if (MaterialTheme.colorScheme.background == dark.background) Color(0xFF86EFAC) else Color(0xFF166534)

@Composable
fun successFill(): Color = if (MaterialTheme.colorScheme.background == dark.background) Color(0xFF183B32) else Color(0xFFDCFCE7)

@Composable
fun successAccent(): Color = if (MaterialTheme.colorScheme.background == dark.background) Color(0xFF4ADE80) else Color(0xFF16A34A)
