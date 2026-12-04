package com.ng.keepawake.data

object TimerPolicy {
    fun endAt(nowMillis: Long, durationMinutes: Int): Long =
        if (durationMinutes <= 0) 0L else nowMillis + durationMinutes * 60_000L

    fun isExpired(endAtMillis: Long, nowMillis: Long): Boolean =
        endAtMillis > 0L && nowMillis >= endAtMillis
}

object BatteryPolicy {
    fun shouldStop(levelPercent: Int, thresholdPercent: Int): Boolean =
        thresholdPercent > 0 && levelPercent <= thresholdPercent

    fun shouldPause(chargingOnly: Boolean, isCharging: Boolean): Boolean =
        chargingOnly && !isCharging

    /** Per-app mode may resume a paused session after its next foreground-app poll. */
    fun shouldRemainPaused(chargingOnly: Boolean, isCharging: Boolean, perAppEnabled: Boolean): Boolean =
        shouldPause(chargingOnly, isCharging) || perAppEnabled
}

sealed interface KeepAwakeEvent {
    data class Start(val overlayAvailable: Boolean) : KeepAwakeEvent
    data object Pause : KeepAwakeEvent
    data object Stop : KeepAwakeEvent
    data object Fail : KeepAwakeEvent
}

object KeepAwakeStateMachine {
    fun reduce(current: KeepAwakeState, event: KeepAwakeEvent): KeepAwakeState = when (event) {
        is KeepAwakeEvent.Start -> if (event.overlayAvailable) KeepAwakeState.On else KeepAwakeState.Error
        KeepAwakeEvent.Pause -> if (current == KeepAwakeState.On || current == KeepAwakeState.Limited) KeepAwakeState.Paused else current
        KeepAwakeEvent.Stop -> KeepAwakeState.Off
        KeepAwakeEvent.Fail -> KeepAwakeState.Error
    }
}
