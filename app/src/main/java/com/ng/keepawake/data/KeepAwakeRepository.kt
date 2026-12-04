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
import kotlinx.coroutines.flow.map

private val Context.keepAwakeStore by preferencesDataStore(name = "keep_awake")

class KeepAwakeRepository(private val context: Context) {
    private val enabledKey = booleanPreferencesKey("enabled")
    private val stateKey = intPreferencesKey("state")
    private val endAtKey = longPreferencesKey("end_at")
    private val _state = MutableStateFlow(KeepAwakeState.Off)
    val state: StateFlow<KeepAwakeState> = _state.asStateFlow()

    val enabled: Flow<Boolean> = context.keepAwakeStore.data.map { it[enabledKey] ?: false }
    val endAt: Flow<Long> = context.keepAwakeStore.data.map { it[endAtKey] ?: 0L }

    suspend fun restore() {
        context.keepAwakeStore.data.collect { prefs ->
            val active = prefs[enabledKey] ?: false
            val stored = KeepAwakeState.entries.getOrElse(prefs[stateKey] ?: 0) { KeepAwakeState.Off }
            _state.value = if (!active) KeepAwakeState.Off else stored
        }
    }

    suspend fun setState(value: KeepAwakeState) {
        _state.value = value
        context.keepAwakeStore.edit {
            it[enabledKey] = value == KeepAwakeState.On || value == KeepAwakeState.Limited
            it[stateKey] = value.ordinal
        }
    }

    suspend fun setEndAt(value: Long) {
        context.keepAwakeStore.edit { it[endAtKey] = value }
    }

    suspend fun isEnabled(): Boolean {
        return context.keepAwakeStore.data.map { it[enabledKey] ?: false }.firstValue()
    }

    private suspend fun <T> Flow<T>.firstValue(): T = kotlinx.coroutines.flow.first(this)
}
