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
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.DisplayMetrics
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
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
    private var pending = 0
    private var started = false
    private var destroyed = false
    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    private var overlay: LinearLayout? = null
    private lateinit var tvBig: TextView
    private lateinit var tvChance: TextView
    private lateinit var tvEta: TextView
    private lateinit var tvOdds: TextView
    private lateinit var tvStat: TextView
    private lateinit var tvHist: TextView
    private lateinit var tvDebug: TextView
    private lateinit var tvToggle: TextView
    private lateinit var detail: LinearLayout
    private var barFill: View? = null
    private var barRest: View? = null

    // estimasi waktu & riwayat
    private val gaps = ArrayList<Double>()
    private var lastCatchAt = 0L
    private val hist = ArrayList<Int>()
    private var collapsed = false

    // counter pity di tombol Mancing (n/25)
    private var cur = -1
    private var max = 25
    private var cand = -1
    private var candCount = 0

    // hitungan tangkapan dari popup hasil
    private var cSince = 0
    private var cTotal = 0
    private var cTop = 0
    private var cLastTop = 0
    private var lastRarity = "-"
    private var inPopup = false
    private var popupMiss = 0

    private var pityRaw = ""
    private var popupRaw = ""

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        prefs = getSharedPreferences("pity", MODE_PRIVATE)
        cSince = prefs.getInt("cSince", 0)
        cTotal = prefs.getInt("cTotal", 0)
        cTop = prefs.getInt("cTop", 0)
        cLastTop = prefs.getInt("cLastTop", 0)
        max = prefs.getInt("max", 25)
        collapsed = prefs.getBoolean("collapsed", false)
        prefs.getString("hist", "")!!.split(",").forEach { s -> s.toIntOrNull()?.let { hist.add(it) } }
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
            .setContentText("Membaca hasil tangkapan dari layar")
            .build()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(1, n)
        }
    }

    // ---------- Overlay ----------

    private fun dp(v: Float): Int = (v * resources.displayMetrics.density).toInt()

    private fun pill(label: String, textColor: Int, fill: Int, onClick: () -> Unit): TextView {
        val t = TextView(this)
        t.text = label
        t.setTextColor(textColor)
        t.textSize = 12f
        t.typeface = Typeface.DEFAULT_BOLD
        t.gravity = Gravity.CENTER
        t.setPadding(dp(12f), dp(6f), dp(12f), dp(6f))
        val g = GradientDrawable()
        g.setColor(fill)
        g.cornerRadius = dp(20f).toFloat()
        t.background = g
        t.setOnClickListener { onClick() }
        return t
    }

    private fun line(size: Float, color: Int, bold: Boolean = false): TextView {
        val t = TextView(this)
        t.textSize = size
        t.setTextColor(color)
        if (bold) t.typeface = Typeface.DEFAULT_BOLD
        t.setPadding(0, dp(2f), 0, 0)
        return t
    }

    private fun buildOverlay() {
        val gold = Color.rgb(255, 200, 87)
        val cyan = Color.rgb(92, 225, 230)

        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.setPadding(dp(12f), dp(8f), dp(12f), dp(10f))
        val bg = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(Color.argb(240, 27, 35, 66), Color.argb(240, 13, 18, 36))
        )
        bg.cornerRadius = dp(18f).toFloat()
        bg.setStroke(dp(1f), Color.argb(130, 255, 200, 87))
        card.background = bg
        card.minimumWidth = dp(215f)

        // header (juga jadi pegangan geser)
        val header = LinearLayout(this)
        header.orientation = LinearLayout.HORIZONTAL
        header.gravity = Gravity.CENTER_VERTICAL
        val title = TextView(this)
        title.text = "🎣 PELACAK"
        title.textSize = 11f
        title.setTextColor(cyan)
        title.typeface = Typeface.DEFAULT_BOLD
        title.letterSpacing = 0.12f
        header.addView(title, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        tvToggle = pill(if (collapsed) "+" else "–", Color.WHITE, Color.argb(70, 255, 255, 255)) { toggleCollapse() }
        header.addView(tvToggle)
        val gap = View(this)
        header.addView(gap, LinearLayout.LayoutParams(dp(6f), 1))
        header.addView(pill("✕", Color.WHITE, Color.argb(90, 220, 70, 70)) { stopSelf() })
        card.addView(header)

        // angka besar
        val bigRow = LinearLayout(this)
        bigRow.orientation = LinearLayout.HORIZONTAL
        bigRow.gravity = Gravity.BOTTOM
        tvBig = TextView(this)
        tvBig.textSize = 38f
        tvBig.typeface = Typeface.DEFAULT_BOLD
        tvBig.setTextColor(Color.WHITE)
        bigRow.addView(tvBig)
        val bigLabel = TextView(this)
        bigLabel.text = "  lempar sejak\n  Mythic/Secret"
        bigLabel.textSize = 11f
        bigLabel.setTextColor(Color.rgb(170, 182, 214))
        bigLabel.setPadding(0, 0, 0, dp(6f))
        bigRow.addView(bigLabel)
        card.addView(bigRow)

        // bar peluang yang sudah "terlewati"
        val track = LinearLayout(this)
        track.orientation = LinearLayout.HORIZONTAL
        val tg = GradientDrawable()
        tg.setColor(Color.argb(60, 255, 255, 255))
        tg.cornerRadius = dp(4f).toFloat()
        track.background = tg
        val fill = View(this)
        val fg = GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(Color.rgb(255, 160, 60), gold)
        )
        fg.cornerRadius = dp(4f).toFloat()
        fill.background = fg
        val rest = View(this)
        track.addView(fill, LinearLayout.LayoutParams(0, dp(7f), 0.01f))
        track.addView(rest, LinearLayout.LayoutParams(0, dp(7f), 0.99f))
        barFill = fill
        barRest = rest
        val tlp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(7f))
        tlp.topMargin = dp(2f)
        card.addView(track, tlp)

        // bagian yang bisa dilipat
        detail = LinearLayout(this)
        detail.orientation = LinearLayout.VERTICAL
        tvChance = line(12f, Color.WHITE, true)
        tvEta = line(11f, gold)
        tvOdds = line(10.5f, Color.rgb(170, 182, 214))
        tvStat = line(10.5f, Color.rgb(170, 182, 214))
        tvHist = line(10.5f, Color.rgb(170, 182, 214))
        tvDebug = line(9f, Color.rgb(110, 120, 150))
        detail.addView(tvChance)
        detail.addView(tvEta)
        detail.addView(tvOdds)
        detail.addView(tvStat)
        detail.addView(tvHist)
        detail.addView(tvDebug)

        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.setPadding(0, dp(8f), 0, 0)
        row.addView(pill("+1", Color.WHITE, Color.argb(90, 92, 225, 230)) { manual(1) })
        row.addView(View(this), LinearLayout.LayoutParams(dp(6f), 1))
        row.addView(pill("−1", Color.WHITE, Color.argb(70, 255, 255, 255)) { manual(-1) })
        row.addView(View(this), LinearLayout.LayoutParams(dp(6f), 1))
        row.addView(pill("Reset 0", gold, Color.argb(60, 255, 200, 87)) { manualReset() })
        detail.addView(row)
        card.addView(detail)
        detail.visibility = if (collapsed) View.GONE else View.VISIBLE

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.TOP or Gravity.START
        lp.x = dp(16f)
        lp.y = dp(70f)

        var sx = 0
        var sy = 0
        var tx = 0f
        var ty = 0f
        val drag = View.OnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    sx = lp.x; sy = lp.y; tx = e.rawX; ty = e.rawY
                }
                MotionEvent.ACTION_MOVE -> {
                    lp.x = sx + (e.rawX - tx).toInt()
                    lp.y = sy + (e.rawY - ty).toInt()
                    wm.updateViewLayout(card, lp)
                }
            }
            true
        }
        title.setOnTouchListener(drag)
        bigRow.setOnTouchListener(drag)

        wm.addView(card, lp)
        overlay = card
    }

    private fun toggleCollapse() {
        collapsed = !collapsed
        detail.visibility = if (collapsed) View.GONE else View.VISIBLE
        tvToggle.text = if (collapsed) "+" else "–"
        prefs.edit().putBoolean("collapsed", collapsed).apply()
    }

    // ---------- Perkiraan peluang ----------

    // Peluang per lempar: gabungan tebakan awal (1 in X dari pengaturan, bobot 100 lempar)
    // dengan data nyata yang sudah tercatat. Makin banyak lemparan, makin dipercaya data nyata.
    private fun rate(): Double {
        val x = prefs.getInt("oddsTop", 400).coerceIn(2, 100000)
        val w = 100.0
        val p = (cTop + w / x) / (cTotal + w)
        return p.coerceIn(0.0001, 0.9)
    }

    private fun chance(p: Double, n: Int): Double = 1.0 - Math.pow(1.0 - p, n.toDouble())

    private fun medianCasts(p: Double): Int =
        Math.ceil(Math.log(0.5) / Math.log(1.0 - p)).toInt().coerceAtLeast(1)

    private fun pct(v: Double): String {
        val s = v * 100.0
        return if (s < 10.0) String.format(java.util.Locale.US, "%.1f%%", s) else "${Math.round(s)}%"
    }

    private fun fmtTime(sec: Double): String {
        val m = (sec / 60.0).toInt()
        return when {
            m < 1 -> "<1 mnt"
            m < 60 -> "$m mnt"
            else -> "${m / 60} j ${m % 60} mnt"
        }
    }

    private fun setBar(f: Double) {
        val v = f.coerceIn(0.01, 1.0).toFloat()
        (barFill?.layoutParams as? LinearLayout.LayoutParams)?.weight = v
        (barRest?.layoutParams as? LinearLayout.LayoutParams)?.weight = 1f - v + 0.0001f
        barFill?.requestLayout()
    }

    private fun refreshUi() {
        val p = rate()
        val oneIn = Math.round(1.0 / p).toInt()
        val near = cur >= 0 && max - cur in 0..3

        tvBig.text = "$cSince"
        tvBig.setTextColor(if (near) Color.rgb(255, 200, 60) else Color.WHITE)
        setBar(chance(p, cSince))

        tvChance.text = "Dalam 10 lempar: ${pct(chance(p, 10))} · 50: ${pct(chance(p, 50))} · 100: ${pct(chance(p, 100))}"
        val n50 = medianCasts(p)
        val g = if (gaps.size >= 2) gaps.average() else 0.0
        tvEta.text = if (g > 0.0) "50% dapat dalam ±$n50 lempar (≈ ${fmtTime(n50 * g)})"
        else "50% dapat dalam ±$n50 lempar"
        tvOdds.text = "Perkiraan peluang: 1 in $oneIn · sudah lewat ${pct(chance(p, cSince))}"
        val pity = if (cur < 0) "membaca…" else "$cur/$max"
        tvStat.text = "Pity: $pity · Terakhir: $lastRarity · Total: $cTotal · Top: ${cTop}x"
        tvHist.text = if (hist.isEmpty()) "" else "Jarak Mythic/Secret: " + hist.asReversed().joinToString(" · ")
        tvHist.visibility = if (hist.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun updateDebug() {
        tvDebug.text = "OCR: $pityRaw | P: $popupRaw"
    }

    private fun save() {
        prefs.edit()
            .putInt("cSince", cSince).putInt("cTotal", cTotal)
            .putInt("cTop", cTop).putInt("cLastTop", cLastTop)
            .putInt("max", max)
            .putString("hist", hist.joinToString(","))
            .apply()
    }

    @Suppress("DEPRECATION")
    private fun buzz(ms: Long) {
        val v = getSystemService(VIBRATOR_SERVICE) as Vibrator
        v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    // ---------- Logika hitungan ----------

    private fun manual(d: Int) {
        cSince = (cSince + d).coerceAtLeast(0)
        if (d > 0) cTotal += d
        save()
        refreshUi()
    }

    private fun manualReset() {
        cSince = 0
        save()
        refreshUi()
    }

    private fun onCatch(r: String) {
        val now = SystemClock.elapsedRealtime()
        if (lastCatchAt > 0L) {
            val gSec = (now - lastCatchAt) / 1000.0
            if (gSec in 2.0..180.0) {
                gaps.add(gSec)
                if (gaps.size > 12) gaps.removeAt(0)
            }
        }
        lastCatchAt = now

        cSince++
        cTotal++
        lastRarity = r.replaceFirstChar { it.uppercase() }
        val top = r.startsWith("myth") || r.startsWith("secr") || r.startsWith("rahas") ||
            r.startsWith("mitos") || r.startsWith("mitik")
        if (top) {
            cTop++
            cLastTop = cSince
            hist.add(cSince)
            while (hist.size > 5) hist.removeAt(0)
            cSince = 0
            buzz(600)
        }
        save()
        refreshUi()
    }

    private fun parsePopup(raw: String) {
        val t = raw.replace('\n', ' ')
        popupRaw = t.take(22)
        updateDebug()
        val m = Regex("([A-Za-z]{3,12})\\W{0,4}[1lI]\\s*i[nm]\\s*[\\d.,]+", RegexOption.IGNORE_CASE).find(t)
        if (m != null) {
            popupMiss = 0
            if (!inPopup) {
                inPopup = true
                onCatch(m.groupValues[1].lowercase())
            }
        } else {
            popupMiss++
            if (popupMiss >= 2) inPopup = false
        }
    }

    private fun onAccepted(v: Int, m: Int) {
        max = m
        val prev = cur
        cur = v
        if (prev >= 0 && v < prev) buzz(400)
        else if (prev >= 0 && v > prev && max - cur in 0..3) buzz(250)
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
        pityRaw = raw.replace("\n", " ").take(14)
        updateDebug()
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

    private fun region(full: Bitmap, iw: Int, ih: Int, l: Float, t: Float, r: Float, b: Float, scale: Int): Bitmap {
        val x = (iw * l / 100f).toInt().coerceIn(0, iw - 16)
        val y = (ih * t / 100f).toInt().coerceIn(0, ih - 16)
        val cw = ((iw * r / 100f).toInt() - x).coerceIn(16, iw - x)
        val ch = ((ih * b / 100f).toInt() - y).coerceIn(16, ih - y)
        val crop = Bitmap.createBitmap(full, x, y, cw, ch)
        val scaled = Bitmap.createScaledBitmap(crop, cw * scale, ch * scale, true)
        if (scaled !== crop) crop.recycle()
        return scaled
    }

    private fun runOcr(bmp: Bitmap, isPity: Boolean) {
        recognizer.process(InputImage.fromBitmap(bmp, 0))
            .addOnSuccessListener { if (isPity) parse(it.text) else parsePopup(it.text) }
            .addOnFailureListener { tvDebug.text = "OCR gagal" }
            .addOnCompleteListener {
                pending--
                bmp.recycle()
            }
    }

    private fun capture() {
        if (pending > 0) return
        val (w, h) = realSize()
        if (w != capW || h != capH) rebuild(w, h)
        val img = reader?.acquireLatestImage() ?: return

        var pityBmp: Bitmap? = null
        var popupBmp: Bitmap? = null
        try {
            val p = img.planes[0]
            val rowPixels = p.rowStride / p.pixelStride
            val full = Bitmap.createBitmap(rowPixels, img.height, Bitmap.Config.ARGB_8888)
            full.copyPixelsFromBuffer(p.buffer)
            val iw = img.width
            val ih = img.height
            pityBmp = region(
                full, iw, ih,
                prefs.getFloat("pl", 90f), prefs.getFloat("pt", 84f),
                prefs.getFloat("pr", 95.5f), prefs.getFloat("pb", 92.5f), 3
            )
            // badge rarity di popup hasil tangkapan: "Rare · 1 in 30"
            popupBmp = region(full, iw, ih, 40f, 13f, 60f, 25f, 2)
            full.recycle()
        } finally {
            img.close()
        }

        pending = 2
        runOcr(pityBmp!!, true)
        runOcr(popupBmp!!, false)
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
