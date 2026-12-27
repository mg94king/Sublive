package com.example.sublive

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private val reqProjection = 1
    private val reqPerms = 2
    private val boxes = LinkedHashMap<String, CheckBox>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            buildUi()
        } catch (t: Throwable) {
            // Never die silently on launch: show the error so it can be reported.
            val tv = TextView(this).apply {
                text = "خطا هنگام شروع SubLive:\n\n" +
                    android.util.Log.getStackTraceString(t)
                textSize = 13f
                setPadding(40, 56, 40, 40)
                setTextIsSelectable(true)
            }
            setContentView(ScrollView(this).apply { addView(tv) })
        }
    }

    private fun buildUi() {
        val prefs = getSharedPreferences("s", MODE_PRIVATE)
        val saved = prefs.getStringSet("langs", Langs.defaults) ?: Langs.defaults

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(40, 56, 40, 40)
        }

        root.addView(TextView(this).apply {
            text = "SubLive\nزیرنویس زنده‌ی فارسی برای ویدیوهای در حال پخش"
            textSize = 18f
            gravity = Gravity.CENTER
        })

        root.addView(TextView(this).apply {
            text = "\nزبان‌هایی که ممکنه ویدیو داشته باشه رو انتخاب کن.\n" +
                "هر زبان یه بار حدود ۴۰ تا ۵۰ مگابایت دانلود می‌شه. " +
                "زبان‌های کمتر یعنی تشخیص سریع‌تر و دقیق‌تر:\n"
            textSize = 14f
        })

        for (l in Langs.all) {
            val cb = CheckBox(this).apply {
                text = l.name
                isChecked = l.code in saved
            }
            boxes[l.code] = cb
            root.addView(cb)
        }

        root.addView(Button(this).apply {
            text = "شروع"
            setOnClickListener { begin() }
        })
        root.addView(Button(this).apply {
            text = "توقف"
            setOnClickListener {
                startService(Intent(this@MainActivity, CaptureService::class.java).apply {
                    action = CaptureService.ACTION_STOP
                })
            }
        })

        setContentView(ScrollView(this).apply { addView(root) })
    }

    private fun selected(): Array<String> =
        boxes.filter { it.value.isChecked }.keys.toTypedArray()

    private fun begin() {
        if (selected().isEmpty()) {
            Toast.makeText(this, "حداقل یه زبان انتخاب کن", Toast.LENGTH_SHORT).show()
            return
        }
        getSharedPreferences("s", MODE_PRIVATE).edit()
            .putStringSet("langs", selected().toSet()).apply()

        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "اجازه‌ی «نمایش روی برنامه‌ها» رو روشن کن و دوباره شروع رو بزن", Toast.LENGTH_LONG).show()
            startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
            )
            return
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(
                arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS),
                reqPerms
            )
            return
        }
        val mpm = getSystemService(MediaProjectionManager::class.java)
        startActivityForResult(mpm.createScreenCaptureIntent(), reqProjection)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<out String>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == reqPerms) begin()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == reqProjection && resultCode == RESULT_OK && data != null) {
            val svc = Intent(this, CaptureService::class.java).apply {
                putExtra("code", resultCode)
                putExtra("data", data)
                putExtra("langs", selected())
            }
            startForegroundService(svc)
            Toast.makeText(this, "شروع شد. برو سراغ ویدیوت", Toast.LENGTH_LONG).show()
        }
    }
}
