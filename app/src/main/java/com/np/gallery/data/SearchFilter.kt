package com.np.gallery.data

import com.np.gallery.model.MediaItem
import java.util.Calendar
import java.util.TimeZone

// 검색 필터 (검색창이 열려 있을 때만 의미가 있음. 검색어와 AND로 결합)
enum class SearchMediaType { ALL, PHOTO, VIDEO }

enum class SearchPeriod { ALL, TODAY, THIS_MONTH, THIS_YEAR, CUSTOM }

@androidx.compose.runtime.Immutable
data class SearchFilter(
    val type: SearchMediaType = SearchMediaType.ALL,
    val period: SearchPeriod = SearchPeriod.ALL,
    // CUSTOM 기간: Material3 DateRangePicker가 주는 "UTC 자정" millis (날짜만 의미). 끝 날짜는 그날 하루 전체 포함.
    val customStartUtcMillis: Long? = null,
    val customEndUtcMillis: Long? = null,
    // 폴더 절대경로 (Album.folderPath). null이면 전체
    val folderPath: String? = null
) {
    val isDefault: Boolean get() = this == DEFAULT

    companion object {
        val DEFAULT = SearchFilter()
    }
}

/** [start, endExclusive) 밀리초 구간 */
data class TimeWindow(val start: Long, val endExclusive: Long) {
    operator fun contains(millis: Long): Boolean = millis >= start && millis < endExclusive
}

/** 기간 필터의 경계. ALL(또는 CUSTOM인데 날짜가 없으면)은 null = 제한 없음. [zone]은 보통 기기 기본 시간대. */
fun periodWindow(filter: SearchFilter, nowMillis: Long, zone: TimeZone): TimeWindow? {
    val cal = Calendar.getInstance(zone)
    fun startOfDay(c: Calendar) {
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0)
        c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
    }
    return when (filter.period) {
        SearchPeriod.ALL -> null
        SearchPeriod.TODAY -> {
            cal.timeInMillis = nowMillis; startOfDay(cal)
            val s = cal.timeInMillis
            cal.add(Calendar.DAY_OF_MONTH, 1)
            TimeWindow(s, cal.timeInMillis)
        }
        SearchPeriod.THIS_MONTH -> {
            cal.timeInMillis = nowMillis; startOfDay(cal); cal.set(Calendar.DAY_OF_MONTH, 1)
            val s = cal.timeInMillis
            cal.add(Calendar.MONTH, 1)
            TimeWindow(s, cal.timeInMillis)
        }
        SearchPeriod.THIS_YEAR -> {
            cal.timeInMillis = nowMillis; startOfDay(cal); cal.set(Calendar.DAY_OF_YEAR, 1)
            val s = cal.timeInMillis
            cal.add(Calendar.YEAR, 1)
            TimeWindow(s, cal.timeInMillis)
        }
        SearchPeriod.CUSTOM -> {
            val startUtc = filter.customStartUtcMillis ?: return null
            val endUtc = filter.customEndUtcMillis ?: startUtc
            val s = localDayStart(minOf(startUtc, endUtc), zone)
            // 끝 날짜 하루 전체 포함 → 다음날 0시(로컬) 미포함
            val e = Calendar.getInstance(zone).apply {
                timeInMillis = localDayStart(maxOf(startUtc, endUtc), zone)
                add(Calendar.DAY_OF_MONTH, 1)
            }.timeInMillis
            TimeWindow(s, e)
        }
    }
}

// 피커의 UTC 자정 millis가 가리키는 "달력 날짜"를 [zone]의 그날 0시로 바꾼다
private fun localDayStart(utcDateMillis: Long, zone: TimeZone): Long {
    val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = utcDateMillis }
    return Calendar.getInstance(zone).apply {
        clear()
        set(utc.get(Calendar.YEAR), utc.get(Calendar.MONTH), utc.get(Calendar.DAY_OF_MONTH), 0, 0, 0)
    }.timeInMillis
}

/** 파일 전체 경로의 부모 폴더 (MediaRepository.getDirectoryPath의 fullPath 경로와 같은 규칙) */
fun parentDirOf(item: MediaItem): String {
    val full = item.fullPath.replace('\\', '/')
    val idx = full.lastIndexOf('/')
    return if (idx > 0) full.substring(0, idx) else ""
}

private fun matchesIn(
    item: MediaItem,
    filter: SearchFilter,
    window: TimeWindow?,
    query: String,
    dirOf: (MediaItem) -> String
): Boolean {
    when (filter.type) {
        SearchMediaType.ALL -> Unit
        SearchMediaType.PHOTO -> if (item.isVideo) return false
        SearchMediaType.VIDEO -> if (!item.isVideo) return false
    }
    if (window != null && item.dateTaken !in window) return false
    val folder = filter.folderPath
    if (folder != null && dirOf(item).trimEnd('/') != folder.replace('\\', '/').trimEnd('/')) return false
    // 검색어는 VM과 같은 규칙(파일명 부분 일치)
    if (query.isNotBlank() && !item.displayName.contains(query, ignoreCase = true)) return false
    return true
}

/** 항목 1건이 필터(+선택적 검색어)를 모두 만족하는지. */
fun matches(
    item: MediaItem,
    filter: SearchFilter,
    nowMillis: Long,
    zone: TimeZone,
    query: String = "",
    dirOf: (MediaItem) -> String = ::parentDirOf
): Boolean = matchesIn(item, filter, periodWindow(filter, nowMillis, zone), query, dirOf)

/** 목록 필터링. 기본 필터면 원본을 그대로 돌려줘 비용이 없다. 순서는 유지. */
fun applySearchFilter(
    items: List<MediaItem>,
    filter: SearchFilter,
    nowMillis: Long,
    zone: TimeZone,
    dirOf: (MediaItem) -> String = ::parentDirOf
): List<MediaItem> {
    if (filter.isDefault) return items
    val window = periodWindow(filter, nowMillis, zone)
    return items.filter { matchesIn(it, filter, window, "", dirOf) }
}
