package com.np.gallery.model

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class MediaCountFormatTest {

    // strings_gallery.xml의 plurals와 같은 모양의 라벨
    private val koPhoto: (Int, String) -> String = { _, s -> "사진 $s" }
    private val koVideo: (Int, String) -> String = { _, s -> "동영상 $s" }
    private val enPhoto: (Int, String) -> String = { n, s -> if (n == 1) "$s photo" else "$s photos" }
    private val enVideo: (Int, String) -> String = { n, s -> if (n == 1) "$s video" else "$s videos" }

    @Test
    fun bothTypes_joinedWithSeparator_andGrouped() {
        assertEquals(
            "사진 1,234 · 동영상 5",
            formatMediaCounts(1234, 5, koPhoto, koVideo, Locale.KOREA)
        )
    }

    @Test
    fun onlyPhotos_showsPhotosOnly() {
        assertEquals("사진 3", formatMediaCounts(3, 0, koPhoto, koVideo, Locale.KOREA))
    }

    @Test
    fun onlyVideos_showsVideosOnly() {
        assertEquals("동영상 12,000", formatMediaCounts(0, 12000, koPhoto, koVideo, Locale.KOREA))
    }

    @Test
    fun nothing_isEmpty() {
        assertEquals("", formatMediaCounts(0, 0, koPhoto, koVideo, Locale.KOREA))
    }

    @Test
    fun english_usesQuantityForPlurals() {
        assertEquals("1 photo · 2 videos", formatMediaCounts(1, 2, enPhoto, enVideo, Locale.US))
        assertEquals("1,500 photos · 1 video", formatMediaCounts(1500, 1, enPhoto, enVideo, Locale.US))
    }

    @Test
    fun groupingFollowsLocale() {
        assertEquals("1.234.567 photos", formatMediaCounts(1234567, 0, enPhoto, enVideo, Locale.GERMANY))
    }
}
