package de.teutonstudio.zentralbank.schnittstelle.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.patrykandpatrick.vico.compose.common.ProvideVicoTheme
import com.patrykandpatrick.vico.compose.m3.common.rememberM3VicoTheme

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF8DD6BE), onPrimary = Tannengruen,
    primaryContainer = Tafelgruen, onPrimaryContainer = Color(0xFFCEEFE4),
    secondary = Color(0xFFB8CEC0), onSecondary = Tinte,
    secondaryContainer = Color(0xFF364D43), onSecondaryContainer = Color(0xFFE0EDDA),
    tertiary = Gold, onTertiary = Color(0xFF402C07),
    tertiaryContainer = Color(0xFF58421B), onTertiaryContainer = Gold,
    background = Color(0xFF0F1D19), onBackground = Elfenbein,
    surface = Color(0xFF14231F), onSurface = Elfenbein,
    surfaceVariant = Color(0xFF354740), onSurfaceVariant = Color(0xFFCCDAD2),
    surfaceContainerLowest = Color(0xFF101D19), surfaceContainerLow = Color(0xFF1A2B26),
    surfaceContainer = Color(0xFF20342D), surfaceContainerHigh = Color(0xFF283D35),
    surfaceContainerHighest = Color(0xFF31493E),
    outline = Color(0xFF95A89D), outlineVariant = Color(0xFF465A51),
    inverseSurface = Elfenbein, inverseOnSurface = Tinte, inversePrimary = Tafelgruen,
)

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF056452), onPrimary = Color.White,
    primaryContainer = Color(0xFFE1EFE7), onPrimaryContainer = Color(0xFF075643),
    secondary = Color(0xFF465F54), onSecondary = Color.White,
    secondaryContainer = Color(0xFFE0E9DB), onSecondaryContainer = Tinte,
    tertiary = Color(0xFF795119), onTertiary = Color.White,
    tertiaryContainer = Gold, onTertiaryContainer = Color(0xFF412B08),
    background = Color(0xFFF8F6ED), onBackground = Tinte,
    surface = Color(0xFFF8F6ED), onSurface = Tinte,
    surfaceVariant = Color(0xFFE5E9DF), onSurfaceVariant = Color(0xFF495F56),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFFFFDF5),
    surfaceContainer = Color(0xFFF0F0E7), surfaceContainerHigh = Color(0xFFE9EDDF),
    surfaceContainerHighest = Color(0xFFE2E8DA),
    outline = Color(0xFF6D8075), outlineVariant = Color(0xFFD4D9CB),
    inverseSurface = Tannengruen, inverseOnSurface = Elfenbein, inversePrimary = Gold,
)

@Composable
fun CZBTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    // Dynamic color is available on Android 12+
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    CZBOracleRechnerTheme(
        darkTheme = darkTheme,
        dynamicColor = dynamicColor,
        content = content,
    )
}

@Composable
fun CZBOracleRechnerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    // Dynamic color is available on Android 12+
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }

        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    Vollbildmodus()
    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
    ) {
        ProvideVicoTheme(
            theme = rememberM3VicoTheme(
                lineColor = colorScheme.outline,
                textColor = colorScheme.onSurface,
            ),
        ) {
            // Ohne eine Surface bleibt der Activity-Fensterhintergrund sichtbar.
            // Der war bislang immer hell und führte im Dark Mode zu hellem Text
            // auf hellem Untergrund, insbesondere in den WLAN-Aktivitäten.
            Surface(
                color = colorScheme.background,
                contentColor = colorScheme.onBackground,
                content = content,
            )
        }
    }
}
