package com.mik.pelacakpancingan

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private val reqCapture = 100
    private val keys = arrayOf("pl", "pt", "pr", "pb")
    private val defs = floatArrayOf(90f, 84f, 95.5f, 92.5f)
    private val names = arrayOf("Kiri (%)", "Atas (%)", "Kanan (%)", "Bawah (%)")
    private val fields = ArrayList<EditText>()
    private var notifAsked = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("pity", MODE_PRIVATE)
        val pad = (20 * resources.displayMetrics.density).toInt()

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setPadding(pad, pad, pad, pad)

        val title = TextView(this)
        title.text = "Pelacak Pancingan"
        title.textSize = 22f
        root.addView(title)

        val info = TextView(this)
        info.text = "Menghitung lemparan sejak ikan Mythic/Secret terakhir dengan membaca popup hasil tangkapan (mis. Rare · 1 in 30) dari layar, plus membaca counter 🍀 n/25 di tombol Mancing. Tidak menyentuh data atau memori game.\n\n" +
            "Area baca counter (persen layar, mode landscape). Kalau baris OCR di overlay kosong atau salah, geser angka di bawah ini."
        info.textSize = 13f
        info.setPadding(0, pad / 2, 0, pad / 2)
        root.addView(info)

        for (i in 0..3) {
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            val label = TextView(this)
            label.text = names[i]
            row.addView(label, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            val et = EditText(this)
            et.setText(prefs.getFloat(keys[i], defs[i]).toString())
            et.inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            fields.add(et)
            row.addView(et, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            root.addView(row)
        }

        val start = Button(this)
        start.text = "Mulai"
        start.setOnClickListener { begin() }
        root.addView(start)

        val stop = Button(this)
        stop.text = "Berhenti"
        stop.setOnClickListener { stopService(Intent(this, PityService::class.java)) }
        root.addView(stop)

        val sv = ScrollView(this)
        sv.addView(root)
        setContentView(sv)
    }

    private fun saveRegion() {
        val e = getSharedPreferences("pity", MODE_PRIVATE).edit()
        for (i in 0..3) {
            e.putFloat(keys[i], fields[i].text.toString().toFloatOrNull() ?: defs[i])
        }
        e.apply()
    }

    private fun begin() {
        saveRegion()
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
