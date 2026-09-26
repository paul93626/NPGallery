package com.np.gallery.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
    AMOLED
}

// 앱 공통 테마 (10종 테마 팔레트 + Light, Dark, AMOLED Pure Black 완벽 지원 + DIY 커스텀 팔레트)
@Composable
fun NPTheme(
    palette: ThemePalette = ThemePalette.FOREST_SAGE,
    customColorScheme: androidx.compose.material3.ColorScheme? = null,
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    darkTheme: Boolean? = null,
    amoledDark: Boolean = false,
    content: @Composable () -> Unit
) {
    val systemInDark = isSystemInDarkTheme()

    // darkTheme / amoledDark 매개변수 우선 적용
    val isDark = when {
        darkTheme != null -> darkTheme
        else -> when (themeMode) {
            ThemeMode.SYSTEM -> systemInDark
            ThemeMode.LIGHT -> false
            ThemeMode.DARK, ThemeMode.AMOLED -> true
        }
    }

    val isAmoled = amoledDark || themeMode == ThemeMode.AMOLED

    // 커스텀 팔레트 우선 적용
    val colorScheme = customColorScheme ?: palette.getColorScheme(isDark = isDark, isAmoled = isAmoled)

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            window.statusBarColor = colorScheme.surface.toArgb()
            window.navigationBarColor = colorScheme.surface.toArgb()
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = !isDark
            insetsController.isAppearanceLightNavigationBars = !isDark
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography(),
        content = content
    )
}
