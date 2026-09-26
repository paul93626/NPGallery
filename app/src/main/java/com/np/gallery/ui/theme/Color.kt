package com.np.gallery.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

// 시드 그린 (#76B900) & 머티리얼 3 컬러 토큰 정의
val SeedGreen = Color(0xFF76B900)
val DarkGreen = Color(0xFF436B00)
val LightGreenContainer = Color(0xFFC8F079)
val DarkGreenContainer = Color(0xFF2E4C00)

// 1. 라이트 테마 (밝고 화사한 머티리얼 3)
val LightColorScheme = lightColorScheme(
    primary = DarkGreen,
    onPrimary = Color.White,
    primaryContainer = LightGreenContainer,
    onPrimaryContainer = Color(0xFF101F00),
    secondary = Color(0xFF576249),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDBE7C8),
    onSecondaryContainer = Color(0xFF151E0B),
    tertiary = Color(0xFF386663),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFBCECE7),
    onTertiaryContainer = Color(0xFF00201E),
    background = Color(0xFFF9FAEF),
    onBackground = Color(0xFF1A1C16),
    surface = Color(0xFFF9FAEF),
    onSurface = Color(0xFF1A1C16),
    surfaceVariant = Color(0xFFE1E4D5),
    onSurfaceVariant = Color(0xFF44483E),
    surfaceContainer = Color(0xFFF0F1E6),
    surfaceContainerHigh = Color(0xFFEBECE1),
    surfaceContainerHighest = Color(0xFFE5E6DC),
    outline = Color(0xFF75796C),
    outlineVariant = Color(0xFFC5C8BA),
    error = Color(0xFFBA1A1A),
    onError = Color.White
)

// 2. 다크 테마 (세련된 다크 차콜 / 슬레이트 머티리얼 3)
val DarkColorScheme = darkColorScheme(
    primary = Color(0xFFADCE60),
    onPrimary = Color(0xFF203600),
    primaryContainer = Color(0xFF324D00),
    onPrimaryContainer = Color(0xFFC8F079),
    secondary = Color(0xFFBFCBAD),
    onSecondary = Color(0xFF2A331E),
    secondaryContainer = Color(0xFF404A33),
    onSecondaryContainer = Color(0xFFDBE7C8),
    tertiary = Color(0xFFA0D0CB),
    onTertiary = Color(0xFF003735),
    tertiaryContainer = Color(0xFF1F4E4C),
    onTertiaryContainer = Color(0xFFBCECE7),
    background = Color(0xFF12140E),
    onBackground = Color(0xFFE2E3D8),
    surface = Color(0xFF12140E),
    onSurface = Color(0xFFE2E3D8),
    surfaceVariant = Color(0xFF44483E),
    onSurfaceVariant = Color(0xFFC5C8BA),
    surfaceContainer = Color(0xFF1A1D15),
    surfaceContainerHigh = Color(0xFF25271F),
    surfaceContainerHighest = Color(0xFF2F3229),
    outline = Color(0xFF8F9285),
    outlineVariant = Color(0xFF44483E),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005)
)

// 3. AMOLED 퓨어 블랙 테마 (QuickPic 감성의 완벽한 #000000 블랙 & 전력 절감 극대화)
val AmoledColorScheme = darkColorScheme(
    primary = Color(0xFFADCE60),
    onPrimary = Color(0xFF182800),
    primaryContainer = Color(0xFF2E4400),
    onPrimaryContainer = Color(0xFFC8F079),
    secondary = Color(0xFFBFCBAD),
    onSecondary = Color(0xFF222B16),
    secondaryContainer = Color(0xFF333B27),
    onSecondaryContainer = Color(0xFFDBE7C8),
    tertiary = Color(0xFFA0D0CB),
    onTertiary = Color(0xFF002E2D),
    tertiaryContainer = Color(0xFF163C3A),
    onTertiaryContainer = Color(0xFFBCECE7),
    background = Color(0xFF000000),      // Pure Pitch Black
    onBackground = Color(0xFFEDEDED),
    surface = Color(0xFF000000),         // Pure Pitch Black
    onSurface = Color(0xFFEDEDED),
    surfaceVariant = Color(0xFF141414),  // 미세한 서피스 분리용 다크 그레이
    onSurfaceVariant = Color(0xFFB8B8B8),
    surfaceContainer = Color(0xFF000000),
    surfaceContainerHigh = Color(0xFF101010),
    surfaceContainerHighest = Color(0xFF181818),
    outline = Color(0xFF3A3A3A),
    outlineVariant = Color(0xFF242424),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005)
)
