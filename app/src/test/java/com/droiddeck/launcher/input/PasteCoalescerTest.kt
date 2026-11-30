package com.droiddeck.launcher.input

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 连续提交不能叠在同一个粘贴窗口里：先按下的那批还没发出去，后一批就改了剪贴板，
 * 粘出来的会是「世界世界」这种重复。这里锁住合并规则。
 */
class PasteCoalescerTest {
    @Test
    fun singleBatchIsTakenWhole() {
        val coalescer = PasteCoalescer()
        assertTrue(coalescer.offer("你好"))
        assertEquals("你好", coalescer.take())
        assertFalse(coalescer.finish())
        assertFalse(coalescer.busy())
    }

    @Test
    fun secondSubmissionDuringAFlightWaitsForTheNextBatch() {
        val coalescer = PasteCoalescer()
        assertTrue(coalescer.offer("你好"))
        assertEquals("你好", coalescer.take())

        // 还没按下去，第二次提交进来：不能再发布，只能排队。
        assertFalse(coalescer.offer("世界"))
        assertTrue(coalescer.busy())

        // 第一批按完，第二批接上。
        assertTrue(coalescer.finish())
        assertEquals("世界", coalescer.take())
        assertFalse(coalescer.finish())
    }

    @Test
    fun rapidSubmissionsArrivingBeforeTheTakeAreMergedNotRepeated() {
        val coalescer = PasteCoalescer()
        assertTrue(coalescer.offer("你"))
        coalescer.offer("好")
        coalescer.offer("世")
        coalescer.offer("界")
        assertEquals("你好世界", coalescer.take())
        assertFalse(coalescer.finish())
    }

    @Test
    fun emptyTextIsDroppedAndNeverStartsABatch() {
        val coalescer = PasteCoalescer()
        assertFalse(coalescer.offer(""))
        assertFalse(coalescer.busy())
        assertFalse(coalescer.finish())
    }

    @Test
    fun abortDropsTheBatchAndLetsTheNextThrough() {
        val coalescer = PasteCoalescer()
        assertTrue(coalescer.offer("你好"))
        assertEquals("你好", coalescer.take())
        assertFalse(coalescer.offer("世界"))

        coalescer.abort()
        assertFalse(coalescer.busy())

        assertTrue(coalescer.offer("再来"))
        assertEquals("再来", coalescer.take())
    }

    @Test
    fun finishedBatchDoesNotResurrectItsText() {
        val coalescer = PasteCoalescer()
        assertTrue(coalescer.offer("你好"))
        coalescer.take()
        coalescer.finish()

        assertFalse(coalescer.finish())
        assertEquals("", coalescer.take())
    }
}
