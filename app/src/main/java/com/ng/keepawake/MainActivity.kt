package com.ng.keepawake

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.graphics.drawable.Icon
import android.net.Uri
import android.app.AlarmManager
import android.app.StatusBarManager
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TextButton
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.ng.keepawake.data.KeepAwakeState
import com.ng.keepawake.data.TimerPolicy
import com.ng.keepawake.service.KeepAwakeIntents
import com.ng.keepawake.service.KeepAwakeService
import com.ng.keepawake.service.KeepAwakeTileService
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import com.ng.keepawake.schedule.ScheduleManager

class MainActivity : ComponentActivity() {
    private val overlaySettings = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { }
    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        val repository = (application as NgKeepAwakeApp).repository
        lifecycleScope.launch { repository.restore() }
        setContent {
            val state by repository.state.collectAsState()
            val chargingOnly by repository.chargingOnly.collectAsState(initial = false)
            val batteryLimit by repository.batteryThreshold.collectAsState(initial = 0)
            val dim by repository.dim.collectAsState(initial = false)
            val theme by repository.theme.collectAsState(initial = "system")
            val haptics by repository.haptics.collectAsState(initial = true)
            val scheduleEnabled by repository.scheduleEnabled.collectAsState(initial = false)
            val scheduleDays by repository.scheduleDays.collectAsState(initial = 62)
            val scheduleStart by repository.scheduleStart.collectAsState(initial = 540)
            val scheduleEnd by repository.scheduleEnd.collectAsState(initial = 1020)
            val perAppEnabled by repository.perAppEnabled.collectAsState(initial = false)
            val selectedApps by repository.selectedApps.collectAsState(initial = emptySet())
            val launchableApps = remember { packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0).map { it.activityInfo.packageName to it.loadLabel(packageManager).toString() }.distinctBy { it.first }.sortedBy { it.second.lowercase() } }
            var showWarning by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) { showWarning = !repository.hasShownWarning() }
            var batteryLimitValue by remember { mutableIntStateOf(0) }
            var scheduleStartValue by remember { mutableIntStateOf(540) }
            var scheduleEndValue by remember { mutableIntStateOf(1020) }
            LaunchedEffect(batteryLimit) { batteryLimitValue = batteryLimit }
            LaunchedEffect(scheduleStart) { scheduleStartValue = scheduleStart }
            LaunchedEffect(scheduleEnd) { scheduleEndValue = scheduleEnd }
            var durationMinutes by remember { mutableIntStateOf(0) }
            var customMinutes by remember { mutableIntStateOf(60) }
            val haptic = LocalHapticFeedback.current
            val active = state == KeepAwakeState.On || state == KeepAwakeState.Limited || state == KeepAwakeState.Paused
            val setTimer: (Int) -> Unit = { minutes ->
                if (haptics) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                durationMinutes = minutes
                if (active) lifecycleScope.launch { repository.setEndAt(TimerPolicy.endAt(System.currentTimeMillis(), minutes)) }
            }
            val dark = when (theme) { "dark" -> true; "light" -> false; else -> isSystemInDarkTheme() }
            MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
                if (showWarning) {
                    AlertDialog(
                        onDismissRequest = {
                            lifecycleScope.launch { repository.markWarningShown(); showWarning = false }
                        },
                        title = { Text(getString(R.string.battery_warning_title)) },
                        text = { Text(getString(R.string.battery_warning_message)) },
                        confirmButton = {
                            TextButton(onClick = {
                                lifecycleScope.launch { repository.markWarningShown(); showWarning = false }
                            }) { Text(getString(R.string.understand)) }
                        }
                    )
                }
                Surface(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CenterAlignedTopAppBar(title = { Text(getString(R.string.app_name)) })
                        if (state == KeepAwakeState.Limited) {
                            Surface(color = MaterialTheme.colorScheme.tertiaryContainer, shape = MaterialTheme.shapes.small) {
                                Text(getString(R.string.status_limited), modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                            }
                        } else {
                            Text(
                                when (state) {
                                    KeepAwakeState.On -> getString(R.string.status_on)
                                    KeepAwakeState.Paused -> getString(R.string.status_paused)
                                    KeepAwakeState.Error -> getString(R.string.status_error)
                                    KeepAwakeState.Off -> getString(R.string.status_off)
                                    KeepAwakeState.Limited -> getString(R.string.status_limited)
                                },
                                style = MaterialTheme.typography.titleLarge
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(getString(R.string.turn_on), modifier = Modifier.weight(1f))
                            Switch(checked = active, modifier = Modifier.semantics { contentDescription = getString(R.string.turn_on) }, onCheckedChange = { enabled ->
                                if (haptics) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                lifecycleScope.launch {
                                    repository.setEndAt(if (enabled) TimerPolicy.endAt(System.currentTimeMillis(), durationMinutes) else 0L)
                                    val intent = Intent(this@MainActivity, KeepAwakeService::class.java)
                                        .setAction(if (enabled) KeepAwakeIntents.ACTION_START else KeepAwakeIntents.ACTION_STOP)
                                    if (enabled) ContextCompat.startForegroundService(this@MainActivity, intent) else startService(intent)
                                }
                            })
                        }
                        Text(getString(R.string.timer_title), style = MaterialTheme.typography.titleMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(15, 30, 60).forEach { minutes ->
                                Button(onClick = { setTimer(minutes) }) { Text(when (minutes) { 15 -> getString(R.string.timer_15m); 30 -> getString(R.string.timer_30m); else -> getString(R.string.timer_1h) }) }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(120, 240, 0).forEach { minutes ->
                                Button(onClick = { setTimer(minutes) }) {
                                    Text(when (minutes) { 120 -> getString(R.string.timer_2h); 240 -> getString(R.string.timer_4h); else -> getString(R.string.timer_never) })
                                }
                            }
                        }
                        Text(getString(R.string.timer_custom, customMinutes))
                        Slider(
                            modifier = Modifier.semantics { contentDescription = getString(R.string.timer_custom, customMinutes) },
                            value = customMinutes.toFloat(),
                            onValueChange = { customMinutes = it.toInt(); durationMinutes = customMinutes },
                            onValueChangeFinished = { if (active) lifecycleScope.launch { repository.setEndAt(TimerPolicy.endAt(System.currentTimeMillis(), customMinutes)) } },
                            valueRange = 5f..480f,
                            steps = 94
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(getString(R.string.charging_only), modifier = Modifier.weight(1f))
                            Switch(checked = chargingOnly, modifier = Modifier.semantics { contentDescription = getString(R.string.charging_only) }, onCheckedChange = { value -> lifecycleScope.launch { repository.setChargingOnly(value); if (active) startService(Intent(this@MainActivity, KeepAwakeService::class.java).setAction(KeepAwakeIntents.ACTION_UPDATE)) } })
                        }
                        Text(getString(R.string.battery_limit, batteryLimitValue))
                        Slider(
                            modifier = Modifier.semantics { contentDescription = getString(R.string.battery_limit, batteryLimitValue) },
                            value = batteryLimitValue.toFloat(),
                            onValueChange = { batteryLimitValue = it.toInt() },
                            onValueChangeFinished = {
                                lifecycleScope.launch {
                                    repository.setBatteryThreshold(batteryLimitValue)
                                    if (active) startService(Intent(this@MainActivity, KeepAwakeService::class.java).setAction(KeepAwakeIntents.ACTION_UPDATE))
                                }
                            },
                            valueRange = 0f..50f,
                            steps = 49
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(getString(R.string.dim_mode), modifier = Modifier.weight(1f))
                            Switch(checked = dim, modifier = Modifier.semantics { contentDescription = getString(R.string.dim_mode) }, onCheckedChange = { value ->
                                lifecycleScope.launch { repository.setDim(value) }
                                if (active) startService(Intent(this@MainActivity, KeepAwakeService::class.java).setAction(KeepAwakeIntents.ACTION_UPDATE))
                            })
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(getString(R.string.haptics), modifier = Modifier.weight(1f))
                            Switch(checked = haptics, modifier = Modifier.semantics { contentDescription = getString(R.string.haptics) }, onCheckedChange = { value -> lifecycleScope.launch { repository.setHaptics(value) } })
                        }
                        Text(getString(R.string.theme_title), style = MaterialTheme.typography.titleMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Button(onClick = { lifecycleScope.launch { repository.setTheme("system") } }) { Text(getString(R.string.theme_system)) }
                            Button(onClick = { lifecycleScope.launch { repository.setTheme("light") } }) { Text(getString(R.string.theme_light)) }
                            Button(onClick = { lifecycleScope.launch { repository.setTheme("dark") } }) { Text(getString(R.string.theme_dark)) }
                        }
                        Text(getString(R.string.schedule_title), style = MaterialTheme.typography.titleMedium)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(getString(R.string.schedule_enabled), modifier = Modifier.weight(1f))
                            Switch(checked = scheduleEnabled, modifier = Modifier.semantics { contentDescription = getString(R.string.schedule_enabled) }, onCheckedChange = { value ->
                                lifecycleScope.launch(Dispatchers.IO) {
                                    repository.setSchedule(value, scheduleDays, scheduleStart, scheduleEnd)
                                    ScheduleManager.applyAndSchedule(this@MainActivity)
                                }
                            })
                        }
                        Text(getString(R.string.schedule_days))
                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            listOf(R.string.day_sun to 1, R.string.day_mon to 2, R.string.day_tue to 4, R.string.day_wed to 8, R.string.day_thu to 16, R.string.day_fri to 32, R.string.day_sat to 64).forEach { (label, bit) ->
                                Button(onClick = {
                                    val updated = scheduleDays xor bit
                                    lifecycleScope.launch(Dispatchers.IO) {
                                        repository.setSchedule(scheduleEnabled, updated, scheduleStart, scheduleEnd)
                                        ScheduleManager.applyAndSchedule(this@MainActivity)
                                    }
                                }) { Text(getString(label)) }
                            }
                        }
                        Text(getString(R.string.schedule_start, scheduleStartValue / 60, scheduleStartValue % 60))
                        Slider(modifier = Modifier.semantics { contentDescription = getString(R.string.schedule_start, scheduleStartValue / 60, scheduleStartValue % 60) }, value = scheduleStartValue.toFloat(), onValueChange = { scheduleStartValue = it.toInt() }, onValueChangeFinished = {
                            lifecycleScope.launch(Dispatchers.IO) { repository.setSchedule(scheduleEnabled, scheduleDays, scheduleStartValue, scheduleEndValue); ScheduleManager.applyAndSchedule(this@MainActivity) }
                        }, valueRange = 0f..1439f)
                        Text(getString(R.string.schedule_end, scheduleEndValue / 60, scheduleEndValue % 60))
                        Slider(modifier = Modifier.semantics { contentDescription = getString(R.string.schedule_end, scheduleEndValue / 60, scheduleEndValue % 60) }, value = scheduleEndValue.toFloat(), onValueChange = { scheduleEndValue = it.toInt() }, onValueChangeFinished = {
                            lifecycleScope.launch(Dispatchers.IO) { repository.setSchedule(scheduleEnabled, scheduleDays, scheduleStartValue, scheduleEndValue); ScheduleManager.applyAndSchedule(this@MainActivity) }
                        }, valueRange = 0f..1439f)
                        val exactAllowed = Build.VERSION.SDK_INT < 31 || getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
                        if (!exactAllowed) Text(getString(R.string.inexact_schedule_notice), style = MaterialTheme.typography.bodySmall)
                        if (!Settings.canDrawOverlays(this@MainActivity)) {
                            Text(getString(R.string.overlay_explanation), style = MaterialTheme.typography.bodySmall)
                            Button(onClick = {
                                overlaySettings.launch(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                            }) { Text(getString(R.string.allow_overlay)) }
                        }
                        if (Build.VERSION.SDK_INT >= 33) {
                            Text(getString(R.string.notification_permission_explanation), style = MaterialTheme.typography.bodySmall)
                            Button(onClick = { notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS) }) {
                                Text(getString(R.string.allow_notifications))
                            }
                            Button(onClick = {
                                getSystemService(StatusBarManager::class.java).requestAddTileService(
                                    ComponentName(this@MainActivity, KeepAwakeTileService::class.java),
                                    getString(R.string.app_name),
                                    Icon.createWithResource(this@MainActivity, R.drawable.ic_screen_sun),
                                    mainExecutor
                                ) { }
                            }) { Text(getString(R.string.add_tile)) }
                        }
                        Text(getString(R.string.optional_permissions_title), style = MaterialTheme.typography.titleMedium)
                        Text(getString(R.string.usage_access_explanation), style = MaterialTheme.typography.bodySmall)
                        Button(onClick = { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }) { Text(getString(R.string.usage_access)) }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(getString(R.string.per_app_mode), modifier = Modifier.weight(1f))
                            Switch(checked = perAppEnabled, modifier = Modifier.semantics { contentDescription = getString(R.string.per_app_mode) }, onCheckedChange = { value ->
                                lifecycleScope.launch {
                                    repository.setPerAppEnabled(value)
                                    if (active) startService(Intent(this@MainActivity, KeepAwakeService::class.java).setAction(KeepAwakeIntents.ACTION_UPDATE))
                                }
                            })
                        }
                        Text(getString(R.string.per_app_tradeoff), style = MaterialTheme.typography.bodySmall)
                        launchableApps.forEach { (appPackage, appLabel) ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(appLabel, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                                Checkbox(checked = appPackage in selectedApps, modifier = Modifier.semantics { contentDescription = getString(R.string.select_app, appLabel) }, onCheckedChange = { checked ->
                                    lifecycleScope.launch {
                                        repository.setSelectedApps(if (checked) selectedApps + appPackage else selectedApps - appPackage)
                                        if (active && perAppEnabled) startService(Intent(this@MainActivity, KeepAwakeService::class.java).setAction(KeepAwakeIntents.ACTION_UPDATE))
                                    }
                                })
                            }
                        }
                        Text(getString(R.string.exact_alarm_explanation), style = MaterialTheme.typography.bodySmall)
                        if (Build.VERSION.SDK_INT >= 31) {
                            Button(onClick = {
                                startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName")))
                            }) { Text(getString(R.string.exact_alarm_access)) }
                        }
                        Text(getString(R.string.battery_optimization_explanation), style = MaterialTheme.typography.bodySmall)
                        Button(onClick = {
                            if (Build.VERSION.SDK_INT >= 23) startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
                        }) { Text(getString(R.string.battery_optimization)) }
                        Button(onClick = { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://dontkillmyapp.com/"))) }) {
                            Text(getString(R.string.oem_help))
                        }
                    }
                }
            }
        }
    }
}
