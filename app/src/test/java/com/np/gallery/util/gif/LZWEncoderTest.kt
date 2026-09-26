package com.np.gallery.util.gif

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.Random

class LZWEncoderTest {

    /**
     * GIF LZW 서브블록 스트림을 파싱하여 개별 (code, codeSizeAtEmission) 시퀀스를 반환하는 헬퍼.
     */
    private data class DecodedCode(val code: Int, val codeSize: Int)

    private fun extractCodesFromLzwStream(data: ByteArray): Pair<List<DecodedCode>, List<Int>> {
        assertTrue("LZW 데이터는 최소 3바이트 이상이어야 합니다.", data.size >= 3)
        val initCodeSize = data[0].toInt() and 0xFF
        assertEquals("기본 initCodeSize는 8이어야 합니다.", 8, initCodeSize)

        // 서브블록 페이로드 추출
        val payload = ByteArrayOutputStream()
        var pos = 1
        while (pos < data.size) {
            val blockSize = data[pos++].toInt() and 0xFF
            if (blockSize == 0) break // Block terminator
            payload.write(data, pos, blockSize)
            pos += blockSize
        }
        val rawBytes = payload.toByteArray()

        // 비트 스트림 언패커 (LSB first)
        var bitPos = 0
        fun readBits(nBits: Int): Int {
            var result = 0
            for (i in 0 until nBits) {
                val byteIdx = bitPos / 8
                val bitOffset = bitPos % 8
                if (byteIdx >= rawBytes.size) return -1
                val bit = (rawBytes[byteIdx].toInt() shr bitOffset) and 1
                result = result or (bit shl i)
                bitPos++
            }
            return result
        }

        val clearCode = 1 shl initCodeSize // 256
        val eofCode = clearCode + 1 // 257
        var codeSize = initCodeSize + 1 // 9
        var nextCode = eofCode + 1 // 258

        val dict = mutableMapOf<Int, List<Int>>()
        fun resetDict() {
            dict.clear()
            for (i in 0 until clearCode) {
                dict[i] = listOf(i)
            }
            codeSize = initCodeSize + 1
            nextCode = eofCode + 1
        }
        resetDict()

        val codes = mutableListOf<DecodedCode>()
        val decodedPixels = mutableListOf<Int>()
        var oldCode = -1

        while (true) {
            val currentCodeSize = codeSize
            val code = readBits(currentCodeSize)
            if (code == -1 || code == eofCode) {
                if (code == eofCode) {
                    codes.add(DecodedCode(code, currentCodeSize))
                }
                break
            }

            codes.add(DecodedCode(code, currentCodeSize))

            if (code == clearCode) {
                resetDict()
                oldCode = -1
                continue
            }

            val pattern: List<Int> = if (dict.containsKey(code)) {
                dict[code]!!
            } else if (code == nextCode && oldCode != -1) {
                dict[oldCode]!! + dict[oldCode]!!.first()
            } else {
                error("유효하지 않은 LZW 코드: $code (nextCode: $nextCode, codeSize: $currentCodeSize)")
            }

            decodedPixels.addAll(pattern)

            if (oldCode != -1 && nextCode < 4096) {
                dict[nextCode++] = dict[oldCode]!! + pattern.first()
                if (nextCode >= (1 shl codeSize) && codeSize < 12) {
                    codeSize++
                }
            }
            oldCode = code
        }

        return Pair(codes, decodedPixels)
    }

    @Test
    fun testSinglePixel1x1EncodingAndCodes() {
        // 1x1 단색(색상 인덱스 42)
        val pixels = byteArrayOf(42)
        val encoder = LZWEncoder(1, 1, pixels, 8)
        val baos = ByteArrayOutputStream()
        encoder.encode(baos)

        val output = baos.toByteArray()

        // 1. 최소 코드 크기 검증: 첫 바이트는 8
        assertEquals(8, output[0].toInt() and 0xFF)

        // 2. 터미네이터 검증: 마지막 바이트는 0x00
        assertEquals(0x00.toByte(), output.last())

        // 3. 코드 시퀀스 및 디코딩 검증
        val (codes, decodedPixels) = extractCodesFromLzwStream(output)

        // 최소 3개 코드: ClearCode(256), pixel(42), EOFCode(257)
        assertTrue("코드가 3개 이상이어야 합니다: ${codes.size}", codes.size >= 3)
        assertEquals("첫 번째 코드는 ClearCode(256)여야 합니다.", 256, codes[0].code)
        assertEquals("초기 코드 비트 폭은 9비트여야 합니다.", 9, codes[0].codeSize)

        assertEquals("두 번째 코드는 픽셀 인덱스 42여야 합니다.", 42, codes[1].code)
        assertEquals("픽셀 코드 비트 폭은 9비트여야 합니다.", 9, codes[1].codeSize)

        assertEquals("마지막 코드는 EOFCode(257)여야 합니다.", 257, codes.last().code)

        // 디코딩된 픽셀 일치 확인
        assertEquals(1, decodedPixels.size)
        assertEquals(42, decodedPixels[0])
    }

    @Test
    fun testOddSizeFrames() {
        val oddSizes = listOf(Pair(3, 5), Pair(7, 1), Pair(1, 7), Pair(5, 7))

        for ((w, h) in oddSizes) {
            val totalPixels = w * h
            val pixels = ByteArray(totalPixels) { (it * 17 % 256).toByte() }
            val encoder = LZWEncoder(w, h, pixels, 8)
            val baos = ByteArrayOutputStream()
            encoder.encode(baos)

            val output = baos.toByteArray()
            assertEquals(8, output[0].toInt() and 0xFF)
            assertEquals(0x00.toByte(), output.last())

            val (_, decodedPixels) = extractCodesFromLzwStream(output)
            assertEquals("${w}x${h} 프레임 픽셀 수 불일치", totalPixels, decodedPixels.size)
            for (i in 0 until totalPixels) {
                assertEquals(
                    "${w}x${h} 프레임 $i 번째 픽셀 불일치",
                    pixels[i].toInt() and 0xFF,
                    decodedPixels[i]
                )
            }
        }
    }

    @Test
    fun test256ColorPaletteData() {
        // 16x16 = 256개 픽셀에 0..255의 모든 팔레트 색상 인덱스 포함
        val w = 16
        val h = 16
        val pixels = ByteArray(256) { it.toByte() }
        val encoder = LZWEncoder(w, h, pixels, 8)
        val baos = ByteArrayOutputStream()
        encoder.encode(baos)

        val output = baos.toByteArray()
        assertEquals(8, output[0].toInt() and 0xFF)
        assertEquals(0x00.toByte(), output.last())

        val (_, decodedPixels) = extractCodesFromLzwStream(output)
        assertEquals(256, decodedPixels.size)
        for (i in 0 until 256) {
            assertEquals(i, decodedPixels[i])
        }
    }

    @Test
    fun testLargeFrameDictionaryExpansionAndClear() {
        // 64x64 = 4096 픽셀 또는 사전 포화(4096개)를 유도할 수 있는 그라데이션 및 반복 패턴
        // 사전 항목 수가 4096을 초과하면 dictionary clear(256)가 발생해야 함
        val w = 128
        val h = 64 // 8192 픽셀
        val rnd = Random(12345)
        val pixels = ByteArray(w * h)
        // 그라데이션과 국소 변형 패턴 생성하여 사전 항목이 급증하도록 구성
        for (y in 0 until h) {
            for (x in 0 until w) {
                pixels[y * w + x] = ((x xor y) + (rnd.nextInt(8))).toByte()
            }
        }

        val encoder = LZWEncoder(w, h, pixels, 8)
        val baos = ByteArrayOutputStream()
        encoder.encode(baos)

        val output = baos.toByteArray()
        assertEquals(8, output[0].toInt() and 0xFF)
        assertEquals(0x00.toByte(), output.last())

        val (codes, decodedPixels) = extractCodesFromLzwStream(output)

        // 1. 코드 비트 폭이 9 -> 10 -> 11 -> 12로 확장되었는지 확인
        val bitSizes = codes.map { it.codeSize }.toSet()
        assertTrue("9비트 포함되어야 함", bitSizes.contains(9))
        assertTrue("10비트로 확장되어야 함", bitSizes.contains(10))
        assertTrue("11비트로 확장되어야 함", bitSizes.contains(11))
        assertTrue("12비트로 확장되어야 함", bitSizes.contains(12))

        // 2. 인코딩 도중 사전을 리셋하는 ClearCode(256)가 최초(index 0) 이후에도 발생했는지 확인
        val clearCodesAfterStart = codes.drop(1).filter { it.code == 256 }
        assertTrue("사전 용량 초과로 인한 dictionary clear가 최소 1회 이상 발생해야 함", clearCodesAfterStart.isNotEmpty())

        // 3. ClearCode 이후 비트 폭이 다시 9비트로 초기화되었는지 검증
        val clearIndex = codes.drop(1).indexOfFirst { it.code == 256 } + 1
        if (clearIndex < codes.size - 1) {
            val codeAfterClear = codes[clearIndex + 1]
            assertEquals("ClearCode 직후의 코드 비트 폭은 9비트로 리셋되어야 합니다.", 9, codeAfterClear.codeSize)
        }

        // 4. 전체 픽셀 무손실 복원 검증
        assertEquals("전체 픽셀 수가 원본과 동일해야 함", pixels.size, decodedPixels.size)
        for (i in pixels.indices) {
            assertEquals("픽셀 $i 불일치", pixels[i].toInt() and 0xFF, decodedPixels[i])
        }
    }

    @Test
    fun testZeroPixelAndEmptyDataDefense() {
        // 0픽셀/빈 데이터 처리 시 크래시 없이 안전하게 초기화 및 종료 블록 기록
        val emptyPixels = ByteArray(0)
        val encoder = LZWEncoder(0, 0, emptyPixels, 8)
        val baos = ByteArrayOutputStream()
        encoder.encode(baos)

        val output = baos.toByteArray()
        assertTrue("최소 스트림 헤더와 블록 구조가 생성되어야 함", output.size >= 4)
        assertEquals(8, output[0].toInt() and 0xFF) // initCodeSize
        assertEquals(0x00.toByte(), output.last()) // Block terminator

        val (codes, decodedPixels) = extractCodesFromLzwStream(output)
        assertTrue("디코딩된 픽셀은 0개여야 함", decodedPixels.isEmpty())
        assertTrue("ClearCode와 EOFCode가 정상적으로 기록되어야 함", codes.any { it.code == 256 })
        assertTrue("EOFCode가 기록되어야 함", codes.any { it.code == 257 })
    }
}
