package com.example.sublive

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.text.SpannableStringBuilder
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.TextView

class CaptureService : Service() {

    companion object {
        const val ACTION_STOP = "sublive.STOP"
        private const val CHANNEL = "sublive"
    }

    private var projection: MediaProjection? = null
    private var record: AudioRecord? = null
    private var worker: Thread? = null
    private var engine: Engine? = null
    @Volatile private var running = false

    private var wm: WindowManager? = null
    private var overlay: TextView? = null
    private val ui = Handler(Looper.getMainLooper())
    private val hideRunnable = Runnable { overlay?.visibility = View.INVISIBLE }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (running) return START_NOT_STICKY

        startForeground(
            1, buildNotification(),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
        )

        val code = intent?.getIntExtra("code", 0) ?: 0
        @Suppress("DEPRECATION")
        val data = intent?.getParcelableExtra<Intent>("data")
        val codes = intent?.getStringArrayExtra("langs")
        if (data == null || codes == null) {
            stopSelf()
            return START_NOT_STICKY
        }

        val mpm = getSystemService(MediaProjectionManager::class.java)
        projection = mpm.getMediaProjection(code, data).also {
            it.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() {
                    stopSelf()
                }
            }, ui)
        }

        showStatus("در حال شروع...")

        engine = Engine(
            applicationContext,
            Langs.byCodes(codes.toList()),
            onStatus = { showStatus(it) },
            onSubtitle = { fa, src, lang -> showSubtitle(fa, src, lang) }
        ).also { it.start() }

        startCapture()
        return START_NOT_STICKY
    }

    private fun startCapture() {
        val config = AudioPlaybackCaptureConfiguration.Builder(projection!!)
            .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
            .addMatchingUsage(AudioAttributes.USAGE_GAME)
            .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
            .build()

        val format = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(Engine.RATE)
            .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
            .build()

        val minBuf = AudioRecord.getMinBufferSize(
            Engine.RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
        )

        record = AudioRecord.Builder()
            .setAudioFormat(format)
            .setBufferSizeInBytes(minBuf * 4)
            .setAudioPlaybackCaptureConfig(config)
            .build()

        record!!.startRecording()
        running = true

        worker = Thread {
            val buf = ShortArray(Engine.RATE / 5) // 200 ms chunks
            while (running) {
                val n = record?.read(buf, 0, buf.size) ?: break
                if (n > 0) engine?.feed(buf, n)
            }
        }.also { it.start() }
    }

    private fun ensureOverlay() {
        if (overlay != null) return
        val manager = getSystemService(WINDOW_SERVICE) as WindowManager
        wm = manager
        overlay = TextView(this).apply {
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.argb(180, 0, 0, 0))
            textSize = 20f
            gravity = Gravity.CENTER
            setPadding(24, 16, 24, 16)
        }
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM
            y = 160
        }
        manager.addView(overlay, lp)
    }

    private fun showStatus(text: String) {
        ui.post {
            ui.removeCallbacks(hideRunnable)
            if (text.isEmpty()) {
                overlay?.visibility = View.INVISIBLE
                return@post
            }
            ensureOverlay()
            overlay?.apply {
                this.text = text
                visibility = View.VISIBLE
            }
        }
    }

    private fun showSubtitle(fa: String, src: String, lang: Lang) {
        val sb = SpannableStringBuilder(fa)
        val start = sb.length
        sb.append("\n").append("${lang.name}: $src")
        sb.setSpan(RelativeSizeSpan(0.65f), start, sb.length, 0)
        sb.setSpan(ForegroundColorSpan(Color.LTGRAY), start, sb.length, 0)
        ui.post {
            ensureOverlay()
            overlay?.apply {
                text = sb
                visibility = View.VISIBLE
            }
            ui.removeCallbacks(hideRunnable)
            ui.postDelayed(hideRunnable, 7000)
        }
    }

    private fun buildNotification(): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "SubLive", NotificationManager.IMPORTANCE_LOW)
        )
        return Notification.Builder(this, CHANNEL)
            .setContentTitle("SubLive")
            .setContentText("زیرنویس زنده فعاله")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .build()
    }

    override fun onDestroy() {
        running = false
        engine?.stop()
        worker?.join(500)
        record?.run { stop(); release() }
        projection?.stop()
        ui.removeCallbacksAndMessages(null)
        overlay?.let { v -> runCatching { wm?.removeView(v) } }
        overlay = null
        super.onDestroy()
    }
}
