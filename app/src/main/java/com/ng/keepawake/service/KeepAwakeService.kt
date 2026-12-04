package com.ng.keepawake.service

import android.app.Service
import android.app.NotificationManager
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.content.Context
import android.view.WindowManager.LayoutParams
import android.content.pm.ServiceInfo
import com.ng.keepawake.NgKeepAwakeApp
import com.ng.keepawake.data.KeepAwakeState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class KeepAwakeService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val handler = Handler(Looper.getMainLooper())
    private var overlay: View? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var limited = false

    override fun onCreate() {
        super.onCreate()
        KeepAwakeNotification.createChannel(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        if (action == KeepAwakeIntents.ACTION_STOP) {
            stopEngine()
            return START_NOT_STICKY
        }
        startForegroundCompat(KeepAwakeNotification.build(this, false))
        scope.launch {
            val repository = (application as NgKeepAwakeApp).repository
            if (action == KeepAwakeIntents.ACTION_START || repository.isEnabled()) {
                repository.setState(KeepAwakeState.On)
                startEngine()
            } else {
                stopSelf(startId)
            }
        }
        return START_STICKY
    }

    private fun startForegroundCompat(notification: android.app.Notification) {
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(
                KeepAwakeNotification.NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(KeepAwakeNotification.NOTIFICATION_ID, notification)
        }
    }

    private fun startEngine() {
        releaseResources()
        limited = !Settings.canDrawOverlays(this)
        if (!limited) {
            try {
                val wm = getSystemService(WINDOW_SERVICE) as WindowManager
                val params = LayoutParams(
                    1, 1,
                    LayoutParams.TYPE_APPLICATION_OVERLAY,
                    LayoutParams.FLAG_KEEP_SCREEN_ON or LayoutParams.FLAG_NOT_FOCUSABLE or
                        LayoutParams.FLAG_NOT_TOUCHABLE or LayoutParams.FLAG_NOT_TOUCH_MODAL,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.TOP or Gravity.START
                    x = 0
                    y = 0
                    screenBrightness = -1f
                }
                overlay = View(this).also { wm.addView(it, params) }
            } catch (_: RuntimeException) {
                limited = true
                overlay = null
            }
        }
        if (limited) acquireFallbackWakeLock()
        val state = if (limited) KeepAwakeState.Limited else KeepAwakeState.On
        scope.launch {
            (application as NgKeepAwakeApp).repository.setState(state)
            val notification = KeepAwakeNotification.build(this@KeepAwakeService, limited)
            val manager = getSystemService(NotificationManager::class.java)
            manager.notify(KeepAwakeNotification.NOTIFICATION_ID, notification)
        }
    }

    private fun acquireFallbackWakeLock() {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        val lock = wakeLock ?: pm.newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK, "NG_KeepAwake:Fallback").also { wakeLock = it }
        if (!lock.isHeld) lock.acquire(FALLBACK_TIMEOUT_MS)
        handler.removeCallbacks(renewWakeLock)
        handler.postDelayed(renewWakeLock, RENEW_INTERVAL_MS)
    }

    private val renewWakeLock = object : Runnable {
        override fun run() {
            if (limited && wakeLock != null) {
                try { acquireFallbackWakeLock() } catch (_: RuntimeException) { }
            }
        }
    }

    private fun stopEngine() {
        releaseResources()
        scope.launch {
            (application as NgKeepAwakeApp).repository.setState(KeepAwakeState.Off)
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun releaseResources() {
        handler.removeCallbacks(renewWakeLock)
        overlay?.let {
            try { (getSystemService(WINDOW_SERVICE) as WindowManager).removeView(it) } catch (_: RuntimeException) { }
        }
        overlay = null
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
        limited = false
    }

    override fun onDestroy() {
        releaseResources()
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val FALLBACK_TIMEOUT_MS = 10 * 60 * 1000L
        private const val RENEW_INTERVAL_MS = 8 * 60 * 1000L
    }
}
