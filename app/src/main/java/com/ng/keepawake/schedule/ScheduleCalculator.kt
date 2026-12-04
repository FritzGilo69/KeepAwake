package com.ng.keepawake.schedule

import com.ng.keepawake.data.ScheduleConfig
import java.util.Calendar

data class ScheduleEvent(val atMillis: Long, val starts: Boolean)

object ScheduleCalculator {
    fun isActive(nowMillis: Long, config: ScheduleConfig): Boolean {
        if (!config.enabled || config.daysMask == 0) return false
        for (offset in -1..0) {
            val start = Calendar.getInstance().apply {
                timeInMillis = nowMillis
                set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                add(Calendar.DAY_OF_YEAR, offset)
            }
            val dayBit = 1 shl (start.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY)
            if ((config.daysMask and dayBit) == 0) continue
            start.add(Calendar.MINUTE, config.startMinute)
            val end = (start.clone() as Calendar).apply {
                if (config.endMinute <= config.startMinute) add(Calendar.DAY_OF_YEAR, 1)
                set(Calendar.HOUR_OF_DAY, config.endMinute / 60)
                set(Calendar.MINUTE, config.endMinute % 60)
            }
            if (nowMillis >= start.timeInMillis && nowMillis < end.timeInMillis) return true
        }
        return false
    }

    fun nextEvent(nowMillis: Long, config: ScheduleConfig): ScheduleEvent? {
        if (!config.enabled || config.daysMask == 0) return null
        val candidates = mutableListOf<ScheduleEvent>()
        for (offset in -1..8) {
            val start = Calendar.getInstance().apply {
                timeInMillis = nowMillis
                set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                add(Calendar.DAY_OF_YEAR, offset)
            }
            val dayBit = 1 shl (start.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY)
            if ((config.daysMask and dayBit) == 0) continue
            start.add(Calendar.MINUTE, config.startMinute)
            val end = (start.clone() as Calendar).apply {
                if (config.endMinute <= config.startMinute) add(Calendar.DAY_OF_YEAR, 1)
                set(Calendar.HOUR_OF_DAY, config.endMinute / 60)
                set(Calendar.MINUTE, config.endMinute % 60)
            }
            if (start.timeInMillis > nowMillis) candidates += ScheduleEvent(start.timeInMillis, true)
            if (end.timeInMillis > nowMillis) candidates += ScheduleEvent(end.timeInMillis, false)
        }
        return candidates.minByOrNull { it.atMillis }
    }
}

enum class ScheduleSessionDecision { START_SCHEDULED, STOP_SCHEDULED, KEEP_MANUAL, NO_CHANGE }

object ScheduleSessionPolicy {
    fun decide(scheduleActive: Boolean, sessionEnabled: Boolean, scheduledSession: Boolean): ScheduleSessionDecision =
        when {
            scheduleActive && sessionEnabled && !scheduledSession -> ScheduleSessionDecision.KEEP_MANUAL
            scheduleActive -> ScheduleSessionDecision.START_SCHEDULED
            scheduledSession -> ScheduleSessionDecision.STOP_SCHEDULED
            else -> ScheduleSessionDecision.NO_CHANGE
        }
}
