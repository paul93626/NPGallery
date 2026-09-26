package com.np.gallery.data

import android.net.Uri
import com.np.gallery.model.MediaItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.Mockito.mock
import java.util.Calendar
import java.util.TimeZone

class SearchFilterTest {

    private val seoul: TimeZone = TimeZone.getTimeZone("Asia/Seoul")
    private val uri: Uri = mock(Uri::class.java)

    private fun local(y: Int, m: Int, d: Int, h: Int = 0, min: Int = 0, s: Int = 0, ms: Int = 0, zone: TimeZone = seoul): Long =
        Calendar.getInstance(zone).apply {
            clear()
            set(y, m - 1, d, h, min, s)
            set(Calendar.MILLISECOND, ms)
        }.timeInMillis

    // DateRangePicker가 주는 형태: 해당 날짜의 UTC 자정
    private fun utcDate(y: Int, m: Int, d: Int): Long = local(y, m, d, zone = TimeZone.getTimeZone("UTC"))

    private fun item(
        name: String = "a.jpg",
        date: Long = 0L,
        video: Boolean = false,
        path: String = "/storage/emulated/0/DCIM/Camera/$name"
    ) = MediaItem(
        id = name.hashCode().toLong(), uri = uri, displayName = name, dateTaken = date,
        width = 0, height = 0, size = 0L, bucketName = "b",
        mimeType = if (video) "video/mp4" else "image/jpeg", isVideo = video, fullPath = path
    )

    private val now = local(2026, 9, 26, 14, 30)

    private fun m(it: MediaItem, f: SearchFilter, q: String = "") = matches(it, f, now, seoul, q)

    @Test
    fun defaultFilterMatchesEverythingAndApplyReturnsSameList() {
        val list = listOf(item("a.jpg"), item("b.mp4", video = true))
        assertTrue(SearchFilter().isDefault)
        assertTrue(list.all { m(it, SearchFilter()) })
        assertSame(list, applySearchFilter(list, SearchFilter(), now, seoul))
    }

    @Test
    fun typeFilter() {
        val photo = item("p.jpg")
        val video = item("v.mp4", video = true)
        val photos = SearchFilter(type = SearchMediaType.PHOTO)
        val videos = SearchFilter(type = SearchMediaType.VIDEO)
        assertTrue(m(photo, photos)); assertFalse(m(video, photos))
        assertTrue(m(video, videos)); assertFalse(m(photo, videos))
    }

    @Test
    fun todayBoundaries() {
        val f = SearchFilter(period = SearchPeriod.TODAY)
        assertTrue(m(item(date = local(2026, 9, 26, 0, 0)), f))
        assertTrue(m(item(date = local(2026, 9, 26, 23, 59, 59, 999)), f))
        assertFalse(m(item(date = local(2026, 9, 25, 23, 59, 59, 999)), f))
        assertFalse(m(item(date = local(2026, 9, 27, 0, 0)), f))
    }

    @Test
    fun thisMonthBoundaries() {
        val f = SearchFilter(period = SearchPeriod.THIS_MONTH)
        assertTrue(m(item(date = local(2026, 9, 1)), f))
        assertTrue(m(item(date = local(2026, 9, 30, 23, 59, 59, 999)), f))
        assertFalse(m(item(date = local(2026, 8, 31, 23, 59, 59, 999)), f))
        assertFalse(m(item(date = local(2026, 10, 1)), f))
    }

    @Test
    fun thisMonthInDecemberRollsIntoNextYear() {
        val dec = local(2026, 12, 15, 10, 0)
        val f = SearchFilter(period = SearchPeriod.THIS_MONTH)
        val w = periodWindow(f, dec, seoul)!!
        assertEquals(local(2026, 12, 1), w.start)
        assertEquals(local(2027, 1, 1), w.endExclusive)
    }

    @Test
    fun thisYearBoundaries() {
        val f = SearchFilter(period = SearchPeriod.THIS_YEAR)
        assertTrue(m(item(date = local(2026, 1, 1)), f))
        assertTrue(m(item(date = local(2026, 12, 31, 23, 59, 59, 999)), f))
        assertFalse(m(item(date = local(2025, 12, 31, 23, 59, 59, 999)), f))
        assertFalse(m(item(date = local(2027, 1, 1)), f))
    }

    @Test
    fun periodUsesGivenZone() {
        // 서울 9/26 00:30 = UTC 9/25 15:30 → 서울 기준 "오늘"이지만 UTC 기준으로는 어제
        val t = local(2026, 9, 26, 0, 30)
        val f = SearchFilter(period = SearchPeriod.TODAY)
        val nowSeoul = local(2026, 9, 26, 10, 0)
        assertTrue(matches(item(date = t), f, nowSeoul, seoul))
        assertFalse(matches(item(date = t), f, nowSeoul, TimeZone.getTimeZone("UTC")))
    }

    @Test
    fun customRangeIncludesWholeEndDay() {
        val f = SearchFilter(
            period = SearchPeriod.CUSTOM,
            customStartUtcMillis = utcDate(2026, 3, 10),
            customEndUtcMillis = utcDate(2026, 3, 12)
        )
        assertTrue(m(item(date = local(2026, 3, 10, 0, 0)), f))
        assertTrue(m(item(date = local(2026, 3, 12, 23, 59, 59, 999)), f))
        assertFalse(m(item(date = local(2026, 3, 9, 23, 59, 59, 999)), f))
        assertFalse(m(item(date = local(2026, 3, 13, 0, 0)), f))
    }

    @Test
    fun customSingleDayAndMissingEnd() {
        val f = SearchFilter(period = SearchPeriod.CUSTOM, customStartUtcMillis = utcDate(2026, 3, 10))
        assertTrue(m(item(date = local(2026, 3, 10, 12, 0)), f))
        assertFalse(m(item(date = local(2026, 3, 11, 0, 0)), f))
    }

    @Test
    fun customWithoutDatesIsUnbounded() {
        assertNull(periodWindow(SearchFilter(period = SearchPeriod.CUSTOM), now, seoul))
        assertNull(periodWindow(SearchFilter(), now, seoul))
    }

    @Test
    fun folderMatchesFullDirectoryPathOnly() {
        val cam = item("a.jpg", path = "/storage/emulated/0/DCIM/Camera/a.jpg")
        // 이름이 같은 다른 폴더(Camera)는 제외돼야 함
        val otherCam = item("b.jpg", path = "/storage/emulated/0/Pictures/Camera/b.jpg")
        val sub = item("c.jpg", path = "/storage/emulated/0/DCIM/Camera/sub/c.jpg")
        val f = SearchFilter(folderPath = "/storage/emulated/0/DCIM/Camera")
        assertTrue(m(cam, f))
        assertFalse(m(otherCam, f))
        assertFalse(m(sub, f))
        assertTrue(m(cam, SearchFilter(folderPath = "/storage/emulated/0/DCIM/Camera/")))
    }

    @Test
    fun customDirResolverIsUsed() {
        val f = SearchFilter(folderPath = "/x")
        assertTrue(matches(item(path = ""), f, now, seoul, dirOf = { "/x" }))
    }

    @Test
    fun combinesWithQueryUsingAnd() {
        val f = SearchFilter(type = SearchMediaType.VIDEO, period = SearchPeriod.THIS_YEAR)
        val hit = item("Trip_2026.mp4", date = local(2026, 5, 1), video = true)
        assertTrue(m(hit, f, "trip"))
        assertFalse(m(hit, f, "beach"))
        assertFalse(m(item("Trip.jpg", date = local(2026, 5, 1)), f, "trip"))
        assertFalse(m(item("Trip.mp4", date = local(2025, 5, 1), video = true), f, "trip"))
    }

    @Test
    fun applyFilterKeepsOrder() {
        val list = listOf(
            item("1.mp4", video = true), item("2.jpg"), item("3.mp4", video = true)
        )
        val out = applySearchFilter(list, SearchFilter(type = SearchMediaType.VIDEO), now, seoul)
        assertEquals(listOf("1.mp4", "3.mp4"), out.map { it.displayName })
    }
}
