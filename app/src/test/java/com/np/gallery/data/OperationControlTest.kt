package com.np.gallery.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OperationControlTest {

    @Test
    fun cancellable_stopsBeforeNextItem_andKeepsProcessedOnes() {
        val control = OperationControl(total = 6)
        val processed = mutableListOf<Int>()
        for (i in (0 until 6).toList().cancellable(control)) {
            processed += i
            // 세 번째 항목 처리 도중 취소: 이 항목은 끝까지 처리되고 다음 항목은 시작하지 않아야 한다
            if (i == 2) control.cancel()
        }
        assertEquals(listOf(0, 1, 2), processed)
        assertEquals(3, control.doneCount)
        assertTrue(control.stoppedEarly)
    }

    @Test
    fun cancellable_countsItemsThatEndWithContinue() {
        val control = OperationControl(total = 4)
        val seen = mutableListOf<Int>()
        for (i in listOf(0, 1, 2, 3).cancellable(control)) {
            if (i % 2 == 0) continue
            seen += i
        }
        assertEquals(listOf(1, 3), seen)
        assertEquals(4, control.doneCount)
        assertFalse(control.stoppedEarly)
    }

    @Test
    fun cancellable_reportsProgressAfterEachItem() {
        val reports = mutableListOf<Pair<Int, Int>>()
        val control = OperationControl(total = 3) { done, total -> reports += done to total }
        listOf("a", "b", "c").cancellable(control).forEach { /* no-op */ }
        assertEquals(listOf(1 to 3, 2 to 3, 3 to 3), reports)
    }

    @Test
    fun cancellable_cancelledBeforeStart_processesNothing() {
        val control = OperationControl(total = 2).apply { cancel() }
        var ran = 0
        listOf(1, 2).cancellable(control).forEach { ran++ }
        assertEquals(0, ran)
    }

    @Test
    fun cancellable_withoutControl_isPlainIteration() {
        val list = listOf(1, 2, 3)
        assertEquals(list, list.cancellable(null).toList())
    }

    @Test
    fun cancelDuringLastItem_isNotStoppedEarly() {
        val control = OperationControl(total = 2)
        for (i in listOf(0, 1).cancellable(control)) if (i == 1) control.cancel()
        assertTrue(control.isCancelled)
        assertFalse("마지막 항목까지 처리됐으면 '일부만 처리'가 아니다", control.stoppedEarly)
    }

    @Test
    fun progressIsShownOnlyForFiveOrMoreItems() {
        assertFalse(shouldTrackProgress(0))
        assertTrue(shouldTrackProgress(1))
        assertTrue(shouldTrackProgress(4))
        assertTrue(shouldTrackProgress(5))
        assertTrue(shouldTrackProgress(340))
    }

    @Test
    fun progressFraction_isClamped() {
        assertEquals(0f, OperationProgress(OperationKind.MOVE, 0, 0).fraction, 0f)
        assertEquals(0.5f, OperationProgress(OperationKind.COPY, 5, 10).fraction, 0.0001f)
        assertEquals(1f, OperationProgress(OperationKind.TRASH, 12, 10).fraction, 0f)
    }
}

