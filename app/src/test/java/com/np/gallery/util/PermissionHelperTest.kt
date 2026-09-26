package com.np.gallery.util

import android.Manifest
import android.os.Build
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 시나리오 13: Android 10, 11, 13, 14 권한 조합별 동작 및 부분 권한 테스트
 * - Android 14 (API 34): READ_MEDIA_VISUAL_USER_SELECTED 및 이미지/비디오 부분 권한 조합
 * - Android 13 (API 33): READ_MEDIA_IMAGES, READ_MEDIA_VIDEO 개별/조합 권한
 * - Android 11 (API 30): MANAGE_EXTERNAL_STORAGE (isExternalStorageManager) 및 레거시 저장소 권한
 * - Android 10 (API 29): READ_EXTERNAL_STORAGE 권한
 */
class PermissionHelperTest {

    // --- Android 14 (API 34) Tests ---

    @Test
    fun testAndroid14_requiredPermissionsIncludesVisualUserSelected() {
        val permissions = PermissionHelper.getRequiredPermissions(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
        val expected = arrayOf(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
        )
        assertArrayEquals(expected, permissions)
    }

    @Test
    fun testAndroid14_visualUserSelectedOnly_grantsAccess() {
        // Android 14 사진 선택기에서 사용자가 특정 사진만 선택한 경우 (부분 권한)
        val granted = PermissionHelper.checkHasMediaPermission(
            sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
            isExternalStorageManager = false,
            permissionChecker = { perm ->
                perm == Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            }
        )
        assertTrue("READ_MEDIA_VISUAL_USER_SELECTED must grant media access on Android 14+", granted)
    }

    @Test
    fun testAndroid14_imagesOnly_grantsAccess() {
        val granted = PermissionHelper.checkHasMediaPermission(
            sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
            isExternalStorageManager = false,
            permissionChecker = { perm ->
                perm == Manifest.permission.READ_MEDIA_IMAGES
            }
        )
        assertTrue("READ_MEDIA_IMAGES only must grant media access on Android 14+", granted)
    }

    @Test
    fun testAndroid14_videoOnly_grantsAccess() {
        val granted = PermissionHelper.checkHasMediaPermission(
            sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
            isExternalStorageManager = false,
            permissionChecker = { perm ->
                perm == Manifest.permission.READ_MEDIA_VIDEO
            }
        )
        assertTrue("READ_MEDIA_VIDEO only must grant media access on Android 14+", granted)
    }

    @Test
    fun testAndroid14_noneGranted_deniesAccess() {
        val granted = PermissionHelper.checkHasMediaPermission(
            sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
            isExternalStorageManager = false,
            permissionChecker = { false }
        )
        assertFalse("Access must be denied when no permissions are granted on Android 14+", granted)
    }

    // --- Android 13 (API 33) Tests ---

    @Test
    fun testAndroid13_requiredPermissions() {
        val permissions = PermissionHelper.getRequiredPermissions(Build.VERSION_CODES.TIRAMISU)
        val expected = arrayOf(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VIDEO
        )
        assertArrayEquals(expected, permissions)
    }

    @Test
    fun testAndroid13_imagesOnly_grantsAccess() {
        val granted = PermissionHelper.checkHasMediaPermission(
            sdkInt = Build.VERSION_CODES.TIRAMISU,
            isExternalStorageManager = false,
            permissionChecker = { perm ->
                perm == Manifest.permission.READ_MEDIA_IMAGES
            }
        )
        assertTrue("READ_MEDIA_IMAGES only must grant media access on Android 13", granted)
    }

    @Test
    fun testAndroid13_videoOnly_grantsAccess() {
        val granted = PermissionHelper.checkHasMediaPermission(
            sdkInt = Build.VERSION_CODES.TIRAMISU,
            isExternalStorageManager = false,
            permissionChecker = { perm ->
                perm == Manifest.permission.READ_MEDIA_VIDEO
            }
        )
        assertTrue("READ_MEDIA_VIDEO only must grant media access on Android 13", granted)
    }

    @Test
    fun testAndroid13_noneGranted_deniesAccess() {
        val granted = PermissionHelper.checkHasMediaPermission(
            sdkInt = Build.VERSION_CODES.TIRAMISU,
            isExternalStorageManager = false,
            permissionChecker = { false }
        )
        assertFalse("Access must be denied when neither images nor video permissions are granted on Android 13", granted)
    }

    // --- Android 11 (API 30) Tests ---

    @Test
    fun testAndroid11_allFilesAccessManager_grantsAccess() {
        val granted = PermissionHelper.checkHasMediaPermission(
            sdkInt = Build.VERSION_CODES.R,
            isExternalStorageManager = true,
            permissionChecker = { false }
        )
        assertTrue("isExternalStorageManager == true must grant media access on Android 11+", granted)
    }

    @Test
    fun testAndroid11_readExternalStorage_grantsAccess() {
        val granted = PermissionHelper.checkHasMediaPermission(
            sdkInt = Build.VERSION_CODES.R,
            isExternalStorageManager = false,
            permissionChecker = { perm ->
                perm == Manifest.permission.READ_EXTERNAL_STORAGE
            }
        )
        assertTrue("READ_EXTERNAL_STORAGE must grant media access on Android 11 when manager is false", granted)
    }

    @Test
    fun testAndroid11_noneGranted_deniesAccess() {
        val granted = PermissionHelper.checkHasMediaPermission(
            sdkInt = Build.VERSION_CODES.R,
            isExternalStorageManager = false,
            permissionChecker = { false }
        )
        assertFalse("Access must be denied when no permission is granted on Android 11", granted)
    }

    // --- Android 10 (API 29) Tests ---

    @Test
    fun testAndroid10_requiredPermissions() {
        val permissions = PermissionHelper.getRequiredPermissions(Build.VERSION_CODES.Q)
        assertArrayEquals(arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE), permissions)
    }

    @Test
    fun testAndroid10_readExternalStorage_grantsAccess() {
        val granted = PermissionHelper.checkHasMediaPermission(
            sdkInt = Build.VERSION_CODES.Q,
            isExternalStorageManager = false,
            permissionChecker = { perm ->
                perm == Manifest.permission.READ_EXTERNAL_STORAGE
            }
        )
        assertTrue("READ_EXTERNAL_STORAGE must grant access on Android 10", granted)
    }

    @Test
    fun testAndroid10_notGranted_deniesAccess() {
        val granted = PermissionHelper.checkHasMediaPermission(
            sdkInt = Build.VERSION_CODES.Q,
            isExternalStorageManager = false,
            permissionChecker = { false }
        )
        assertFalse("Access must be denied when READ_EXTERNAL_STORAGE is not granted on Android 10", granted)
    }

    // --- Permission Result Callback Combination Tests ---

    @Test
    fun testIsPermissionGrantedFromResult_anyGrantedIsTrue() {
        val resultMap = mapOf(
            Manifest.permission.READ_MEDIA_IMAGES to false,
            Manifest.permission.READ_MEDIA_VIDEO to true
        )
        val result = PermissionHelper.isPermissionGrantedFromResult(resultMap) { false }
        assertTrue("If any permission in result is true, result must be true", result)
    }

    @Test
    fun testIsPermissionGrantedFromResult_allFalse_checksFallback() {
        val resultMap = mapOf(
            Manifest.permission.READ_MEDIA_IMAGES to false,
            Manifest.permission.READ_MEDIA_VIDEO to false
        )
        val resultFallbackTrue = PermissionHelper.isPermissionGrantedFromResult(resultMap) { true }
        assertTrue("If resultMap is all false but fallback is true, result must be true", resultFallbackTrue)

        val resultFallbackFalse = PermissionHelper.isPermissionGrantedFromResult(resultMap) { false }
        assertFalse("If resultMap is all false and fallback is false, result must be false", resultFallbackFalse)
    }
}
