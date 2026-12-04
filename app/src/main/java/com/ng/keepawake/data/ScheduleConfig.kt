package com.ng.keepawake.data

data class ScheduleConfig(
    val enabled: Boolean,
    val daysMask: Int,
    val startMinute: Int,
    val endMinute: Int
)
