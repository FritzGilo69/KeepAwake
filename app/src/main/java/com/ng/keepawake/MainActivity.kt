package com.ng.keepawake

import android.Manifest
import android.app.AlarmManager
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import com.ng.keepawake.data.KeepAwakeState
import com.ng.keepawake.data.TimerPolicy
import com.ng.keepawake.schedule.ScheduleManager
import com.ng.keepawake.service.KeepAwakeIntents
import com.ng.keepawake.service.KeepAwakeService
import com.ng.keepawake.service.KeepAwakeStopReceiver
import com.ng.keepawake.service.KeepAwakeTileService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
class MainActivity : ComponentActivity() {
    private var overlayAllowedState by mutableStateOf(false)
    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        overlayAllowedState = Settings.canDrawOverlays(this)
        val repository = (application as NgKeepAwakeApp).repository

        setContent {
            val state by repository.state.collectAsState()
            val endAt by repository.endAt.collectAsState(initial = 0L)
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
            val launchableApps = remember {
                packageManager.queryIntentActivities(
                    Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0
                ).map { it.activityInfo.packageName to it.loadLabel(packageManager).toString() }
                    .distinctBy { it.first }.sortedBy { it.second.lowercase() }
            }
            var selectedPage by remember { mutableIntStateOf(0) }
            var durationMinutes by remember { mutableIntStateOf(0) }
            var customMinutes by remember { mutableIntStateOf(60) }
            var batteryLimitValue by remember { mutableIntStateOf(batteryLimit) }
            var scheduleStartValue by remember { mutableIntStateOf(scheduleStart) }
            var scheduleEndValue by remember { mutableIntStateOf(scheduleEnd) }
            var showWarning by remember { mutableStateOf(false) }
            var appSearchQuery by remember { mutableStateOf("") }
            val filteredApps = remember(launchableApps, appSearchQuery) {
                launchableApps.filter { (pkg, label) ->
                    label.contains(appSearchQuery, ignoreCase = true) || pkg.contains(appSearchQuery, ignoreCase = true)
                }
            }
            val active = state == KeepAwakeState.On || state == KeepAwakeState.Paused

            LaunchedEffect(Unit) {
                showWarning = !repository.hasShownWarning()
            }
            LaunchedEffect(endAt) {
                val remaining = if (endAt > System.currentTimeMillis()) {
                    ((endAt - System.currentTimeMillis() + 59_999L) / 60_000L).toInt()
                } else 0
                durationMinutes = remaining
                if (remaining > 0) customMinutes = remaining.coerceIn(5, 480)
            }
            LaunchedEffect(batteryLimit) { batteryLimitValue = batteryLimit }
            LaunchedEffect(scheduleStart) { scheduleStartValue = scheduleStart }
            LaunchedEffect(scheduleEnd) { scheduleEndValue = scheduleEnd }

            val dark = when (theme) {
                "dark" -> true
                "light" -> false
                else -> isSystemInDarkTheme()
            }
            MaterialTheme(colorScheme = if (dark) androidx.compose.material3.darkColorScheme() else androidx.compose.material3.lightColorScheme()) {
                if (showWarning) {
                    AlertDialog(
                        onDismissRequest = {
                            lifecycleScope.launch { repository.markWarningShown() }
                            showWarning = false
                        },
                        title = { Text(getString(R.string.battery_warning_title)) },
                        text = { Text(getString(R.string.battery_warning_message)) },
                        confirmButton = {
                            TextButton(onClick = {
                                lifecycleScope.launch { repository.markWarningShown() }
                                showWarning = false
                            }) { Text(getString(R.string.understand)) }
                        }
                    )
                }

                Scaffold(
                    topBar = {
                        TopAppBar(
                            title = {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(getString(R.string.app_name), fontWeight = FontWeight.Bold)
                                    Text(getString(R.string.app_description), style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        )
                    },
                    bottomBar = {
                        NavigationBar {
                            listOf(R.string.nav_control, R.string.nav_automation, R.string.nav_settings).forEachIndexed { index, label ->
                                NavigationBarItem(
                                    selected = selectedPage == index,
                                    onClick = { selectedPage = index },
                                    icon = {
                                        Icon(
                                            imageVector = when (index) {
                                                0 -> Icons.Outlined.PowerSettingsNew
                                                1 -> Icons.Outlined.Schedule
                                                else -> Icons.Outlined.Settings
                                            },
                                            contentDescription = null
                                        )
                                    },
                                    label = { Text(getString(label)) }
                                )
                            }
                        }
                    }
                ) { innerPadding ->
                    Column(
                        modifier = Modifier.fillMaxSize().padding(innerPadding)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        when (selectedPage) {
                            0 -> {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(22.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Text(
                                            when (state) {
                                                KeepAwakeState.On -> getString(R.string.status_on)
                                                KeepAwakeState.Paused -> getString(R.string.status_paused)
                                                KeepAwakeState.Limited -> getString(R.string.status_limited)
                                                KeepAwakeState.Error -> getString(R.string.status_error)
                                                KeepAwakeState.Off -> getString(R.string.status_off)
                                            },
                                            style = MaterialTheme.typography.headlineMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                        Text(
                                            if (active) getString(R.string.control_active_hint)
                                            else getString(R.string.control_idle_hint),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                        Button(
                                            onClick = {
                                                if (!active && !overlayAllowedState) {
                                                    startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                                                } else if (active) {
                                                    sendBroadcast(Intent(this@MainActivity, KeepAwakeStopReceiver::class.java))
                                                } else {
                                                    lifecycleScope.launch {
                                                        repository.setEndAt(TimerPolicy.endAt(System.currentTimeMillis(), durationMinutes))
                                                        repository.setScheduledSession(false)
                                                        repository.setState(KeepAwakeState.On)
                                                        try {
                                                            ContextCompat.startForegroundService(
                                                                this@MainActivity,
                                                                Intent(this@MainActivity, KeepAwakeService::class.java)
                                                                    .setAction(KeepAwakeIntents.ACTION_START)
                                                            )
                                                        } catch (_: RuntimeException) {
                                                            repository.setState(KeepAwakeState.Error)
                                                            repository.setEndAt(0L)
                                                        }
                                                    }
                                                }
                                            },
                                            modifier = Modifier.fillMaxWidth().height(54.dp)
                                        ) {
                                            Text(
                                                when {
                                                    active -> getString(R.string.turn_off_action)
                                                    !overlayAllowedState -> getString(R.string.grant_overlay_action)
                                                    else -> getString(R.string.turn_on_action)
                                                },
                                                style = MaterialTheme.typography.titleMedium
                                            )
                                        }
                                        if (!overlayAllowedState) {
                                            Text(
                                                getString(R.string.overlay_required_hint),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                        }
                                    }
                                }

                                SectionCard(title = getString(R.string.timer_title), subtitle = getString(R.string.timer_subtitle)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                        listOf(15, 30, 60).forEach { minutes ->
                                            FilterChip(
                                                selected = durationMinutes == minutes,
                                                onClick = {
                                                    durationMinutes = minutes
                                                    if (active) lifecycleScope.launch {
                                                        repository.setEndAt(TimerPolicy.endAt(System.currentTimeMillis(), minutes))
                                                    }
                                                },
                                                label = { Text(when (minutes) {
                                                    15 -> getString(R.string.timer_15m)
                                                    30 -> getString(R.string.timer_30m)
                                                    else -> getString(R.string.timer_1h)
                                                }) }
                                            )
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                        listOf(120, 240, 0).forEach { minutes ->
                                            FilterChip(
                                                selected = durationMinutes == minutes,
                                                onClick = {
                                                    durationMinutes = minutes
                                                    if (active) lifecycleScope.launch {
                                                        repository.setEndAt(TimerPolicy.endAt(System.currentTimeMillis(), minutes))
                                                    }
                                                },
                                                label = { Text(when (minutes) {
                                                    120 -> getString(R.string.timer_2h)
                                                    240 -> getString(R.string.timer_4h)
                                                    else -> getString(R.string.timer_never)
                                                }) }
                                            )
                                        }
                                    }
                                    Text(getString(R.string.timer_custom, customMinutes), style = MaterialTheme.typography.bodyMedium)
                                    Slider(
                                        value = customMinutes.toFloat(),
                                        onValueChange = { customMinutes = it.toInt() },
                                        onValueChangeFinished = {
                                            durationMinutes = customMinutes
                                            if (active) lifecycleScope.launch {
                                                repository.setEndAt(TimerPolicy.endAt(System.currentTimeMillis(), customMinutes))
                                            }
                                        },
                                        valueRange = 5f..480f,
                                        steps = 94,
                                        modifier = Modifier.semantics { contentDescription = getString(R.string.timer_custom, customMinutes) }
                                    )
                                }

                                SectionCard(title = getString(R.string.quick_settings_title), subtitle = getString(R.string.quick_settings_hint)) {
                                    if (Build.VERSION.SDK_INT >= 33) {
                                        Button(onClick = { addQuickSettingsTile() }, modifier = Modifier.fillMaxWidth()) {
                                            Text(getString(R.string.add_tile))
                                        }
                                    } else {
                                        Text(getString(R.string.quick_settings_manual_hint), style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }

                            1 -> {
                                SectionCard(title = getString(R.string.power_rules_title), subtitle = getString(R.string.power_rules_hint)) {
                                    SettingSwitch(getString(R.string.charging_only), chargingOnly, haptics) { value ->
                                        lifecycleScope.launch {
                                            repository.setChargingOnly(value)
                                            updateRunningService(active)
                                        }
                                    }
                                    Text(getString(R.string.battery_limit, batteryLimitValue), style = MaterialTheme.typography.bodyMedium)
                                    Slider(
                                        value = batteryLimitValue.toFloat(),
                                        onValueChange = { batteryLimitValue = it.toInt() },
                                        onValueChangeFinished = {
                                            lifecycleScope.launch {
                                                repository.setBatteryThreshold(batteryLimitValue)
                                                updateRunningService(active)
                                            }
                                        },
                                        valueRange = 0f..50f,
                                        steps = 49
                                    )
                                    SettingSwitch(getString(R.string.dim_mode), dim, haptics) { value ->
                                        lifecycleScope.launch { repository.setDim(value); updateRunningService(active) }
                                    }
                                }

                                SectionCard(title = getString(R.string.schedule_title), subtitle = getString(R.string.schedule_subtitle)) {
                                    SettingSwitch(getString(R.string.schedule_enabled), scheduleEnabled, haptics) { value ->
                                        lifecycleScope.launch(Dispatchers.IO) {
                                            repository.setSchedule(value, scheduleDays, scheduleStartValue, scheduleEndValue)
                                            ScheduleManager.applyAndSchedule(this@MainActivity)
                                        }
                                    }
                                    Text(getString(R.string.schedule_days), style = MaterialTheme.typography.bodyMedium)
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                                        listOf(
                                            R.string.day_sun to 1, R.string.day_mon to 2, R.string.day_tue to 4,
                                            R.string.day_wed to 8, R.string.day_thu to 16, R.string.day_fri to 32,
                                            R.string.day_sat to 64
                                        ).forEach { (label, bit) ->
                                            FilterChip(
                                                selected = scheduleDays and bit != 0,
                                                onClick = {
                                                    val updated = scheduleDays xor bit
                                                    lifecycleScope.launch(Dispatchers.IO) {
                                                        repository.setSchedule(scheduleEnabled, updated, scheduleStartValue, scheduleEndValue)
                                                        ScheduleManager.applyAndSchedule(this@MainActivity)
                                                    }
                                                },
                                                label = { Text(getString(label)) }
                                            )
                                        }
                                    }
                                    Text(getString(R.string.schedule_start, scheduleStartValue / 60, scheduleStartValue % 60))
                                    Slider(value = scheduleStartValue.toFloat(), onValueChange = { scheduleStartValue = it.toInt() },
                                        onValueChangeFinished = { lifecycleScope.launch { saveSchedule(scheduleEnabled, scheduleDays, scheduleStartValue, scheduleEndValue) } },
                                        valueRange = 0f..1439f)
                                    Text(getString(R.string.schedule_end, scheduleEndValue / 60, scheduleEndValue % 60))
                                    Slider(value = scheduleEndValue.toFloat(), onValueChange = { scheduleEndValue = it.toInt() },
                                        onValueChangeFinished = { lifecycleScope.launch { saveSchedule(scheduleEnabled, scheduleDays, scheduleStartValue, scheduleEndValue) } },
                                        valueRange = 0f..1439f)
                                    if (Build.VERSION.SDK_INT >= 31 && !getSystemService(AlarmManager::class.java).canScheduleExactAlarms()) {
                                        Text(getString(R.string.inexact_schedule_notice), color = MaterialTheme.colorScheme.error,
                                            style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }

                            else -> {
                                SectionCard(title = getString(R.string.permissions_title), subtitle = getString(R.string.permissions_subtitle)) {
                                    Text(getString(R.string.overlay_explanation), style = MaterialTheme.typography.bodySmall)
                                    Button(
                                        onClick = { startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))) },
                                        modifier = Modifier.fillMaxWidth()
                                    ) { Text(if (overlayAllowedState) getString(R.string.overlay_granted) else getString(R.string.allow_overlay)) }

                                    if (Build.VERSION.SDK_INT >= 33) {
                                        Text(getString(R.string.notification_permission_explanation), style = MaterialTheme.typography.bodySmall)
                                        Button(onClick = { notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS) },
                                            modifier = Modifier.fillMaxWidth()) { Text(getString(R.string.allow_notifications)) }
                                    }
                                    Button(onClick = { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) },
                                        modifier = Modifier.fillMaxWidth()) { Text(getString(R.string.usage_access)) }
                                    if (Build.VERSION.SDK_INT >= 31) {
                                        Text(getString(R.string.exact_alarm_explanation), style = MaterialTheme.typography.bodySmall)
                                        Button(onClick = {
                                            startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName")))
                                        }, modifier = Modifier.fillMaxWidth()) { Text(getString(R.string.exact_alarm_access)) }
                                    }
                                    Text(getString(R.string.battery_optimization_explanation), style = MaterialTheme.typography.bodySmall)
                                    Button(onClick = {
                                        if (Build.VERSION.SDK_INT >= 23) startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
                                    }, modifier = Modifier.fillMaxWidth()) { Text(getString(R.string.battery_optimization)) }
                                    Button(onClick = { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://dontkillmyapp.com/"))) },
                                        modifier = Modifier.fillMaxWidth()) { Text(getString(R.string.oem_help)) }
                                }

                                SectionCard(title = getString(R.string.per_app_mode), subtitle = getString(R.string.per_app_tradeoff)) {
                                    SettingSwitch(getString(R.string.per_app_mode), perAppEnabled, haptics) { value ->
                                        lifecycleScope.launch {
                                            repository.setPerAppEnabled(value)
                                            updateRunningService(active)
                                        }
                                    }
                                    OutlinedTextField(
                                        value = appSearchQuery,
                                        onValueChange = { appSearchQuery = it },
                                        label = { Text(getString(R.string.search_apps)) },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Text(getString(R.string.selected_apps_count, selectedApps.size), style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    filteredApps.forEach { (appPackage, appLabel) ->
                                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                            Text(appLabel, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                                            Switch(
                                                checked = appPackage in selectedApps,
                                                onCheckedChange = { checked ->
                                                    lifecycleScope.launch {
                                                        repository.setSelectedApps(if (checked) selectedApps + appPackage else selectedApps - appPackage)
                                                        updateRunningService(active)
                                                    }
                                                },
                                                modifier = Modifier.semantics { contentDescription = getString(R.string.select_app, appLabel) }
                                            )
                                        }
                                    }
                                    if (filteredApps.isEmpty()) {
                                        Text(getString(R.string.no_apps_match), style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }

                                SectionCard(title = getString(R.string.appearance_title)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf("system" to R.string.theme_system, "light" to R.string.theme_light, "dark" to R.string.theme_dark).forEach { (value, label) ->
                                            FilterChip(selected = theme == value, onClick = { lifecycleScope.launch { repository.setTheme(value) } },
                                                label = { Text(getString(label)) })
                                        }
                                    }
                                    SettingSwitch(getString(R.string.haptics), haptics, haptics) { value ->
                                        lifecycleScope.launch { repository.setHaptics(value) }
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        overlayAllowedState = Settings.canDrawOverlays(this)
        lifecycleScope.launch {
            val repo = (application as NgKeepAwakeApp).repository
            repo.restore()
            // Reconcile scheduled ownership before recovering a dead service; otherwise
            // opening the UI after a missed end alarm could resurrect an expired schedule.
            ScheduleManager.applyAndSchedule(this@MainActivity)
            if (repo.isEnabled() && !repo.isScheduledSession() && !KeepAwakeService.isRunning(this@MainActivity)) {
                if (Settings.canDrawOverlays(this@MainActivity)) {
                    try {
                        ContextCompat.startForegroundService(
                            this@MainActivity,
                            Intent(this@MainActivity, KeepAwakeService::class.java).setAction(KeepAwakeIntents.ACTION_START)
                        )
                    } catch (_: RuntimeException) {
                        repo.setState(KeepAwakeState.Error)
                        repo.setEndAt(0L)
                    }
                } else {
                    repo.setState(KeepAwakeState.Error)
                    repo.setEndAt(0L)
                }
            }
        }
    }

    private fun addQuickSettingsTile() {
        if (Build.VERSION.SDK_INT >= 33) {
            getSystemService(StatusBarManager::class.java).requestAddTileService(
                ComponentName(this, KeepAwakeTileService::class.java),
                getString(R.string.app_name),
                Icon.createWithResource(this, R.drawable.ic_screen_sun),
                mainExecutor
            ) { }
        }
    }

    private suspend fun saveSchedule(enabled: Boolean, days: Int, start: Int, end: Int) {
        repository().setSchedule(enabled, days, start, end)
        ScheduleManager.applyAndSchedule(this)
    }

    private fun repository() = (application as NgKeepAwakeApp).repository

    private fun updateRunningService(active: Boolean) {
        if (active) {
            try {
                ContextCompat.startForegroundService(
                    this,
                    Intent(this, KeepAwakeService::class.java).setAction(KeepAwakeIntents.ACTION_UPDATE)
                )
            } catch (_: RuntimeException) {
                lifecycleScope.launch {
                    repository().setState(KeepAwakeState.Error)
                    repository().setEndAt(0L)
                }
            }
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    subtitle: String? = null,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            content()
        }
    }
}

@Composable
private fun SettingSwitch(
    label: String,
    checked: Boolean,
    hapticsEnabled: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Switch(
            checked = checked,
            onCheckedChange = { value ->
                if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onCheckedChange(value)
            }
        )
    }
}
