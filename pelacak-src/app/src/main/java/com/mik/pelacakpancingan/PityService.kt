package com.mik.pelacakpancingan

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.DisplayMetrics
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

class PityService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var wm: WindowManager
    private lateinit var prefs: SharedPreferences

    private var projection: MediaProjection? = null
    private var vd: VirtualDisplay? = null
    private var reader: ImageReader? = null
    private var capW = 0
    private var capH = 0
    private var busy = false
    private var started = false
    private var destroyed = false
    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    private var overlay: LinearLayout? = null
    private lateinit var tvMain: TextView
    private lateinit var tvSub: TextView
    private lateinit var tvDebug: TextView

    private var cur = -1
    private var max = 25
    private var cand = -1
    private var candCount = 0
    private var since = 0
    private var total = 0
    private var resets = 0
    private var lastResetAt = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        prefs = getSharedPreferences("pity", MODE_PRIVATE)
        since = prefs.getInt("since", 0)
        total = prefs.getInt("total", 0)
        resets = prefs.getInt("resets", 0)
        lastResetAt = prefs.getInt("lastResetAt", 0)
        max = prefs.getInt("max", 25)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "STOP") {
            stopSelf()
            return START_NOT_STICKY
        }
        if (started) return START_NOT_STICKY
        goForeground()
        val code = intent?.getIntExtra("code", 0) ?: 0
        val data = readData(intent)
        if (data == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        val mpm = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val proj = mpm.getMediaProjection(code, data)
        proj.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                handler.post { stopSelf() }
            }
        }, handler)
        projection = proj
        started = true
        buildOverlay()
        refreshUi()
        handler.post(tick)
        return START_NOT_STICKY
    }

    @Suppress("DEPRECATION")
    private fun readData(intent: Intent?): Intent? {
        if (intent == null) return null
        return if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra("data", Intent::class.java)
        else intent.getParcelableExtra<Intent>("data")
    }

    private fun goForeground() {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel("pity", "Pelacak Pancingan", NotificationManager.IMPORTANCE_LOW))
        val n = Notification.Builder(this, "pity")
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentTitle("Pelacak Pancingan aktif")
            .setContentText("Membaca counter pity dari layar")
            .build()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(1, n)
        }
    }

    // ---------- Overlay ----------

    private fun buildOverlay() {
        val dp = resources.displayMetrics.density
        fun px(v: Int) = (v * dp).toInt()

        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(px(10), px(6), px(10), px(8))
        val bg = GradientDrawable()
        bg.setColor(Color.argb(210, 20, 24, 40))
        bg.cornerRadius = px(12).toFloat()
        box.background = bg

        tvMain = TextView(this)
        tvMain.setTextColor(Color.WHITE)
        tvMain.textSize = 16f
        tvMain.setTypeface(tvMain.typeface, Typeface.BOLD)
        tvSub = TextView(this)
        tvSub.setTextColor(Color.rgb(200, 210, 230))
        tvSub.textSize = 11f
        tvDebug = TextView(this)
        tvDebug.setTextColor(Color.rgb(140, 150, 170))
        tvDebug.textSize = 10f

        box.addView(tvMain)
        box.addView(tvSub)
        box.addView(tvDebug)

        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        fun btn(t: String, f: () -> Unit) {
            val b = Button(this)
            b.text = t
            b.textSize = 11f
            b.minWidth = 0
            b.minimumWidth = 0
            b.setPadding(px(10), 0, px(10), 0)
            b.setOnClickListener { f() }
            row.addView(b, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, px(34)))
        }
        btn("+1") { manual(1) }
        btn("-1") { manual(-1) }
        btn("0") { manualReset() }
        btn("✕") { stopSelf() }
        box.addView(row)

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.TOP or Gravity.START
        lp.x = px(16)
        lp.y = px(90)

        var sx = 0
        var sy = 0
        var tx = 0f
        var ty = 0f
        tvMain.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    sx = lp.x; sy = lp.y; tx = e.rawX; ty = e.rawY
                }
                MotionEvent.ACTION_MOVE -> {
                    lp.x = sx + (e.rawX - tx).toInt()
                    lp.y = sy + (e.rawY - ty).toInt()
                    wm.updateViewLayout(box, lp)
                }
            }
            true
        }

        wm.addView(box, lp)
        overlay = box
    }

    private fun refreshUi() {
        val remain = if (cur >= 0) max - cur else -1
        tvMain.text = if (cur < 0) "Pity: membaca…" else "Pity $cur/$max · sisa $remain"
        tvMain.setTextColor(if (remain in 0..3) Color.rgb(255, 200, 60) else Color.WHITE)
        var s = "Lempar sejak reset: $since · total: $total · reset: ${resets}x"
        if (resets > 0) s += " (terakhir di $lastResetAt)"
        tvSub.text = s
    }

    private fun save() {
        prefs.edit()
            .putInt("since", since).putInt("total", total)
            .putInt("resets", resets).putInt("lastResetAt", lastResetAt)
            .putInt("max", max)
            .apply()
    }

    @Suppress("DEPRECATION")
    private fun buzz(ms: Long) {
        val v = getSystemService(VIBRATOR_SERVICE) as Vibrator
        v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    // ---------- Logika pity ----------

    private fun manual(d: Int) {
        val base = if (cur < 0) 0 else cur
        val next = (base + d).coerceIn(0, max)
        if (next > base) {
            since += next - base
            total += next - base
        }
        cur = next
        save()
        refreshUi()
    }

    private fun manualReset() {
        cur = 0
        since = 0
        save()
        refreshUi()
    }

    private fun onAccepted(v: Int, m: Int) {
        max = m
        if (cur < 0) {
            cur = v
        } else if (v > cur) {
            val d = v - cur
            since += d
            total += d
            cur = v
            if (max - cur in 0..3) buzz(250)
        } else if (v < cur) {
            resets++
            lastResetAt = since
            since = v
            total += v
            cur = v
            buzz(600)
        }
        save()
        refreshUi()
    }

    private fun feed(v: Int, m: Int) {
        if (v == cand) candCount++ else {
            cand = v
            candCount = 1
        }
        if (candCount >= 2 && v != cur) onAccepted(v, m)
    }

    private fun parse(raw: String) {
        tvDebug.text = "OCR: " + raw.replace("\n", " ").take(24)
        val t = raw.replace('\n', ' ')
            .replace('O', '0').replace('o', '0')
            .replace('l', '1').replace('I', '1')
            .replace('|', '/').replace('\\', '/')
        val m = Regex("(\\d{1,3})\\s*/\\s*(\\d{1,3})").find(t) ?: return
        val v = m.groupValues[1].toIntOrNull() ?: return
        val mx = m.groupValues[2].toIntOrNull() ?: return
        if (mx < 5 || mx > 200 || v > mx) return
        feed(v, mx)
    }

    // ---------- Tangkap layar + OCR ----------

    private val tick = object : Runnable {
        override fun run() {
            if (destroyed) return
            try {
                capture()
            } catch (e: Throwable) {
                tvDebug.text = "err: " + e.javaClass.simpleName
            }
            handler.postDelayed(this, 700)
        }
    }

    @Suppress("DEPRECATION")
    private fun realSize(): Pair<Int, Int> {
        val dm = DisplayMetrics()
        (getSystemService(DISPLAY_SERVICE) as DisplayManager)
            .getDisplay(Display.DEFAULT_DISPLAY).getRealMetrics(dm)
        return Pair(dm.widthPixels, dm.heightPixels)
    }

    private fun rebuild(w: Int, h: Int) {
        reader?.close()
        val r = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2)
        val dpi = resources.displayMetrics.densityDpi
        val existing = vd
        if (existing == null) {
            vd = projection!!.createVirtualDisplay(
                "pity", w, h, dpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, r.surface, null, null
            )
        } else {
            existing.resize(w, h, dpi)
            existing.surface = r.surface
        }
        reader = r
        capW = w
        capH = h
    }

    private fun capture() {
        if (busy) return
        val (w, h) = realSize()
        if (w != capW || h != capH) rebuild(w, h)
        val img = reader?.acquireLatestImage() ?: return

        val bmp: Bitmap = try {
            val p = img.planes[0]
            val rowPixels = p.rowStride / p.pixelStride
            val full = Bitmap.createBitmap(rowPixels, img.height, Bitmap.Config.ARGB_8888)
            full.copyPixelsFromBuffer(p.buffer)
            val iw = img.width
            val ih = img.height
            val l = (iw * prefs.getFloat("rl", 90f) / 100f).toInt().coerceIn(0, iw - 16)
            val t = (ih * prefs.getFloat("rt", 88.5f) / 100f).toInt().coerceIn(0, ih - 16)
            val r = (iw * prefs.getFloat("rr", 95f) / 100f).toInt()
            val b = (ih * prefs.getFloat("rb", 93f) / 100f).toInt()
            val cw = (r - l).coerceIn(16, iw - l)
            val ch = (b - t).coerceIn(16, ih - t)
            val crop = Bitmap.createBitmap(full, l, t, cw, ch)
            full.recycle()
            val scaled = Bitmap.createScaledBitmap(crop, cw * 3, ch * 3, true)
            if (scaled !== crop) crop.recycle()
            scaled
        } finally {
            img.close()
        }

        busy = true
        recognizer.process(InputImage.fromBitmap(bmp, 0))
            .addOnSuccessListener { parse(it.text) }
            .addOnFailureListener { tvDebug.text = "OCR gagal" }
            .addOnCompleteListener {
                busy = false
                bmp.recycle()
            }
    }

    override fun onDestroy() {
        destroyed = true
        handler.removeCallbacksAndMessages(null)
        try { overlay?.let { wm.removeView(it) } } catch (e: Throwable) { }
        try { vd?.release() } catch (e: Throwable) { }
        try { reader?.close() } catch (e: Throwable) { }
        try { recognizer.close() } catch (e: Throwable) { }
        try { projection?.stop() } catch (e: Throwable) { }
        super.onDestroy()
    }
}
