package com.ng.keepawake.service

import android.content.ComponentName
import android.content.Intent
import android.app.PendingIntent
import android.annotation.SuppressLint
import android.os.Build
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.ng.keepawake.MainActivity
import com.ng.keepawake.NgKeepAwakeApp
import com.ng.keepawake.R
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
            // DataStore is the source of truth even when Android has killed our process.
            repository.restore()
            val enabled = repository.isEnabled()
            val serviceRunning = KeepAwakeService.isRunning(this@KeepAwakeTileService)
            if (enabled && serviceRunning) {
                sendBroadcast(Intent(this@KeepAwakeTileService, KeepAwakeStopReceiver::class.java))
                qsTile?.state = Tile.STATE_INACTIVE
                qsTile?.updateTile()
                return@launch
            }

            // Do not silently fall back to a less reliable wake lock. Guide the user
            // to the one required permission, then the tile works without opening the
            // app on subsequent taps.
            if (!Settings.canDrawOverlays(this@KeepAwakeTileService)) {
                qsTile?.state = Tile.STATE_UNAVAILABLE
                qsTile?.updateTile()
                openMainActivity()
                return@launch
            }

            repository.setEndAt(0L)
            repository.setScheduledSession(false)
            repository.setState(com.ng.keepawake.data.KeepAwakeState.On)
            try {
                ContextCompat.startForegroundService(
                    this@KeepAwakeTileService,
                    Intent(this@KeepAwakeTileService, KeepAwakeService::class.java)
                        .setAction(KeepAwakeIntents.ACTION_START)
                )
                qsTile?.state = Tile.STATE_ACTIVE
            } catch (_: RuntimeException) {
                repository.setState(com.ng.keepawake.data.KeepAwakeState.Error)
                repository.setEndAt(0L)
                qsTile?.state = Tile.STATE_UNAVAILABLE
                openMainActivity()
            }
            qsTile?.updateTile()
        }
    }


    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun openMainActivity() {
        val intent = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        if (Build.VERSION.SDK_INT >= 34) {
            val pendingIntent = PendingIntent.getActivity(
                this,
                0,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pendingIntent)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    private fun refreshTile() {
        val tile = qsTile ?: return
        scope.launch {
            val repository = (application as NgKeepAwakeApp).repository
            repository.restore()
            val enabled = repository.isEnabled()
            val serviceRunning = KeepAwakeService.isRunning(this@KeepAwakeTileService)
            val overlayAllowed = Settings.canDrawOverlays(this@KeepAwakeTileService)
            tile.state = when {
                !overlayAllowed && !(enabled && serviceRunning) -> Tile.STATE_UNAVAILABLE
                enabled && serviceRunning -> Tile.STATE_ACTIVE
                else -> Tile.STATE_INACTIVE
            }
            if (Build.VERSION.SDK_INT >= 29) {
                tile.subtitle = when {
                    enabled && serviceRunning && repository.state.value == com.ng.keepawake.data.KeepAwakeState.Paused -> getString(R.string.tile_paused)
                    enabled && serviceRunning -> getString(R.string.tile_on)
                    !overlayAllowed -> getString(R.string.tile_permission_required)
                    else -> getString(R.string.tile_off)
                }
            }
            tile.label = getString(R.string.app_name)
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
