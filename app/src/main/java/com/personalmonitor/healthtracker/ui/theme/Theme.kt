package com.personalmonitor.healthtracker.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.personalmonitor.healthtracker.domain.Severity

val BrandRed = Color(0xFFE8543F)
val BrandRedSoft = Color(0xFFFFE4DE)
val InkStrong = Color(0xFF201A18)
val InkMedium = Color(0xFF5C524E)
val InkWeak = Color(0xFF8A7F7A)
val SurfaceWarm = Color(0xFFFFFBFA)
val BackgroundWarm = Color(0xFFF7F2F0)
val DividerWarm = Color(0xFFEFE5E1)
val DarkBrandRed = Color(0xFFFF8A73)
val DarkSurface = Color(0xFF221A17)
val DarkBackground = Color(0xFF17110F)
val DarkOnSurface = Color(0xFFF2E9E5)
val DarkOnSurfaceVariant = Color(0xFFC4B5AF)
val DarkDivider = Color(0xFF3A2F2B)
val SeverityNormal = Color(0xFF2E7D52)
val SeverityAttention = Color(0xFFB7791F)
val SeverityWarning = Color(0xFFD97706)
val SeverityDanger = Color(0xFFC62828)
val DarkSeverityNormal = Color(0xFF6BD08F)
val DarkSeverityAttention = Color(0xFFE8B44A)
val DarkSeverityWarning = Color(0xFFF0A93A)
val DarkSeverityDanger = Color(0xFFFF8A80)

@Composable
fun severityColor(severity: Severity): Color {
    val dark = isSystemInDarkTheme()
    return when (severity) {
        Severity.NORMAL -> if (dark) DarkSeverityNormal else SeverityNormal
        Severity.ATTENTION -> if (dark) DarkSeverityAttention else SeverityAttention
        Severity.WARNING -> if (dark) DarkSeverityWarning else SeverityWarning
        Severity.DANGER -> if (dark) DarkSeverityDanger else SeverityDanger
    }
}

fun severityColorStatic(severity: Severity): Color =
    when (severity) {
        Severity.NORMAL -> SeverityNormal
        Severity.ATTENTION -> SeverityAttention
        Severity.WARNING -> SeverityWarning
        Severity.DANGER -> SeverityDanger
    }

private val AppColorScheme: ColorScheme =
    lightColorScheme(
        primary = BrandRed,
        onPrimary = Color.White,
        primaryContainer = BrandRedSoft,
        onPrimaryContainer = Color(0xFF5C160B),
        secondary = Color(0xFF5C524E),
        onSecondary = Color.White,
        secondaryContainer = BrandRedSoft,
        onSecondaryContainer = Color(0xFF5C160B),
        background = BackgroundWarm,
        onBackground = InkStrong,
        surface = SurfaceWarm,
        onSurface = InkStrong,
        surfaceVariant = Color(0xFFF2EBE8),
        onSurfaceVariant = InkMedium,
        error = SeverityDanger,
        outline = Color(0xFFC9BCB6),
        outlineVariant = DividerWarm,
    )

private val AppDarkColorScheme: ColorScheme =
    darkColorScheme(
        primary = DarkBrandRed,
        onPrimary = Color(0xFF3B0A02),
        primaryContainer = Color(0xFF5C1A10),
        onPrimaryContainer = Color(0xFFFFDAD3),
        secondary = DarkOnSurfaceVariant,
        onSecondary = Color(0xFF221A17),
        secondaryContainer = Color(0xFF4A2018),
        onSecondaryContainer = Color(0xFFFFDAD3),
        background = DarkBackground,
        onBackground = DarkOnSurface,
        surface = DarkSurface,
        onSurface = DarkOnSurface,
        surfaceVariant = Color(0xFF2E2522),
        onSurfaceVariant = DarkOnSurfaceVariant,
        error = DarkSeverityDanger,
        outline = Color(0xFF5C524E),
        outlineVariant = DarkDivider,
    )

private val AppShapes: Shapes =
    Shapes(
        RoundedCornerShape(8.dp),
        RoundedCornerShape(10.dp),
        RoundedCornerShape(16.dp),
        RoundedCornerShape(22.dp),
        RoundedCornerShape(28.dp),
    )

@Composable
fun PersonalMonitorTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) AppDarkColorScheme else AppColorScheme,
        shapes = AppShapes,
        content = content,
    )
}
