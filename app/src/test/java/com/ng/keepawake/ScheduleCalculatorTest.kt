package com.ng.keepawake

import com.ng.keepawake.data.ScheduleConfig
import com.ng.keepawake.schedule.ScheduleCalculator
import java.util.Calendar
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScheduleCalculatorTest {
    @Test fun weekdayScheduleStartsAtNextStartAndIsActiveInsideWindow() {
        val previous = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
        try {
            val mondayMorning = Calendar.getInstance().apply {
                set(2026, Calendar.DECEMBER, 7, 8, 0, 0); set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            val config = ScheduleConfig(true, 1 shl (Calendar.MONDAY - Calendar.SUNDAY), 9 * 60, 17 * 60)
            val event = ScheduleCalculator.nextEvent(mondayMorning, config)
            assertNotNull(event)
            assertTrue(event!!.starts)
            assertEquals(mondayMorning + 60 * 60 * 1000L, event.atMillis)
            val tenAm = mondayMorning + 2 * 60 * 60 * 1000L
            assertTrue(ScheduleCalculator.isActive(tenAm, config))
            assertTrue(!ScheduleCalculator.isActive(mondayMorning, config))
        } finally {
            TimeZone.setDefault(previous)
        }
    }
 
    @Test fun overnightWindowContinuesIntoFollowingDay() {
        val previous = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
        try {
            val mondayLate = Calendar.getInstance().apply {
                set(2026, Calendar.DECEMBER, 7, 23, 30, 0); set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            val mondayOnly = 1 shl (Calendar.MONDAY - Calendar.SUNDAY)
            val config = ScheduleConfig(true, mondayOnly, 22 * 60, 2 * 60)
            assertTrue(ScheduleCalculator.isActive(mondayLate, config))
            assertTrue(ScheduleCalculator.isActive(mondayLate + 2 * 60 * 60 * 1000L, config))
            assertTrue(!ScheduleCalculator.isActive(mondayLate + 3 * 60 * 60 * 1000L, config))
        } finally {
            TimeZone.setDefault(previous)
        }
    }

    @Test fun nextEventFindsEndOfOvernightWindowStartedYesterday() {
        val previous = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
        try {
            val mondayLate = Calendar.getInstance().apply {
                set(2026, Calendar.DECEMBER, 7, 23, 30, 0); set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            val mondayOnly = 1 shl (Calendar.MONDAY - Calendar.SUNDAY)
            val config = ScheduleConfig(true, mondayOnly, 22 * 60, 2 * 60)
            val next = ScheduleCalculator.nextEvent(mondayLate, config)
            assertTrue(next != null)
            assertTrue(!next!!.starts)
            assertEquals(mondayLate + 150 * 60 * 1000L, next.atMillis)
        } finally {
            TimeZone.setDefault(previous)
        }
    }

    @Test fun disabledScheduleHasNoEvent() {
        assertEquals(null, ScheduleCalculator.nextEvent(System.currentTimeMillis(), ScheduleConfig(false, 127, 500, 900)))
    }
}
