package com.touchlock.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val pad = (16 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }

        fun label(s: String, size: Float) = TextView(this).apply {
            text = s
            textSize = size
            setPadding(0, pad / 2, 0, pad / 2)
        }

        fun button(s: String, action: () -> Unit) = Button(this).apply {
            text = s
            setOnClickListener { action() }
        }

        root.addView(label("Touch Lock", 26f))
        root.addView(
            label(
                "طريقة الاستخدام:\n" +
                        "1) اسمح للتطبيق بالظهور فوق التطبيقات.\n" +
                        "2) اختر مدة القفل واضغط «تفعيل».\n" +
                        "3) ابدأ مكالمة ماسنجر.\n" +
                        "4) اسحب شريط الإشعارات واضغط «قفل الآن».\n" +
                        "5) لفك القفل: اضغط مطولاً 3 ثواني على الركن العلوي الأيمن من الشاشة.",
                16f
            )
        )

        root.addView(button("1) السماح بالظهور فوق التطبيقات") { openOverlaySettings() })

        root.addView(label("مدة القفل:", 16f))
        spinner = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@MainActivity,
                android.R.layout.simple_spinner_dropdown_item,
                minuteLabels
            )
        }
        root.addView(spinner)

        root.addView(button("2) تفعيل Touch Lock") { arm() })
        root.addView(button("إيقاف التطبيق بالكامل") { stopAll() })

        root.addView(
            label(
                "ملاحظة: لازم تسمح بالإشعارات علشان يظهر زرار «قفل الآن». " +
                        "ولو الموبايل Xiaomi/Redmi: فعّل «التشغيل التلقائي» وخلّي توفير البطارية «بدون قيود» للتطبيق.",
                14f
            )
        )

        setContentView(ScrollView(this).apply { addView(root) })
    }

    private fun openOverlaySettings() {
        startActivity(
            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
        )
    }

    private fun arm() {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "اسمح بالظهور فوق التطبيقات الأول", Toast.LENGTH_LONG).show()
            openOverlaySettings()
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
        startForegroundService(i)
        Toast.makeText(this, "تم التفعيل. اسحب الإشعارات واضغط «قفل الآن» أثناء المكالمة", Toast.LENGTH_LONG).show()
    }

    private fun stopAll() {
        startForegroundService(
            Intent(this, LockService::class.java).setAction(LockService.ACTION_STOP)
        )
    }
}
