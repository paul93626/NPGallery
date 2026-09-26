package com.np.gallery.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class DragSelectTest {

    private val ids = listOf(10L, 11L, 12L, 13L, 14L, 15L)

    @Test
    fun forward_selectsContiguousRange() {
        assertEquals(setOf(11L, 12L, 13L), dragSelectResult(ids, 1, 3, emptySet(), deselect = false))
    }

    @Test
    fun backward_selectsRangeBeforeStart() {
        assertEquals(setOf(12L, 13L, 14L), dragSelectResult(ids, 4, 2, emptySet(), deselect = false))
    }

    @Test
    fun movingBack_shrinksRange() {
        val far = dragSelectResult(ids, 1, 4, emptySet(), deselect = false)
        val back = dragSelectResult(ids, 1, 2, emptySet(), deselect = false)
        assertEquals(setOf(11L, 12L, 13L, 14L), far)
        assertEquals(setOf(11L, 12L), back)
    }

    @Test
    fun deselectMode_removesRangeOnly() {
        val initial = setOf(10L, 11L, 12L, 13L, 15L)
        assertEquals(setOf(10L, 15L), dragSelectResult(ids, 1, 3, initial, deselect = true))
    }

    @Test
    fun priorSelectionOutsideRange_isPreserved() {
        val initial = setOf(10L, 15L, 99L)
        assertEquals(setOf(10L, 15L, 99L, 12L, 13L), dragSelectResult(ids, 2, 3, initial, deselect = false))
        // 되돌아와 구간이 줄어도 원래 선택은 그대로
        assertEquals(setOf(10L, 15L, 99L, 12L), dragSelectResult(ids, 2, 2, initial, deselect = false))
    }

    @Test
    fun indices_areClamped() {
        assertEquals(ids.toSet(), dragSelectResult(ids, -3, 100, emptySet(), deselect = false))
        assertEquals(setOf(15L), dragSelectResult(ids, 9, 7, emptySet(), deselect = false))
    }

    @Test
    fun emptyList_returnsInitial() {
        assertEquals(setOf(1L), dragSelectResult(emptyList(), 0, 3, setOf(1L), deselect = false))
    }

    @Test
    fun autoScroll_proportionalToEdgeProximity() {
        assertEquals(0f, dragSelectAutoScrollDelta(500f, 1000f, 100f, 20f), 0.001f)
        assertEquals(-10f, dragSelectAutoScrollDelta(50f, 1000f, 100f, 20f), 0.001f)
        assertEquals(-20f, dragSelectAutoScrollDelta(-30f, 1000f, 100f, 20f), 0.001f)
        assertEquals(10f, dragSelectAutoScrollDelta(950f, 1000f, 100f, 20f), 0.001f)
        assertEquals(20f, dragSelectAutoScrollDelta(1200f, 1000f, 100f, 20f), 0.001f)
        assertEquals(0f, dragSelectAutoScrollDelta(50f, 0f, 100f, 20f), 0.001f)
    }
}
