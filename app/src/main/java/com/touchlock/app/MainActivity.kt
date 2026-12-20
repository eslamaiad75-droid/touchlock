package com.touchlock.app

import android.Manifest
import android.app.Activity
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private val minuteValues = intArrayOf(0, 15, 30, 60, 120)
    private val minuteLabels = listOf(
        "بدون مؤقت (حتى أفك القفل بنفسي)",
        "15 دقيقة",
        "30 دقيقة",
        "ساعة",
        "ساعتين"
    )

    private lateinit var spinner: Spinner
    private lateinit var bubbleCheck: CheckBox
    private lateinit var btnOverlay: Button
    private lateinit var btnNotif: Button

    private fun dp(n: Int) = (n * resources.displayMetrics.density).toInt()

    private fun label(s: String, size: Float) = TextView(this).apply {
        text = s
        textSize = size
        setPadding(0, dp(6), 0, dp(6))
    }

    private fun btn(s: String, action: () -> Unit) = Button(this).apply {
        text = s
        setOnClickListener { action() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }

        root.addView(label("Touch Lock", 26f))

        root.addView(label("أولاً: الإعدادات المطلوبة", 18f))
        btnOverlay = btn("السماح بالظهور فوق التطبيقات") { openOverlay() }
        btnNotif = btn("السماح بالإشعارات") { openNotif() }
        root.addView(btnOverlay)
        root.addView(btnNotif)
        root.addView(btn("فعّل التشغيل التلقائي (Autostart)") { openAutostart() })
        root.addView(btn("توفير البطارية: اختار «بدون قيود»") { openBattery() })
        root.addView(
            label(
                "ملاحظة: التشغيل التلقائي والبطارية مش بيظهر لهم حالة، افتح الإعداد وتأكد بنفسك.",
                13f
            )
        )

        root.addView(label("ثانياً: التفعيل", 18f))
        root.addView(label("مدة القفل:", 16f))
        spinner = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@MainActivity,
                android.R.layout.simple_spinner_dropdown_item,
                minuteLabels
            )
        }
        root.addView(spinner)
        bubbleCheck = CheckBox(this).apply {
            text = "إظهار زرار القفل العائم 🔒 (تقدر تحركه بإصبعك)"
            isChecked = true
        }
        root.addView(bubbleCheck)
        root.addView(btn("تفعيل Touch Lock") { arm() })
        root.addView(btn("إيقاف التطبيق بالكامل") { stopAll() })

        root.addView(label("ثالثاً: قفل أزرار التنقل الثلاثة (اختياري)", 18f))
        root.addView(
            label(
                "التطبيق نفسه ما يقدرش يعطّل أزرار الرجوع والهوم والتطبيقات الأخيرة. " +
                        "اللي بيعطّلهم هو «تثبيت الشاشة» من أندرويد:\n" +
                        "1) فعّل «تثبيت الشاشة» من الزرار تحت " +
                        "(كلمات المرور والأمان ← الخصوصية ← تثبيت الشاشة).\n" +
                        "2) أثناء المكالمة افتح التطبيقات الأخيرة وثبّت ماسنجر.\n" +
                        "3) اضغط زرار القفل العائم 🔒.\n" +
                        "4) لفك القفل: اضغط مطولاً 3 ثواني على الركن العلوي الأيمن.\n" +
                        "5) لفك التثبيت: اضغط مطولاً على زرار الرجوع + زرار التطبيقات الأخيرة معاً.",
                14f
            )
        )
        root.addView(btn("فتح إعدادات تثبيت الشاشة") { openPinSettings() })

        setContentView(ScrollView(this).apply { addView(root) })
    }

    override fun onResume() {
        super.onResume()
        val ok = "✅ "
        val no = "❌ "
        btnOverlay.text = (if (Settings.canDrawOverlays(this)) ok else no) +
                "السماح بالظهور فوق التطبيقات"
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        btnNotif.text = (if (nm.areNotificationsEnabled()) ok else no) + "السماح بالإشعارات"
    }

    // ---------- Settings shortcuts ----------

    private fun tryStart(i: Intent): Boolean = try {
        startActivity(i)
        true
    } catch (e: Exception) {
        false
    }

    private fun openAppDetails() {
        tryStart(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
        )
    }

    private fun openOverlay() {
        if (!tryStart(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
            )
        ) openAppDetails()
    }

    private fun openNotif() {
        val i = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        if (!tryStart(i)) openAppDetails()
    }

    private fun openAutostart() {
        val i = Intent().setComponent(
            ComponentName(
                "com.miui.securitycenter",
                "com.miui.permcenter.autostart.AutoStartManagementActivity"
            )
        )
        if (!tryStart(i)) {
            Toast.makeText(this, "افتح: الأذونات ← التشغيل التلقائي وفعّل Touch Lock", Toast.LENGTH_LONG).show()
            openAppDetails()
        }
    }

    private fun openBattery() {
        val miui = Intent().setComponent(
            ComponentName(
                "com.miui.powerkeeper",
                "com.miui.powerkeeper.ui.HiddenAppsConfigActivity"
            )
        ).putExtra("package_name", packageName).putExtra("package_label", "Touch Lock")

        if (tryStart(miui)) return
        if (tryStart(
                Intent(
                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:$packageName")
                )
            )
        ) return
        Toast.makeText(this, "افتح: توفير البطارية واختار «بدون قيود»", Toast.LENGTH_LONG).show()
        openAppDetails()
    }

    private fun openPinSettings() {
        if (!tryStart(Intent(Settings.ACTION_SECURITY_SETTINGS))) {
            Toast.makeText(this, "الإعدادات ← كلمات المرور والأمان ← الخصوصية ← تثبيت الشاشة", Toast.LENGTH_LONG).show()
        }
    }

    // ---------- Service control ----------

    private fun arm() {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "اسمح بالظهور فوق التطبيقات الأول", Toast.LENGTH_LONG).show()
            openOverlay()
            return
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        val i = Intent(this, LockService::class.java)
            .setAction(LockService.ACTION_ARM)
            .putExtra(LockService.EXTRA_MINUTES, minuteValues[spinner.selectedItemPosition])
            .putExtra(LockService.EXTRA_BUBBLE, bubbleCheck.isChecked)
        startForegroundService(i)
        Toast.makeText(this, "تم التفعيل", Toast.LENGTH_SHORT).show()
    }

    private fun stopAll() {
        startForegroundService(
            Intent(this, LockService::class.java).setAction(LockService.ACTION_STOP)
        )
    }
}
