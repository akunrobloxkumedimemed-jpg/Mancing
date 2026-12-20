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
    private lateinit var etOdds: EditText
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
        titles.addView(text("Hitung lemparan sampai Mythic/Secret", 12.5f, cMuted))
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
        odds.addView(text("Peluang Mythic/Secret", 13f, cGold, true))
        val oddsTxt = text(
            "Tebakan awal peluang per lempar. Makin banyak lemparan tercatat, hitungan otomatis makin pakai data aslimu. " +
                "Kalau tahu angka aslinya dari game, isi di sini.",
            12.5f, cMuted
        )
        oddsTxt.setPadding(0, dp(4f), 0, dp(10f))
        odds.addView(oddsTxt)
        val orow = LinearLayout(this)
        orow.orientation = LinearLayout.HORIZONTAL
        orow.gravity = Gravity.CENTER_VERTICAL
        orow.addView(text("1 in ", 16f, Color.WHITE, true))
        etOdds = input(prefs.getInt("oddsTop", 400).toString(), false)
        orow.addView(etOdds, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        orow.addView(text("  lempar", 13f, cMuted))
        odds.addView(orow)
        root.addView(odds)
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

    private fun confirmReset() {
        AlertDialog.Builder(this)
            .setTitle("Reset hitungan?")
            .setMessage("Hitungan lempar, total, jumlah Mythic/Secret, dan riwayat akan dikosongkan.")
            .setNegativeButton("Batal", null)
            .setPositiveButton("Reset") { _, _ ->
                stopService(Intent(this, PityService::class.java))
                getSharedPreferences("pity", MODE_PRIVATE).edit()
                    .putInt("cSince", 0).putInt("cTotal", 0)
                    .putInt("cTop", 0).putInt("cLastTop", 0)
                    .putString("hist", "")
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
        e.putInt("oddsTop", (etOdds.text.toString().toIntOrNull() ?: 400).coerceIn(2, 100000))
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
