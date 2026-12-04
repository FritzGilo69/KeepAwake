package com.ng.keepawake

import com.ng.keepawake.data.BatteryPolicy
import com.ng.keepawake.data.KeepAwakeEvent
import com.ng.keepawake.data.KeepAwakeState
import com.ng.keepawake.data.KeepAwakeStateMachine
import com.ng.keepawake.data.TimerPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeepAwakeRulesTest {
    @Test fun timerEndAtAndNever() {
        assertEquals(1_900_000L, TimerPolicy.endAt(1_000_000L, 15))
        assertEquals(0L, TimerPolicy.endAt(1_000_000L, 0))
    }

    @Test fun timerExpiresOnlyAtDeadline() {
        assertFalse(TimerPolicy.isExpired(2_000L, 1_999L))
        assertTrue(TimerPolicy.isExpired(2_000L, 2_000L))
        assertFalse(TimerPolicy.isExpired(0L, 99_999L))
    }

    @Test fun batteryThresholdAndChargingPolicy() {
        assertTrue(BatteryPolicy.shouldStop(15, 15))
        assertFalse(BatteryPolicy.shouldStop(16, 15))
        assertFalse(BatteryPolicy.shouldStop(1, 0))
        assertTrue(BatteryPolicy.shouldPause(true, false))
        assertFalse(BatteryPolicy.shouldPause(true, true))
        assertFalse(BatteryPolicy.shouldPause(false, false))
        assertTrue(BatteryPolicy.shouldRemainPaused(true, false, false))
        assertTrue(BatteryPolicy.shouldRemainPaused(false, true, true))
        assertFalse(BatteryPolicy.shouldRemainPaused(false, true, false))
    }

    @Test fun stateMachineRequiresOverlayAndSupportsPauseResume() {
        assertEquals(KeepAwakeState.On, KeepAwakeStateMachine.reduce(KeepAwakeState.Off, KeepAwakeEvent.Start(true)))
        assertEquals(KeepAwakeState.Error, KeepAwakeStateMachine.reduce(KeepAwakeState.Off, KeepAwakeEvent.Start(false)))
        assertEquals(KeepAwakeState.Paused, KeepAwakeStateMachine.reduce(KeepAwakeState.On, KeepAwakeEvent.Pause))
        assertEquals(KeepAwakeState.Off, KeepAwakeStateMachine.reduce(KeepAwakeState.Paused, KeepAwakeEvent.Stop))
        assertEquals(KeepAwakeState.Error, KeepAwakeStateMachine.reduce(KeepAwakeState.On, KeepAwakeEvent.Fail))
    }
}
