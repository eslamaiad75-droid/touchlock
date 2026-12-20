package com.touchlock.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.Toast

class LockService : Service() {

    companion object {
        const val ACTION_ARM = "com.touchlock.app.ARM"
        const val ACTION_LOCK = "com.touchlock.app.LOCK"
        const val ACTION_STOP = "com.touchlock.app.STOP"
        const val EXTRA_MINUTES = "minutes"
        private const val CHANNEL_ID = "touchlock"
        private const val NOTIF_ID = 1
        private const val HOLD_MS = 3000L
    }

    private lateinit var wm: WindowManager
    private lateinit var nm: NotificationManager
    private var overlay: View? = null
    private var minutes = 0
    private val handler = Handler(Looper.getMainLooper())
    private val unlockRunnable = Runnable { unlock() }

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Touch Lock", NotificationManager.IMPORTANCE_LOW)
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_ARM -> {
                minutes = intent.getIntExtra(EXTRA_MINUTES, 0)
                startFg(buildArmed())
            }
            ACTION_LOCK -> lock()
            else -> stopAll()
        }
        return START_NOT_STICKY
    }

    private fun startFg(n: Notification) {
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, n)
        }
    }

    private fun pi(action: String, code: Int): PendingIntent =
        PendingIntent.getForegroundService(
            this, code,
            Intent(this, LockService::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

    @Suppress("DEPRECATION")
    private fun buildArmed(): Notification =
        Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
            .setContentTitle("Touch Lock جاهز")
            .setContentText("اضغط «قفل الآن» أثناء المكالمة")
            .setOngoing(true)
            .addAction(0, "قفل الآن", pi(ACTION_LOCK, 1))
            .addAction(0, "إيقاف", pi(ACTION_STOP, 2))
            .build()

    private fun buildLocked(): Notification =
        Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
            .setContentTitle("الشاشة مقفولة")
            .setContentText("لفك القفل: اضغط مطولاً 3 ثواني على الركن العلوي الأيمن")
            .setOngoing(true)
            .build()

    private fun inUnlockZone(v: View, e: MotionEvent): Boolean =
        e.x > v.width * 0.75f && e.y < v.height * 0.15f

    private fun lock() {
        if (overlay != null) return
        startFg(buildLocked())

        val view = FrameLayout(this)
        view.setBackgroundColor(0x01000000)
        view.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    handler.removeCallbacks(unlockRunnable)
                    if (inUnlockZone(v, e)) handler.postDelayed(unlockRunnable, HOLD_MS)
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!inUnlockZone(v, e)) handler.removeCallbacks(unlockRunnable)
                }
                MotionEvent.ACTION_POINTER_DOWN,
                MotionEvent.ACTION_UP,
                MotionEvent.ACTION_CANCEL -> handler.removeCallbacks(unlockRunnable)
            }
            true
        }

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                    WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.TOP or Gravity.START
        if (Build.VERSION.SDK_INT >= 28) {
            lp.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }

        try {
            wm.addView(view, lp)
            overlay = view
        } catch (e: Exception) {
            Toast.makeText(this, "تعذر القفل: تأكد من صلاحية الظهور فوق التطبيقات", Toast.LENGTH_LONG).show()
            startFg(buildArmed())
            return
        }

        if (minutes > 0) {
            handler.postDelayed({ unlock() }, minutes * 60_000L)
        }
    }

    private fun removeOverlay() {
        handler.removeCallbacksAndMessages(null)
        overlay?.let {
            try { wm.removeView(it) } catch (_: Exception) {}
        }
        overlay = null
    }

    private fun unlock() {
        removeOverlay()
        startFg(buildArmed())
    }

    private fun stopAll() {
        removeOverlay()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        removeOverlay()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
