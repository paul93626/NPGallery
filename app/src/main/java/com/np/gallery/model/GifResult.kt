package com.np.gallery.model

import android.net.Uri

/**
 * GIF 생성 작업의 결과를 나타내는 봉인 인터페이스
 */
sealed interface GifResult {
    /**
     * GIF 생성 및 MediaStore 저장 성공
     * @param uri 저장된 GIF의 MediaStore Content URI
     * @param frameCount 인코딩된 프레임 수
     * @param durationMs GIF 총 재생 시간 (밀리초)
     */
    data class Success(
        val uri: Uri,
        val frameCount: Int,
        val durationMs: Long
    ) : GifResult

    /**
     * GIF 생성 실패
     * @param message 사용자 친화적 에러 메시지
     * @param cause 원인 예외 (선택적)
     */
    data class Failure(
        val message: String,
        val cause: Throwable? = null
    ) : GifResult

    /**
     * 사용자 또는 시스템에 의해 작업이 취소됨
     */
    data object Cancelled : GifResult
}
