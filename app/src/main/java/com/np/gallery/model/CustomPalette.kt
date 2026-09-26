package com.np.gallery.model

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/**
 * 사용자 정의(DIY) 팔레트
 * - primaryColorHex: 주요 색상 #RRGGBB
 * - secondaryColorHex: 보조 색상 #RRGGBB
 * - backgroundColorHex: 배경 색상 #RRGGBB
 * - isDark: true이면 다크 기반 ColorScheme 생성
 */
data class CustomPalette(
    val id: String,
    val title: String,
    val primaryColorHex: String,
    val secondaryColorHex: String,
    val backgroundColorHex: String,
    val isDark: Boolean = false
) {
    val previewPrimary: Color get() = parseHexColor(primaryColorHex)
    val previewSecondary: Color get() = parseHexColor(secondaryColorHex)
    val previewBackground: Color get() = parseHexColor(backgroundColorHex)

    fun toColorScheme(): ColorScheme {
        val primary = parseHexColor(primaryColorHex)
        val secondary = parseHexColor(secondaryColorHex)
        val background = parseHexColor(backgroundColorHex)

        // 대비 색상 자동 계산
        val onPrimary = if (luminance(primary) > 0.5f) Color(0xFF1A1A1A) else Color.White
        val onSecondary = if (luminance(secondary) > 0.5f) Color(0xFF1A1A1A) else Color.White
        val onBackground = if (luminance(background) > 0.5f) Color(0xFF1A1A1A) else Color(0xFFEEEEEE)
        val surface = background.copy(red = (background.red * 0.98f).coerceIn(0f, 1f))
        val surfaceVariant = background.copy(
            red = (background.red + if (isDark) 0.07f else -0.05f).coerceIn(0f, 1f),
            green = (background.green + if (isDark) 0.07f else -0.05f).coerceIn(0f, 1f),
            blue = (background.blue + if (isDark) 0.07f else -0.05f).coerceIn(0f, 1f),
        )

        return if (isDark) {
            darkColorScheme(
                primary = primary,
                onPrimary = onPrimary,
                secondary = secondary,
                onSecondary = onSecondary,
                background = background,
                onBackground = onBackground,
                surface = surface,
                onSurface = onBackground,
                surfaceVariant = surfaceVariant,
                onSurfaceVariant = onBackground.copy(alpha = 0.7f),
                primaryContainer = primary.copy(alpha = 0.18f),
                onPrimaryContainer = primary
            )
        } else {
            lightColorScheme(
                primary = primary,
                onPrimary = onPrimary,
                secondary = secondary,
                onSecondary = onSecondary,
                background = background,
                onBackground = onBackground,
                surface = surface,
                onSurface = onBackground,
                surfaceVariant = surfaceVariant,
                onSurfaceVariant = onBackground.copy(alpha = 0.7f),
                primaryContainer = primary.copy(alpha = 0.12f),
                onPrimaryContainer = primary
            )
        }
    }

    companion object {
        fun parseHexColor(hex: String): Color {
            return try {
                val clean = hex.trimStart('#').padStart(6, '0').take(6)
                val r = clean.substring(0, 2).toInt(16) / 255f
                val g = clean.substring(2, 4).toInt(16) / 255f
                val b = clean.substring(4, 6).toInt(16) / 255f
                Color(r, g, b)
            } catch (e: Exception) {
                Color.Gray
            }
        }

        fun luminance(color: Color): Float {
            val r = if (color.red <= 0.04045f) color.red / 12.92f else Math.pow(((color.red + 0.055) / 1.055).toDouble(), 2.4).toFloat()
            val g = if (color.green <= 0.04045f) color.green / 12.92f else Math.pow(((color.green + 0.055) / 1.055).toDouble(), 2.4).toFloat()
            val b = if (color.blue <= 0.04045f) color.blue / 12.92f else Math.pow(((color.blue + 0.055) / 1.055).toDouble(), 2.4).toFloat()
            return 0.2126f * r + 0.7152f * g + 0.0722f * b
        }

        fun colorToHex(color: Color): String {
            val r = (color.red * 255f).toInt().coerceIn(0, 255)
            val g = (color.green * 255f).toInt().coerceIn(0, 255)
            val b = (color.blue * 255f).toInt().coerceIn(0, 255)
            return String.format(java.util.Locale.ROOT, "#%02X%02X%02X", r, g, b)
        }

        fun hsvToColor(h: Float, s: Float, v: Float): Color {
            val hsv = floatArrayOf(h.coerceIn(0f, 360f), s.coerceIn(0f, 1f), v.coerceIn(0f, 1f))
            return Color(android.graphics.Color.HSVToColor(hsv))
        }

        fun colorToHsv(color: Color): FloatArray {
            val r = (color.red * 255f).toInt().coerceIn(0, 255)
            val g = (color.green * 255f).toInt().coerceIn(0, 255)
            val b = (color.blue * 255f).toInt().coerceIn(0, 255)
            val hsv = FloatArray(3)
            android.graphics.Color.RGBToHSV(r, g, b, hsv)
            return hsv
        }
    }
}
