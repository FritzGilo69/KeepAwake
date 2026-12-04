package com.ng.keepawake.service

import android.app.Service
import android.app.ActivityManager
import android.media.AudioManager
import android.app.NotificationManager
import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import androidx.core.content.ContextCompat
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import com.ng.keepawake.NgKeepAwakeApp
import com.ng.keepawake.data.KeepAwakeState
import com.ng.keepawake.data.KeepAwakeStateMachine
import com.ng.keepawake.data.KeepAwakeEvent
import com.ng.keepawake.data.BatteryPolicy
import com.ng.keepawake.data.TimerPolicy
import com.ng.keepawake.widget.NgKeepAwakeWidget
import com.ng.keepawake.widget.KeepAwakeWidgetUpdater
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.launch

class KeepAwakeService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val engineMutex = Mutex()
    private val handler = Handler(Looper.getMainLooper())
    private var overlay: View? = null
    private var overlayParams: LayoutParams? = null
    private var limited = false
    private var overlayPermissionGranted = false
    private var receiverRegistered = false
    private var lastUsageQuery = System.currentTimeMillis() - 10_000L
    private val foregroundAppTracker = ForegroundAppTracker()
    private var isCurrentlyCharging = true
    private var lastNotifiedMinute: Long = -1L

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_BATTERY_CHANGED) handleBattery(intent)
        }
    }

    override fun onCreate() {
        super.onCreate()
        KeepAwakeNotification.createChannel(this)
        ContextCompat.registerReceiver(this, batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
        receiverRegistered = true
        registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.let(::updateChargingState)
        handler.post(timerCheck)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == KeepAwakeIntents.ACTION_STOP) { stopEngine(); return START_NOT_STICKY }
        try {
            startForegroundCompat(KeepAwakeNotification.build(this, false))
        } catch (_: RuntimeException) {
            scope.launch {
                val repo = (application as NgKeepAwakeApp).repository
                repo.setState(KeepAwakeState.Error)
                repo.setEndAt(0L)
                getSystemService(NotificationManager::class.java).cancel(KeepAwakeNotification.NOTIFICATION_ID)
                refreshTileSafely()
                refreshWidgetSafely()
                withContext(Dispatchers.Main) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf(startId)
                }
            }
            return START_NOT_STICKY
        }
        scope.launch {
            val repository = (application as NgKeepAwakeApp).repository
            repository.restore()
            // A stop request may arrive while startForegroundService is still being
            // delivered. Re-check desired state before creating the keep-screen-on window.
            if (repository.isEnabled()) {
                // Paused is a persisted user/policy state. A sticky restart must not
                // silently turn a paused session back on.
                if (repository.state.value == KeepAwakeState.Paused &&
                    BatteryPolicy.shouldRemainPaused(
                        repository.isChargingOnly(),
                        isCurrentlyCharging,
                        repository.isPerAppEnabled()
                    )
                ) {
                    releaseResources()
                    notifyState()
                } else {
                    // A policy change (for example disabling charging-only or per-app
                    // mode) must release a stale Paused state on service update/restart.
                    startEngine()
                }
                registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.let(::handleBattery)
                updatePerAppPolling()
            } else stopSelf(startId)
        }
        return START_STICKY
    }

    private fun startForegroundCompat(notification: android.app.Notification) {
        if (Build.VERSION.SDK_INT >= 34) startForeground(KeepAwakeNotification.NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(KeepAwakeNotification.NOTIFICATION_ID, notification)
    }

    private suspend fun startEngine() {
        engineMutex.withLock {
            releaseResources()
            val repo = (application as NgKeepAwakeApp).repository
            if (BatteryPolicy.shouldPause(repo.isChargingOnly(), isCurrentlyCharging)) {
                releaseResources()
                repo.setState(KeepAwakeStateMachine.reduce(repo.state.value, KeepAwakeEvent.Pause))
                notifyState()
                return
            }
            if (!Settings.canDrawOverlays(this)) {
                // Overlay permission is required for the supported keep-awake mode.
                // Never silently report success while running a weaker fallback.
                failEngineLocked()
                return
            }

            try {
                val power = getSystemService(PowerManager::class.java)
                val audio = getSystemService(Context.AUDIO_SERVICE) as AudioManager
                val dimScreen = repo.isDim() || power.isPowerSaveMode ||
                    audio.mode == AudioManager.MODE_IN_CALL ||
                    audio.mode == AudioManager.MODE_IN_COMMUNICATION
                withContext(Dispatchers.Main) {
                    val wm = getSystemService(WINDOW_SERVICE) as WindowManager
                    val params = LayoutParams(
                        1, 1, LayoutParams.TYPE_APPLICATION_OVERLAY,
                        LayoutParams.FLAG_KEEP_SCREEN_ON or LayoutParams.FLAG_NOT_FOCUSABLE or
                            LayoutParams.FLAG_NOT_TOUCHABLE or LayoutParams.FLAG_NOT_TOUCH_MODAL,
                        PixelFormat.TRANSLUCENT
                    ).apply {
                        gravity = Gravity.TOP or Gravity.START
                        x = 0
                        y = 0
                        screenBrightness = if (dimScreen) 0.05f else -1f
                    }
                    val view = View(this@KeepAwakeService)
                    wm.addView(view, params)
                    overlayParams = params
                    overlay = view
                }
                overlayPermissionGranted = true
                limited = false
                repo.setState(KeepAwakeStateMachine.reduce(repo.state.value, KeepAwakeEvent.Start(true)))
                notifyState()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: RuntimeException) {
                // OEM WindowManager implementations throw different RuntimeException
                // subclasses when overlay permission is revoked or the window is rejected.
                failEngineLocked()
            }
        }
    }

    private fun updatePerAppPolling() {
        handler.removeCallbacks(perAppPoll)
        scope.launch {
            if ((application as NgKeepAwakeApp).repository.isPerAppEnabled()) {
                foregroundAppTracker.onBackground(foregroundAppTracker.foregroundPackage)
                lastUsageQuery = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
                handler.postDelayed(perAppPoll, 2_000L)
            }
        }
    }

    private val perAppPoll = object : Runnable {
        override fun run() {
            val task = this
            scope.launch {
                val repo = (application as NgKeepAwakeApp).repository
                if (!repo.isEnabled() || !repo.isPerAppEnabled()) {
                    handler.removeCallbacks(task)
                    return@launch
                }
                val appOps = getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
                val allowed = appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), packageName) == AppOpsManager.MODE_ALLOWED
                if (!allowed) {
                    if (repo.state.value == KeepAwakeState.On || repo.state.value == KeepAwakeState.Limited) pauseEngine()
                } else {
                    try {
                        val now = System.currentTimeMillis()
                        val usage = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
                        val events = usage.queryEvents(lastUsageQuery, now)
                        val event = UsageEvents.Event()
                        while (events.hasNextEvent()) {
                            events.getNextEvent(event)
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                when (event.eventType) {
                                    UsageEvents.Event.ACTIVITY_RESUMED ->
                                        foregroundAppTracker.onForeground(event.packageName)
                                    UsageEvents.Event.ACTIVITY_PAUSED ->
                                        foregroundAppTracker.onBackground(event.packageName)
                                }
                            } else {
                                when (event.eventType) {
                                    UsageEvents.Event.MOVE_TO_FOREGROUND ->
                                        foregroundAppTracker.onForeground(event.packageName)
                                    UsageEvents.Event.MOVE_TO_BACKGROUND ->
                                        foregroundAppTracker.onBackground(event.packageName)
                                }
                            }
                        }
                        lastUsageQuery = now
                        val selected = repo.getSelectedApps()
                        val foregroundAllowed = foregroundAppTracker.foregroundPackage?.let { it in selected } == true
                        if (!foregroundAllowed && (repo.state.value == KeepAwakeState.On || repo.state.value == KeepAwakeState.Limited)) pauseEngine()
                        else if (foregroundAllowed && repo.state.value == KeepAwakeState.Paused && (!repo.isChargingOnly() || isCurrentlyCharging)) startEngine()
                    } catch (_: SecurityException) {
                        if (repo.state.value != KeepAwakeState.Paused) pauseEngine()
                    }
                }
                handler.postDelayed(task, 2_000L)
            }
        }
    }

    private fun updateChargingState(intent: Intent) {
        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        isCurrentlyCharging = plugged || status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
    }

    private fun handleBattery(intent: Intent) {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        val percent = if (level >= 0) level * 100 / scale else 100
        updateChargingState(intent)
        val charging = isCurrentlyCharging
        scope.launch {
            val repo = (application as NgKeepAwakeApp).repository
            val threshold = repo.getBatteryThreshold()
            if (BatteryPolicy.shouldStop(percent, threshold)) stopEngine()
            else if (repo.isEnabled() && BatteryPolicy.shouldPause(repo.isChargingOnly(), charging)) pauseEngine()
            else if (repo.isEnabled() && repo.isChargingOnly() && charging && !repo.isPerAppEnabled() && repo.state.value == KeepAwakeState.Paused) startEngine()
        }
    }

    private suspend fun pauseEngine() = engineMutex.withLock {
        releaseResources()
        val repo = (application as NgKeepAwakeApp).repository
        repo.setState(KeepAwakeStateMachine.reduce(repo.state.value, KeepAwakeEvent.Pause))
        notifyState()
    }

    private val timerCheck = object : Runnable {
        override fun run() {
            scope.launch {
                refreshOverlayBrightness()
                val repository = (application as NgKeepAwakeApp).repository
                val endAt = repository.getEndAt()
                val now = System.currentTimeMillis()
                if (TimerPolicy.isExpired(endAt, now)) stopEngine()
                else if (endAt > 0L) {
                    val minute = (endAt - now + 59_999L) / 60_000L
                    if (minute != lastNotifiedMinute) { lastNotifiedMinute = minute; notifyState() }
                }
                if (!TimerPolicy.isExpired(endAt, now) && repository.isEnabled() && repository.state.value != KeepAwakeState.Paused &&
                    Settings.canDrawOverlays(this@KeepAwakeService) != overlayPermissionGranted) startEngine()
            }
            handler.postDelayed(this, 5_000L)
        }
    }

    private fun refreshOverlayBrightness() {
        val repo = (application as NgKeepAwakeApp).repository
        scope.launch {
            val power = getSystemService(PowerManager::class.java)
            val audio = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val dim = repo.isDim() || power.isPowerSaveMode ||
                audio.mode == AudioManager.MODE_IN_CALL || audio.mode == AudioManager.MODE_IN_COMMUNICATION
            val brightness = if (dim) 0.05f else -1f
            handler.post {
                val params = overlayParams
                val view = overlay
                if (params != null && view != null && params.screenBrightness != brightness) {
                    params.screenBrightness = brightness
                    try { (getSystemService(WINDOW_SERVICE) as WindowManager).updateViewLayout(view, params) }
                    catch (_: RuntimeException) { }
                }
            }
        }
    }

    private suspend fun failEngineLocked() {
        releaseResources()
        val repo = (application as NgKeepAwakeApp).repository
        repo.setState(KeepAwakeStateMachine.reduce(repo.state.value, KeepAwakeEvent.Fail))
        repo.setEndAt(0L)
        getSystemService(NotificationManager::class.java).cancel(KeepAwakeNotification.NOTIFICATION_ID)
        refreshTileSafely()
        refreshWidgetSafely()
        withContext(Dispatchers.Main) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun refreshTileSafely() {
        try {
            KeepAwakeTileService.requestRefresh(this)
        } catch (_: RuntimeException) {
            // Quick Settings is an optional surface; it must never take down the engine.
        }
    }

    private suspend fun refreshWidgetSafely() {
        try {
            KeepAwakeWidgetUpdater.update(this)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Launcher/widget host failures must not invalidate the keep-awake session.
        }
    }

    private suspend fun notifyState() {
        val repo = (application as NgKeepAwakeApp).repository
        if (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            try {
                getSystemService(NotificationManager::class.java).notify(
                    KeepAwakeNotification.NOTIFICATION_ID,
                    KeepAwakeNotification.build(this, limited, repo.state.value == KeepAwakeState.Paused, repo.getEndAt())
                )
            } catch (_: RuntimeException) {
                // Notification delivery is optional when Android/OEM notification policy rejects it.
            }
        }
        refreshTileSafely()
        refreshWidgetSafely()
    }

    private fun stopEngine() {
        scope.launch {
            engineMutex.withLock {
                releaseResources()
                val repo = (application as NgKeepAwakeApp).repository
                repo.setState(KeepAwakeStateMachine.reduce(repo.state.value, KeepAwakeEvent.Stop))
                repo.setEndAt(0L)
                refreshTileSafely()
                refreshWidgetSafely()
                withContext(Dispatchers.Main) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            }
        }
    }

    private suspend fun releaseResources() {
        withContext(Dispatchers.Main) { releaseResourcesNow() }
    }

    private fun releaseResourcesNow() {
        overlay?.let { try { (getSystemService(WINDOW_SERVICE) as WindowManager).removeView(it) } catch (_: RuntimeException) { } }
        overlay = null
        overlayParams = null
        limited = false
    }

    override fun onDestroy() {
        handler.removeCallbacks(timerCheck)
        handler.removeCallbacks(perAppPoll)
        if (receiverRegistered) try { unregisterReceiver(batteryReceiver) } catch (_: IllegalArgumentException) { }
        releaseResourcesNow()
        stopForeground(STOP_FOREGROUND_REMOVE)
        scope.cancel()
        super.onDestroy()
    }
    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        @Suppress("DEPRECATION")
        fun isRunning(context: Context): Boolean {
            val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            return manager.getRunningServices(Int.MAX_VALUE).any {
                it.service.className == KeepAwakeService::class.java.name
            }
        }
    }
}
