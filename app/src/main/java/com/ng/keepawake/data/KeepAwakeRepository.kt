package com.ng.keepawake.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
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
    private val _state = MutableStateFlow(KeepAwakeState.Off)
    val state: StateFlow<KeepAwakeState> = _state.asStateFlow()
    val enabled: Flow<Boolean> = context.keepAwakeStore.data.map { it[enabledKey] ?: false }
    val endAt: Flow<Long> = context.keepAwakeStore.data.map { it[endAtKey] ?: 0L }
    val chargingOnly: Flow<Boolean> = context.keepAwakeStore.data.map { it[chargingOnlyKey] ?: false }
    val batteryThreshold: Flow<Int> = context.keepAwakeStore.data.map { it[batteryThresholdKey] ?: 0 }

    suspend fun restore() {
        val prefs = context.keepAwakeStore.data.first()
        val active = prefs[enabledKey] ?: false
        val stored = KeepAwakeState.entries.getOrElse(prefs[stateKey] ?: 0) { KeepAwakeState.Off }
        _state.value = if (!active) KeepAwakeState.Off else stored
    }

    suspend fun setState(value: KeepAwakeState) {
        _state.value = value
        context.keepAwakeStore.edit {
            it[enabledKey] = value != KeepAwakeState.Off && value != KeepAwakeState.Error
            it[stateKey] = value.ordinal
        }
    }

    suspend fun setEndAt(value: Long) { context.keepAwakeStore.edit { it[endAtKey] = value } }
    suspend fun getEndAt(): Long = context.keepAwakeStore.data.first()[endAtKey] ?: 0L
    suspend fun setChargingOnly(value: Boolean) { context.keepAwakeStore.edit { it[chargingOnlyKey] = value } }
    suspend fun isChargingOnly(): Boolean = context.keepAwakeStore.data.first()[chargingOnlyKey] ?: false
    suspend fun setBatteryThreshold(value: Int) { context.keepAwakeStore.edit { it[batteryThresholdKey] = value.coerceIn(0, 50) } }
    suspend fun getBatteryThreshold(): Int = context.keepAwakeStore.data.first()[batteryThresholdKey] ?: 0
    suspend fun isEnabled(): Boolean = context.keepAwakeStore.data.first()[enabledKey] ?: false
}
