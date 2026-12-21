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
    private val keys = arrayOf("pl", "pt", "pr", "pb")
    private val defs = floatArrayOf(90f, 84f, 95.5f, 92.5f)
    private val names = arrayOf("Kiri %", "Atas %", "Kanan %", "Bawah %")
    private val fields = ArrayList<EditText>()
    private lateinit var etOddsM: EditText
    private lateinit var etOddsS: EditText
    private lateinit var etInt: EditText
    private lateinit var etAx: EditText
    private lateinit var etAy: EditText
    private lateinit var tvAutoStatus: TextView
    private lateinit var tvStats: TextView
    private lateinit var etTok: EditText
    private lateinit var etChat: EditText
    private lateinit var etBat: EditText
    private lateinit var etMax: EditText
    private var notifAsked = false

    private val cBg = Color.rgb(14, 18, 36)
    private val cCard = Color.rgb(26, 33, 64)
    private val cGold = Color.rgb(255, 200, 87)
    private val cCyan = Color.rgb(92, 225, 230)
    private val cMuted = Color.rgb(160, 172, 205)

    private fun dp(v: Float): Int = (v * resources.displayMetrics.density).toInt()

    private fun rounded(color: Int, radius: Float): GradientDrawable {
        val g = GradientDrawable()
        g.setColor(color)
        g.cornerRadius = dp(radius).toFloat()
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
        c.background = rounded(cCard, 18f)
        return c
    }

    private fun addGap(parent: LinearLayout, h: Float) {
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
        et.background = rounded(Color.rgb(14, 18, 36), 10f)
        return et
    }

    private fun textInput(value: String, hint: String): EditText {
        val et = EditText(this)
        et.setText(value)
        et.hint = hint
        et.setHintTextColor(Color.rgb(100, 110, 140))
        et.setTextColor(Color.WHITE)
        et.textSize = 13f
        et.setSingleLine(true)
        et.inputType = InputType.TYPE_CLASS_TEXT
        et.setPadding(dp(12f), dp(8f), dp(12f), dp(8f))
        et.background = rounded(Color.rgb(14, 18, 36), 10f)
        return et
    }

    private fun toggleRow(label: String, key: String, def: Boolean): TextView {
        val p = getSharedPreferences("pity", MODE_PRIVATE)
        val txt = { label + ": " + (if (p.getBoolean(key, def)) "NYALA" else "MATI") }
        val b = bigButton(txt(), Color.WHITE, Color.argb(60, 255, 255, 255), cMuted) { }
        b.setOnClickListener {
            p.edit().putBoolean(key, !p.getBoolean(key, def)).apply()
            b.text = txt()
        }
        return b
    }

    private fun bigButton(label: String, textColor: Int, fill: Int, strokeColor: Int?, onClick: () -> Unit): TextView {
        val b = text(label, 15f, textColor, true)
        b.gravity = Gravity.CENTER
        b.setPadding(0, dp(14f), 0, dp(14f))
        val g = rounded(fill, 26f)
        if (strokeColor != null) g.setStroke(dp(1.5f), strokeColor)
        b.background = g
        b.setOnClickListener { onClick() }
        return b
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("pity", MODE_PRIVATE)
        window.statusBarColor = cBg
        window.navigationBarColor = cBg

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setPadding(dp(18f), dp(26f), dp(18f), dp(26f))
        root.setBackgroundColor(cBg)

        // header: logo + judul
        val head = LinearLayout(this)
        head.orientation = LinearLayout.HORIZONTAL
        head.gravity = Gravity.CENTER_VERTICAL
        val logo = ImageView(this)
        logo.setImageResource(R.drawable.ic_logo)
        logo.setPadding(dp(4f), dp(4f), dp(4f), dp(4f))
        logo.background = rounded(Color.rgb(27, 39, 80), 20f)
        head.addView(logo, LinearLayout.LayoutParams(dp(68f), dp(68f)))
        val titles = LinearLayout(this)
        titles.orientation = LinearLayout.VERTICAL
        titles.setPadding(dp(14f), 0, 0, 0)
        titles.addView(text("Pelacak Pancingan", 22f, Color.WHITE, true))
        titles.addView(text("Hitung strike sampai Mythic/Secret", 12.5f, cMuted))
        head.addView(titles)
        root.addView(head)
        addGap(root, 18f)

        // kartu: cara kerja
        val how = card()
        how.addView(text("Cara kerja", 13f, cCyan, true))
        val howTxt = text(
            "Membaca popup hasil tangkapan (mis. Rare · 1 in 30) dan counter 🍀 n/25 langsung dari layar. " +
                "Tidak menyentuh data atau memori game.",
            12.5f, cMuted
        )
        howTxt.setPadding(0, dp(4f), 0, 0)
        how.addView(howTxt)
        root.addView(how)
        addGap(root, 12f)

        // kartu: peluang
        val odds = card()
        odds.addView(text("Peluang per strike", 13f, cGold, true))
        val oddsTxt = text(
            "Tebakan awal 1 in N. Isi dari Buku Koleksi: jumlahkan peluang semua ikan Mythic (atau Secret) di zonamu. " +
                "Contoh: dua ikan Secret masing-masing 1 in 12.000 berarti 1 in 6.000. " +
                "Makin banyak strike tercatat, hitungan makin pakai data aslimu.",
            12.5f, cMuted
        )
        oddsTxt.setPadding(0, dp(4f), 0, dp(10f))
        odds.addView(oddsTxt)
        val r1 = LinearLayout(this)
        r1.orientation = LinearLayout.HORIZONTAL
        r1.gravity = Gravity.CENTER_VERTICAL
        r1.addView(text("Mythic  1 in ", 14f, Color.WHITE, true))
        etOddsM = input(prefs.getInt("oddsM", 400).toString(), false)
        r1.addView(etOddsM, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        odds.addView(r1)
        addGap(odds, 8f)
        val r2 = LinearLayout(this)
        r2.orientation = LinearLayout.HORIZONTAL
        r2.gravity = Gravity.CENTER_VERTICAL
        r2.addView(text("Secret  1 in ", 14f, Color.WHITE, true))
        etOddsS = input(prefs.getInt("oddsS", 2000).toString(), false)
        r2.addView(etOddsS, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        odds.addView(r2)
        root.addView(odds)
        addGap(root, 12f)

        // kartu: auto mancing
        val auto = card()
        auto.addView(text("Auto Mancing", 13f, cCyan, true))
        tvAutoStatus = text("", 12.5f, cMuted)
        tvAutoStatus.setPadding(0, dp(4f), 0, dp(6f))
        auto.addView(tvAutoStatus)
        val autoTxt = text(
            "Mengikuti label tombol aksi: tahan Mancing buat lempar, diam saat Lepas!/Angkat, ketuk saat Strike!, " +
                "ketuk cepat saat Tarik Tambang, ketuk Pegang, ketuk ikan yang nyangkut, dan nutup layar hasil ('Tap untuk menutup'). " +
                "Fase Tarik dengan bar naik/turun diikuti otomatis (kotak ngikutin ikan). Mode lain (horizontal, rintangan, tembak ikan) masih manual. " +
                "Butuh layanan Aksesibilitas 'Pelacak Pancingan Auto'. " +
                "Kalau tombol di pengaturan abu-abu (Android 13+): Info aplikasi → ⋮ → Izinkan setelan terbatas. " +
                "Nyalakan/matikan lewat tombol AUTO di overlay.",
            12f, cMuted
        )
        autoTxt.setPadding(0, 0, 0, dp(10f))
        auto.addView(autoTxt)
        auto.addView(bigButton("Buka Pengaturan Aksesibilitas", Color.WHITE, Color.argb(60, 92, 225, 230), cCyan) {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })
        addGap(auto, 10f)
        val ar = LinearLayout(this)
        ar.orientation = LinearLayout.HORIZONTAL
        val cells = arrayOf("Tahan lempar (ms)", "Tap X %", "Tap Y %")
        val ets = arrayOf(
            input(prefs.getFloat("ahold", 1000f).toInt().toString(), false),
            input(prefs.getFloat("ax", 91f).toString(), true),
            input(prefs.getFloat("ay", 84f).toString(), true)
        )
        etInt = ets[0]; etAx = ets[1]; etAy = ets[2]
        for (i in 0..2) {
            val cell = LinearLayout(this)
            cell.orientation = LinearLayout.VERTICAL
            cell.setPadding(if (i > 0) dp(8f) else 0, 0, 0, 0)
            cell.addView(text(cells[i], 11f, cMuted))
            cell.addView(ets[i])
            ar.addView(cell, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
        auto.addView(ar)
        root.addView(auto)
        addGap(root, 12f)

        // kartu: auto jual
        val sell = card()
        sell.addView(text("Auto Jual Ikan", 13f, cGold, true))
        val sellTxt = text(
            "Saat muncul 'Tas penuh', jalan ke lapak penjual, jual ikan, lalu balik ke tempat mancing. " +
                "Pilih arah dari tempat mancing ke lapak (dari video kamu: kanan). Jalannya berhenti otomatis " +
                "begitu tombol berubah jadi Belanja, dan baliknya dihitung dari lama jalan tadi. " +
                "Bisa dites dulu lewat tombol JUAL IKAN di overlay (buka lipatan +).",
            12f, cMuted
        )
        sellTxt.setPadding(0, dp(4f), 0, dp(10f))
        sell.addView(sellTxt)
        val dirNames = arrayOf("Kiri", "Kanan", "Atas", "Bawah", "Kanan-atas", "Kanan-bawah", "Kiri-atas", "Kiri-bawah")
        val onTxt = { if (prefs.getBoolean("sellOn", false)) "NYALA" else "MATI" }
        val tOn = bigButton("Auto jual saat tas penuh: " + onTxt(), Color.WHITE, Color.argb(60, 255, 255, 255), cMuted) { }
        tOn.setOnClickListener {
            prefs.edit().putBoolean("sellOn", !prefs.getBoolean("sellOn", false)).apply()
            tOn.text = "Auto jual saat tas penuh: " + onTxt()
        }
        sell.addView(tOn)
        addGap(sell, 8f)
        val tDir = bigButton("Arah ke lapak: " + dirNames[prefs.getInt("sellDir", 1).coerceIn(0, 7)], Color.WHITE, Color.argb(60, 255, 255, 255), cMuted) { }
        tDir.setOnClickListener {
            val n = (prefs.getInt("sellDir", 1) + 1) % 8
            prefs.edit().putInt("sellDir", n).apply()
            tDir.text = "Arah ke lapak: " + dirNames[n]
        }
        sell.addView(tDir)
        addGap(sell, 8f)
        val keepTxt = { if (prefs.getBoolean("sellKeep", true)) "Simpan yang berharga" else "Jual semua" }
        val tKeep = bigButton("Saat dialog: " + keepTxt(), Color.WHITE, Color.argb(60, 255, 255, 255), cMuted) { }
        tKeep.setOnClickListener {
            prefs.edit().putBoolean("sellKeep", !prefs.getBoolean("sellKeep", true)).apply()
            tKeep.text = "Saat dialog: " + keepTxt()
        }
        sell.addView(tKeep)
        root.addView(sell)
        addGap(root, 12f)

        // kartu: peringatan, baterai, Telegram
        val warn = card()
        warn.addView(text("Peringatan, Baterai, Telegram", 13f, cCyan, true))
        val warnTxt = text(
            "Dapat Mythic/Secret/Divine, AUTO macet, atau berhenti: HP getar + notifikasi, dan dikirim ke Telegram kalau diisi. " +
                "Anti-macet: 1 menit tanpa kemajuan dia ketuk layar, lalu coba tutup jendela, lalu kabari.",
            12f, cMuted
        )
        warnTxt.setPadding(0, dp(4f), 0, dp(10f))
        warn.addView(warnTxt)
        warn.addView(toggleRow("Berhenti saat dapat Mythic/Secret/Divine", "stopTop", false))
        addGap(warn, 8f)
        warn.addView(toggleRow("Layar digelapkan saat AUTO", "dim", false))
        addGap(warn, 8f)
        warn.addView(bigButton("Izinkan ubah kecerahan", Color.WHITE, Color.argb(40, 255, 255, 255), cMuted) {
            startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:$packageName")))
        })
        addGap(warn, 10f)
        val br = LinearLayout(this)
        br.orientation = LinearLayout.HORIZONTAL
        val c1 = LinearLayout(this)
        c1.orientation = LinearLayout.VERTICAL
        c1.addView(text("Berhenti di baterai % (0=mati)", 11f, cMuted))
        etBat = input(prefs.getInt("batMin", 20).toString(), false)
        c1.addView(etBat)
        br.addView(c1, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val c2 = LinearLayout(this)
        c2.orientation = LinearLayout.VERTICAL
        c2.setPadding(dp(8f), 0, 0, 0)
        c2.addView(text("Batas waktu AUTO (menit, 0=tanpa)", 11f, cMuted))
        etMax = input(prefs.getInt("autoMax", 0).toString(), false)
        c2.addView(etMax)
        br.addView(c2, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        warn.addView(br)
        addGap(warn, 12f)
        warn.addView(text("Bot Telegram", 12.5f, cGold, true))
        val tgTxt = text(
            "1) Chat @BotFather → /newbot → salin token. 2) Kirim satu pesan apa saja ke bot barumu. " +
                "3) Chat @userinfobot buat dapat chat ID. Isi keduanya di bawah, lalu tekan Tes kirim.",
            11.5f, cMuted
        )
        tgTxt.setPadding(0, dp(2f), 0, dp(8f))
        warn.addView(tgTxt)
        etTok = textInput(prefs.getString("tgToken", "") ?: "", "Token bot (123456:ABC...)")
        warn.addView(etTok)
        addGap(warn, 8f)
        etChat = textInput(prefs.getString("tgChat", "") ?: "", "Chat ID (angka)")
        warn.addView(etChat)
        addGap(warn, 8f)
        warn.addView(bigButton("Tes kirim ke Telegram", Color.WHITE, Color.argb(60, 92, 225, 230), cCyan) {
            saveSettings()
            Notifier.telegram(this, "🎣 Tes dari Pelacak Pancingan ✓") { msg ->
                runOnUiThread { Toast.makeText(this, msg, Toast.LENGTH_LONG).show() }
            }
        })
        root.addView(warn)
        addGap(root, 12f)

        // kartu: statistik
        val st = card()
        st.addView(text("Statistik", 13f, cGold, true))
        tvStats = text("", 12.5f, Color.WHITE)
        tvStats.setPadding(0, dp(6f), 0, dp(10f))
        st.addView(tvStats)
        st.addView(bigButton("Reset statistik", Color.rgb(255, 130, 130), Color.TRANSPARENT, Color.argb(120, 255, 130, 130)) {
            getSharedPreferences("pity", MODE_PRIVATE).edit()
                .remove("stRar").remove("stTimes").remove("stHist").remove("stDia").remove("stStart").apply()
            refreshStats()
        })
        root.addView(st)
        addGap(root, 12f)

        // kartu: area baca counter
        val area = card()
        area.addView(text("Area baca counter pity", 13f, cCyan, true))
        val areaTxt = text(
            "Persen layar (mode landscape). Kalau baris OCR di overlay kosong atau salah, geser angka ini.",
            12.5f, cMuted
        )
        areaTxt.setPadding(0, dp(4f), 0, dp(10f))
        area.addView(areaTxt)
        for (r in 0..1) {
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            for (c in 0..1) {
                val i = r * 2 + c
                val cell = LinearLayout(this)
                cell.orientation = LinearLayout.VERTICAL
                cell.setPadding(if (c == 1) dp(10f) else 0, 0, 0, dp(8f))
                cell.addView(text(names[i], 11f, cMuted))
                val et = input(prefs.getFloat(keys[i], defs[i]).toString(), true)
                fields.add(et)
                cell.addView(et)
                row.addView(cell, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            }
            area.addView(row)
        }
        root.addView(area)
        addGap(root, 18f)

        root.addView(bigButton("▶  Mulai", Color.rgb(30, 24, 8), cGold, null) { begin() })
        addGap(root, 10f)
        root.addView(bigButton("Berhenti", Color.WHITE, Color.TRANSPARENT, Color.argb(120, 255, 255, 255)) {
            stopService(Intent(this, PityService::class.java))
        })
        addGap(root, 10f)
        val reset = text("Reset semua hitungan", 12.5f, Color.rgb(255, 130, 130))
        reset.gravity = Gravity.CENTER
        reset.setPadding(0, dp(12f), 0, dp(12f))
        reset.setOnClickListener { confirmReset() }
        root.addView(reset)

        val sv = ScrollView(this)
        sv.setBackgroundColor(cBg)
        sv.addView(root)
        setContentView(sv)
    }

    override fun onResume() {
        super.onResume()
        val on = AutoTapService.instance != null
        tvAutoStatus.text = if (on) "Status: layanan aktif ✓" else "Status: layanan belum aktif"
        tvAutoStatus.setTextColor(if (on) Color.rgb(90, 220, 130) else Color.rgb(255, 160, 100))
        refreshStats()
    }

    override fun onPause() {
        super.onPause()
        saveSettings()
    }

    private fun refreshStats() {
        val p = getSharedPreferences("pity", MODE_PRIVATE)
        val rar = p.getString("stRar", "")!!.split(",").mapNotNull { e ->
            val x = e.split(":")
            if (x.size == 2) Pair(x[0], x[1].toIntOrNull() ?: 0) else null
        }
        val total = rar.sumOf { it.second }
        val cut = System.currentTimeMillis() - 3600000L
        val perHour = p.getString("stTimes", "")!!.split(",").mapNotNull { it.toLongOrNull() }.count { it >= cut }
        val order = listOf("common", "uncommon", "rare", "epic", "legendary", "mythic", "secret", "divine")
        val sorted = rar.sortedBy { val i = order.indexOf(it.first); if (i < 0) 99 else i }
        val sb = StringBuilder()
        sb.append("Strike tercatat: $total · 1 jam terakhir: $perHour\n")
        if (sorted.isNotEmpty()) {
            sb.append(sorted.joinToString(" · ") { it.first.replaceFirstChar { c -> c.uppercase() } + " " + it.second })
            sb.append("\n")
        }
        sb.append("Diamond dari jual (dialog): ${p.getLong("stDia", 0L)}\n")
        val hist = p.getString("stHist", "")!!.split(";").filter { it.isNotBlank() }.takeLast(8).reversed()
        if (hist.isEmpty()) {
            sb.append("Belum ada Mythic/Secret/Divine tercatat.")
        } else {
            sb.append("Riwayat terbaru:")
            for (h in hist) {
                val x = h.split("|")
                if (x.size == 3) sb.append("\n• ${x[0]} ${x[1].replaceFirstChar { c -> c.uppercase() }} setelah ${x[2]} strike")
            }
        }
        tvStats.text = sb.toString()
    }

    private fun confirmReset() {
        AlertDialog.Builder(this)
            .setTitle("Reset hitungan?")
            .setMessage("Hitungan strike, total, dan jumlah Mythic/Secret akan dikosongkan.")
            .setNegativeButton("Batal", null)
            .setPositiveButton("Reset") { _, _ ->
                stopService(Intent(this, PityService::class.java))
                getSharedPreferences("pity", MODE_PRIVATE).edit()
                    .putInt("sM", 0).putInt("sS", 0)
                    .putInt("tM", 0).putInt("tS", 0)
                    .putInt("cSince", 0).putInt("cTotal", 0)
                    .apply()
                Toast.makeText(this, "Hitungan direset", Toast.LENGTH_SHORT).show()
            }
            .show()
    }

    private fun saveSettings() {
        val e = getSharedPreferences("pity", MODE_PRIVATE).edit()
        for (i in 0..3) {
            e.putFloat(keys[i], fields[i].text.toString().toFloatOrNull() ?: defs[i])
        }
        e.putInt("oddsM", (etOddsM.text.toString().toIntOrNull() ?: 400).coerceIn(2, 1000000))
        e.putInt("oddsS", (etOddsS.text.toString().toIntOrNull() ?: 2000).coerceIn(2, 1000000))
        e.putString("tgToken", etTok.text.toString().trim())
        e.putString("tgChat", etChat.text.toString().trim())
        e.putInt("batMin", (etBat.text.toString().toIntOrNull() ?: 20).coerceIn(0, 99))
        e.putInt("autoMax", (etMax.text.toString().toIntOrNull() ?: 0).coerceIn(0, 1440))
        e.putFloat("ahold", (etInt.text.toString().toFloatOrNull() ?: 1000f).coerceIn(100f, 5000f))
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
