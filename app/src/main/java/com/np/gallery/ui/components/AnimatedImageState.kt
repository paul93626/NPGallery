package com.np.gallery.ui.components

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import com.np.gallery.util.AnimatedImageHelper

/**
 * 움직이는 이미지(GIF/애니메이션 WebP) 여부를 컴포지션을 막지 않고 판별한다.
 * 첫 프레임은 디스크를 읽지 않는 빠른 판별값을 쓰고, WebP 헤더 확인은 IO에서 끝난 뒤 반영한다.
 * (기존에는 remember { isAnimated(...) }가 메인 스레드에서 파일을 열었음)
 */
@Composable
fun rememberIsAnimated(
    uri: Uri?,
    mimeType: String? = null,
    displayName: String? = null,
    fullPath: String? = null
): Boolean {
    val context = LocalContext.current
    val animated by produceState(
        initialValue = AnimatedImageHelper.isFastAnimated(mimeType, displayName, fullPath, uri),
        uri, mimeType, fullPath
    ) {
        if (!value && uri != null) {
            value = AnimatedImageHelper.isAnimatedAsync(context, uri, mimeType, displayName, fullPath)
        }
    }
    return animated
}
