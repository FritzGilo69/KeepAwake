package com.ng.keepawake.service

import android.content.ComponentName
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.ng.keepawake.NgKeepAwakeApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import androidx.core.content.ContextCompat

class KeepAwakeTileService : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        val repository = (application as NgKeepAwakeApp).repository
        scope.launch {
            val enabled = repository.isEnabled()
            val intent = Intent(this@KeepAwakeTileService, KeepAwakeService::class.java)
                .setAction(if (enabled) KeepAwakeIntents.ACTION_STOP else KeepAwakeIntents.ACTION_START)
            if (enabled) startService(intent) else ContextCompat.startForegroundService(this@KeepAwakeTileService, intent)
            qsTile?.state = if (enabled) Tile.STATE_INACTIVE else Tile.STATE_ACTIVE
            qsTile?.updateTile()
        }
    }

    private fun refreshTile() {
        val tile = qsTile ?: return
        scope.launch {
            val repository = (application as NgKeepAwakeApp).repository
            repository.restore()
            val state = repository.state.value
            val enabled = repository.isEnabled()
            tile.state = when { state == com.ng.keepawake.data.KeepAwakeState.Error -> Tile.STATE_UNAVAILABLE; enabled -> Tile.STATE_ACTIVE; else -> Tile.STATE_INACTIVE }
            if (Build.VERSION.SDK_INT >= 29) tile.subtitle = when (state) { com.ng.keepawake.data.KeepAwakeState.Paused -> getString(com.ng.keepawake.R.string.tile_paused); com.ng.keepawake.data.KeepAwakeState.Error -> getString(com.ng.keepawake.R.string.status_error); else -> if (enabled) getString(com.ng.keepawake.R.string.tile_on) else getString(com.ng.keepawake.R.string.tile_off) }
            tile.label = getString(com.ng.keepawake.R.string.app_name)
            tile.updateTile()
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        fun requestRefresh(context: android.content.Context) {
            TileService.requestListeningState(context, ComponentName(context, KeepAwakeTileService::class.java))
        }
    }
}
