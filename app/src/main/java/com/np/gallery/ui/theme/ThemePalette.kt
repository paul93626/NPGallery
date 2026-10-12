package com.np.gallery.ui.theme

import androidx.annotation.StringRes
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import com.np.gallery.R

/**
 * 최신 디자인 트렌드 기반 10종 테마 팔레트
 */
enum class ThemePalette(
    val id: String,
    @StringRes val titleRes: Int,
    @StringRes val subtitleRes: Int,
    val isLightOnly: Boolean = false,
    val isDarkOnly: Boolean = false,
    val previewPrimary: Color,
    val previewSecondary: Color,
    val previewBackground: Color
) {
    // 0. 시스템 색상 (Android 12+ Material You 동적 색상, 미만 버전은 포레스트 세이지로 대체)
    SYSTEM_DYNAMIC(
        id = "system_dynamic",
        titleRes = R.string.settings_palette_system_dynamic_title,
        subtitleRes = R.string.settings_palette_system_dynamic_subtitle,
        previewPrimary = Color(0xFF6750A4),
        previewSecondary = Color(0xFF625B71),
        previewBackground = Color(0xFFFFFBFE)
    ),

    // 1. 클래식 화이트 (애플 / 미니멀 라이트)
    CLASSIC_WHITE(
        id = "classic_white",
        titleRes = R.string.settings_palette_classic_white_title,
        subtitleRes = R.string.settings_palette_classic_white_subtitle,
        isLightOnly = true,
        previewPrimary = Color(0xFF2563EB),
        previewSecondary = Color(0xFF64748B),
        previewBackground = Color(0xFFFFFFFF)
    ),

    // 2. 미드나잇 다크 (슬레이트 차콜)
    MIDNIGHT_DARK(
        id = "midnight_dark",
        titleRes = R.string.settings_palette_midnight_dark_title,
        subtitleRes = R.string.settings_palette_midnight_dark_subtitle,
        isDarkOnly = true,
        previewPrimary = Color(0xFF60A5FA),
        previewSecondary = Color(0xFF94A3B8),
        previewBackground = Color(0xFF0F172A)
    ),

    // 3. AMOLED 퓨어 블랙 (OLED #000000 리얼 블랙)
    AMOLED_BLACK(
        id = "amoled_black",
        titleRes = R.string.settings_palette_amoled_black_title,
        subtitleRes = R.string.settings_palette_amoled_black_subtitle,
        isDarkOnly = true,
        previewPrimary = Color(0xFFADCE60),
        previewSecondary = Color(0xFFC8F079),
        previewBackground = Color(0xFF000000)
    ),

    // 4. 포레스트 세이지 (앱 시그니처 내추럴 그린)
    FOREST_SAGE(
        id = "forest_sage",
        titleRes = R.string.settings_palette_forest_sage_title,
        subtitleRes = R.string.settings_palette_forest_sage_subtitle,
        previewPrimary = Color(0xFF76B900),
        previewSecondary = Color(0xFF436B00),
        previewBackground = Color(0xFFF9FAEF)
    ),

    // 5. 오션 코발트 (모던 테크 블루)
    OCEAN_COBALT(
        id = "ocean_cobalt",
        titleRes = R.string.settings_palette_ocean_cobalt_title,
        subtitleRes = R.string.settings_palette_ocean_cobalt_subtitle,
        previewPrimary = Color(0xFF2563EB),
        previewSecondary = Color(0xFF38BDF8),
        previewBackground = Color(0xFFF0F7FF)
    ),

    // 6. 로즈 선셋 (코랄 & 로즈 핑크)
    ROSE_SUNSET(
        id = "rose_sunset",
        titleRes = R.string.settings_palette_rose_sunset_title,
        subtitleRes = R.string.settings_palette_rose_sunset_subtitle,
        previewPrimary = Color(0xFFE11D48),
        previewSecondary = Color(0xFFFB7185),
        previewBackground = Color(0xFFFFF1F2)
    ),

    // 7. 모던 라벤더 (트렌디 바이올렛)
    MODERN_LAVENDER(
        id = "modern_lavender",
        titleRes = R.string.settings_palette_modern_lavender_title,
        subtitleRes = R.string.settings_palette_modern_lavender_subtitle,
        previewPrimary = Color(0xFF7C3AED),
        previewSecondary = Color(0xFFA78BFA),
        previewBackground = Color(0xFFF7F5FF)
    ),

    // 8. 웜 라떼 & 베이지 (어시 웜 미니멀리즘)
    WARM_LATTE(
        id = "warm_latte",
        titleRes = R.string.settings_palette_warm_latte_title,
        subtitleRes = R.string.settings_palette_warm_latte_subtitle,
        previewPrimary = Color(0xFF92400E),
        previewSecondary = Color(0xFFD97706),
        previewBackground = Color(0xFFFAF7F2)
    ),

    // 9. 티타늄 슬레이트 (인더스트리얼 모노톤)
    TITANIUM_SLATE(
        id = "titanium_slate",
        titleRes = R.string.settings_palette_titanium_slate_title,
        subtitleRes = R.string.settings_palette_titanium_slate_subtitle,
        previewPrimary = Color(0xFF475569),
        previewSecondary = Color(0xFF9CA3AF),
        previewBackground = Color(0xFFF8FAFC)
    ),

    // 10. 선샤인 앰버 (비비드 탠저린 오렌지 & 골드)
    SUNSHINE_AMBER(
        id = "sunshine_amber",
        titleRes = R.string.settings_palette_sunshine_amber_title,
        subtitleRes = R.string.settings_palette_sunshine_amber_subtitle,
        previewPrimary = Color(0xFFEA580C),
        previewSecondary = Color(0xFFF59E0B),
        previewBackground = Color(0xFFFFFBF5)
    );

    fun getColorScheme(isDark: Boolean, isAmoled: Boolean): ColorScheme {
        return when (this) {
            CLASSIC_WHITE -> classicWhiteLightScheme
            MIDNIGHT_DARK -> midnightDarkScheme
            AMOLED_BLACK -> amoledBlackScheme
            SYSTEM_DYNAMIC, FOREST_SAGE -> {
                if (isDark) {
                    if (isAmoled) toAmoled(forestDarkScheme) else forestDarkScheme
                } else {
                    forestLightScheme
                }
            }
            OCEAN_COBALT -> {
                if (isDark) {
                    if (isAmoled) toAmoled(oceanDarkScheme) else oceanDarkScheme
                } else {
                    oceanLightScheme
                }
            }
            ROSE_SUNSET -> {
                if (isDark) {
                    if (isAmoled) toAmoled(roseDarkScheme) else roseDarkScheme
                } else {
                    roseLightScheme
                }
            }
            MODERN_LAVENDER -> {
                if (isDark) {
                    if (isAmoled) toAmoled(lavenderDarkScheme) else lavenderDarkScheme
                } else {
                    lavenderLightScheme
                }
            }
            WARM_LATTE -> {
                if (isDark) {
                    if (isAmoled) toAmoled(latteDarkScheme) else latteDarkScheme
                } else {
                    latteLightScheme
                }
            }
            TITANIUM_SLATE -> {
                if (isDark) {
                    if (isAmoled) toAmoled(titaniumDarkScheme) else titaniumDarkScheme
                } else {
                    titaniumLightScheme
                }
            }
            SUNSHINE_AMBER -> {
                if (isDark) {
                    if (isAmoled) toAmoled(amberDarkScheme) else amberDarkScheme
                } else {
                    amberLightScheme
                }
            }
        }
    }

    companion object {
        fun fromId(id: String?): ThemePalette {
            return values().firstOrNull { it.id == id } ?: FOREST_SAGE
        }
    }
}

// AMOLED 퓨어 블랙 변환 헬퍼 (배경 및 서피스를 완전 칠흑 #000000으로 교체)
internal fun toAmoled(base: ColorScheme): ColorScheme {
    return base.copy(
        background = Color.Black,
        surface = Color.Black,
        surfaceContainer = Color.Black,
        surfaceContainerHigh = Color(0xFF101010),
        surfaceContainerHighest = Color(0xFF181818),
        surfaceVariant = Color(0xFF141414),
        outline = Color(0xFF3A3A3A),
        outlineVariant = Color(0xFF242424)
    )
}

// --- 1. 클래식 화이트 ---
private val classicWhiteLightScheme = lightColorScheme(
    primary = Color(0xFF2563EB),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDBEAFE),
    onPrimaryContainer = Color(0xFF1E3A8A),
    secondary = Color(0xFF475569),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE2E8F0),
    onSecondaryContainer = Color(0xFF0F172A),
    background = Color(0xFFFFFFFF),
    onBackground = Color(0xFF0F172A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFF1F5F9),
    onSurfaceVariant = Color(0xFF475569),
    surfaceContainer = Color(0xFFF8FAFC),
    surfaceContainerHigh = Color(0xFFF1F5F9),
    surfaceContainerHighest = Color(0xFFE2E8F0),
    outline = Color(0xFFCBD5E1),
    outlineVariant = Color(0xFFE2E8F0)
)

// --- 2. 미드나잇 다크 ---
private val midnightDarkScheme = darkColorScheme(
    primary = Color(0xFF60A5FA),
    onPrimary = Color(0xFF0F172A),
    primaryContainer = Color(0xFF1E3A8A),
    onPrimaryContainer = Color(0xFFDBEAFE),
    secondary = Color(0xFF94A3B8),
    onSecondary = Color(0xFF0F172A),
    secondaryContainer = Color(0xFF334155),
    onSecondaryContainer = Color(0xFFF1F5F9),
    background = Color(0xFF0F172A),
    onBackground = Color(0xFFF8FAFC),
    surface = Color(0xFF0F172A),
    onSurface = Color(0xFFF8FAFC),
    surfaceVariant = Color(0xFF1E293B),
    onSurfaceVariant = Color(0xFFCBD5E1),
    surfaceContainer = Color(0xFF1E293B),
    surfaceContainerHigh = Color(0xFF273549),
    surfaceContainerHighest = Color(0xFF334155),
    outline = Color(0xFF475569),
    outlineVariant = Color(0xFF334155)
)

// --- 3. AMOLED 퓨어 블랙 ---
private val amoledBlackScheme = darkColorScheme(
    primary = Color(0xFFADCE60),
    onPrimary = Color(0xFF182800),
    primaryContainer = Color(0xFF2E4400),
    onPrimaryContainer = Color(0xFFC8F079),
    secondary = Color(0xFFBFCBAD),
    onSecondary = Color(0xFF222B16),
    secondaryContainer = Color(0xFF333B27),
    onSecondaryContainer = Color(0xFFDBE7C8),
    background = Color(0xFF000000),
    onBackground = Color(0xFFEDEDED),
    surface = Color(0xFF000000),
    onSurface = Color(0xFFEDEDED),
    surfaceVariant = Color(0xFF141414),
    onSurfaceVariant = Color(0xFFB8B8B8),
    surfaceContainer = Color(0xFF000000),
    surfaceContainerHigh = Color(0xFF101010),
    surfaceContainerHighest = Color(0xFF181818),
    outline = Color(0xFF3A3A3A),
    outlineVariant = Color(0xFF242424)
)

// --- 4. 포레스트 세이지 ---
private val forestLightScheme = LightColorScheme
private val forestDarkScheme = DarkColorScheme

// --- 5. 오션 코발트 ---
private val oceanLightScheme = lightColorScheme(
    primary = Color(0xFF1D4ED8),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDBEAFE),
    onPrimaryContainer = Color(0xFF1E3A8A),
    secondary = Color(0xFF0284C7),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE0F2FE),
    onSecondaryContainer = Color(0xFF0C4A6E),
    background = Color(0xFFF0F7FF),
    onBackground = Color(0xFF0F172A),
    surface = Color(0xFFF0F7FF),
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFE2E8F0),
    onSurfaceVariant = Color(0xFF475569),
    surfaceContainer = Color(0xFFE8F1FC),
    surfaceContainerHigh = Color(0xFFE0ECFA),
    surfaceContainerHighest = Color(0xFFD6E4F7),
    outline = Color(0xFF94A3B8),
    outlineVariant = Color(0xFFCBD5E1)
)

private val oceanDarkScheme = darkColorScheme(
    primary = Color(0xFF93C5FD),
    onPrimary = Color(0xFF0F172A),
    primaryContainer = Color(0xFF1E40AF),
    onPrimaryContainer = Color(0xFFDBEAFE),
    secondary = Color(0xFF38BDF8),
    onSecondary = Color(0xFF0C4A6E),
    secondaryContainer = Color(0xFF075985),
    onSecondaryContainer = Color(0xFFE0F2FE),
    background = Color(0xFF0B1329),
    onBackground = Color(0xFFF0F7FF),
    surface = Color(0xFF0B1329),
    onSurface = Color(0xFFF0F7FF),
    surfaceVariant = Color(0xFF172545),
    onSurfaceVariant = Color(0xFF94A3B8),
    surfaceContainer = Color(0xFF121D3B),
    surfaceContainerHigh = Color(0xFF1A274D),
    surfaceContainerHighest = Color(0xFF223260),
    outline = Color(0xFF475569),
    outlineVariant = Color(0xFF1E293B)
)

// --- 6. 로즈 선셋 ---
private val roseLightScheme = lightColorScheme(
    primary = Color(0xFFBE185D),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE4E6),
    onPrimaryContainer = Color(0xFF881337),
    secondary = Color(0xFFFB7185),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFF1F2),
    onSecondaryContainer = Color(0xFF9F1239),
    background = Color(0xFFFFF5F5),
    onBackground = Color(0xFF2B0B13),
    surface = Color(0xFFFFF5F5),
    onSurface = Color(0xFF2B0B13),
    surfaceVariant = Color(0xFFFCE7F3),
    onSurfaceVariant = Color(0xFF701A75),
    surfaceContainer = Color(0xFFFEECEE),
    surfaceContainerHigh = Color(0xFFFCE3E6),
    surfaceContainerHighest = Color(0xFFFAD7DC),
    outline = Color(0xFFF43F5E),
    outlineVariant = Color(0xFFFECDD3)
)

private val roseDarkScheme = darkColorScheme(
    primary = Color(0xFFFDA4AF),
    onPrimary = Color(0xFF4C0519),
    primaryContainer = Color(0xFF881337),
    onPrimaryContainer = Color(0xFFFFE4E6),
    secondary = Color(0xFFF43F5E),
    onSecondary = Color(0xFF4C0519),
    secondaryContainer = Color(0xFF9F1239),
    onSecondaryContainer = Color(0xFFFFF1F2),
    background = Color(0xFF1C0A10),
    onBackground = Color(0xFFFFF1F2),
    surface = Color(0xFF1C0A10),
    onSurface = Color(0xFFFFF1F2),
    surfaceVariant = Color(0xFF33141E),
    onSurfaceVariant = Color(0xFFFDA4AF),
    surfaceContainer = Color(0xFF270F17),
    surfaceContainerHigh = Color(0xFF331520),
    surfaceContainerHighest = Color(0xFF401C29),
    outline = Color(0xFF9F1239),
    outlineVariant = Color(0xFF4C0519)
)

// --- 7. 모던 라벤더 ---
private val lavenderLightScheme = lightColorScheme(
    primary = Color(0xFF7C3AED),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEDE9FE),
    onPrimaryContainer = Color(0xFF4C1D95),
    secondary = Color(0xFF8B5CF6),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF5F3FF),
    onSecondaryContainer = Color(0xFF5B21B6),
    background = Color(0xFFF8F6FF),
    onBackground = Color(0xFF1E1035),
    surface = Color(0xFFF8F6FF),
    onSurface = Color(0xFF1E1035),
    surfaceVariant = Color(0xFFE9E5F8),
    onSurfaceVariant = Color(0xFF5B21B6),
    surfaceContainer = Color(0xFFF1EEFC),
    surfaceContainerHigh = Color(0xFFEAE5F9),
    surfaceContainerHighest = Color(0xFFE1DAF5),
    outline = Color(0xFFA78BFA),
    outlineVariant = Color(0xFFDDD6FE)
)

private val lavenderDarkScheme = darkColorScheme(
    primary = Color(0xFFC4B5FD),
    onPrimary = Color(0xFF2E1065),
    primaryContainer = Color(0xFF5B21B6),
    onPrimaryContainer = Color(0xFFEDE9FE),
    secondary = Color(0xFFA78BFA),
    onSecondary = Color(0xFF2E1065),
    secondaryContainer = Color(0xFF6D28D9),
    onSecondaryContainer = Color(0xFFF5F3FF),
    background = Color(0xFF130D24),
    onBackground = Color(0xFFF5F3FF),
    surface = Color(0xFF130D24),
    onSurface = Color(0xFFF5F3FF),
    surfaceVariant = Color(0xFF231A3D),
    onSurfaceVariant = Color(0xFFC4B5FD),
    surfaceContainer = Color(0xFF1C1333),
    surfaceContainerHigh = Color(0xFF251A42),
    surfaceContainerHighest = Color(0xFF2E2152),
    outline = Color(0xFF7C3AED),
    outlineVariant = Color(0xFF4C1D95)
)

// --- 8. 웜 라떼 & 베이지 ---
private val latteLightScheme = lightColorScheme(
    primary = Color(0xFF92400E),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFEF3C7),
    onPrimaryContainer = Color(0xFF451A03),
    secondary = Color(0xFFD97706),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFFBEB),
    onSecondaryContainer = Color(0xFF78350F),
    background = Color(0xFFFAF7F2),
    onBackground = Color(0xFF271A0C),
    surface = Color(0xFFFAF7F2),
    onSurface = Color(0xFF271A0C),
    surfaceVariant = Color(0xFFEFE8DD),
    onSurfaceVariant = Color(0xFF78350F),
    surfaceContainer = Color(0xFFF3ECE0),
    surfaceContainerHigh = Color(0xFFECE4D6),
    surfaceContainerHighest = Color(0xFFE3D9C8),
    outline = Color(0xFFB45309),
    outlineVariant = Color(0xFFFDE68A)
)

private val latteDarkScheme = darkColorScheme(
    primary = Color(0xFFFDE68A),
    onPrimary = Color(0xFF451A03),
    primaryContainer = Color(0xFF78350F),
    onPrimaryContainer = Color(0xFFFEF3C7),
    secondary = Color(0xFFF59E0B),
    onSecondary = Color(0xFF451A03),
    secondaryContainer = Color(0xFF92400E),
    onSecondaryContainer = Color(0xFFFFFBEB),
    background = Color(0xFF1C150C),
    onBackground = Color(0xFFFFFBEB),
    surface = Color(0xFF1C150C),
    onSurface = Color(0xFFFFFBEB),
    surfaceVariant = Color(0xFF2E2215),
    onSurfaceVariant = Color(0xFFFDE68A),
    surfaceContainer = Color(0xFF251C11),
    surfaceContainerHigh = Color(0xFF312518),
    surfaceContainerHighest = Color(0xFF3D2F1F),
    outline = Color(0xFFD97706),
    outlineVariant = Color(0xFF78350F)
)

// --- 9. 티타늄 슬레이트 ---
private val titaniumLightScheme = lightColorScheme(
    primary = Color(0xFF475569),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE2E8F0),
    onPrimaryContainer = Color(0xFF0F172A),
    secondary = Color(0xFF64748B),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF1F5F9),
    onSecondaryContainer = Color(0xFF1E293B),
    background = Color(0xFFF8FAFC),
    onBackground = Color(0xFF0F172A),
    surface = Color(0xFFF8FAFC),
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFE2E8F0),
    onSurfaceVariant = Color(0xFF475569),
    surfaceContainer = Color(0xFFF1F5F9),
    surfaceContainerHigh = Color(0xFFE9EEF4),
    surfaceContainerHighest = Color(0xFFDFE5ED),
    outline = Color(0xFF94A3B8),
    outlineVariant = Color(0xFFCBD5E1)
)

private val titaniumDarkScheme = darkColorScheme(
    primary = Color(0xFFCBD5E1),
    onPrimary = Color(0xFF0F172A),
    primaryContainer = Color(0xFF334155),
    onPrimaryContainer = Color(0xFFF8FAFC),
    secondary = Color(0xFF94A3B8),
    onSecondary = Color(0xFF0F172A),
    secondaryContainer = Color(0xFF475569),
    onSecondaryContainer = Color(0xFFF1F5F9),
    background = Color(0xFF111827),
    onBackground = Color(0xFFF8FAFC),
    surface = Color(0xFF111827),
    onSurface = Color(0xFFF8FAFC),
    surfaceVariant = Color(0xFF1F2937),
    onSurfaceVariant = Color(0xFFCBD5E1),
    surfaceContainer = Color(0xFF1A2234),
    surfaceContainerHigh = Color(0xFF232D42),
    surfaceContainerHighest = Color(0xFF2C3952),
    outline = Color(0xFF64748B),
    outlineVariant = Color(0xFF374151)
)

// --- 10. 선샤인 앰버 ---
private val amberLightScheme = lightColorScheme(
    primary = Color(0xFFEA580C),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFEDD5),
    onPrimaryContainer = Color(0xFF7C2D12),
    secondary = Color(0xFFF59E0B),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFFBEB),
    onSecondaryContainer = Color(0xFF9A3412),
    background = Color(0xFFFFFBF5),
    onBackground = Color(0xFF2A1205),
    surface = Color(0xFFFFFBF5),
    onSurface = Color(0xFF2A1205),
    surfaceVariant = Color(0xFFFCE7D6),
    onSurfaceVariant = Color(0xFF9A3412),
    surfaceContainer = Color(0xFFFDF0E2),
    surfaceContainerHigh = Color(0xFFF9E6D4),
    surfaceContainerHighest = Color(0xFFF5DCC4),
    outline = Color(0xFFFB923C),
    outlineVariant = Color(0xFFFED7AA)
)

private val amberDarkScheme = darkColorScheme(
    primary = Color(0xFFFED7AA),
    onPrimary = Color(0xFF431407),
    primaryContainer = Color(0xFF9A3412),
    onPrimaryContainer = Color(0xFFFFEDD5),
    secondary = Color(0xFFFB923C),
    onSecondary = Color(0xFF431407),
    secondaryContainer = Color(0xFFC2410C),
    onSecondaryContainer = Color(0xFFFFFBEB),
    background = Color(0xFF1F0E04),
    onBackground = Color(0xFFFFFBF5),
    surface = Color(0xFF1F0E04),
    onSurface = Color(0xFFFFFBF5),
    surfaceVariant = Color(0xFF35190A),
    onSurfaceVariant = Color(0xFFFED7AA),
    surfaceContainer = Color(0xFF281307),
    surfaceContainerHigh = Color(0xFF341A0B),
    surfaceContainerHighest = Color(0xFF41220F),
    outline = Color(0xFFEA580C),
    outlineVariant = Color(0xFF7C2D12)
)
