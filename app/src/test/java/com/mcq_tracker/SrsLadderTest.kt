package com.mcq_tracker

import com.mcq_tracker.domain.SrsLadder
import org.junit.Assert.*
import org.junit.Test

class SrsLadderTest {
    @Test fun ladderAdvances() {
        assertEquals(1, SrsLadder.next(0, true, 4).nextInDays)
        assertEquals(3, SrsLadder.next(1, true, 4).nextInDays)
        assertEquals(7, SrsLadder.next(2, true, 4).nextInDays)
        assertEquals(21, SrsLadder.next(3, true, 4).nextInDays)
        assertEquals(60, SrsLadder.next(4, true, 4).nextInDays)
    }
    @Test fun missReturnsTomorrow() {
        val r = SrsLadder.next(3, false, 4)
        assertEquals(1, r.nextInDays); assertEquals(0, r.newStreak)
    }
    @Test fun guessingReturnsIn2Days() {
        val r = SrsLadder.next(2, true, 1)
        assertEquals(2, r.nextInDays); assertEquals(2, r.newStreak)
    }
    @Test fun gradingIsCaseInsensitive() {
        assertTrue(SrsLadder.grade("b", "B"))
    }
}
