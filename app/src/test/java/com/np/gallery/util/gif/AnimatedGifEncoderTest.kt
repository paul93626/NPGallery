package com.np.gallery.util.gif

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class AnimatedGifEncoderTest {

    /**
     * Java 표준 javax.imageio.ImageIO 및 ImageReader를 런타임 호스트 JVM(JBR)에서 리플렉션으로 호출하는
     * 표준 디코더 검증 헬퍼 (Android 컴파일 클래스패스 분리 대응)
     */
    private object JavaStandardGifDecoder {
        data class DecodedFrame(val width: Int, val height: Int)

        fun readSingleImage(gifBytes: ByteArray): DecodedFrame? {
            val imageIoClass = Class.forName("javax.imageio.ImageIO")
            val readMethod = imageIoClass.getMethod("read", java.io.InputStream::class.java)
            val image = readMethod.invoke(null, ByteArrayInputStream(gifBytes)) ?: return null
            val w = image.javaClass.getMethod("getWidth").invoke(image) as Int
            val h = image.javaClass.getMethod("getHeight").invoke(image) as Int
            return DecodedFrame(w, h)
        }

        fun readAllFrames(gifBytes: ByteArray): List<DecodedFrame> {
            val imageIoClass = Class.forName("javax.imageio.ImageIO")
            val streamMethod = imageIoClass.getMethod("createImageInputStream", Any::class.java)
            val stream = streamMethod.invoke(null, ByteArrayInputStream(gifBytes))
            val getReadersMethod = imageIoClass.getMethod("getImageReadersByFormatName", String::class.java)
            val readers = getReadersMethod.invoke(null, "gif") as Iterator<*>
            if (!readers.hasNext()) error("GIF ImageReader not found in host JRE")
            val reader = readers.next()!!

            val imageReaderClass = Class.forName("javax.imageio.ImageReader")
            val setInputMethod = imageReaderClass.getMethod("setInput", Any::class.java)
            setInputMethod.invoke(reader, stream)

            val getNumImagesMethod = imageReaderClass.getMethod("getNumImages", Boolean::class.javaPrimitiveType)
            val count = getNumImagesMethod.invoke(reader, true) as Int
            val readFrameMethod = imageReaderClass.getMethod("read", Int::class.javaPrimitiveType)

            val frames = mutableListOf<DecodedFrame>()
            for (i in 0 until count) {
                val img = readFrameMethod.invoke(reader, i) ?: error("Frame $i failed to decode")
                val w = img.javaClass.getMethod("getWidth").invoke(img) as Int
                val h = img.javaClass.getMethod("getHeight").invoke(img) as Int
                frames.add(DecodedFrame(w, h))
            }

            try {
                val disposeMethod = imageReaderClass.getMethod("dispose")
                disposeMethod.invoke(reader)
            } catch (_: Exception) {}

            return frames
        }
    }

    /**
     * GIF 바이트 스트림에서 Graphic Control Extension (0x21 0xF9 0x04)을 탐색하여
     * 각 프레임의 딜레이(centisecond, 1/100초 단위) 목록을 추출하는 헬퍼
     */
    private fun extractDelaysCentiseconds(gifBytes: ByteArray): List<Int> {
        val delays = mutableListOf<Int>()
        var i = 0
        while (i < gifBytes.size - 7) {
            // Extension Introducer (0x21), GCE Label (0xF9), Block Size (0x04)
            if ((gifBytes[i].toInt() and 0xFF) == 0x21 &&
                (gifBytes[i + 1].toInt() and 0xFF) == 0xF9 &&
                (gifBytes[i + 2].toInt() and 0xFF) == 0x04
            ) {
                val delayLow = gifBytes[i + 4].toInt() and 0xFF
                val delayHigh = gifBytes[i + 5].toInt() and 0xFF
                val delayCs = delayLow or (delayHigh shl 8)
                delays.add(delayCs)
                i += 7
            } else {
                i++
            }
        }
        return delays
    }

    @Test
    fun testZeroFramesFinishReturnsFalseAndNoTrailer() {
        val encoder = AnimatedGifEncoder()
        val baos = ByteArrayOutputStream()

        assertTrue("start()는 정상 스트림에서 true여야 함", encoder.start(baos))
        // 프레임을 하나도 추가하지 않은 상태에서 finish() 호출
        val finishResult = encoder.finish()

        assertFalse("0프레임 시 finish()는 false를 반환해야 함", finishResult)
        assertEquals("프레임 수는 0이어야 함", 0, encoder.getFrameCount())

        val bytes = baos.toByteArray()
        // 0x3B(GIF trailer)가 기록되지 않아야 함
        val hasTrailer = bytes.isNotEmpty() && bytes.last() == 0x3B.toByte()
        assertFalse("0프레임 시 유효한 GIF Trailer(0x3B)가 기록되지 않아야 함", hasTrailer)
    }

    @Test
    fun testValidFrameProducesTrailerAndDecodes() {
        val encoder = AnimatedGifEncoder()
        val baos = ByteArrayOutputStream()

        assertTrue(encoder.start(baos))
        encoder.setRepeat(0)
        encoder.setFrameRate(10f)

        val w = 8
        val h = 8
        val rgb = IntArray(w * h) { 0xFFFF0000.toInt() } // Red
        assertTrue("addFrame() 성공해야 함", encoder.addFrame(rgb, w, h))
        assertEquals(1, encoder.getFrameCount())

        assertTrue("finish() 성공해야 함", encoder.finish())

        val bytes = baos.toByteArray()
        assertTrue("GIF 스트림은 최소 헤더 및 데이터 크기를 만족해야 함", bytes.size > 20)
        assertEquals("스트림 마지막 바이트는 GIF Trailer(0x3B)여야 함", 0x3B.toByte(), bytes.last())

        // Java 표준 javax.imageio.ImageIO를 통한 디코딩 검증
        val decoded = JavaStandardGifDecoder.readSingleImage(bytes)
        assertNotNull("표준 ImageIO 디코더에서 BufferedImage로 성공적으로 디코딩되어야 함", decoded)
        assertEquals("디코딩된 너비 불일치", w, decoded!!.width)
        assertEquals("디코딩된 높이 불일치", h, decoded.height)
    }

    @Test
    fun test10FpsAnd15FpsCumulativeDelayAccuracy() {
        // 1. 10 FPS: 3초(30프레임) -> 총 딜레이 300 centiseconds (3000ms = 3.0s)
        run {
            val encoder = AnimatedGifEncoder()
            val baos = ByteArrayOutputStream()
            assertTrue(encoder.start(baos))
            encoder.setFrameRate(10f)

            val frameCount = 30
            val w = 4
            val h = 4
            for (i in 0 until frameCount) {
                val rgb = IntArray(w * h) { (0xFF000000.toInt() or (i * 8 shl 16)) }
                assertTrue(encoder.addFrame(rgb, w, h))
            }
            assertTrue(encoder.finish())

            val delays = extractDelaysCentiseconds(baos.toByteArray())
            assertEquals("딜레이 블록 수 불일치", frameCount, delays.size)
            // 10 FPS는 100ms = 10cs 단위로 정확히 분할됨
            for (d in delays) {
                assertEquals("10 FPS의 각 프레임 지연시간은 10cs(100ms)여야 함", 10, d)
            }
            val totalDelayCs = delays.sum()
            assertEquals("10 FPS 30프레임 총 지연시간은 300cs(3.0초)여야 함", 300, totalDelayCs)
        }

        // 2. 15 FPS: 3초(45프레임) -> 1000/15 = 66.666ms per frame -> 총 딜레이 300 centiseconds에 정확히 수렴
        run {
            val encoder = AnimatedGifEncoder()
            val baos = ByteArrayOutputStream()
            assertTrue(encoder.start(baos))
            encoder.setFrameRate(15f)

            val frameCount = 45
            val w = 4
            val h = 4
            for (i in 0 until frameCount) {
                val rgb = IntArray(w * h) { (0xFF000000.toInt() or (i * 5 shl 8)) }
                assertTrue(encoder.addFrame(rgb, w, h))
            }
            assertTrue(encoder.finish())

            val delays = extractDelaysCentiseconds(baos.toByteArray())
            assertEquals("딜레이 블록 수 불일치", frameCount, delays.size)

            // 15 FPS(6.667cs)에서는 7cs와 6cs가 누적 오차에 따라 교대로 분배되어야 함
            for (d in delays) {
                assertTrue("15 FPS 프레임 지연은 6cs 또는 7cs여야 함: $d", d == 6 || d == 7)
            }

            val totalDelayCs = delays.sum()
            assertEquals("15 FPS 45프레임(3초) 총 지연시간은 300cs(3.0초)로 정확히 수렴해야 함", 300, totalDelayCs)
        }
    }

    @Test
    fun testStandardImageIoFullGifDecodingMultiFrame() {
        // 다중 프레임 GIF(애니메이션)에 대해 표준 ImageIO ImageReader로 모든 프레임 순회 디코딩 검증
        val encoder = AnimatedGifEncoder()
        val baos = ByteArrayOutputStream()
        assertTrue(encoder.start(baos))
        encoder.setRepeat(0)
        encoder.setFrameRate(15f)

        val totalFrames = 15
        val w = 12
        val h = 10

        for (f in 0 until totalFrames) {
            val rgb = IntArray(w * h) { idx ->
                val r = (f * 16) and 0xFF
                val g = (idx * 2) and 0xFF
                val b = 200
                (0xFF000000.toInt() or (r shl 16) or (g shl 8) or b)
            }
            assertTrue(encoder.addFrame(rgb, w, h))
        }
        assertTrue(encoder.finish())

        val gifBytes = baos.toByteArray()
        assertTrue(gifBytes.isNotEmpty())
        assertEquals(0x3B.toByte(), gifBytes.last())

        // ImageIO ImageReader를 통해 프레임 수 및 각 프레임 디코딩 확인
        val frames = JavaStandardGifDecoder.readAllFrames(gifBytes)
        assertEquals("디코딩된 전체 프레임 수가 일치해야 함", totalFrames, frames.size)

        for (i in 0 until totalFrames) {
            val frame = frames[i]
            assertEquals("프레임 $i 너비 불일치", w, frame.width)
            assertEquals("프레임 $i 높이 불일치", h, frame.height)
        }
    }
}
