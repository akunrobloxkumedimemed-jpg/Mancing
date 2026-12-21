package com.mik.pelacakpancingan

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.IntentFilter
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
import kotlin.random.Random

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
    private lateinit var blockM: Block
    private lateinit var blockS: Block
    private lateinit var tvStat: TextView
    private lateinit var tvDebug: TextView
    private lateinit var tvToggle: TextView
    private lateinit var tvAuto: TextView
    private lateinit var tvStatus: TextView
    private lateinit var detail: LinearLayout
    private var collapsed = false

    // counter pity di tombol Mancing (n/25)
    private var cur = -1
    private var max = 25
    private var cand = -1
    private var candCount = 0

    // hitungan: strike sejak terakhir dapat, dan jumlah yang sudah didapat
    private var sM = 0
    private var sS = 0
    private var tM = 0
    private var tS = 0
    private var cTotal = 0
    private var lastRarity = "-"
    private var inPopup = false
    private var popupMiss = 0

    // auto jual ikan
    private var sellState = 0          // 0 diam, 1 jalan ke lapak, 2 buka toko, 3 di toko, 5 tutup toko, 6 jalan balik
    private var sellT0 = 0L
    private var walkMs = 0L
    private var walkNext = 0L
    private var backT0 = 0L
    private var sellNext = 0L
    private var sellCool = 0L
    private var sellOcrBusy = false
    private var sellShopTaps = 0
    private var sellUnknown = 0
    private var capScale = 1f
    private var tickN = 0
    private var fastN = 0
    private var fullBmp: Bitmap? = null
    private val dirV = arrayOf(
        floatArrayOf(-1f, 0f), floatArrayOf(1f, 0f), floatArrayOf(0f, -1f), floatArrayOf(0f, 1f),
        floatArrayOf(0.7f, -0.7f), floatArrayOf(0.7f, 0.7f), floatArrayOf(-0.7f, -0.7f), floatArrayOf(-0.7f, 0.7f)
    )

    // anti-macet, batas, statistik
    private var lastProgress = 0L
    private var stuckLevel = 0
    private var lastStateSeen = ""
    private var autoStartAt = 0L
    private var lastLimitCheck = 0L
    private var lastStuckAlert = 0L
    private var sellGain = 0
    private var dimmed = false
    private var oldBright = -1
    private var oldBrightMode = -1
    private val catchTimes = ArrayList<Long>()

    // estimasi waktu
    private val gaps = ArrayList<Double>()
    private var lastCatchAt = 0L

    // auto mancing (digerakkan oleh label tombol: Mancing / Lepas! / Angkat / Strike! / Tarik / Pegang)
    private var autoOn = false
    private var btnState = ""
    private var btnTapMode = false
    private var btnRaw = ""
    private var autoBlockUntil = 0L
    private var spamRunning = false

    // ikuti ikan (fase Tarik dengan bar naik/turun)
    private var btnText = ""
    private var btnHoriz = false
    private var followInvert = false
    private var fastRunning = false
    private var prevBc = -1f
    private var lastFish = -1f
    private var fishMiss = 0
    private var followDbg = ""
    private var lostFrames = 0
    private var lastDuty = -1f

    private var pityRaw = ""
    private var popupRaw = ""

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        prefs = getSharedPreferences("pity", MODE_PRIVATE)
        if (prefs.contains("sM")) {
            sM = prefs.getInt("sM", 0)
            sS = prefs.getInt("sS", 0)
        } else {
            // migrasi dari versi lama (satu hitungan gabungan)
            sM = prefs.getInt("cSince", 0)
            sS = sM
        }
        tM = prefs.getInt("tM", 0)
        tS = prefs.getInt("tS", 0)
        cTotal = prefs.getInt("cTotal", 0)
        max = prefs.getInt("max", 25)
        collapsed = prefs.getBoolean("collapsed", true)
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

    private val cMuted = Color.rgb(160, 172, 205)

    private fun pill(label: String, textColor: Int, fill: Int, onClick: () -> Unit): TextView {
        val t = TextView(this)
        t.text = label
        t.setTextColor(textColor)
        t.textSize = 9.5f
        t.typeface = Typeface.DEFAULT_BOLD
        t.gravity = Gravity.CENTER
        t.setPadding(dp(7f), dp(3f), dp(7f), dp(3f))
        val g = GradientDrawable()
        g.setColor(fill)
        g.cornerRadius = dp(12f).toFloat()
        t.background = g
        t.setOnClickListener { onClick() }
        return t
    }

    // Satu blok per kelas ikan: nama + angka besar, bar peluang, perkiraan sisa
    private inner class Block(name: String, accent: Int) {
        val root = LinearLayout(this@PityService)
        val tvNum = TextView(this@PityService)
        val tvEta = TextView(this@PityService)
        val more = LinearLayout(this@PityService)
        val fill = View(this@PityService)
        val rest = View(this@PityService)

        init {
            root.orientation = LinearLayout.VERTICAL
            root.setPadding(0, dp(3f), 0, 0)

            val row = LinearLayout(this@PityService)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            val tvName = TextView(this@PityService)
            tvName.text = name
            tvName.textSize = 9f
            tvName.setTextColor(accent)
            tvName.typeface = Typeface.DEFAULT_BOLD
            tvName.letterSpacing = 0.1f
            row.addView(tvName, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            tvNum.textSize = 17f
            tvNum.typeface = Typeface.DEFAULT_BOLD
            tvNum.setTextColor(Color.WHITE)
            row.addView(tvNum)
            root.addView(row)

            more.orientation = LinearLayout.VERTICAL
            val track = LinearLayout(this@PityService)
            track.orientation = LinearLayout.HORIZONTAL
            val tg = GradientDrawable()
            tg.setColor(Color.argb(60, 255, 255, 255))
            tg.cornerRadius = dp(3f).toFloat()
            track.background = tg
            val fg = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(Color.argb(160, Color.red(accent), Color.green(accent), Color.blue(accent)), accent))
            fg.cornerRadius = dp(3f).toFloat()
            fill.background = fg
            track.addView(fill, LinearLayout.LayoutParams(0, dp(4f), 0.01f))
            track.addView(rest, LinearLayout.LayoutParams(0, dp(4f), 0.99f))
            more.addView(track, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(4f)))
            tvEta.textSize = 8.5f
            tvEta.setTextColor(cMuted)
            tvEta.setPadding(0, dp(2f), 0, 0)
            more.addView(tvEta)
            root.addView(more)
        }

        fun setBar(f: Double) {
            val v = f.coerceIn(0.01, 1.0).toFloat()
            (fill.layoutParams as LinearLayout.LayoutParams).weight = v
            (rest.layoutParams as LinearLayout.LayoutParams).weight = 1f - v + 0.0001f
            fill.requestLayout()
        }
    }

    private fun buildOverlay() {
        val cyan = Color.rgb(92, 225, 230)
        val gold = Color.rgb(255, 200, 87)

        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.setPadding(dp(8f), dp(5f), dp(8f), dp(7f))
        val bg = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(Color.argb(235, 27, 35, 66), Color.argb(235, 13, 18, 36))
        )
        bg.cornerRadius = dp(12f).toFloat()
        bg.setStroke(dp(1f), Color.argb(110, 255, 200, 87))
        card.background = bg

        // header: judul (pegangan geser) + AUTO + lipat + tutup
        val header = LinearLayout(this)
        header.orientation = LinearLayout.HORIZONTAL
        header.gravity = Gravity.CENTER_VERTICAL
        val title = TextView(this)
        title.text = "🎣"
        title.textSize = 12f
        title.setTextColor(cyan)
        title.typeface = Typeface.DEFAULT_BOLD
        header.addView(title, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        tvAuto = pill("AUTO", Color.WHITE, Color.argb(70, 255, 255, 255)) { toggleAuto() }
        header.addView(tvAuto)
        header.addView(View(this), LinearLayout.LayoutParams(dp(4f), 1))
        tvToggle = pill(if (collapsed) "+" else "–", Color.WHITE, Color.argb(70, 255, 255, 255)) { toggleCollapse() }
        header.addView(tvToggle)
        header.addView(View(this), LinearLayout.LayoutParams(dp(4f), 1))
        header.addView(pill("✕", Color.WHITE, Color.argb(90, 220, 70, 70)) { stopSelf() })
        card.addView(header)

        tvStatus = TextView(this)
        tvStatus.textSize = 8.5f
        tvStatus.setTextColor(gold)
        tvStatus.maxLines = 2
        tvStatus.setPadding(0, dp(3f), 0, 0)
        tvStatus.visibility = View.GONE
        card.addView(tvStatus)

        blockM = Block("MYTHIC", Color.rgb(255, 120, 200))
        blockS = Block("SECRET", cyan)
        card.addView(blockM.root)
        card.addView(blockS.root)

        detail = LinearLayout(this)
        detail.orientation = LinearLayout.VERTICAL
        detail.setPadding(0, dp(6f), 0, 0)
        tvStat = TextView(this)
        tvStat.textSize = 9f
        tvStat.setTextColor(cMuted)
        detail.addView(tvStat)
        val legend = TextView(this)
        legend.text = "Angka besar = strike sejak terakhir dapat. \"rata-rata ±N lagi\" cuma perkiraan, bukan hitung mundur: peluang tiap strike selalu sama."
        legend.textSize = 8f
        legend.setTextColor(Color.rgb(120, 130, 160))
        legend.setPadding(0, dp(2f), 0, 0)
        detail.addView(legend)
        tvDebug = TextView(this)
        tvDebug.textSize = 7.5f
        tvDebug.setTextColor(Color.rgb(100, 110, 140))
        tvDebug.setPadding(0, dp(2f), 0, 0)
        detail.addView(tvDebug)

        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.setPadding(0, dp(6f), 0, 0)
        row.addView(pill("+1", Color.WHITE, Color.argb(90, 92, 225, 230)) { manual(1) })
        row.addView(View(this), LinearLayout.LayoutParams(dp(4f), 1))
        row.addView(pill("−1", Color.WHITE, Color.argb(70, 255, 255, 255)) { manual(-1) })
        row.addView(View(this), LinearLayout.LayoutParams(dp(4f), 1))
        row.addView(pill("M0", Color.rgb(255, 120, 200), Color.argb(50, 255, 120, 200)) { resetM() })
        row.addView(View(this), LinearLayout.LayoutParams(dp(4f), 1))
        row.addView(pill("S0", cyan, Color.argb(50, 92, 225, 230)) { resetS() })
        detail.addView(row)
        val row2 = LinearLayout(this)
        row2.orientation = LinearLayout.HORIZONTAL
        row2.setPadding(0, dp(4f), 0, 0)
        row2.addView(pill("JUAL IKAN", gold, Color.argb(60, 255, 200, 87)) { startSell(true) })
        detail.addView(row2)
        card.addView(detail)
        applyCollapse()

        // lebar dikunci supaya overlay tetap kecil
        val lp = WindowManager.LayoutParams(
            dp(128f),
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.TOP or Gravity.START
        lp.x = dp(12f)
        lp.y = dp(60f)

        var sx = 0
        var sy = 0
        var tx = 0f
        var ty = 0f
        title.setOnTouchListener { _, e ->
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

        wm.addView(card, lp)
        overlay = card
        updateAutoPill()
    }

    private fun applyCollapse() {
        val v = if (collapsed) View.GONE else View.VISIBLE
        blockM.more.visibility = v
        blockS.more.visibility = v
        detail.visibility = v
        tvToggle.text = if (collapsed) "+" else "–"
    }

    private fun toggleCollapse() {
        collapsed = !collapsed
        applyCollapse()
        prefs.edit().putBoolean("collapsed", collapsed).apply()
    }

    // ---------- Perkiraan peluang ----------

    // Peluang per strike. Tebakan awal (1 in X dari pengaturan) bobotnya setara 3 kejadian,
    // jadi 1-2 kejadian beruntung di awal tidak langsung bikin angkanya meleset jauh.
    private fun rate(cnt: Int, key: String, def: Int): Double {
        val x = prefs.getInt(key, def).coerceIn(2, 1000000)
        val a = 3.0
        return ((cnt + a) / (cTotal + a * x)).coerceIn(0.00001, 0.9)
    }

    private fun chance(p: Double, n: Int): Double = 1.0 - Math.pow(1.0 - p, n.toDouble())

    private fun fmtN(n: Int): String = when {
        n >= 10000 -> "${n / 1000}rb"
        n >= 1000 -> String.format(java.util.Locale.US, "%.1frb", n / 1000.0)
        else -> "$n"
    }

    private fun fmtTime(sec: Double): String {
        val m = (sec / 60.0).toInt()
        return when {
            m < 1 -> "<1 mnt"
            m < 60 -> "$m mnt"
            else -> "${m / 60} j ${m % 60} mnt"
        }
    }

    private fun fillBlock(b: Block, since: Int, p: Double, g: Double) {
        b.tvNum.text = "$since"
        b.setBar(chance(p, since))
        val left = Math.round(1.0 / p).toInt()
        var s = "rata-rata ±${fmtN(left)} strike lagi"
        if (g > 0.0) s += " · ≈${fmtTime(left * g)}"
        b.tvEta.text = s
    }

    private fun refreshUi() {
        val g = if (gaps.size >= 2) gaps.average() else 0.0
        fillBlock(blockM, sM, rate(tM, "oddsM", 400), g)
        fillBlock(blockS, sS, rate(tS, "oddsS", 2000), g)
        val near = cur >= 0 && max - cur in 0..3
        val pity = if (cur < 0) "membaca…" else "$cur/$max"
        tvStat.setTextColor(if (near) Color.rgb(255, 200, 60) else cMuted)
        tvStat.text = "Pity $pity · Terakhir: $lastRarity\nTotal $cTotal · ≈${perHour()}/jam\nMythic ${tM}x · Secret ${tS}x"
    }

    private fun updateDebug() {
        tvDebug.text = "OCR: $pityRaw | P: $popupRaw | B: $btnRaw ($btnState)\nF: $followDbg"
    }

    private fun save() {
        prefs.edit()
            .putInt("sM", sM).putInt("sS", sS)
            .putInt("tM", tM).putInt("tS", tS)
            .putInt("cTotal", cTotal)
            .putInt("max", max)
            .apply()
    }

    @Suppress("DEPRECATION")
    private fun buzz(ms: Long) {
        val v = getSystemService(VIBRATOR_SERVICE) as Vibrator
        v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    // ---------- Auto mancing ----------

    private fun updateAutoPill() {
        val g = GradientDrawable()
        g.cornerRadius = dp(14f).toFloat()
        g.setColor(if (autoOn) Color.rgb(46, 160, 90) else Color.argb(70, 255, 255, 255))
        tvAuto.background = g
        tvStatus.visibility = if (autoOn) View.VISIBLE else View.GONE
        if (!autoOn) tvStatus.text = ""
    }

    private fun setStatus(t: String) {
        if (autoOn || sellState != 0) {
            tvStatus.visibility = View.VISIBLE
            tvStatus.text = t
        }
    }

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
            autoStartAt = SystemClock.elapsedRealtime()
            lastProgress = autoStartAt
            stuckLevel = 0
            if (prefs.getBoolean("dim", false)) dimOn()
            if (!fastRunning) {
                fastRunning = true
                prevBc = -1f
                lastFish = -1f
                fishMiss = 0
                handler.post(fastRun)
            }
        } else {
            autoOn = false
            dimOff()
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

    // ---------- Ikuti ikan ----------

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
        svc.tap(sal[0] * capScale, sal[1] * capScale, 60L)
        autoBlockUntil = now + 500L
        followDbg = "Strike! ketuk lingkaran"
        setStatus(followDbg)
    }

    // Satu langkah kontrol (~tiap 100 ms): tahan tombol sebagian waktu (PWM) supaya kotak ngikutin ikan
    private fun followStep() {
        if (sellState != 0) {
            markProgress()
            sellStep()
            return
        }
        if (!autoOn) return
        fastN++
        watchdog()
        checkLimits()
        val img = reader?.acquireLatestImage() ?: return
        var res: FloatArray? = null
        var sal: FloatArray? = null
        var green = false
        try {
            green = isTarikGreen(img)
            if (green && !btnTapMode && !btnHoriz) res = analyze(img)
            else if (!green && fastN % 2 == 0) sal = findSalmon(img)
        } finally {
            img.close()
        }
        if (green) markProgress()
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
            if (destroyed || (!autoOn && sellState == 0)) {
                fastRunning = false
                return
            }
            try {
                followStep()
            } catch (e: Throwable) {
                followDbg = "err " + e.javaClass.simpleName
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

    private fun parseBtn(raw: String) {
        val t = raw.lowercase().replace('\n', ' ')
        btnText = t
        btnRaw = t.take(30)
        val st = when {
            has(t, "strike") -> "strike"
            t.contains("di mana") || has(t, "lanjut") || has(t, "menutup") || t.contains("untuk menu") -> "reveal"
            has(t, "tarik") -> "tarik"
            has(t, "angkat") -> "angkat"
            has(t, "pegang") -> "pegang"
            has(t, "lepas") -> "lepas"
            has(t, "mancing", 2) -> "mancing"
            else -> ""
        }
        btnState = st
        if (st != "" && st != lastStateSeen) {
            lastStateSeen = st
            markProgress()
        }
        btnTapMode = st == "tarik" && has(t, "cepat")
        btnHoriz = has(t, "kanan") || has(t, "kiri")
        followInvert = has(t, "turun")
        updateDebug()
        val bagFull = has(t, "tas penuh") || has(t, "lapak alex") || has(t, "jual ikan di")
        if (autoOn && bagFull && sellState == 0 && prefs.getBoolean("sellOn", false) &&
            SystemClock.elapsedRealtime() >= sellCool
        ) startSell(false)
        if (autoOn) autoStep(st)
    }

    private fun autoStep(st: String) {
        if (sellState != 0) return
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
                val (w, h) = realSize()
                svc.tap(w * 0.5f, h * 0.5f, 60L)
                autoBlockUntil = now + 1500L
                setStatus("Lanjut dari layar hasil")
            }
        }
    }

    // ---------- Anti-macet, batas, notifikasi ----------

    private fun markProgress() {
        lastProgress = SystemClock.elapsedRealtime()
        stuckLevel = 0
    }

    // Kalau 1 menit tidak ada kemajuan: ketuk tengah, lalu coba tutup jendela (✕), lalu kabari
    private fun watchdog() {
        if (!autoOn || sellState != 0) return
        val svc = AutoTapService.instance ?: return
        val now = SystemClock.elapsedRealtime()
        val idle = now - lastProgress
        val (w, h) = realSize()
        if (idle > 60000L && stuckLevel == 0) {
            stuckLevel = 1
            svc.tap(w * 0.5f, h * 0.5f, 60L)
            setStatus("Macet 1 menit: ketuk layar")
        } else if (idle > 90000L && stuckLevel == 1) {
            stuckLevel = 2
            var pos: FloatArray? = null
            val img = reader?.acquireLatestImage()
            if (img != null) {
                try {
                    pos = findRedX(img)
                } finally {
                    img.close()
                }
            }
            val p = pos
            svc.tap(if (p != null) p[0] else w * 0.965f, if (p != null) p[1] else h * 0.07f, 60L)
            setStatus("Macet: coba tutup jendela")
        } else if (idle > 120000L && stuckLevel == 2) {
            stuckLevel = 3
            if (now - lastStuckAlert > 300000L || lastStuckAlert == 0L) {
                lastStuckAlert = now
                alert("AUTO macet", "Tidak ada kemajuan lebih dari 2 menit. Cek HP-mu.", true)
            }
        }
    }

    private fun checkLimits() {
        val now = SystemClock.elapsedRealtime()
        if (now - lastLimitCheck < 30000L) return
        lastLimitCheck = now
        val bi = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        if (bi != null) {
            val lv = bi.getIntExtra("level", -1)
            val sc = bi.getIntExtra("scale", 100)
            val plugged = bi.getIntExtra("plugged", 0) != 0
            val pct = if (lv >= 0 && sc > 0) lv * 100 / sc else -1
            val minBat = prefs.getInt("batMin", 20)
            if (minBat > 0 && !plugged && pct in 0..minBat) {
                stopAuto("baterai tinggal $pct%")
                return
            }
        }
        val maxMin = prefs.getInt("autoMax", 0)
        if (maxMin > 0 && now - autoStartAt > maxMin * 60000L) stopAuto("batas waktu $maxMin menit")
    }

    private fun stopAuto(reason: String) {
        autoOn = false
        dimOff()
        updateAutoPill()
        alert("AUTO berhenti", reason, true)
    }

    private fun alert(title: String, text: String, tele: Boolean) {
        try {
            val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            val ch = NotificationChannel("alert", "Peringatan Pelacak", NotificationManager.IMPORTANCE_HIGH)
            nm.createNotificationChannel(ch)
            val n = Notification.Builder(this, "alert")
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(title)
                .setContentText(text)
                .setAutoCancel(true)
                .build()
            nm.notify((System.currentTimeMillis() % 100000).toInt() + 10, n)
        } catch (e: Throwable) { }
        try { buzz(900) } catch (e: Throwable) { }
        if (tele) Notifier.telegram(this, "🎣 $title: $text")
    }

    // Layar digelapkan selama AUTO (butuh izin ubah kecerahan)
    private fun dimOn() {
        try {
            if (!Settings.System.canWrite(this)) {
                Toast.makeText(this, "Izin ubah kecerahan belum diberikan (lihat halaman utama)", Toast.LENGTH_LONG).show()
                return
            }
            if (dimmed) return
            oldBright = Settings.System.getInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)
            oldBrightMode = Settings.System.getInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, 0)
            Settings.System.putInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, 0)
            Settings.System.putInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, 3)
            dimmed = true
        } catch (e: Throwable) { }
    }

    private fun dimOff() {
        if (!dimmed) return
        try {
            if (oldBrightMode >= 0) Settings.System.putInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, oldBrightMode)
            if (oldBright >= 0) Settings.System.putInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, oldBright)
        } catch (e: Throwable) { }
        dimmed = false
    }

    // Statistik sesi (dibaca halaman utama)
    private fun recordStats(rk: String, gap: Int, top: Boolean) {
        val nowMs = System.currentTimeMillis()
        val map = LinkedHashMap<String, Int>()
        prefs.getString("stRar", "")!!.split(",").forEach { e ->
            val p = e.split(":")
            if (p.size == 2) map[p[0]] = p[1].toIntOrNull() ?: 0
        }
        map[rk] = (map[rk] ?: 0) + 1
        catchTimes.add(nowMs)
        while (catchTimes.size > 300) catchTimes.removeAt(0)
        val ed = prefs.edit()
            .putString("stRar", map.entries.joinToString(",") { it.key + ":" + it.value })
            .putString("stTimes", catchTimes.joinToString(","))
        if (prefs.getLong("stStart", 0L) == 0L) ed.putLong("stStart", nowMs)
        if (top) {
            val fmt = java.text.SimpleDateFormat("dd/MM HH:mm", java.util.Locale.US)
            val item = fmt.format(java.util.Date(nowMs)) + "|" + rk + "|" + gap
            val old = prefs.getString("stHist", "")!!.split(";").filter { it.isNotBlank() }
            ed.putString("stHist", (old + item).takeLast(30).joinToString(";"))
        }
        ed.apply()
    }

    private fun perHour(): Int {
        val cut = System.currentTimeMillis() - 3600000L
        return catchTimes.count { it >= cut }
    }

    // ---------- Auto jual ikan ----------

    private fun startSell(manual: Boolean) {
        if (AutoTapService.instance == null) {
            Toast.makeText(this, "Aktifkan layanan Aksesibilitas dulu", Toast.LENGTH_SHORT).show()
            return
        }
        if (sellState != 0) return
        sellState = 1
        sellT0 = SystemClock.elapsedRealtime()
        walkNext = 0L
        sellShopTaps = 0
        sellUnknown = 0
        sellGain = 0
        if (!fastRunning) {
            fastRunning = true
            prevBc = -1f
            handler.post(fastRun)
        }
        setStatus(if (manual) "Jual ikan: jalan ke lapak" else "Tas penuh: jalan ke lapak")
    }

    private fun walk(svc: AutoTapService, reverse: Boolean, dur: Long) {
        val (w, h) = realSize()
        val d = dirV[prefs.getInt("sellDir", 1).coerceIn(0, 7)]
        val sgn = if (reverse) -1f else 1f
        val amp = w * 0.04f
        svc.tap(w * 0.157f + sgn * d[0] * amp, h * 0.75f + sgn * d[1] * amp, dur)
    }

    // Tombol aksi berwarna emas = "Belanja" (dekat lapak)
    private fun isBelanja(img: android.media.Image): Boolean {
        val w = img.width
        val h = img.height
        val plane = img.planes[0]
        val buf = plane.buffer
        val rs = plane.rowStride
        val ps = plane.pixelStride
        val cx = w * 0.911f
        val cy = h * 0.84f
        val rad = w * 0.045f
        val offs = arrayOf(
            floatArrayOf(-0.5f, -0.55f), floatArrayOf(0.5f, -0.55f),
            floatArrayOf(-0.62f, 0f), floatArrayOf(0.62f, 0f)
        )
        var hits = 0
        for (o in offs) {
            val x = (cx + o[0] * rad).toInt().coerceIn(0, w - 1)
            val y = (cy + o[1] * rad).toInt().coerceIn(0, h - 1)
            val idx = y * rs + x * ps
            val pr = buf.get(idx).toInt() and 0xFF
            val pg = buf.get(idx + 1).toInt() and 0xFF
            val pb = buf.get(idx + 2).toInt() and 0xFF
            if (pr >= 235 && pg in 185..232 && pb in 70..160) hits++
        }
        return hits >= 3
    }

    // Tombol tutup merah di pojok kanan atas jendela toko. Hasil: [x, y] piksel layar asli, atau null.
    private fun findRedX(img: android.media.Image): FloatArray? {
        val w = img.width
        val h = img.height
        val plane = img.planes[0]
        val buf = plane.buffer
        val rs = plane.rowStride
        val ps = plane.pixelStride
        val s = 3
        var sx = 0L
        var sy = 0L
        var n = 0
        var y = 0
        while (y < (h * 0.16f).toInt()) {
            var x = (w * 0.85f).toInt()
            while (x < w) {
                val idx = y * rs + x * ps
                val pr = buf.get(idx).toInt() and 0xFF
                val pg = buf.get(idx + 1).toInt() and 0xFF
                val pb = buf.get(idx + 2).toInt() and 0xFF
                if (pr > 190 && pg < 95 && pb < 95 && pr - pg > 100) {
                    sx += x
                    sy += y
                    n++
                }
                x += s
            }
            y += s
        }
        if (n < 15) return null
        return floatArrayOf(sx.toFloat() / n * capScale, sy.toFloat() / n * capScale)
    }

    private fun grabFrame(): Bitmap? {
        val img = reader?.acquireLatestImage() ?: return null
        try {
            val p = img.planes[0]
            val rowPixels = p.rowStride / p.pixelStride
            val bmp = Bitmap.createBitmap(rowPixels, img.height, Bitmap.Config.ARGB_8888)
            bmp.copyPixelsFromBuffer(p.buffer)
            if (rowPixels == img.width) return bmp
            val c = Bitmap.createBitmap(bmp, 0, 0, img.width, img.height)
            bmp.recycle()
            return c
        } finally {
            img.close()
        }
    }

    private fun abortSell(reason: String) {
        val now = SystemClock.elapsedRealtime()
        sellCool = now + 120000L
        setStatus("Jual batal: $reason")
        when (sellState) {
            1 -> {
                walkMs = now - sellT0
                sellState = 6
                backT0 = 0L
                sellNext = now + 200L
            }
            3 -> {
                sellState = 5
                sellNext = now + 200L
            }
            else -> sellState = 0
        }
    }

    private fun finishSell() {
        sellState = 0
        sellCool = SystemClock.elapsedRealtime() + 45000L
        markProgress()
        if (sellGain > 0) {
            prefs.edit().putLong("stDia", prefs.getLong("stDia", 0L) + sellGain).apply()
            Notifier.telegram(this, "🎣 Jual ikan selesai: +$sellGain diamond")
            sellGain = 0
        }
        if (autoOn) setStatus("Jual selesai, lanjut mancing") else tvStatus.visibility = View.GONE
    }

    private fun sellStep() {
        val svc = AutoTapService.instance
        if (svc == null) {
            sellState = 0
            return
        }
        val now = SystemClock.elapsedRealtime()
        when (sellState) {
            1 -> {
                if (now - sellT0 > 20000L) {
                    abortSell("lapak tidak ketemu")
                    return
                }
                if (now < walkNext) return
                var shop = false
                val img = reader?.acquireLatestImage()
                if (img != null) {
                    try {
                        shop = isBelanja(img)
                    } finally {
                        img.close()
                    }
                }
                if (shop) {
                    walkMs = now - sellT0
                    sellState = 2
                    sellNext = now + 500L
                    setStatus("Jual ikan: sampai lapak")
                    return
                }
                walk(svc, false, 350L)
                walkNext = now + 300L
                setStatus("Jual ikan: jalan ${(now - sellT0) / 1000}d")
            }
            2 -> {
                if (now < sellNext) return
                val (x, y) = tapPoint()
                svc.tap(x, y, 80L)
                sellState = 3
                sellNext = now + 1800L
                setStatus("Jual ikan: buka toko")
            }
            3 -> {
                if (now < sellNext || sellOcrBusy) return
                if (now - sellT0 > 80000L) {
                    abortSell("toko macet")
                    return
                }
                requestSellOcr()
            }
            5 -> {
                if (now < sellNext) return
                var pos: FloatArray? = null
                val img = reader?.acquireLatestImage()
                if (img != null) {
                    try {
                        pos = findRedX(img)
                    } finally {
                        img.close()
                    }
                }
                val (w, h) = realSize()
                val p = pos
                val x = if (p != null) p[0] else w * 0.965f
                val y = if (p != null) p[1] else h * 0.07f
                svc.tap(x, y, 80L)
                sellState = 6
                backT0 = 0L
                sellNext = now + 1200L
                setStatus("Jual ikan: tutup toko")
            }
            6 -> {
                if (now < sellNext) return
                if (backT0 == 0L) backT0 = now
                if (now - backT0 >= walkMs || now - backT0 > 20000L) {
                    finishSell()
                    return
                }
                if (now < walkNext) return
                walk(svc, true, 350L)
                walkNext = now + 300L
                setStatus("Jual ikan: balik ${(now - backT0) / 1000}d")
            }
        }
    }

    private fun requestSellOcr() {
        val bmp = grabFrame() ?: return
        sellOcrBusy = true
        recognizer.process(InputImage.fromBitmap(bmp, 0))
            .addOnSuccessListener { onSellText(it) }
            .addOnCompleteListener {
                sellOcrBusy = false
                sellNext = SystemClock.elapsedRealtime() + 700L
                bmp.recycle()
            }
    }

    private fun onSellText(text: Text) {
        if (sellState != 3) return
        val svc = AutoTapService.instance ?: return
        val now = SystemClock.elapsedRealtime()
        val lines = ArrayList<Triple<String, Float, Float>>()
        for (b in text.textBlocks) {
            for (l in b.lines) {
                val r = l.boundingBox ?: continue
                lines.add(Triple(l.text.lowercase(), r.exactCenterX() * capScale, r.exactCenterY() * capScale))
            }
        }
        val all = lines.joinToString(" ") { it.first }
        val (w, _) = realSize()

        // dialog "Jual ikan berharga juga?"
        if (has(all, "berharga juga", 2)) {
            val want = if (prefs.getBoolean("sellKeep", true)) "simpan yang" else "jual semua"
            val pick = lines.filter { has(it.first, want, 1) }.minByOrNull { Math.abs(it.second - w / 2f) }
            if (pick != null) {
                val gainStr = Regex("[0-9][0-9.,]*").findAll(pick.first).lastOrNull()?.value
                val gain = gainStr?.replace(".", "")?.replace(",", "")?.toIntOrNull()
                if (gain != null) sellGain += gain
                svc.tap(pick.second, pick.third, 80L)
                sellNext = now + 1800L
                setStatus("Jual ikan: konfirmasi")
            } else {
                sellUnknown++
            }
            return
        }
        // jendela toko
        if (has(all, "jual ikan", 1) || has(all, "limit harian", 2)) {
            val pick = lines.filter { has(it.first, "jual semua", 1) && it.second > w * 0.6f }.maxByOrNull { it.third }
            if (pick == null) {
                sellUnknown++
                if (sellUnknown >= 6) {
                    sellState = 5
                    sellNext = now + 300L
                }
                return
            }
            val numStr = Regex("[0-9][0-9.,]*").findAll(pick.first).lastOrNull()?.value
            val num = numStr?.replace(".", "")?.replace(",", "")?.toIntOrNull()
            if ((num != null && num == 0 && sellShopTaps >= 1) || sellShopTaps >= 3) {
                sellState = 5
                sellNext = now + 400L
                setStatus("Jual ikan: selesai jual")
                return
            }
            svc.tap(pick.second, pick.third, 80L)
            sellShopTaps++
            sellNext = now + 1800L
            setStatus("Jual ikan: Jual semua")
            return
        }
        sellUnknown++
        if (sellUnknown >= 6) {
            sellState = 5
            sellNext = now + 300L
        }
    }

    // ---------- Logika hitungan ----------

    private fun manual(d: Int) {
        sM = (sM + d).coerceAtLeast(0)
        sS = (sS + d).coerceAtLeast(0)
        if (d > 0) cTotal += d
        save()
        refreshUi()
    }

    private fun resetM() {
        sM = 0
        save()
        refreshUi()
    }

    private fun resetS() {
        sS = 0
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

        sM++
        sS++
        cTotal++
        lastRarity = r.replaceFirstChar { it.uppercase() }
        val isM = r.startsWith("myth") || r.startsWith("mitos") || r.startsWith("mitik")
        val isS = r.startsWith("secr") || r.startsWith("rahas")
        val isD = r.startsWith("divin")
        val rk = when {
            isM -> "mythic"
            isS -> "secret"
            else -> r
        }
        val gap = if (isM) sM else if (isS) sS else 0
        if (isM) {
            tM++
            sM = 0
            buzz(600)
        }
        if (isS) {
            tS++
            sS = 0
            buzz(900)
        }
        val top = isM || isS || isD
        recordStats(rk, gap, top)
        markProgress()
        if (top) {
            val label = rk.replaceFirstChar { it.uppercase() }
            alert("$label didapat!", "Setelah $gap strike (total $cTotal, Mythic ${tM}x, Secret ${tS}x)", true)
            if (autoOn && prefs.getBoolean("stopTop", false)) {
                autoOn = false
                dimOff()
                updateAutoPill()
                setStatus("AUTO berhenti: dapat $label")
            }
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
        // tangkap di 75% ukuran layar: jauh lebih ringan, semua deteksi memakai persen/rasio
        val cw = ((w * 0.75f).toInt() / 2) * 2
        val ch = ((h * 0.75f).toInt() / 2) * 2
        val r = ImageReader.newInstance(cw, ch, PixelFormat.RGBA_8888, 2)
        val dpi = resources.displayMetrics.densityDpi
        val existing = vd
        if (existing == null) {
            vd = projection!!.createVirtualDisplay(
                "pity", cw, ch, dpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, r.surface, null, null
            )
        } else {
            existing.resize(cw, ch, dpi)
            existing.surface = r.surface
        }
        reader = r
        capW = w
        capH = h
        capScale = w.toFloat() / cw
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

    private fun runOcr(bmp: Bitmap, kind: Int) {
        recognizer.process(InputImage.fromBitmap(bmp, 0))
            .addOnSuccessListener {
                when (kind) {
                    0 -> parse(it.text)
                    1 -> parsePopup(it.text)
                    else -> parseBtn(it.text)
                }
            }
            .addOnFailureListener { tvDebug.text = "OCR gagal" }
            .addOnCompleteListener {
                pending--
                bmp.recycle()
            }
    }

    private fun capture() {
        if (pending > 0) return
        if (sellState != 0) return
        val (w, h) = realSize()
        if (w != capW || h != capH) rebuild(w, h)
        val img = reader?.acquireLatestImage() ?: return
        tickN++

        var pityBmp: Bitmap? = null
        var popupBmp: Bitmap? = null
        var btnBmp: Bitmap? = null
        try {
            val green = isTarikGreen(img)
            // OCR dijarangkan: lebih ringan untuk HP
            val doPity = !green && tickN % 4 == 0
            val doPopup = !green && tickN % 3 == 0
            val doBtn = if (green) tickN % 4 == 0 else (autoOn || tickN % 2 == 0)
            if (doPity || doPopup || doBtn) {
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
                if (doPity) {
                    pityBmp = region(
                        full, iw, ih,
                        prefs.getFloat("pl", 90f), prefs.getFloat("pt", 84f),
                        prefs.getFloat("pr", 95.5f), prefs.getFloat("pb", 92.5f), 4
                    )
                }
                // badge rarity di popup hasil tangkapan: "Rare · 1 in 30"
                if (doPopup) popupBmp = region(full, iw, ih, 40f, 13f, 60f, 25f, 3)
                // pojok kanan bawah: label tombol aksi + teks "Tap untuk menutup" / "Tas penuh"
                if (doBtn) btnBmp = region(full, iw, ih, 38f, 60f, 100f, 100f, 1)
            }
        } finally {
            img.close()
        }

        var n = 0
        if (pityBmp != null) n++
        if (popupBmp != null) n++
        if (btnBmp != null) n++
        if (n == 0) return
        pending = n
        if (pityBmp != null) runOcr(pityBmp, 0)
        if (popupBmp != null) runOcr(popupBmp, 1)
        if (btnBmp != null) runOcr(btnBmp, 2)
    }

    override fun onDestroy() {
        destroyed = true
        autoOn = false
        dimOff()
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
