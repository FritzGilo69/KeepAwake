package com.ng.keepawake.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.keepAwakeStore by preferencesDataStore(name = "keep_awake")

class KeepAwakeRepository(private val context: Context) {
    private val enabledKey = booleanPreferencesKey("enabled")
    private val stateKey = intPreferencesKey("state")
    private val endAtKey = longPreferencesKey("end_at")
    private val chargingOnlyKey = booleanPreferencesKey("charging_only")
    private val batteryThresholdKey = intPreferencesKey("battery_threshold")
    private val dimKey = booleanPreferencesKey("dim")
    private val themeKey = androidx.datastore.preferences.core.stringPreferencesKey("theme")
    private val hapticsKey = booleanPreferencesKey("haptics")
    private val scheduleEnabledKey = booleanPreferencesKey("schedule_enabled")
    private val scheduleDaysKey = intPreferencesKey("schedule_days")
    private val scheduleStartKey = intPreferencesKey("schedule_start")
    private val scheduleEndKey = intPreferencesKey("schedule_end")
    private val perAppEnabledKey = booleanPreferencesKey("per_app_enabled")
    private val selectedAppsKey = stringSetPreferencesKey("selected_apps")
    private val warningShownKey = booleanPreferencesKey("warning_shown")
    private val scheduledSessionKey = booleanPreferencesKey("scheduled_session")
    private val _state = MutableStateFlow(KeepAwakeState.Off)
    val state: StateFlow<KeepAwakeState> = _state.asStateFlow()
    val enabled: Flow<Boolean> = context.keepAwakeStore.data.map { it[enabledKey] ?: false }
    val endAt: Flow<Long> = context.keepAwakeStore.data.map { it[endAtKey] ?: 0L }
    val chargingOnly: Flow<Boolean> = context.keepAwakeStore.data.map { it[chargingOnlyKey] ?: false }
    val batteryThreshold: Flow<Int> = context.keepAwakeStore.data.map { it[batteryThresholdKey] ?: 0 }
    val dim: Flow<Boolean> = context.keepAwakeStore.data.map { it[dimKey] ?: false }
    val theme: Flow<String> = context.keepAwakeStore.data.map { it[themeKey] ?: "system" }
    val haptics: Flow<Boolean> = context.keepAwakeStore.data.map { it[hapticsKey] ?: true }
    val scheduleEnabled: Flow<Boolean> = context.keepAwakeStore.data.map { it[scheduleEnabledKey] ?: false }
    val scheduleDays: Flow<Int> = context.keepAwakeStore.data.map { it[scheduleDaysKey] ?: 62 }
    val scheduleStart: Flow<Int> = context.keepAwakeStore.data.map { it[scheduleStartKey] ?: 540 }
    val scheduleEnd: Flow<Int> = context.keepAwakeStore.data.map { it[scheduleEndKey] ?: 1020 }
    val perAppEnabled: Flow<Boolean> = context.keepAwakeStore.data.map { it[perAppEnabledKey] ?: false }
    val selectedApps: Flow<Set<String>> = context.keepAwakeStore.data.map { it[selectedAppsKey] ?: emptySet() }

    suspend fun restore() {
        val prefs = context.keepAwakeStore.data.first()
        val active = prefs[enabledKey] ?: false
        val stored = KeepAwakeState.entries.getOrElse(prefs[stateKey] ?: 0) { KeepAwakeState.Off }
        if (active && TimerPolicy.isExpired(prefs[endAtKey] ?: 0L, System.currentTimeMillis())) {
            context.keepAwakeStore.edit {
                it[enabledKey] = false
                it[stateKey] = KeepAwakeState.Off.ordinal
                // Keep the expired deadline until a live service can observe it
                // and release its overlay; a fresh start explicitly resets it.
                it[scheduledSessionKey] = false
            }
            _state.value = KeepAwakeState.Off
            return
        }
        // Legacy Limited meant a temporary wake lock. That lock cannot survive process
        // death, so never restore a stale Limited session as if it were still active.
        if (active && stored != KeepAwakeState.On && stored != KeepAwakeState.Paused) {
            // Reconcile corrupt or legacy active flags instead of exposing a phantom
            // session. In particular, a migrated Limited session has no live resource.
            context.keepAwakeStore.edit {
                it[enabledKey] = false
                it[stateKey] = if (stored == KeepAwakeState.Error) KeepAwakeState.Error.ordinal else KeepAwakeState.Off.ordinal
                it[endAtKey] = 0L
                it[scheduledSessionKey] = false
            }
            _state.value = if (stored == KeepAwakeState.Error) KeepAwakeState.Error else KeepAwakeState.Off
        } else {
            _state.value = if (active) stored else if (stored == KeepAwakeState.Error) KeepAwakeState.Error else KeepAwakeState.Off
        }
    }

    suspend fun setState(value: KeepAwakeState) {
        _state.value = value
        context.keepAwakeStore.edit {
            it[enabledKey] = value != KeepAwakeState.Off && value != KeepAwakeState.Error
            it[stateKey] = value.ordinal
            if (value == KeepAwakeState.Off || value == KeepAwakeState.Error) it[scheduledSessionKey] = false
        }
    }

    suspend fun setEndAt(value: Long) { context.keepAwakeStore.edit { it[endAtKey] = value } }
    suspend fun getEndAt(): Long = context.keepAwakeStore.data.first()[endAtKey] ?: 0L
    suspend fun setChargingOnly(value: Boolean) { context.keepAwakeStore.edit { it[chargingOnlyKey] = value } }
    suspend fun isChargingOnly(): Boolean = context.keepAwakeStore.data.first()[chargingOnlyKey] ?: false
    suspend fun setBatteryThreshold(value: Int) { context.keepAwakeStore.edit { it[batteryThresholdKey] = value.coerceIn(0, 50) } }
    suspend fun getBatteryThreshold(): Int = context.keepAwakeStore.data.first()[batteryThresholdKey] ?: 0
    suspend fun setDim(value: Boolean) { context.keepAwakeStore.edit { it[dimKey] = value } }
    suspend fun isDim(): Boolean = context.keepAwakeStore.data.first()[dimKey] ?: false
    suspend fun setTheme(value: String) { context.keepAwakeStore.edit { it[themeKey] = value } }
    suspend fun setHaptics(value: Boolean) { context.keepAwakeStore.edit { it[hapticsKey] = value } }
    suspend fun setSchedule(enabled: Boolean, days: Int, startMinute: Int, endMinute: Int) { context.keepAwakeStore.edit { it[scheduleEnabledKey] = enabled; it[scheduleDaysKey] = days; it[scheduleStartKey] = startMinute.coerceIn(0, 1439); it[scheduleEndKey] = endMinute.coerceIn(0, 1439) } }
    suspend fun getSchedule(): ScheduleConfig { val p = context.keepAwakeStore.data.first(); return ScheduleConfig(p[scheduleEnabledKey] ?: false, p[scheduleDaysKey] ?: 62, p[scheduleStartKey] ?: 540, p[scheduleEndKey] ?: 1020) }
    suspend fun setPerAppEnabled(value: Boolean) { context.keepAwakeStore.edit { it[perAppEnabledKey] = value } }
    suspend fun isPerAppEnabled(): Boolean = context.keepAwakeStore.data.first()[perAppEnabledKey] ?: false
    suspend fun setSelectedApps(value: Set<String>) { context.keepAwakeStore.edit { it[selectedAppsKey] = value } }
    suspend fun getSelectedApps(): Set<String> = context.keepAwakeStore.data.first()[selectedAppsKey] ?: emptySet()
    suspend fun hasShownWarning(): Boolean = context.keepAwakeStore.data.first()[warningShownKey] ?: false
    suspend fun markWarningShown() { context.keepAwakeStore.edit { it[warningShownKey] = true } }
    suspend fun isEnabled(): Boolean = context.keepAwakeStore.data.first()[enabledKey] ?: false
    suspend fun setScheduledSession(value: Boolean) { context.keepAwakeStore.edit { it[scheduledSessionKey] = value } }
    suspend fun isScheduledSession(): Boolean = context.keepAwakeStore.data.first()[scheduledSessionKey] ?: false
}
