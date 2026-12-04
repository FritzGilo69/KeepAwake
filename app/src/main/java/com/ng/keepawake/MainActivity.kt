package com.ng.keepawake

import android.content.ComponentName
import android.content.Intent
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.service.quicksettings.TileService
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.ng.keepawake.data.KeepAwakeState
import com.ng.keepawake.service.KeepAwakeIntents
import com.ng.keepawake.service.KeepAwakeService
import com.ng.keepawake.service.KeepAwakeTileService
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val overlaySettings = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        val repository = (application as NgKeepAwakeApp).repository
        lifecycleScope.launch { repository.restore() }
        setContent {
            val state by repository.state.collectAsState()
            val active = state == KeepAwakeState.On || state == KeepAwakeState.Limited
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(getString(R.string.app_name), style = MaterialTheme.typography.headlineMedium)
                        Spacer(Modifier.height(24.dp))
                        Text(
                            when (state) {
                                KeepAwakeState.On -> getString(R.string.status_on)
                                KeepAwakeState.Limited -> getString(R.string.status_limited)
                                KeepAwakeState.Paused -> getString(R.string.status_paused)
                                KeepAwakeState.Error -> getString(R.string.status_error)
                                KeepAwakeState.Off -> getString(R.string.status_off)
                            },
                            style = MaterialTheme.typography.titleLarge
                        )
                        Spacer(Modifier.height(16.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(getString(R.string.turn_on), modifier = Modifier.weight(1f))
                            Switch(checked = active, onCheckedChange = { enabled ->
                                val intent = Intent(this@MainActivity, KeepAwakeService::class.java)
                                    .setAction(if (enabled) KeepAwakeIntents.ACTION_START else KeepAwakeIntents.ACTION_STOP)
                                if (enabled) ContextCompat.startForegroundService(this@MainActivity, intent)
                                else startService(intent)
                            })
                        }
                        if (!Settings.canDrawOverlays(this@MainActivity)) {
                            Spacer(Modifier.height(16.dp))
                            Text(getString(R.string.overlay_explanation), style = MaterialTheme.typography.bodySmall)
                            Button(onClick = {
                                overlaySettings.launch(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                            }) { Text(getString(R.string.allow_overlay)) }
                        }
                        if (Build.VERSION.SDK_INT >= 33) {
                            Button(onClick = {
                                TileService.requestAddTileService(
                                    this@MainActivity,
                                    ComponentName(this@MainActivity, KeepAwakeTileService::class.java),
                                    getString(R.string.app_name),
                                    Icon.createWithResource(this@MainActivity, R.drawable.ic_screen_sun),
                                    mainExecutor
                                ) { }
                            }) { Text(getString(R.string.add_tile)) }
                        }
                    }
                }
            }
        }
    }
}
