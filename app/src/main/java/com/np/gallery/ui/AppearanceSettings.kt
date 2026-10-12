package com.np.gallery.ui

import android.content.SharedPreferences
import com.np.gallery.model.CustomPalette
import com.np.gallery.ui.theme.ThemePalette
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject

/** 외관 설정(테마·팔레트·앱 배경·모션·투명도). 미디어와 무관하므로 GalleryViewModel에서 분리. 값은 SharedPreferences에 즉시 저장한다. */
class AppearanceSettings(private val prefs: SharedPreferences) {
    // QP Gallery 시그니처: 앱 내 커스텀 배경화면 및 투명도 설정
    val appBackgroundUri = MutableStateFlow(prefs.getString(KEY_APP_BACKGROUND_URI, null))
    val appBackgroundAlpha = MutableStateFlow(prefs.getFloat(KEY_APP_BACKGROUND_ALPHA, 0.25f))
    val appBackgroundScale = MutableStateFlow(prefs.getFloat(KEY_APP_BG_SCALE, 1f))
    val appBackgroundOffsetX = MutableStateFlow(prefs.getFloat(KEY_APP_BG_OFFSET_X, 0f))
    val appBackgroundOffsetY = MutableStateFlow(prefs.getFloat(KEY_APP_BG_OFFSET_Y, 0f))
    val reduceMotion = MutableStateFlow(prefs.getBoolean(KEY_REDUCE_MOTION, false))
    val opaqueSurfaces = MutableStateFlow(prefs.getBoolean(KEY_OPAQUE_SURFACES, false))
    val folderCardAlpha = MutableStateFlow(prefs.getFloat(KEY_FOLDER_CARD_ALPHA, 1.0f))

    val themePalette = MutableStateFlow(loadThemePalette())
    val darkTheme = MutableStateFlow<Boolean?>(loadTheme())
    val amoledDark = MutableStateFlow(loadAmoledDark())

    // DIY 커스텀 팔레트 목록 및 현재 활성 커스텀 팔레트
    val customPalettes = MutableStateFlow(loadCustomPalettes())
    val activeCustomPalette = MutableStateFlow(loadActiveCustomPalette())

    // 커스텀 팔레트 활성화 (기존 ThemePalette 선택 해제)
    fun setCustomPalette(palette: CustomPalette) {
        activeCustomPalette.value = palette
        prefs.edit().putString(KEY_ACTIVE_CUSTOM_PALETTE, palette.id).apply()
    }

    // 커스텀 팔레트 비활성화 (일반 ThemePalette로 복귀)
    fun clearCustomPalette() {
        activeCustomPalette.value = null
        prefs.edit().remove(KEY_ACTIVE_CUSTOM_PALETTE).apply()
    }

    // 커스텀 팔레트 추가
    fun addCustomPalette(palette: CustomPalette) {
        val updated = customPalettes.value.toMutableList()
        updated.add(palette)
        customPalettes.value = updated
        saveCustomPalettes(updated)
        // 새로 추가된 팔레트 즉시 활성화
        setCustomPalette(palette)
    }

    // 커스텀 팔레트 삭제
    fun deleteCustomPalette(paletteId: String) {
        val updated = customPalettes.value.filter { it.id != paletteId }
        customPalettes.value = updated
        saveCustomPalettes(updated)
        if (activeCustomPalette.value?.id == paletteId) {
            clearCustomPalette()
        }
    }

    fun setThemePalette(palette: ThemePalette) {
        themePalette.value = palette
        // 일반 팔레트 선택 시 커스텀 팔레트 비활성화
        clearCustomPalette()
        prefs.edit().putString(KEY_THEME_PALETTE, palette.id).apply()
        when {
            palette.isLightOnly -> {
                setTheme(false)
                setAmoledDark(false)
            }
            palette == ThemePalette.MIDNIGHT_DARK -> {
                setTheme(true)
                setAmoledDark(false)
            }
            palette == ThemePalette.AMOLED_BLACK -> {
                setTheme(true)
                setAmoledDark(true)
            }
        }
    }

    // null = 시스템 설정 따름
    fun setTheme(b: Boolean?) {
        darkTheme.value = b
        val e = prefs.edit()
        if (b == null) e.remove(KEY_THEME) else e.putBoolean(KEY_THEME, b)
        e.apply()
    }

    fun setAmoledDark(enabled: Boolean) {
        amoledDark.value = enabled
        prefs.edit().putBoolean(KEY_AMOLED_DARK, enabled).apply()
    }

    fun setReduceMotion(value: Boolean) {
        reduceMotion.value = value
        prefs.edit().putBoolean(KEY_REDUCE_MOTION, value).apply()
    }

    fun setOpaqueSurfaces(value: Boolean) {
        opaqueSurfaces.value = value
        prefs.edit().putBoolean(KEY_OPAQUE_SURFACES, value).apply()
    }

    fun setAppBackground(
        uri: String?,
        alpha: Float = appBackgroundAlpha.value,
        scale: Float = appBackgroundScale.value,
        offsetX: Float = appBackgroundOffsetX.value,
        offsetY: Float = appBackgroundOffsetY.value
    ) {
        appBackgroundUri.value = uri
        appBackgroundAlpha.value = alpha
        appBackgroundScale.value = scale
        appBackgroundOffsetX.value = offsetX
        appBackgroundOffsetY.value = offsetY
        val e = prefs.edit()
        if (uri == null) {
            e.remove(KEY_APP_BACKGROUND_URI)
            e.remove(KEY_APP_BG_SCALE)
            e.remove(KEY_APP_BG_OFFSET_X)
            e.remove(KEY_APP_BG_OFFSET_Y)
        } else {
            e.putString(KEY_APP_BACKGROUND_URI, uri)
            e.putFloat(KEY_APP_BG_SCALE, scale)
            e.putFloat(KEY_APP_BG_OFFSET_X, offsetX)
            e.putFloat(KEY_APP_BG_OFFSET_Y, offsetY)
        }
        e.putFloat(KEY_APP_BACKGROUND_ALPHA, alpha)
        e.apply()
    }

    fun setAppBackgroundTransform(scale: Float, offsetX: Float, offsetY: Float) {
        appBackgroundScale.value = scale
        appBackgroundOffsetX.value = offsetX
        appBackgroundOffsetY.value = offsetY
        prefs.edit()
            .putFloat(KEY_APP_BG_SCALE, scale)
            .putFloat(KEY_APP_BG_OFFSET_X, offsetX)
            .putFloat(KEY_APP_BG_OFFSET_Y, offsetY)
            .apply()
    }

    fun setFolderCardAlpha(alpha: Float) {
        folderCardAlpha.value = alpha
        prefs.edit().putFloat(KEY_FOLDER_CARD_ALPHA, alpha).apply()
    }

    fun setAppBackgroundAlpha(alpha: Float) {
        appBackgroundAlpha.value = alpha
        prefs.edit().putFloat(KEY_APP_BACKGROUND_ALPHA, alpha).apply()
    }

    fun clearAppBackground() {
        setAppBackground(null, alpha = 0.25f, scale = 1f, offsetX = 0f, offsetY = 0f)
    }

    private fun loadThemePalette(): ThemePalette {
        val id = prefs.getString(KEY_THEME_PALETTE, ThemePalette.FOREST_SAGE.id)
        return ThemePalette.fromId(id)
    }

    private fun loadTheme(): Boolean? =
        if (prefs.contains(KEY_THEME)) prefs.getBoolean(KEY_THEME, false) else null

    private fun loadAmoledDark(): Boolean =
        prefs.getBoolean(KEY_AMOLED_DARK, false)

    private fun loadCustomPalettes(): List<CustomPalette> {
        return try {
            val jsonStr = prefs.getString(KEY_CUSTOM_PALETTES, null) ?: return emptyList()
            val arr = JSONArray(jsonStr)
            (0 until arr.length()).map { i ->
                val obj = arr.getJSONObject(i)
                CustomPalette(
                    id = obj.getString("id"),
                    title = obj.getString("title"),
                    primaryColorHex = obj.getString("primary"),
                    secondaryColorHex = obj.getString("secondary"),
                    backgroundColorHex = obj.getString("background"),
                    isDark = obj.optBoolean("isDark", false)
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun saveCustomPalettes(palettes: List<CustomPalette>) {
        val arr = JSONArray()
        palettes.forEach { p ->
            arr.put(JSONObject().apply {
                put("id", p.id)
                put("title", p.title)
                put("primary", p.primaryColorHex)
                put("secondary", p.secondaryColorHex)
                put("background", p.backgroundColorHex)
                put("isDark", p.isDark)
            })
        }
        prefs.edit().putString(KEY_CUSTOM_PALETTES, arr.toString()).apply()
    }

    private fun loadActiveCustomPalette(): CustomPalette? {
        val activeId = prefs.getString(KEY_ACTIVE_CUSTOM_PALETTE, null) ?: return null
        return loadCustomPalettes().find { it.id == activeId }
    }

    companion object {
        private const val KEY_THEME_PALETTE = "theme_palette"
        private const val KEY_THEME = "theme"
        private const val KEY_AMOLED_DARK = "amoled_dark"
        private const val KEY_CUSTOM_PALETTES = "custom_palettes"
        private const val KEY_ACTIVE_CUSTOM_PALETTE = "active_custom_palette"
        private const val KEY_REDUCE_MOTION = "reduce_motion"
        private const val KEY_OPAQUE_SURFACES = "opaque_surfaces"
        private const val KEY_APP_BACKGROUND_URI = "app_background_uri"
        private const val KEY_APP_BACKGROUND_ALPHA = "app_background_alpha"
        private const val KEY_APP_BG_SCALE = "app_bg_scale"
        private const val KEY_APP_BG_OFFSET_X = "app_bg_offset_x"
        private const val KEY_APP_BG_OFFSET_Y = "app_bg_offset_y"
        private const val KEY_FOLDER_CARD_ALPHA = "folder_card_alpha"
    }
}
