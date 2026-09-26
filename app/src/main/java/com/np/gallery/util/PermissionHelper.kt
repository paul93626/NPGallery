package com.np.gallery.util

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import androidx.core.content.ContextCompat

/**
 * NP Gallery 권한 도우미
 * - Android 14+ (API 34): READ_MEDIA_VISUAL_USER_SELECTED 및 이미지/비디오 부분 권한 지원
 * - Android 13 (API 33): READ_MEDIA_IMAGES, READ_MEDIA_VIDEO 세분화 권한 지원
 * - Android 11+ (API 30): MANAGE_EXTERNAL_STORAGE (isExternalStorageManager) 지원
 * - Android 10 이하 (API <= 29): READ_EXTERNAL_STORAGE
 */
object PermissionHelper {

    /**
     * Android 버전에 맞는 필수/요청 권한 목록을 반환합니다.
     */
    fun getRequiredPermissions(sdkInt: Int = Build.VERSION.SDK_INT): Array<String> {
        return when {
            sdkInt >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            )
            sdkInt >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO
            )
            else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }

    /**
     * 권한 체크 순수 함수 (단위 테스트에서 SDK 버전 및 권한 상태별 조합 검증용)
     */
    fun checkHasMediaPermission(
        sdkInt: Int,
        isExternalStorageManager: Boolean,
        permissionChecker: (String) -> Boolean
    ): Boolean {
        if (sdkInt >= Build.VERSION_CODES.R && isExternalStorageManager) {
            return true
        }
        return when {
            sdkInt >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> {
                val img = permissionChecker(Manifest.permission.READ_MEDIA_IMAGES)
                val vid = permissionChecker(Manifest.permission.READ_MEDIA_VIDEO)
                val selected = permissionChecker(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
                img || vid || selected
            }
            sdkInt >= Build.VERSION_CODES.TIRAMISU -> {
                val img = permissionChecker(Manifest.permission.READ_MEDIA_IMAGES)
                val vid = permissionChecker(Manifest.permission.READ_MEDIA_VIDEO)
                img || vid
            }
            else -> {
                permissionChecker(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
        }
    }

    /**
     * Context를 받아 실제 미디어 접근 권한이 있는지 확인합니다.
     */
    fun hasMediaPermission(context: Context): Boolean {
        val isManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                Environment.isExternalStorageManager()
            } catch (_: Exception) {
                false
            }
        } else {
            false
        }
        return checkHasMediaPermission(
            sdkInt = Build.VERSION.SDK_INT,
            isExternalStorageManager = isManager,
            permissionChecker = { perm ->
                ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
            }
        )
    }

    /**
     * RequestMultiplePermissions 결과 및 fallback 검사를 결합하여 권한 획득 여부를 판단합니다.
     */
    fun isPermissionGrantedFromResult(
        results: Map<String, Boolean>,
        fallbackChecker: () -> Boolean
    ): Boolean {
        return results.values.any { it } || fallbackChecker()
    }
}
