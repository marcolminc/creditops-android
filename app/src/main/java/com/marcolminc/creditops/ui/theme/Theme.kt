package com.marcolminc.creditops.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.marcolminc.creditops.*

private val DarkColorScheme = darkColorScheme(
    primary = PrimaryTealDark, // #4DB6AC - Active
    onPrimary = Color(0xFF003731),
    primaryContainer = Color(0xFF005047),
    onPrimaryContainer = Color(0xFF6FF3E3),
    
    secondary = DarkSuccess, // #81C784 - Completed
    onSecondary = Color(0xFF00390E),
    
    tertiary = DarkInfo, // #64B5F6 - Info/System
    onTertiary = Color(0xFF003258),
    
    error = DarkError, // #E57373 - Overdue
    onError = Color(0xFF690005),
    
    background = Color(0xFF191C1B),
    onBackground = Color(0xFFE1E3E0),
    
    surface = Color(0xFF191C1B),
    onSurface = Color(0xFFE1E3E0),
    surfaceVariant = Color(0xFF3F4946),
    onSurfaceVariant = Color(0xFFBFC9C5),
    
    outline = Color(0xFF89938F)
)

private val LightColorScheme = lightColorScheme(
    primary = PrimaryTeal, // #00695C - Active
    onPrimary = Color.White,
    primaryContainer = Color(0xFF6FF3E3),
    onPrimaryContainer = Color(0xFF00201B),
    
    secondary = LightSuccess, // #2E7D32 - Completed
    onSecondary = Color.White,
    
    tertiary = LightInfo, // #1565C0 - Info/System
    onTertiary = Color.White,
    
    error = LightError, // #C62828 - Overdue
    onError = Color.White,
    
    background = Color(0xFFF8FAF9),
    onBackground = Color(0xFF191C1B),
    
    surface = Color(0xFFF8FAF9),
    onSurface = Color(0xFF191C1B),
    surfaceVariant = Color(0xFFDBE5E1),
    onSurfaceVariant = Color(0xFF3F4946),
    
    outline = Color(0xFF6F7976)
)

@Composable
fun NeumorphTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val view = LocalView.current
    if (!view.isInEditMode) {
        androidx.compose.runtime.SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = Color.Transparent.toArgb()
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}

private fun Color.toArgb(): Int = (this.value shr 32).toInt()
