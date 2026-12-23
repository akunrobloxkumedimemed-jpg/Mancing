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
import android.provider.Settings
import android.util.DisplayMetrics
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

// Auto mancing + penghitung ikan per rarity. Tidak menyentuh data game: hanya membaca layar dan mengetuk.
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
    private var tickN = 0
    private var fullBmp: Bitmap? = null
    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    // overlay
    private var overlay: LinearLayout? = null
    private lateinit var tvAuto: TextView
    private lateinit var tvStatus: TextView
    private lateinit var tvCount: TextView
    private lateinit var tvRar: TextView

    // auto mancing
    private var autoOn = false
    private var btnState = ""
    private var btnTapMode = false
    private var btnHoriz = false
    private var btnRaw = ""
    private var btnText = ""
    private var autoBlockUntil = 0L
    private var spamRunning = false
    private var fastRunning = false
    private var followInvert = false
    private var prevBc = -1f
    private var lastFish = -1f
    private var fishMiss = 0
    private var followDbg = ""
    private var lostFrames = 0
    private var lastDuty = -1f
    private var fastN = 0

    // hitung rarity
    private val rarOrder = arrayOf("common", "uncommon", "rare", "epic", "legendary", "mythic", "secret", "divine")
    private var revealStart = 0L
    private var revealCool = 0L
    private var curRarity = ""
    private var curName = ""
    private var curWeight = ""
    private var curMut = ""
    private var cardCream = false
    private val logViews = ArrayList<TextView>()
    private lateinit var logBox: LinearLayout
    private lateinit var tvToggle: TextView
    private var collapsed = false
    private val catchTimes = ArrayList<Long>()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        prefs = getSharedPreferences("pity", MODE_PRIVATE)
        collapsed = prefs.getBoolean("ovCollapsed", false)
        prefs.getString("stTimes", "")!!.split(",").forEach { x -> x.toLongOrNull()?.let { catchTimes.add(it) } }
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
            .setContentText("Membaca layar untuk auto mancing")
            .build()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(1, n)
        }
    }

    // ---------- Overlay kecil ----------

    private fun dp(v: Float): Int = (v * resources.displayMetrics.density).toInt()

    private fun pill(label: String, textColor: Int, fill: Int, onClick: () -> Unit): TextView {
        val t = TextView(this)
        t.text = label
        t.setTextColor(textColor)
        t.textSize = 10f
        t.typeface = Typeface.DEFAULT_BOLD
        t.gravity = Gravity.CENTER
        t.setPadding(dp(8f), dp(3f), dp(8f), dp(3f))
        val g = GradientDrawable()
        g.setColor(fill)
        g.cornerRadius = dp(12f).toFloat()
        t.background = g
        t.setOnClickListener { onClick() }
        return t
    }

    private fun buildOverlay() {
        val cyan = Color.rgb(92, 225, 230)
        val gold = Color.rgb(255, 200, 87)

        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.setPadding(dp(8f), dp(6f), dp(8f), dp(7f))
        val bg = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(Color.argb(235, 27, 35, 66), Color.argb(235, 13, 18, 36))
        )
        bg.cornerRadius = dp(12f).toFloat()
        bg.setStroke(dp(1f), Color.argb(110, 255, 200, 87))
        card.background = bg

        val header = LinearLayout(this)
        header.orientation = LinearLayout.HORIZONTAL
        header.gravity = Gravity.CENTER_VERTICAL
        val title = TextView(this)
        title.text = "🎣"
        title.textSize = 12f
        title.setTextColor(cyan)
        header.addView(title, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        tvAuto = pill("AUTO", Color.WHITE, Color.argb(70, 255, 255, 255)) { toggleAuto() }
        header.addView(tvAuto)
        header.addView(View(this), LinearLayout.LayoutParams(dp(4f), 1))
        tvToggle = pill(if (collapsed) "+" else "–", Color.WHITE, Color.argb(70, 255, 255, 255)) { toggleCollapse() }
        header.addView(tvToggle)
        header.addView(View(this), LinearLayout.LayoutParams(dp(4f), 1))
        header.addView(pill("✕", Color.WHITE, Color.argb(90, 220, 70, 70)) { stopSelf() })
        card.addView(header)

        tvCount = TextView(this)
        tvCount.textSize = 11f
        tvCount.setTextColor(Color.WHITE)
        tvCount.typeface = Typeface.DEFAULT_BOLD
        tvCount.setPadding(0, dp(4f), 0, 0)
        card.addView(tvCount)
        tvRar = TextView(this)
        tvRar.textSize = 9.5f
        tvRar.setTextColor(Color.rgb(170, 182, 214))
        card.addView(tvRar)

        // daftar ikan terbaru (nama + rarity)
        logBox = LinearLayout(this)
        logBox.orientation = LinearLayout.VERTICAL
        logBox.setPadding(0, dp(4f), 0, 0)
        for (i in 0 until 5) {
            val tv = TextView(this)
            tv.textSize = 9.5f
            tv.maxLines = 1
            tv.ellipsize = android.text.TextUtils.TruncateAt.END
            tv.setTextColor(Color.rgb(170, 182, 214))
            logViews.add(tv)
            logBox.addView(tv)
        }
        card.addView(logBox)
        applyCollapse()

        tvStatus = TextView(this)
        tvStatus.textSize = 8.5f
        tvStatus.setTextColor(gold)
        tvStatus.maxLines = 2
        tvStatus.setPadding(0, dp(3f), 0, 0)
        tvStatus.visibility = View.GONE
        card.addView(tvStatus)

        val lp = WindowManager.LayoutParams(
            dp(158f),
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.TOP or Gravity.START
        lp.x = dp(10f)
        lp.y = dp(100f)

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
        tvCount.setOnTouchListener(drag)

        wm.addView(card, lp)
        overlay = card
        updateAutoPill()
    }

    private fun applyCollapse() {
        val v = if (collapsed) View.GONE else View.VISIBLE
        tvRar.visibility = v
        logBox.visibility = v
        tvToggle.text = if (collapsed) "+" else "–"
    }

    private fun toggleCollapse() {
        collapsed = !collapsed
        applyCollapse()
        prefs.edit().putBoolean("ovCollapsed", collapsed).apply()
    }

    private fun updateAutoPill() {
        val g = GradientDrawable()
        g.cornerRadius = dp(12f).toFloat()
        g.setColor(if (autoOn) Color.rgb(46, 160, 90) else Color.argb(70, 255, 255, 255))
        tvAuto.background = g
        tvStatus.visibility = if (autoOn) View.VISIBLE else View.GONE
        if (!autoOn) tvStatus.text = ""
    }

    private fun setStatus(t: String) {
        if (autoOn) tvStatus.text = t
    }

    @Suppress("DEPRECATION")
    private fun buzz(ms: Long) {
        val v = getSystemService(VIBRATOR_SERVICE) as Vibrator
        v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    // ---------- Auto mancing ----------

    private fun toggleAuto() {
        if (!autoOn) {
            if (AutoTapService.instance == null) {
                Toast.makeText(this, "Aktifkan layanan 'Pelacak Pancingan Auto' di Aksesibilitas dulu", Toast.LENGTH_LONG).show()
                val i = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                try { startActivity(i) } catch (e: Throwable) { }
                return
            }
            autoOn = true
            autoBlockUntil = 0L
            if (!fastRunning) {
                fastRunning = true
                prevBc = -1f
                lastFish = -1f
                fishMiss = 0
                handler.post(fastRun)
            }
        } else {
            autoOn = false
        }
        updateAutoPill()
    }

    private fun tapPoint(): Pair<Float, Float> {
        val (w, h) = realSize()
        return Pair(w * prefs.getFloat("ax", 91f) / 100f, h * prefs.getFloat("ay", 84f) / 100f)
    }

    // Ketuk cepat selama fase "Tarik Tambang" (tombol bertuliskan "tap cepat!")
    private val spamRun = object : Runnable {
        override fun run() {
            if (destroyed || !autoOn || btnState != "tarik" || !btnTapMode) {
                spamRunning = false
                return
            }
            val (x, y) = tapPoint()
            AutoTapService.instance?.tap(x, y, 40L)
            handler.postDelayed(this, 110)
        }
    }

    // Cari kotak hijau (patokan), lalu garis cokelat bawah bar. Tinggi bar ≈ 0.535 tinggi layar.
    // Tidak memakai warna air/teal karena warna air di beberapa zona nyaris sama dengan bar.
    // Hasil dalam piksel: [trekAtas, trekBawah, kotakAtas, kotakBawah, ikanY (-1 kalau tidak ketemu)]
    private fun analyze(img: android.media.Image): FloatArray? {
        val w = img.width
        val h = img.height
        val plane = img.planes[0]
        val buf = plane.buffer
        val rs = plane.rowStride
        val ps = plane.pixelStride
        val s = maxOf(2, w / 600)
        val x0 = (w * 0.35f).toInt()
        val x1 = (w * 0.85f).toInt()
        val y0 = (h * 0.15f).toInt()
        val y1 = (h * 0.97f).toInt()
        val cols = (x1 - x0) / s
        val rows = (y1 - y0) / s
        if (cols < 8 || rows < 8) return null

        // bit 1 = hijau (kotak), bit 2 = cokelat (garis bar), bit 4 = gelap (ikan)
        val code = ByteArray(rows * cols)
        for (r in 0 until rows) {
            val base = (y0 + r * s) * rs
            for (c in 0 until cols) {
                val idx = base + (x0 + c * s) * ps
                val pr = buf.get(idx).toInt() and 0xFF
                val pg = buf.get(idx + 1).toInt() and 0xFF
                val pb = buf.get(idx + 2).toInt() and 0xFF
                var k = 0
                if (pg - pb >= 25 && pg - pr >= 15 && pg > 110) k = 1
                else if (pr in 50..85 && pg in 38..62 && pb in 28..52 && pr > pg && pg > pb) k = 2
                else if (maxOf(pr, maxOf(pg, pb)) <= 62) k = 4
                code[r * cols + c] = k.toByte()
            }
        }

        // komponen hijau terbesar yang berbentuk kotak tegak
        val seen = BooleanArray(rows * cols)
        val queue = IntArray(rows * cols)
        var bestArea = 0
        var br0 = 0
        var br1 = 0
        var bc0 = 0
        var bc1 = 0
        for (start in 0 until rows * cols) {
            if ((code[start].toInt() and 1) == 0 || seen[start]) continue
            var qh = 0
            var qt = 0
            queue[qt++] = start
            seen[start] = true
            var minR = rows
            var maxR = -1
            var minC = cols
            var maxC = -1
            var area = 0
            while (qh < qt) {
                val p = queue[qh++]
                val r = p / cols
                val c = p % cols
                area++
                if (r < minR) minR = r
                if (r > maxR) maxR = r
                if (c < minC) minC = c
                if (c > maxC) maxC = c
                if (r > 0) {
                    val q = p - cols
                    if ((code[q].toInt() and 1) != 0 && !seen[q]) { seen[q] = true; queue[qt++] = q }
                }
                if (r < rows - 1) {
                    val q = p + cols
                    if ((code[q].toInt() and 1) != 0 && !seen[q]) { seen[q] = true; queue[qt++] = q }
                }
                if (c > 0) {
                    val q = p - 1
                    if ((code[q].toInt() and 1) != 0 && !seen[q]) { seen[q] = true; queue[qt++] = q }
                }
                if (c < cols - 1) {
                    val q = p + 1
                    if ((code[q].toInt() and 1) != 0 && !seen[q]) { seen[q] = true; queue[qt++] = q }
                }
            }
            val bw = (maxC - minC + 1) * s
            val bh = (maxR - minR + 1) * s
            val fill = area.toFloat() / ((maxR - minR + 1) * (maxC - minC + 1))
            val ratio = bh.toFloat() / bw
            if (fill >= 0.7f && bw >= 0.02f * w && bh >= 0.03f * h && ratio in 0.8f..8f && area > bestArea) {
                bestArea = area
                br0 = minR
                br1 = maxR
                bc0 = minC
                bc1 = maxC
            }
        }
        if (bestArea == 0) return null

        val bwc = bc1 - bc0 + 1
        var ca = bc0 + (bwc * 0.25f).toInt()
        var cb = bc1 - (bwc * 0.25f).toInt()
        if (cb < ca) {
            ca = (bc0 + bc1) / 2
            cb = ca
        }
        val n = cb - ca + 1

        // garis cokelat bawah bar: turun dari dasar kotak
        var bot = -1
        val lim = minOf(rows - 1, br1 + (0.6f * h / s).toInt())
        for (r in br1..lim) {
            var cnt = 0
            for (c in ca..cb) if ((code[r * cols + c].toInt() and 2) != 0) cnt++
            if (cnt >= 0.5 * n) {
                bot = r
                break
            }
        }
        if (bot < 0) return null
        var top = bot - (0.535f * h / s).toInt()
        if (top < 0) top = 0

        // ikan: median y piksel gelap di dalam bar
        val t1 = bot - (0.03f * h / s).toInt()
        val ys = ArrayList<Int>()
        for (r in top..t1) {
            for (c in ca..cb) {
                if ((code[r * cols + c].toInt() and 4) != 0) ys.add(r)
            }
        }
        var fish = -1f
        if (ys.size >= 8) {
            ys.sort()
            fish = (y0 + ys[ys.size / 2] * s).toFloat()
        }
        return floatArrayOf(
            (y0 + top * s).toFloat(), (y0 + bot * s).toFloat(),
            (y0 + br0 * s).toFloat(), (y0 + br1 * s).toFloat(), fish
        )
    }

    // Tombol hijau "Tarik"? (cek warna di atas tulisan tombol, tidak bergantung OCR)
    private fun isTarikGreen(img: android.media.Image): Boolean {
        val w = img.width
        val h = img.height
        val plane = img.planes[0]
        val buf = plane.buffer
        val rs = plane.rowStride
        val ps = plane.pixelStride
        var r = 0
        var g = 0
        var b = 0
        var n = 0
        val xs = floatArrayOf(0.88f, 0.895f, 0.91f)
        for (fx in xs) {
            val x = (w * fx).toInt()
            val y = (h * 0.745f).toInt()
            val idx = y * rs + x * ps
            r += buf.get(idx).toInt() and 0xFF
            g += buf.get(idx + 1).toInt() and 0xFF
            b += buf.get(idx + 2).toInt() and 0xFF
            n++
        }
        r /= n
        g /= n
        b /= n
        return g > 100 && g - r > 35 && g - b > 20
    }

    // Lingkaran salmon = tombol "Strike!" atau ikan yang nyangkut ("Tap ikannya"). Hasil: [x, y] piksel pusatnya.
    private fun findSalmon(img: android.media.Image): FloatArray? {
        val w = img.width
        val h = img.height
        val plane = img.planes[0]
        val buf = plane.buffer
        val rs = plane.rowStride
        val ps = plane.pixelStride
        val s = maxOf(3, w / 500)
        val cols = w / s
        val rows = h / s
        val mask = BooleanArray(rows * cols)
        var any = 0
        for (r in 0 until rows) {
            val base = r * s * rs
            for (c in 0 until cols) {
                val idx = base + c * s * ps
                val pr = buf.get(idx).toInt() and 0xFF
                if (pr < 215) continue
                val pg = buf.get(idx + 1).toInt() and 0xFF
                val pb = buf.get(idx + 2).toInt() and 0xFF
                if (pg in 95..175 && pb in 70..150 && pr - pg > 70) {
                    mask[r * cols + c] = true
                    any++
                }
            }
        }
        if (any < 40) return null
        val seen = BooleanArray(rows * cols)
        val queue = IntArray(rows * cols)
        var bestArea = 0
        var bx = 0f
        var by = 0f
        for (start in 0 until rows * cols) {
            if (!mask[start] || seen[start]) continue
            var qh = 0
            var qt = 0
            queue[qt++] = start
            seen[start] = true
            var minR = rows
            var maxR = -1
            var minC = cols
            var maxC = -1
            var area = 0
            while (qh < qt) {
                val p = queue[qh++]
                val r = p / cols
                val c = p % cols
                area++
                if (r < minR) minR = r
                if (r > maxR) maxR = r
                if (c < minC) minC = c
                if (c > maxC) maxC = c
                if (r > 0 && mask[p - cols] && !seen[p - cols]) { seen[p - cols] = true; queue[qt++] = p - cols }
                if (r < rows - 1 && mask[p + cols] && !seen[p + cols]) { seen[p + cols] = true; queue[qt++] = p + cols }
                if (c > 0 && mask[p - 1] && !seen[p - 1]) { seen[p - 1] = true; queue[qt++] = p - 1 }
                if (c < cols - 1 && mask[p + 1] && !seen[p + 1]) { seen[p + 1] = true; queue[qt++] = p + 1 }
            }
            val bw = (maxC - minC + 1) * s
            val bh = (maxR - minR + 1) * s
            val ratio = bw.toFloat() / bh
            val fill = area.toFloat() / ((maxR - minR + 1) * (maxC - minC + 1))
            if (bw >= 0.045f * w && bw <= 0.13f * w && ratio in 0.8f..1.25f && fill in 0.45f..0.92f && area > bestArea) {
                bestArea = area
                bx = (minC + maxC + 1) / 2f * s
                by = (minR + maxR + 1) / 2f * s
            }
        }
        return if (bestArea == 0) null else floatArrayOf(bx, by)
    }

    private var salmonX = -1f
    private var salmonY = -1f
    private var salmonAt = 0L

    // Ketuk lingkaran salmon begitu terlihat stabil 2 frame (~0.2 detik)
    private fun salmonStep(sal: FloatArray?, svc: AutoTapService) {
        val now = SystemClock.elapsedRealtime()
        if (sal == null) {
            salmonX = -1f
            return
        }
        val same = salmonX >= 0f && Math.abs(sal[0] - salmonX) < 30f && Math.abs(sal[1] - salmonY) < 30f &&
            now - salmonAt < 600L
        salmonX = sal[0]
        salmonY = sal[1]
        salmonAt = now
        if (!same || now < autoBlockUntil) return
        svc.tap(sal[0], sal[1], 60L)
        autoBlockUntil = now + 500L
        followDbg = "Strike! ketuk lingkaran"
        setStatus(followDbg)
    }

    // Satu langkah kontrol (~tiap 100 ms): tahan tombol sebagian waktu (PWM) supaya kotak ngikutin ikan
    private fun followStep() {
        val img = reader?.acquireLatestImage() ?: return
        var res: FloatArray? = null
        var sal: FloatArray? = null
        var green = false
        try {
            green = isTarikGreen(img)
            if (green && !btnTapMode && !btnHoriz) res = analyze(img)
            else if (!green) sal = findSalmon(img)
        } finally {
            img.close()
        }
        if (!green) {
            AutoTapService.instance?.let { salmonStep(sal, it) }
            prevBc = -1f
            lastFish = -1f
            fishMiss = 0
            lastDuty = -1f
            lostFrames = 0
            if (SystemClock.elapsedRealtime() >= autoBlockUntil) {
                followDbg = "tombol: $btnRaw ($btnState)"
                setStatus(followDbg)
            }
            return
        }
        if (btnTapMode) {
            followDbg = "Tarik Tambang: ketuk cepat"
            setStatus(followDbg)
            return
        }
        if (btnHoriz) {
            followDbg = "mode horizontal: main manual"
            setStatus(followDbg)
            return
        }
        val svc = AutoTapService.instance
        if (svc == null) {
            followDbg = "layanan aksesibilitas mati"
            setStatus(followDbg)
            return
        }
        if (res == null) {
            lostFrames++
            val sv = svc
            if (lostFrames <= 3 && lastDuty >= 0f) {
                val d = (lastDuty * 105f).toLong()
                if (d >= 12L) {
                    val (x, y) = tapPoint()
                    sv.tap(x, y, d)
                }
                followDbg = "Tarik: kotak tersembunyi, lanjut"
            } else {
                followDbg = "Tarik: kotak tidak ketemu"
                prevBc = -1f
            }
            setStatus(followDbg)
            return
        }
        lostFrames = 0
        val r = res!!
        val ht = (r[1] - r[0]).coerceAtLeast(1f)
        val bc = (r[2] + r[3]) / 2f
        var fish = r[4]
        if (fish < 0f) {
            fishMiss++
            if (lastFish >= 0f && fishMiss < 6) fish = lastFish
        } else {
            fishMiss = 0
            lastFish = fish
        }
        if (fish < 0f) {
            followDbg = "Tarik: ikan tidak ketemu"
            prevBc = bc
            setStatus(followDbg)
            return
        }
        val e = (bc - fish) / ht                          // + : ikan di atas kotak, perlu naik
        val vUp = if (prevBc >= 0f) (prevBc - bc) / ht else 0f
        prevBc = bc
        val kp = prefs.getFloat("kp", 1.6f)
        val kd = prefs.getFloat("kd", 6f)
        val ff = prefs.getFloat("ff", 0.45f)
        var duty = (ff + kp * e - kd * vUp).coerceIn(0f, 1f)   // peluang "tahan" agar kotak naik
        if (followInvert) duty = 1f - duty                     // mode Gravitasi: tahan = turun
        lastDuty = duty
        val dur = (duty * 105f).toLong()
        var ok = true
        if (dur >= 12L) {
            val (x, y) = tapPoint()
            ok = svc.tap(x, y, dur)
        }
        followDbg = "Tarik: kotak ${bc.toInt()} ikan ${fish.toInt()} tahan ${(duty * 100).toInt()}%" +
            (if (ok) "" else " (sentuhan ditolak)")
        setStatus(followDbg)
    }

    private val fastRun = object : Runnable {
        override fun run() {
            if (destroyed || !autoOn) {
                fastRunning = false
                return
            }
            try {
                followStep()
            } catch (e: Throwable) {
                followDbg = "err " + e.javaClass.simpleName
                CrashLog.note(this@PityService, "follow: " + e.javaClass.simpleName + " " + (e.message ?: ""))
                setStatus(followDbg)
            }
            handler.postDelayed(this, 100)
        }
    }

    // Cocokkan kata di teks OCR, boleh salah baca 1 huruf
    private fun has(t: String, w: String, tol: Int = 1): Boolean {
        if (t.contains(w)) return true
        if (w.length < 5) return false
        val n = w.length
        var i = 0
        while (i + n <= t.length) {
            var bad = 0
            for (j in 0 until n) {
                if (t[i + j] != w[j]) {
                    bad++
                    if (bad > tol) break
                }
            }
            if (bad <= tol) return true
            i++
        }
        return false
    }


    // Hanya teks di zona tombol (kanan bawah) yang dipakai untuk status tombol, supaya teks HUD lain
    // (hotbar, chat, nama pemain) tidak salah dibaca sebagai "Strike!", "Tarik", dll.
    private fun parseBtn(text: Text, rw: Int, rh: Int) {
        val sb = StringBuilder()
        var reveal = false
        for (b in text.textBlocks) {
            for (l in b.lines) {
                val r = l.boundingBox ?: continue
                val s0 = l.text.lowercase()
                val cx = 35f + r.exactCenterX() / rw * 65f
                val cy = 60f + r.exactCenterY() / rh * 40f
                if (cx >= 78f && cy >= 68f) sb.append(s0).append(' ')
                // "Tap untuk menutup" (kartu krem) atau "Tap di mana saja untuk melanjutkan" (bawah layar)
                if (s0.contains("menutup") && cardCream) reveal = true
                if ((s0.contains("di mana saja") || s0.contains("melanjutkan")) && cy > 80f) reveal = true
            }
        }
        val t = sb.toString().trim()
        btnText = t
        val st = if (reveal) "reveal" else when {
            has(t, "strike") -> "strike"
            has(t, "tarik") -> "tarik"
            has(t, "angkat") -> "angkat"
            has(t, "pegang") -> "pegang"
            has(t, "lepas") -> "lepas"
            has(t, "mancing", 2) -> "mancing"
            else -> ""
        }
        btnRaw = (if (t.isEmpty()) "-" else t.take(22))
        btnState = st
        btnTapMode = st == "tarik" && has(t, "cepat")
        btnHoriz = has(t, "kanan") || has(t, "kiri")
        followInvert = has(t, "turun")

        // layar hasil tangkapan: mulai catat, selesai saat ditutup (oleh AUTO atau kamu)
        val now = SystemClock.elapsedRealtime()
        if (st == "reveal") {
            if (revealStart == 0L && now >= revealCool) {
                revealStart = now
                curRarity = ""
                curName = ""
                curWeight = ""
                curMut = ""
            }
        } else if (revealStart != 0L && st != "") {
            finalizeCatch()
        }
        if (autoOn) autoStep(st)
    }

    private fun autoStep(st: String) {
        val svc = AutoTapService.instance
        if (svc == null) {
            autoOn = false
            updateAutoPill()
            Toast.makeText(this, "Layanan auto mati, AUTO dihentikan", Toast.LENGTH_SHORT).show()
            return
        }
        if (btnTapMode && !spamRunning) {
            spamRunning = true
            handler.post(spamRun)
        }
        val now = SystemClock.elapsedRealtime()
        if (now < autoBlockUntil) return
        val (x, y) = tapPoint()
        when (st) {
            "mancing" -> {
                val hold = prefs.getFloat("ahold", 1000f).toLong().coerceIn(100L, 5000L)
                svc.tap(x, y, hold)
                autoBlockUntil = now + hold + 2500L
                setStatus("Melempar kail…")
            }
            "strike" -> {
                svc.tap(x, y, 60L)
                autoBlockUntil = now + 700L
                setStatus("Strike!")
            }
            "pegang" -> {
                svc.tap(x, y, 60L)
                autoBlockUntil = now + 1200L
                setStatus("Pegang ikan")
            }
            "reveal" -> {
                // beri waktu ±1 detik supaya rarity sempat terbaca sebelum layar ditutup
                if (revealStart != 0L && now - revealStart >= 900L) {
                    val (w, h) = realSize()
                    svc.tap(w * 0.5f, h * 0.5f, 60L)
                    finalizeCatch()
                    autoBlockUntil = now + 1500L
                    setStatus("Tutup layar hasil")
                }
            }
        }
    }

    // ---------- Hitung ikan per rarity ----------

    private fun matchRarity(x: String): String {
        if (x.startsWith("myth") || x.startsWith("mitik") || x.startsWith("mitos")) return "mythic"
        if (x.startsWith("rahas")) return "secret"
        for (w in rarOrder) {
            if (x == w) return w
            if (w.length >= 6 && has(x, w, 1)) return w
        }
        return ""
    }

    private fun rank(r: String): Int = rarOrder.indexOf(r)

    private fun rarCode(r: String): String = when (r) {
        "common" -> "C"
        "uncommon" -> "U"
        "rare" -> "R"
        "epic" -> "E"
        "legendary" -> "L"
        "mythic" -> "M"
        "secret" -> "S"
        "divine" -> "D"
        else -> "?"
    }

    private fun rarColorOf(r: String): Int = when (r) {
        "common" -> Color.rgb(170, 180, 198)
        "uncommon" -> Color.rgb(120, 210, 130)
        "rare" -> Color.rgb(100, 165, 255)
        "epic" -> Color.rgb(185, 130, 255)
        "legendary" -> Color.rgb(255, 180, 70)
        "mythic" -> Color.rgb(255, 120, 200)
        "secret" -> Color.rgb(92, 225, 230)
        "divine" -> Color.rgb(255, 215, 100)
        else -> Color.WHITE
    }

    // Baca rarity dari teks layar hasil: "Rare · 1 in 113" atau "Kelangkaan: Secret"
    private fun parseRarity(raw: String) {
        if (revealStart == 0L) return
        val t = raw.lowercase().replace('\n', ' ')
        var found = ""
        val m = Regex("([a-z]{3,12})\\W{0,4}[1li]\\s*i[nm]\\s*[0-9.,]+").find(t)
        if (m != null) found = matchRarity(m.groupValues[1])
        if (found.isEmpty()) {
            val k = Regex("kelangkaan\\W{0,3}([a-z]{3,12})").find(t)
            if (k != null) found = matchRarity(k.groupValues[1])
        }
        if (found.isEmpty()) {
            for (w in arrayOf("uncommon", "common", "legendary", "mythic", "secret", "divine", "epic", "rare")) {
                if (has(t, w, if (w.length >= 6) 1 else 0)) {
                    found = w
                    break
                }
            }
        }
        if (found.isNotEmpty() && (curRarity.isEmpty() || rank(found) > rank(curRarity))) curRarity = found
    }

    private fun clean(x: String): String = x.replace('|', ' ').replace(';', ' ').trim().take(28)

    // Kartu hasil: rarity + nama ikan (baris tepat di atas baris berat) + berat + mutasi
    private fun parseCard(text: Text) {
        if (revealStart == 0L) return
        parseRarity(text.text)
        val ls = ArrayList<Pair<String, Float>>()
        for (b in text.textBlocks) {
            for (l in b.lines) {
                val r = l.boundingBox ?: continue
                ls.add(Pair(l.text.trim(), r.exactCenterY()))
            }
        }
        ls.sortBy { it.second }
        val wre = Regex("([0-9][0-9.,]*)\\s*(gr|kg|ton|g)\\b", RegexOption.IGNORE_CASE)
        for (i in ls.indices) {
            val m = wre.find(ls[i].first) ?: continue
            if (curWeight.isEmpty()) curWeight = m.groupValues[1] + m.groupValues[2].lowercase()
            if (i >= 1 && curName.isEmpty()) {
                val nm = ls[i - 1].first
                val lc = nm.lowercase()
                if (lc.length >= 3 && !lc.contains("mutasi") && !Regex("[0-9]\\s*i[nm]\\s*[0-9]").containsMatchIn(lc)) {
                    curName = clean(nm)
                    if (i >= 2 && ls[i - 2].first.lowercase().contains("mutasi")) curMut = clean(ls[i - 2].first)
                }
            }
            break
        }
    }

    private fun finalizeCatch() {
        if (revealStart == 0L) return
        val r = if (curRarity.isEmpty()) "common" else curRarity
        val nm = curName
        val wt = curWeight
        revealStart = 0L
        curRarity = ""
        curName = ""
        curWeight = ""
        curMut = ""
        revealCool = SystemClock.elapsedRealtime() + 4000L
        recordCatch(r, nm, wt)
    }

    private fun recordCatch(r: String, name: String, weight: String) {
        val nowMs = System.currentTimeMillis()
        val map = LinkedHashMap<String, Int>()
        prefs.getString("stRar", "")!!.split(",").forEach { e ->
            val p = e.split(":")
            if (p.size == 2) map[p[0]] = p[1].toIntOrNull() ?: 0
        }
        val total0 = map.values.sum()
        map[r] = (map[r] ?: 0) + 1
        catchTimes.add(nowMs)
        while (catchTimes.size > 300) catchTimes.removeAt(0)
        val ed = prefs.edit()
            .putString("stRar", map.entries.joinToString(",") { it.key + ":" + it.value })
            .putString("stTimes", catchTimes.joinToString(","))
        if (prefs.getLong("stStart", 0L) == 0L) ed.putLong("stStart", nowMs)
        val special = r == "mythic" || r == "secret" || r == "divine"
        if (special) {
            val fmt = java.text.SimpleDateFormat("dd/MM HH:mm", java.util.Locale.US)
            val lastAt = prefs.getInt("stLastSpecial", 0)
            val gap = total0 + 1 - lastAt
            val item = fmt.format(java.util.Date(nowMs)) + "|" + r + "|" + gap
            val old = prefs.getString("stHist", "")!!.split(";").filter { it.isNotBlank() }
            ed.putString("stHist", (old + item).takeLast(30).joinToString(";"))
            ed.putInt("stLastSpecial", total0 + 1)
            try { buzz(700) } catch (e: Throwable) { }
        }
        val fmt2 = java.text.SimpleDateFormat("HH:mm", java.util.Locale.US)
        val entry = fmt2.format(java.util.Date(nowMs)) + "|" + r + "|" + clean(name) + "|" + clean(weight)
        val oldLog = prefs.getString("stLog", "")!!.split(";").filter { it.isNotBlank() }
        ed.putString("stLog", (oldLog + entry).takeLast(40).joinToString(";"))
        ed.apply()
        refreshUi()
    }

    private fun refreshUi() {
        val map = HashMap<String, Int>()
        prefs.getString("stRar", "")!!.split(",").forEach { e ->
            val p = e.split(":")
            if (p.size == 2) map[p[0]] = p[1].toIntOrNull() ?: 0
        }
        val total = map.values.sum()
        val cut = System.currentTimeMillis() - 3600000L
        val perHour = catchTimes.count { it >= cut }
        tvCount.text = "$total ikan · $perHour/jam"
        fun c(k: String) = map[k] ?: 0
        tvRar.text = "R ${c("rare")} · E ${c("epic")} · L ${c("legendary")} · M ${c("mythic")} · S ${c("secret")} · D ${c("divine")}"
        val log = prefs.getString("stLog", "")!!.split(";").filter { it.isNotBlank() }.takeLast(logViews.size).reversed()
        for (i in logViews.indices) {
            if (i < log.size) {
                val x = log[i].split("|")
                val rar = if (x.size > 1) x[1] else "common"
                val nm = if (x.size > 2 && x[2].isNotEmpty()) x[2] else "(nama tidak terbaca)"
                val wt = if (x.size > 3 && x[3].isNotEmpty()) " " + x[3] else ""
                logViews[i].text = rarCode(rar) + " · " + nm + wt
                logViews[i].setTextColor(rarColorOf(rar))
            } else {
                logViews[i].text = if (i == 0) "Belum ada ikan tercatat" else ""
                logViews[i].setTextColor(Color.rgb(120, 130, 160))
            }
        }
    }

    // ---------- Tangkap layar + OCR ----------

    private val tick = object : Runnable {
        override fun run() {
            if (destroyed) return
            // AUTO mati: tidak membaca layar sama sekali (ringan), kecuali "Hitung ikan saat AUTO mati" dinyalakan
            if (!autoOn && revealStart == 0L && !prefs.getBoolean("countIdle", false)) {
                handler.postDelayed(this, 1500L)
                return
            }
            try {
                capture()
            } catch (e: Throwable) {
                followDbg = "err: " + e.javaClass.simpleName
                CrashLog.note(this@PityService, "capture: " + e.javaClass.simpleName + " " + (e.message ?: ""))
            }
            handler.postDelayed(this, if (autoOn) 500L else 900L)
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
        fullBmp?.recycle()
        fullBmp = null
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
        if (scale <= 1) return crop
        val scaled = Bitmap.createScaledBitmap(crop, cw * scale, ch * scale, true)
        if (scaled !== crop) crop.recycle()
        return scaled
    }

    private fun runOcr(bmp: Bitmap, kind: Int) {
        val bw = bmp.width
        val bh = bmp.height
        recognizer.process(InputImage.fromBitmap(bmp, 0))
            .addOnSuccessListener {
                try {
                    if (kind == 0) parseBtn(it, bw, bh) else parseCard(it)
                } catch (e: Throwable) {
                    CrashLog.note(this, "OCR: " + e.javaClass.simpleName + " " + (e.message ?: ""))
                }
            }
            .addOnCompleteListener {
                pending--
                bmp.recycle()
            }
    }

    // Kartu hasil tangkapan berwarna krem di tengah layar (4 titik sudut kartu)
    private fun isCreamCard(img: android.media.Image): Boolean {
        val w = img.width
        val h = img.height
        val plane = img.planes[0]
        val buf = plane.buffer
        val rs = plane.rowStride
        val ps = plane.pixelStride
        val pts = arrayOf(floatArrayOf(0.34f, 0.26f), floatArrayOf(0.66f, 0.26f), floatArrayOf(0.34f, 0.62f), floatArrayOf(0.66f, 0.62f))
        var hits = 0
        for (p in pts) {
            val idx = (h * p[1]).toInt() * rs + (w * p[0]).toInt() * ps
            val pr = buf.get(idx).toInt() and 0xFF
            val pg = buf.get(idx + 1).toInt() and 0xFF
            val pb = buf.get(idx + 2).toInt() and 0xFF
            if (pr >= 243 && pg in 232..253 && pb in 200..243 && pr - pb >= 8) hits++
        }
        return hits >= 3
    }

    private fun capture() {
        if (pending > 0) return
        val (w, h) = realSize()
        if (w != capW || h != capH) rebuild(w, h)
        val img = reader?.acquireLatestImage() ?: return
        tickN++

        var btnBmp: Bitmap? = null
        var rarBmp: Bitmap? = null
        var rar2Bmp: Bitmap? = null
        try {
            val green = isTarikGreen(img)
            cardCream = isCreamCard(img)
            val doBtn = if (green) tickN % 4 == 0 else true
            val doRar = revealStart != 0L
            if (doBtn || doRar) {
                val p = img.planes[0]
                val rowPixels = p.rowStride / p.pixelStride
                val cached = fullBmp
                val full: Bitmap
                if (cached != null && cached.width == rowPixels && cached.height == img.height) {
                    full = cached
                } else {
                    cached?.recycle()
                    full = Bitmap.createBitmap(rowPixels, img.height, Bitmap.Config.ARGB_8888)
                    fullBmp = full
                }
                full.copyPixelsFromBuffer(p.buffer)
                val iw = img.width
                val ih = img.height
                // pojok kanan bawah + teks "Tap untuk menutup": label tombol aksi
                if (doBtn) btnBmp = region(full, iw, ih, 35f, 60f, 100f, 100f, 1)
                // layar hasil: badge "Rare · 1 in N" di tengah, dan "Kelangkaan: ..." di kiri bawah
                if (doRar) {
                    rarBmp = region(full, iw, ih, 28f, 18f, 72f, 62f, 2)
                    rar2Bmp = region(full, iw, ih, 0f, 76f, 45f, 98f, 2)
                }
            }
        } finally {
            img.close()
        }

        var n = 0
        if (btnBmp != null) n++
        if (rarBmp != null) n++
        if (rar2Bmp != null) n++
        if (n == 0) return
        pending = n
        if (btnBmp != null) runOcr(btnBmp, 0)
        if (rarBmp != null) runOcr(rarBmp, 1)
        if (rar2Bmp != null) runOcr(rar2Bmp, 1)
    }

    override fun onDestroy() {
        destroyed = true
        autoOn = false
        handler.removeCallbacksAndMessages(null)
        try { overlay?.let { wm.removeView(it) } } catch (e: Throwable) { }
        try { vd?.release() } catch (e: Throwable) { }
        try { reader?.close() } catch (e: Throwable) { }
        try { recognizer.close() } catch (e: Throwable) { }
        try { fullBmp?.recycle() } catch (e: Throwable) { }
        try { projection?.stop() } catch (e: Throwable) { }
        super.onDestroy()
    }
}
