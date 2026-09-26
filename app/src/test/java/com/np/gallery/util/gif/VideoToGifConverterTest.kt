package com.np.gallery.util.gif

import android.net.Uri
import com.np.gallery.model.GifResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.Mockito.mock
import java.io.IOException

class VideoToGifConverterTest {

    @Test
    fun testClampOptionsValidInputs() {
        val options = VideoToGifConverter.GifOptions(
            startMs = 1000L,
            durationMs = 3000L,
            fps = 15,
            speed = 1.5f,
            targetWidth = 480
        )
        val result = VideoToGifConverter.clampOptions(options, videoDurationMs = 10000L)

        assertTrue("유효한 옵션은 isValid가 true여야 함", result.isValid)
        assertNull("정상 처리 시 에러 메시지는 null이어야 함", result.errorMessageRes)
        assertEquals(1000L, result.options.startMs)
        assertEquals(3000L, result.options.durationMs)
        assertEquals(15, result.options.fps)
        assertEquals(1.5f, result.options.speed, 0.001f)
        assertEquals(480, result.options.targetWidth)
    }

    @Test
    fun testClampOptionsZeroOrNegativeVideoDuration() {
        val options = VideoToGifConverter.GifOptions(startMs = 0L, durationMs = 3000L)

        val zeroDurationResult = VideoToGifConverter.clampOptions(options, videoDurationMs = 0L)
        assertFalse("동영상 길이가 0이면 isValid가 false여야 함", zeroDurationResult.isValid)
        assertNotNull("에러 메시지가 존재해야 함", zeroDurationResult.errorMessageRes)

        val negativeDurationResult = VideoToGifConverter.clampOptions(options, videoDurationMs = -500L)
        assertFalse("동영상 길이가 음수이면 isValid가 false여야 함", negativeDurationResult.isValid)
        assertNotNull("에러 메시지가 존재해야 함", negativeDurationResult.errorMessageRes)
    }

    @Test
    fun testClampOptionsDurationExceededClamping() {
        // 영상 전체 길이가 5000ms인데, 시작점이 3000ms이고 요청 길이가 4000ms인 경우
        // 남은 시간은 2000ms이므로 durationMs는 2000ms로 클램핑되어야 함
        val options = VideoToGifConverter.GifOptions(
            startMs = 3000L,
            durationMs = 4000L,
            fps = 10
        )
        val result = VideoToGifConverter.clampOptions(options, videoDurationMs = 5000L)

        assertTrue(result.isValid)
        assertEquals(3000L, result.options.startMs)
        assertEquals("초과된 구간은 잔여 영상 길이(2000ms)로 클램핑되어야 함", 2000L, result.options.durationMs)
    }

    @Test
    fun testClampOptionsNegativeOrBeyondStartMs() {
        // 1. 음수 startMs -> 0L로 보정
        val negativeStart = VideoToGifConverter.GifOptions(startMs = -1000L, durationMs = 2000L)
        val res1 = VideoToGifConverter.clampOptions(negativeStart, videoDurationMs = 5000L)
        assertTrue(res1.isValid)
        assertEquals(0L, res1.options.startMs)
        assertEquals(2000L, res1.options.durationMs)

        // 2. startMs가 영상 duration을 초과할 때 -> videoDuration - 1L로 클램핑
        val beyondStart = VideoToGifConverter.GifOptions(startMs = 6000L, durationMs = 1000L)
        val res2 = VideoToGifConverter.clampOptions(beyondStart, videoDurationMs = 5000L)
        assertTrue(res2.isValid)
        assertEquals(4999L, res2.options.startMs)
        assertEquals(1L, res2.options.durationMs)
    }

    @Test
    fun testClampOptionsAutoCorrectInvalidFpsSpeedWidthDuration() {
        // 음수/0 fps, 음수/0 speed, 음수/0 targetWidth, 음수/0 durationMs
        val badOptions = VideoToGifConverter.GifOptions(
            startMs = 0L,
            durationMs = 0L,
            fps = -10,
            speed = 0f,
            targetWidth = -100
        )
        val result = VideoToGifConverter.clampOptions(badOptions, videoDurationMs = 6000L)

        assertTrue(result.isValid)
        assertEquals("음수 fps는 기본값 10으로 자동 보정되어야 함", 10, result.options.fps)
        assertEquals("0 배속은 기본값 1.0f로 자동 보정되어야 함", 1.0f, result.options.speed, 0.001f)
        assertEquals("음수 너비는 기본값 400으로 자동 보정되어야 함", 400, result.options.targetWidth)
        assertTrue("0 이하 duration은 유효한 양수로 자동 보정되어야 함", result.options.durationMs > 0L)
    }

    @Test
    fun testGifResultSuccessContract() {
        val mockUri = mock(Uri::class.java)
        val success: GifResult = GifResult.Success(
            uri = mockUri,
            frameCount = 45,
            durationMs = 3000L
        )

        assertTrue(success is GifResult.Success)
        val casted = success as GifResult.Success
        assertEquals(mockUri, casted.uri)
        assertEquals(45, casted.frameCount)
        assertEquals(3000L, casted.durationMs)

        // 동등성 검증
        val sameSuccess = GifResult.Success(mockUri, 45, 3000L)
        assertEquals(success, sameSuccess)
    }

    @Test
    fun testGifResultFailureContract() {
        val causeException = IOException("디스크 용량 부족")
        val failure: GifResult = GifResult.Failure(
            message = "변환 중 파일 저장 실패",
            cause = causeException
        )

        assertTrue(failure is GifResult.Failure)
        val casted = failure as GifResult.Failure
        assertEquals("변환 중 파일 저장 실패", casted.message)
        assertEquals(causeException, casted.cause)

        // cause 기본값 null 검증
        val failureNoCause = GifResult.Failure("단순 실패")
        assertNull(failureNoCause.cause)
    }

    @Test
    fun testGifResultCancelledContract() {
        val cancelled1: GifResult = GifResult.Cancelled
        val cancelled2: GifResult = GifResult.Cancelled

        assertTrue(cancelled1 is GifResult.Cancelled)
        assertTrue("Cancelled는 data object 싱글톤이어야 함", cancelled1 === cancelled2)
    }

    @Test
    fun testGifResultExhaustiveWhenPatternMatching() {
        val mockUri = mock(Uri::class.java)
        val results: List<GifResult> = listOf(
            GifResult.Success(mockUri, 10, 1000L),
            GifResult.Failure("오류"),
            GifResult.Cancelled
        )

        val mapped = results.map { result ->
            when (result) {
                is GifResult.Success -> "SUCCESS_${result.frameCount}"
                is GifResult.Failure -> "FAILURE_${result.message}"
                is GifResult.Cancelled -> "CANCELLED"
            }
        }

        assertEquals(listOf("SUCCESS_10", "FAILURE_오류", "CANCELLED"), mapped)
    }
}
