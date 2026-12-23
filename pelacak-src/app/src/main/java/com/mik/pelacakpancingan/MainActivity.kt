package com.mik.pelacakpancingan

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private val reqCapture = 100
    private var notifAsked = false
    private val handler = Handler(Looper.getMainLooper())

    private lateinit var etHold: EditText
    private lateinit var etAx: EditText
    private lateinit var etAy: EditText
    private lateinit var tvSvc: TextView
    private lateinit var tvSvcDot: View
    private lateinit var tvTotal: TextView
    private lateinit var tvHour: TextView
    private lateinit var tvHist: TextView
    private lateinit var tvDiag: TextView
    private val chipCount = HashMap<String, TextView>()
    private val logLines = ArrayList<TextView>()

    private val cBg1 = Color.rgb(9, 12, 28)
    private val cBg2 = Color.rgb(22, 30, 62)
    private val cCard = Color.rgb(24, 32, 62)
    private val cStroke = Color.rgb(48, 60, 104)
    private val cGold = Color.rgb(255, 200, 87)
    private val cCyan = Color.rgb(92, 225, 230)
    private val cMuted = Color.rgb(160, 172, 205)

    private val rarities = arrayOf(
        arrayOf("common", "Common"), arrayOf("uncommon", "Uncommon"), arrayOf("rare", "Rare"), arrayOf("epic", "Epic"),
        arrayOf("legendary", "Legendary"), arrayOf("mythic", "Mythic"), arrayOf("secret", "Secret"), arrayOf("divine", "Divine")
    )
    private val rarColor = hashMapOf(
        "common" to Color.rgb(160, 172, 190), "uncommon" to Color.rgb(110, 200, 120),
        "rare" to Color.rgb(80, 150, 255), "epic" to Color.rgb(170, 110, 255),
        "legendary" to Color.rgb(255, 170, 60), "mythic" to Color.rgb(255, 110, 190),
        "secret" to Color.rgb(92, 225, 230), "divine" to Color.rgb(255, 215, 100)
    )

    private fun dp(v: Float): Int = (v * resources.displayMetrics.density).toInt()

    private fun rounded(color: Int, radius: Float, stroke: Int? = null): GradientDrawable {
        val g = GradientDrawable()
        g.setColor(color)
        g.cornerRadius = dp(radius).toFloat()
        if (stroke != null) g.setStroke(dp(1f), stroke)
        return g
    }

    private fun text(s: String, size: Float, color: Int, bold: Boolean = false): TextView {
        val t = TextView(this)
        t.text = s
        t.textSize = size
        t.setTextColor(color)
        if (bold) t.typeface = Typeface.DEFAULT_BOLD
        return t
    }

    private fun card(): LinearLayout {
        val c = LinearLayout(this)
        c.orientation = LinearLayout.VERTICAL
        c.setPadding(dp(16f), dp(14f), dp(16f), dp(14f))
        c.background = rounded(cCard, 18f, cStroke)
        return c
    }

    private fun gap(parent: LinearLayout, h: Float) {
        parent.addView(View(this), LinearLayout.LayoutParams(1, dp(h)))
    }

    private fun input(value: String, decimal: Boolean): EditText {
        val et = EditText(this)
        et.setText(value)
        et.setTextColor(Color.WHITE)
        et.textSize = 15f
        et.setSingleLine(true)
        et.inputType = InputType.TYPE_CLASS_NUMBER or (if (decimal) InputType.TYPE_NUMBER_FLAG_DECIMAL else 0)
        et.setPadding(dp(12f), dp(8f), dp(12f), dp(8f))
        et.background = rounded(Color.rgb(12, 16, 36), 10f, cStroke)
        return et
    }

    private fun bigButton(label: String, textColor: Int, fill: Int, stroke: Int?, onClick: () -> Unit): TextView {
        val b = text(label, 15f, textColor, true)
        b.gravity = Gravity.CENTER
        b.setPadding(0, dp(14f), 0, dp(14f))
        b.background = rounded(fill, 26f, stroke)
        b.setOnClickListener { onClick() }
        return b
    }

    private fun chip(key: String, name: String): LinearLayout {
        val col = rarColor[key] ?: Color.WHITE
        val c = LinearLayout(this)
        c.orientation = LinearLayout.VERTICAL
        c.gravity = Gravity.CENTER
        c.setPadding(dp(4f), dp(10f), dp(4f), dp(10f))
        c.background = rounded(Color.argb(38, Color.red(col), Color.green(col), Color.blue(col)), 14f, Color.argb(140, Color.red(col), Color.green(col), Color.blue(col)))
        val n = text("0", 20f, Color.WHITE, true)
        n.gravity = Gravity.CENTER
        chipCount[key] = n
        c.addView(n)
        val l = text(name, 10f, col, true)
        l.gravity = Gravity.CENTER
        c.addView(l)
        return c
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CrashLog.install(this)
        val prefs = getSharedPreferences("pity", MODE_PRIVATE)
        window.statusBarColor = cBg1
        window.navigationBarColor = cBg2

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setPadding(dp(18f), dp(28f), dp(18f), dp(28f))

        // header
        val head = LinearLayout(this)
        head.orientation = LinearLayout.HORIZONTAL
        head.gravity = Gravity.CENTER_VERTICAL
        val logo = ImageView(this)
        logo.setImageResource(R.drawable.ic_logo)
        logo.setPadding(dp(4f), dp(4f), dp(4f), dp(4f))
        logo.background = rounded(Color.rgb(27, 39, 80), 20f, cStroke)
        head.addView(logo, LinearLayout.LayoutParams(dp(64f), dp(64f)))
        val titles = LinearLayout(this)
        titles.orientation = LinearLayout.VERTICAL
        titles.setPadding(dp(14f), 0, 0, 0)
        titles.addView(text("Pelacak Pancingan", 22f, Color.WHITE, true))
        titles.addView(text("Auto mancing dan hitung ikan", 12.5f, cMuted))
        head.addView(titles)
        root.addView(head)
        gap(root, 18f)

        // status layanan
        val svc = card()
        val sr = LinearLayout(this)
        sr.orientation = LinearLayout.HORIZONTAL
        sr.gravity = Gravity.CENTER_VERTICAL
        tvSvcDot = View(this)
        sr.addView(tvSvcDot, LinearLayout.LayoutParams(dp(10f), dp(10f)))
        val st = LinearLayout(this)
        st.orientation = LinearLayout.VERTICAL
        st.setPadding(dp(12f), 0, 0, 0)
        st.addView(text("Layanan Auto (Aksesibilitas)", 13f, Color.WHITE, true))
        tvSvc = text("", 12f, cMuted)
        st.addView(tvSvc)
        sr.addView(st, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        svc.addView(sr)
        gap(svc, 10f)
        val openAcc = text("Buka pengaturan Aksesibilitas  ›", 12.5f, cCyan, true)
        openAcc.setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        svc.addView(openAcc)
        root.addView(svc)
        gap(root, 14f)

        root.addView(bigButton("▶  Mulai", Color.rgb(30, 24, 8), cGold, null) { begin() })
        gap(root, 10f)
        root.addView(bigButton("■  Berhenti", Color.WHITE, Color.TRANSPARENT, Color.argb(120, 255, 255, 255)) {
            stopService(Intent(this, PityService::class.java))
        })
        gap(root, 14f)

        // hasil tangkapan
        val res = card()
        res.addView(text("Hasil Tangkapan", 13f, cGold, true))
        tvTotal = text("0 ikan", 30f, Color.WHITE, true)
        tvTotal.setPadding(0, dp(4f), 0, 0)
        res.addView(tvTotal)
        tvHour = text("", 12f, cMuted)
        tvHour.setPadding(0, 0, 0, dp(12f))
        res.addView(tvHour)
        for (rowIdx in 0..1) {
            val r = LinearLayout(this)
            r.orientation = LinearLayout.HORIZONTAL
            for (c in 0..3) {
                val rr = rarities[rowIdx * 4 + c]
                val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                lp.setMargins(if (c == 0) 0 else dp(6f), 0, 0, 0)
                r.addView(chip(rr[0], rr[1]), lp)
            }
            res.addView(r)
            gap(res, 8f)
        }
        res.addView(text("Tangkapan terbaru", 12.5f, cCyan, true))
        val logList = LinearLayout(this)
        logList.orientation = LinearLayout.VERTICAL
        logList.setPadding(0, dp(4f), 0, dp(8f))
        for (i in 0 until 12) {
            val tv = text("", 12.5f, cMuted)
            tv.setPadding(0, dp(1f), 0, dp(1f))
            logLines.add(tv)
            logList.addView(tv)
        }
        res.addView(logList)
        tvHist = text("", 12f, cMuted)
        tvHist.setPadding(0, dp(4f), 0, dp(10f))
        res.addView(tvHist)
        val reset = text("Reset hitungan", 12.5f, Color.rgb(255, 130, 130), true)
        reset.setOnClickListener { confirmReset() }
        res.addView(reset)
        root.addView(res)
        gap(root, 14f)

        // pengaturan lanjutan (dilipat)
        val set = card()
        val setHead = text("Pengaturan lanjutan  ▾", 13f, cCyan, true)
        set.addView(setHead)
        val body = LinearLayout(this)
        body.orientation = LinearLayout.VERTICAL
        body.visibility = View.GONE
        gap(body, 10f)
        body.addView(text("Kalau lemparan atau ketukan meleset, ubah di sini.", 12f, cMuted))
        gap(body, 8f)
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        val labels = arrayOf("Tahan lempar (ms)", "Tap X %", "Tap Y %")
        etHold = input(prefs.getFloat("ahold", 1000f).toInt().toString(), false)
        etAx = input(prefs.getFloat("ax", 91f).toString(), true)
        etAy = input(prefs.getFloat("ay", 84f).toString(), true)
        val ets = arrayOf(etHold, etAx, etAy)
        for (i in 0..2) {
            val cell = LinearLayout(this)
            cell.orientation = LinearLayout.VERTICAL
            cell.setPadding(if (i > 0) dp(8f) else 0, 0, 0, 0)
            cell.addView(text(labels[i], 11f, cMuted))
            cell.addView(ets[i])
            row.addView(cell, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
        body.addView(row)
        gap(body, 10f)
        val idleTxt = { if (prefs.getBoolean("countIdle", false)) "NYALA" else "MATI (lebih ringan)" }
        val idleBtn = bigButton("Hitung ikan saat AUTO mati: " + idleTxt(), Color.WHITE, Color.argb(40, 255, 255, 255), cStroke) { }
        idleBtn.textSize = 12.5f
        idleBtn.setOnClickListener {
            prefs.edit().putBoolean("countIdle", !prefs.getBoolean("countIdle", false)).apply()
            idleBtn.text = "Hitung ikan saat AUTO mati: " + idleTxt()
        }
        body.addView(idleBtn)
        set.addView(body)
        setHead.setOnClickListener {
            val open = body.visibility == View.VISIBLE
            body.visibility = if (open) View.GONE else View.VISIBLE
            setHead.text = if (open) "Pengaturan lanjutan  ▾" else "Pengaturan lanjutan  ▴"
        }
        root.addView(set)
        gap(root, 14f)

        // kalau layanan sering "Tidak berfungsi"
        val diag = card()
        diag.addView(text("Kalau layanan sering \"Tidak berfungsi\"", 13f, cCyan, true))
        val diagTxt = text(
            "1. Setelah install APK baru, matikan lalu nyalakan lagi layanan di Aksesibilitas.\n" +
                "2. Info aplikasi → Hemat baterai → Tanpa pembatasan, dan nyalakan Mulai otomatis.\n" +
                "3. Kunci app ini di layar aplikasi terbuka (ikon gembok), supaya tidak dibersihkan sistem.",
            12f, cMuted
        )
        diagTxt.setPadding(0, dp(6f), 0, dp(10f))
        diag.addView(diagTxt)
        diag.addView(bigButton("Buka info aplikasi", Color.WHITE, Color.argb(50, 92, 225, 230), cCyan) {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        })
        gap(diag, 8f)
        diag.addView(bigButton("Pengaturan hemat baterai", Color.WHITE, Color.argb(30, 255, 255, 255), cStroke) {
            try {
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            } catch (e: Throwable) {
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
            }
        })
        tvDiag = text("", 11f, Color.rgb(255, 170, 120))
        tvDiag.setPadding(0, dp(10f), 0, 0)
        tvDiag.setTextIsSelectable(true)
        diag.addView(tvDiag)
        root.addView(diag)
        gap(root, 14f)

        // cara pakai
        val how = card()
        how.addView(text("Cara pakai", 13f, cCyan, true))
        val steps = text(
            "1. Nyalakan layanan Aksesibilitas di atas.\n" +
                "2. Tekan Mulai dan izinkan rekam layar.\n" +
                "3. Buka game, tekan AUTO di overlay kecil.\n\n" +
                "Hitungan rarity dibaca dari layar hasil tangkapan. Ikan tanpa label rarity dihitung Common.",
            12.5f, cMuted
        )
        steps.setPadding(0, dp(6f), 0, 0)
        how.addView(steps)
        root.addView(how)

        root.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(cBg1, cBg2))
        val sv = ScrollView(this)
        sv.setBackgroundColor(cBg1)
        sv.addView(root)
        setContentView(sv)
    }

    private val refresher = object : Runnable {
        override fun run() {
            refreshAll()
            handler.postDelayed(this, 2000)
        }
    }

    override fun onResume() {
        super.onResume()
        handler.post(refresher)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(refresher)
        saveSettings()
    }

    private fun refreshAll() {
        val on = AutoTapService.instance != null
        tvSvc.text = if (on) "Aktif" else "Belum aktif. Nyalakan 'Pelacak Pancingan Auto'."
        tvSvc.setTextColor(if (on) Color.rgb(90, 220, 130) else Color.rgb(255, 160, 100))
        val crash = getSharedPreferences("pity", MODE_PRIVATE).getString("lastCrash", "") ?: ""
        val err = getSharedPreferences("pity", MODE_PRIVATE).getString("lastErr", "") ?: ""
        tvDiag.text = if (crash.isEmpty() && err.isEmpty()) "" else
            (if (crash.isNotEmpty()) "Crash terakhir:\n" + crash.take(700) + "\n\n" else "") +
                (if (err.isNotEmpty()) "Error terakhir: " + err else "")
        tvSvcDot.background = rounded(if (on) Color.rgb(90, 220, 130) else Color.rgb(255, 160, 100), 5f)

        val p = getSharedPreferences("pity", MODE_PRIVATE)
        val map = HashMap<String, Int>()
        p.getString("stRar", "")!!.split(",").forEach { e ->
            val x = e.split(":")
            if (x.size == 2) map[x[0]] = x[1].toIntOrNull() ?: 0
        }
        val total = map.values.sum()
        val cut = System.currentTimeMillis() - 3600000L
        val perHour = p.getString("stTimes", "")!!.split(",").mapNotNull { it.toLongOrNull() }.count { it >= cut }
        tvTotal.text = "$total ikan"
        tvHour.text = "$perHour ikan dalam 1 jam terakhir"
        for (r in rarities) chipCount[r[0]]?.text = (map[r[0]] ?: 0).toString()
        val log = p.getString("stLog", "")!!.split(";").filter { it.isNotBlank() }.takeLast(logLines.size).reversed()
        for (i in logLines.indices) {
            if (i < log.size) {
                val x = log[i].split("|")
                val rar = if (x.size > 1) x[1] else "common"
                val nm = if (x.size > 2 && x[2].isNotEmpty()) x[2] else "(nama tidak terbaca)"
                val wt = if (x.size > 3 && x[3].isNotEmpty()) "  " + x[3] else ""
                logLines[i].text = x[0] + "  " + rar.replaceFirstChar { c -> c.uppercase() } + " · " + nm + wt
                logLines[i].setTextColor(rarColor[rar] ?: Color.WHITE)
            } else {
                logLines[i].text = if (i == 0) "Belum ada ikan tercatat." else ""
            }
        }
        val hist = p.getString("stHist", "")!!.split(";").filter { it.isNotBlank() }.takeLast(5).reversed()
        if (hist.isEmpty()) {
            tvHist.text = "Belum ada Mythic, Secret, atau Divine."
        } else {
            val sb = StringBuilder("Terakhir dapat:")
            for (h in hist) {
                val x = h.split("|")
                if (x.size == 3) sb.append("\n• ${x[0]}  ${x[1].replaceFirstChar { c -> c.uppercase() }}  (${x[2]} ikan sejak yang sebelumnya)")
            }
            tvHist.text = sb.toString()
        }
    }

    private fun confirmReset() {
        AlertDialog.Builder(this)
            .setTitle("Reset hitungan?")
            .setMessage("Semua hitungan ikan dan riwayat dikosongkan.")
            .setNegativeButton("Batal", null)
            .setPositiveButton("Reset") { _, _ ->
                stopService(Intent(this, PityService::class.java))
                getSharedPreferences("pity", MODE_PRIVATE).edit()
                    .remove("stRar").remove("stTimes").remove("stHist").remove("stStart").remove("stLastSpecial").remove("stLog")
                    .apply()
                Toast.makeText(this, "Hitungan direset", Toast.LENGTH_SHORT).show()
                refreshAll()
            }
            .show()
    }

    private fun saveSettings() {
        val e = getSharedPreferences("pity", MODE_PRIVATE).edit()
        e.putFloat("ahold", (etHold.text.toString().toFloatOrNull() ?: 1000f).coerceIn(100f, 5000f))
        e.putFloat("ax", (etAx.text.toString().toFloatOrNull() ?: 91f).coerceIn(0f, 100f))
        e.putFloat("ay", (etAy.text.toString().toFloatOrNull() ?: 84f).coerceIn(0f, 100f))
        e.apply()
    }

    private fun begin() {
        saveSettings()
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Izinkan 'Tampil di atas aplikasi lain', lalu tekan Mulai lagi", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            return
        }
        if (Build.VERSION.SDK_INT >= 33 && !notifAsked &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifAsked = true
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
            return
        }
        val mpm = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        startActivityForResult(mpm.createScreenCaptureIntent(), reqCapture)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        begin()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == reqCapture) {
            if (resultCode == RESULT_OK && data != null) {
                val i = Intent(this, PityService::class.java)
                i.putExtra("code", resultCode)
                i.putExtra("data", data)
                startForegroundService(i)
                moveTaskToBack(true)
            } else {
                Toast.makeText(this, "Izin rekam layar ditolak", Toast.LENGTH_SHORT).show()
            }
        }
    }
}
