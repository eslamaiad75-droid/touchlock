package com.touchlock.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import kotlin.math.abs

class LockService : Service() {

    companion object {
        const val ACTION_ARM = "com.touchlock.app.ARM"
        const val ACTION_LOCK = "com.touchlock.app.LOCK"
        const val ACTION_UNLOCK = "com.touchlock.app.UNLOCK"
        const val ACTION_REFRESH = "com.touchlock.app.REFRESH"
        const val ACTION_STOP = "com.touchlock.app.STOP"
        const val EXTRA_MINUTES = "minutes"
        const val EXTRA_BUBBLE = "bubble"
        private const val CHANNEL_ID = "touchlock"
        private const val NOTIF_ID = 1
        private const val HOLD_MS = 3000L
    }

    private lateinit var wm: WindowManager
    private lateinit var nm: NotificationManager
    private var overlay: View? = null
    private var bubble: View? = null
    private var minutes = 0
    private var bubbleEnabled = true
    private val handler = Handler(Looper.getMainLooper())
    private val holdRunnable = Runnable { unlock() }
    private val timerRunnable = Runnable { unlock() }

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
                bubbleEnabled = intent.getBooleanExtra(EXTRA_BUBBLE, true)
                if (!bubbleEnabled) removeBubble() else if (overlay == null) showBubble()
                startFg(build())
            }
            ACTION_LOCK -> lock()
            ACTION_UNLOCK -> unlock()
            ACTION_REFRESH -> startFg(build())
            else -> stopAll()
        }
        return START_NOT_STICKY
    }

    // ---------- Notification ----------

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
    private fun build(): Notification {
        val locked = overlay != null
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
            .setContentTitle(if (locked) "🔒 الشاشة مقفولة" else "🔓 Touch Lock جاهز")
            .setContentText(
                if (locked) "اضغط «فتح» أو اضغط مطولاً على الركن العلوي الأيمن"
                else "اضغط «قفل» أثناء المكالمة"
            )
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setDeleteIntent(pi(ACTION_REFRESH, 3))
            .addAction(0, "🔒 قفل", pi(ACTION_LOCK, 1))
            .addAction(0, "🔓 فتح", pi(ACTION_UNLOCK, 2))
            .build()
    }

    // ---------- Floating lock button ----------

    private fun showBubble() {
        if (!bubbleEnabled || bubble != null || overlay != null) return

        val density = resources.displayMetrics.density
        val size = (52 * density).toInt()

        val view = TextView(this).apply {
            text = "🔒"
            textSize = 22f
            gravity = Gravity.CENTER
            alpha = 0.75f
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.argb(170, 40, 40, 40))
            }
        }

        val lp = WindowManager.LayoutParams(
            size, size,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.TOP or Gravity.START
        lp.x = 0
        lp.y = resources.displayMetrics.heightPixels / 3

        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        var moved = false

        view.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX
                    downY = e.rawY
                    startX = lp.x
                    startY = lp.y
                    moved = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (e.rawX - downX).toInt()
                    val dy = (e.rawY - downY).toInt()
                    if (abs(dx) > 12 || abs(dy) > 12) moved = true
                    if (moved) {
                        lp.x = startX + dx
                        lp.y = startY + dy
                        try { wm.updateViewLayout(view, lp) } catch (_: Exception) {}
                    }
                }
                MotionEvent.ACTION_UP -> if (!moved) lock()
            }
            true
        }

        try {
            wm.addView(view, lp)
            bubble = view
        } catch (_: Exception) {
            bubble = null
        }
    }

    private fun removeBubble() {
        bubble?.let {
            try { wm.removeView(it) } catch (_: Exception) {}
        }
        bubble = null
    }

    // ---------- Lock overlay ----------

    private fun inUnlockZone(v: View, e: MotionEvent): Boolean =
        e.x > v.width * 0.75f && e.y < v.height * 0.15f

    private fun lock() {
        if (overlay != null) return
        removeBubble()

        val view = FrameLayout(this)
        view.setBackgroundColor(0x01000000)
        view.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    handler.removeCallbacks(holdRunnable)
                    if (inUnlockZone(v, e)) handler.postDelayed(holdRunnable, HOLD_MS)
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!inUnlockZone(v, e)) handler.removeCallbacks(holdRunnable)
                }
                MotionEvent.ACTION_POINTER_DOWN,
                MotionEvent.ACTION_UP,
                MotionEvent.ACTION_CANCEL -> handler.removeCallbacks(holdRunnable)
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
            showBubble()
            startFg(build())
            return
        }

        startFg(build())
        if (minutes > 0) handler.postDelayed(timerRunnable, minutes * 60_000L)
    }

    private fun removeOverlay() {
        handler.removeCallbacks(holdRunnable)
        handler.removeCallbacks(timerRunnable)
        overlay?.let {
            try { wm.removeView(it) } catch (_: Exception) {}
        }
        overlay = null
    }

    private fun unlock() {
        removeOverlay()
        showBubble()
        startFg(build())
    }

    private fun stopAll() {
        removeOverlay()
        removeBubble()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        removeOverlay()
        removeBubble()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
