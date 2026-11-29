package app.myirc.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.myirc.data.AppSettings

private val Dark = darkColorScheme(
    primary = Color(0xFFA5B4FC), onPrimary = Color(0xFF1B1F5E),
    primaryContainer = Color(0xFF3535A8), onPrimaryContainer = Color(0xFFE0E4FF),
    secondary = Color(0xFF7DD3C0), onSecondary = Color(0xFF00382F),
    secondaryContainer = Color(0xFF1F4F47), onSecondaryContainer = Color(0xFFB9F2E4),
    tertiary = Color(0xFFFBBF24), onTertiary = Color(0xFF3D2A00),
    tertiaryContainer = Color(0xFF5A4000), onTertiaryContainer = Color(0xFFFFE08A),
    background = Color(0xFF0E1015), onBackground = Color(0xFFE4E6EE),
    surface = Color(0xFF0E1015), onSurface = Color(0xFFE4E6EE),
    surfaceVariant = Color(0xFF272B36), onSurfaceVariant = Color(0xFFB4B9C8),
    surfaceContainerLowest = Color(0xFF090A0E), surfaceContainerLow = Color(0xFF14171E),
    surfaceContainer = Color(0xFF181B23), surfaceContainerHigh = Color(0xFF1F232C),
    surfaceContainerHighest = Color(0xFF282C37),
    outline = Color(0xFF7A8092), outlineVariant = Color(0xFF2E3340),
    error = Color(0xFFFF8A8A), onError = Color(0xFF4A0000),
)

private val Light = lightColorScheme(
    primary = Color(0xFF4F46E5), onPrimary = Color.White,
    primaryContainer = Color(0xFFE0E4FF), onPrimaryContainer = Color(0xFF14186B),
    secondary = Color(0xFF0F766E), onSecondary = Color.White,
    secondaryContainer = Color(0xFFC9F2E8), onSecondaryContainer = Color(0xFF00201B),
    tertiary = Color(0xFFB45309), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFE9B8), onTertiaryContainer = Color(0xFF3D2A00),
    background = Color(0xFFF7F8FC), onBackground = Color(0xFF14161C),
    surface = Color(0xFFF7F8FC), onSurface = Color(0xFF14161C),
    surfaceVariant = Color(0xFFE3E5EF), onSurfaceVariant = Color(0xFF4A4F5E),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF1F2F8),
    surfaceContainer = Color(0xFFEBEDF5), surfaceContainerHigh = Color(0xFFE5E7F1),
    surfaceContainerHighest = Color(0xFFDFE1EC),
    outline = Color(0xFF787D8D), outlineVariant = Color(0xFFD4D7E3),
)

private fun amoled(base: ColorScheme) = base.copy(
    background = Color.Black, surface = Color.Black,
    surfaceContainerLowest = Color.Black, surfaceContainerLow = Color(0xFF0A0B0E),
    surfaceContainer = Color(0xFF101217), surfaceContainerHigh = Color(0xFF171A20),
    surfaceContainerHighest = Color(0xFF1F222A),
)

private val AppShapes = Shapes(
    small = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
    medium = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
    large = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
)

@Composable
fun isDarkTheme(s: AppSettings): Boolean = when (s.theme) {
    "light" -> false
    "dark", "amoled" -> true
    else -> isSystemInDarkTheme()
}

@Composable
fun MyIrcTheme(settings: AppSettings, content: @Composable () -> Unit) {
    val dark = isDarkTheme(settings)
    val ctx = LocalContext.current
    var scheme = when {
        settings.dynamicColor && Build.VERSION.SDK_INT >= 31 ->
            if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        dark -> Dark
        else -> Light
    }
    if (settings.theme == "amoled") scheme = amoled(scheme)
    MaterialTheme(colorScheme = scheme, shapes = AppShapes, content = content)
}
