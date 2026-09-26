package com.np.gallery.util.gif

import java.io.OutputStream

/**
 * LZW Compression Encoder for GIF
 * Adapted from Jef Poskanzer / Kevin Weiner.
 */
class LZWEncoder(
    private val imgW: Int,
    private val imgH: Int,
    private val pixAry: ByteArray,
    private val initCodeSize: Int
) {
    companion object {
        private const val EOF = -1
        private const val BITS = 12
        private const val HSIZE = 5003
    }

    private var nBits = 0
    private var maxbits = BITS
    private var maxcode = 0
    private var maxmaxcode = 1 shl BITS
    private val htab = IntArray(HSIZE)
    private val codetab = IntArray(HSIZE)
    private var hsize = HSIZE
    private var freeEnt = 0
    private var clearFlg = false
    private var gInitBits = 0
    private var ClearCode = 0
    private var EOFCode = 0

    private var curAccum = 0
    private var curBits = 0

    private var aCount = 0
    private val accum = ByteArray(256)
    private var curPixel = 0

    private fun MAXCODE(n_bits: Int): Int = (1 shl n_bits) - 1

    private fun nextPixel(): Int {
        if (curPixel >= pixAry.size) return EOF
        return pixAry[curPixel++].toInt() and 0xff
    }

    private fun charOut(c: Byte, outs: OutputStream) {
        accum[aCount++] = c
        if (aCount >= 254) flushChar(outs)
    }

    private fun flushChar(outs: OutputStream) {
        if (aCount > 0) {
            outs.write(aCount)
            outs.write(accum, 0, aCount)
            aCount = 0
        }
    }

    private fun clHash(hsize: Int) {
        for (i in 0 until hsize) htab[i] = -1
    }

    private fun clBlock(outs: OutputStream) {
        clHash(hsize)
        freeEnt = ClearCode + 2
        clearFlg = true
        output(ClearCode, outs)
    }

    private fun output(code: Int, outs: OutputStream) {
        curAccum = curAccum or (code shl curBits)
        curBits += nBits

        while (curBits >= 8) {
            charOut((curAccum and 0xff).toByte(), outs)
            curAccum = curAccum shr 8
            curBits -= 8
        }

        if (freeEnt > maxcode || clearFlg) {
            if (clearFlg) {
                nBits = gInitBits
                maxcode = MAXCODE(nBits)
                clearFlg = false
            } else {
                nBits++
                maxcode = if (nBits == maxbits) maxmaxcode else MAXCODE(nBits)
            }
        }

        if (code == EOFCode) {
            while (curBits > 0) {
                charOut((curAccum and 0xff).toByte(), outs)
                curAccum = curAccum shr 8
                curBits -= 8
            }
            flushChar(outs)
        }
    }

    fun encode(outs: OutputStream) {
        outs.write(initCodeSize)
        curPixel = 0

        gInitBits = initCodeSize + 1
        clearFlg = false
        nBits = gInitBits
        maxcode = MAXCODE(nBits)

        ClearCode = 1 shl initCodeSize
        EOFCode = ClearCode + 1
        freeEnt = ClearCode + 2

        aCount = 0

        var ent = nextPixel()
        var hshift = 0
        var fcode = hsize
        while (fcode < 65536) {
            hshift++
            fcode *= 2
        }
        hshift = 8 - hshift

        val hsizeReg = hsize
        clHash(hsizeReg)
        output(ClearCode, outs)

        var c = nextPixel()
        while (c != EOF) {
            fcode = (c shl maxbits) + ent
            var i = (c shl hshift) xor ent

            if (htab[i] == fcode) {
                ent = codetab[i]
                c = nextPixel()
                continue
            } else if (htab[i] >= 0) {
                var disp = hsizeReg - i
                if (i == 0) disp = 1
                var found = false
                do {
                    i -= disp
                    if (i < 0) i += hsizeReg
                    if (htab[i] == fcode) {
                        ent = codetab[i]
                        found = true
                        break
                    }
                } while (htab[i] >= 0)
                if (found) {
                    c = nextPixel()
                    continue
                }
            }
            output(ent, outs)
            ent = c
            if (freeEnt < maxmaxcode) {
                codetab[i] = freeEnt++
                htab[i] = fcode
            } else {
                clBlock(outs)
            }
            c = nextPixel()
        }
        if (ent != EOF) {
            output(ent, outs)
        }
        output(EOFCode, outs)
        outs.write(0) // Block terminator
    }
}
