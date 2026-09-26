package com.np.gallery.util.gif

import android.graphics.Bitmap
import java.io.OutputStream

/**
 * Animated GIF Encoder for Android (GIF89a)
 * Adapted from Kevin Weiner (FM Software).
 */
class AnimatedGifEncoder {
    private var width = 0
    private var height = 0
    private var delay = 10 // hundredths of a second (10 = 100ms = 10 fps)
    private var delayMs = 100f
    private var accumulatedDelayRemainder = 0f
    private var repeat = 0 // 0 = infinite loop
    private var quality = 10 // default sample factor for NeuQuant
    private var out: OutputStream? = null
    private var firstFrame = true
    private var frameCount = 0
    private var pixels: ByteArray? = null
    private var indexedPixels: ByteArray? = null
    private var colorTab: ByteArray? = null

    fun getFrameCount(): Int = frameCount

    fun setDelay(ms: Int) {
        delayMs = ms.toFloat()
        delay = Math.round(ms / 10.0).toInt().coerceAtLeast(1)
    }

    fun setDelay(ms: Float) {
        delayMs = ms
        delay = Math.round(ms / 10.0).toInt().coerceAtLeast(1)
    }

    fun setDelayCentiseconds(cs: Int) {
        delay = cs.coerceAtLeast(1)
        delayMs = cs * 10f
    }

    fun setFrameRate(fps: Float) {
        if (fps > 0f) {
            delayMs = 1000f / fps
            delay = Math.round(delayMs / 10.0).toInt().coerceAtLeast(1)
        }
    }

    fun setRepeat(repeat: Int) {
        this.repeat = repeat
    }

    fun setQuality(quality: Int) {
        this.quality = quality.coerceAtLeast(1)
    }

    fun start(os: OutputStream): Boolean {
        out = os
        firstFrame = true
        frameCount = 0
        accumulatedDelayRemainder = 0f
        return try {
            writeString("GIF89a")
            true
        } catch (_: Exception) {
            false
        }
    }

    fun addFrame(rgb: IntArray, w: Int, h: Int): Boolean {
        if (out == null || w <= 0 || h <= 0 || rgb.size < w * h) return false
        return try {
            width = w
            height = h
            setRgbPixels(rgb, w, h)
            analyzePixels()
            if (firstFrame) {
                writeLSD()
                writePalette()
                if (repeat >= 0) {
                    writeNetscapeExt()
                }
            }
            writeGraphicCtrlExt()
            writeImageDesc()
            if (!firstFrame) {
                writePalette()
            }
            writePixels()
            firstFrame = false
            frameCount++
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    fun addFrame(im: Bitmap): Boolean {
        val w = im.width
        val h = im.height
        if (w <= 0 || h <= 0) return false
        val rgb = IntArray(w * h)
        im.getPixels(rgb, 0, w, 0, 0, w, h)
        return addFrame(rgb, w, h)
    }

    fun finish(): Boolean {
        if (out == null || frameCount == 0) {
            out = null
            pixels = null
            indexedPixels = null
            colorTab = null
            firstFrame = true
            frameCount = 0
            return false
        }
        var ok = true
        try {
            out?.write(0x3b) // GIF trailer
            out?.flush()
        } catch (_: Exception) {
            ok = false
        }
        out = null
        pixels = null
        indexedPixels = null
        colorTab = null
        firstFrame = true
        frameCount = 0
        return ok
    }

    private fun setRgbPixels(rgb: IntArray, w: Int, h: Int) {
        pixels = ByteArray(w * h * 3)
        var count = 0
        val total = w * h
        for (i in 0 until total) {
            val p = rgb[i]
            pixels!![count++] = (p and 0xFF).toByte() // B
            pixels!![count++] = ((p shr 8) and 0xFF).toByte() // G
            pixels!![count++] = ((p shr 16) and 0xFF).toByte() // R
        }
    }

    private fun analyzePixels() {
        val len = pixels!!.size
        val nPix = len / 3
        indexedPixels = ByteArray(nPix)
        val nq = NeuQuant(pixels!!, len, quality)
        colorTab = nq.process()
        var k = 0
        for (i in 0 until nPix) {
            val index = nq.inxsearch(
                pixels!![k++].toInt() and 0xff,
                pixels!![k++].toInt() and 0xff,
                pixels!![k++].toInt() and 0xff
            )
            indexedPixels!![i] = index.toByte()
        }
        pixels = null
    }

    private fun writeGraphicCtrlExt() {
        out?.write(0x21) // extension introducer
        out?.write(0xf9) // GCE
        out?.write(4) // byte size
        out?.write(0) // packed fields (no transparency, disposal=0)
        val currentDelayCs = if (delayMs > 0f) {
            val targetCs = (delayMs / 10f) + accumulatedDelayRemainder
            val roundedCs = Math.round(targetCs).toInt().coerceAtLeast(1)
            accumulatedDelayRemainder = targetCs - roundedCs
            roundedCs
        } else {
            delay
        }
        writeShort(currentDelayCs) // delay time (10ms units)
        out?.write(0) // transparent color index
        out?.write(0) // block terminator
    }

    private fun writeImageDesc() {
        out?.write(0x2c) // image separator
        writeShort(0) // image left
        writeShort(0) // image top
        writeShort(width) // image width
        writeShort(height) // image height
        if (firstFrame) {
            out?.write(0) // no local color table on first frame (uses global)
        } else {
            out?.write(0x80 or 0x07) // local color table, 256 colors
        }
    }

    private fun writeLSD() {
        writeShort(width)
        writeShort(height)
        out?.write(0x80 or 0x70 or 0x07) // GCT flag, 8 bits/pixel, 256 colors
        out?.write(0) // background color index
        out?.write(0) // pixel aspect ratio
    }

    private fun writeNetscapeExt() {
        out?.write(0x21) // extension introducer
        out?.write(0xff) // app extension label
        out?.write(11) // block size
        writeString("NETSCAPE2.0")
        out?.write(3) // sub-block size
        out?.write(1) // loop sub-block id
        writeShort(repeat) // loop count (0 = infinite)
        out?.write(0) // block terminator
    }

    private fun writePalette() {
        out?.write(colorTab!!, 0, colorTab!!.size)
        val n = (3 * 256) - colorTab!!.size
        for (i in 0 until n) {
            out?.write(0)
        }
    }

    private fun writePixels() {
        val encoder = LZWEncoder(width, height, indexedPixels!!, 8)
        encoder.encode(out!!)
    }

    private fun writeShort(value: Int) {
        out?.write(value and 0xff)
        out?.write((value shr 8) and 0xff)
    }

    private fun writeString(s: String) {
        for (element in s) {
            out?.write(element.code)
        }
    }
}
