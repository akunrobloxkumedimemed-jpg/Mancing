package com.mik.pelacakpancingan

import android.content.Context

// Mencatat crash terakhir ke penyimpanan supaya bisa dilihat di halaman utama (membantu cari penyebab layanan "Tidak berfungsi")
object CrashLog {
    private var installed = false

    fun install(ctx: Context) {
        if (installed) return
        installed = true
        val app = ctx.applicationContext
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            try {
                val sw = java.io.StringWriter()
                e.printStackTrace(java.io.PrintWriter(sw))
                val fmt = java.text.SimpleDateFormat("dd/MM HH:mm:ss", java.util.Locale.US)
                val txt = fmt.format(java.util.Date()) + " [" + t.name + "]\n" + sw.toString().take(1800)
                app.getSharedPreferences("pity", Context.MODE_PRIVATE).edit().putString("lastCrash", txt).commit()
            } catch (x: Throwable) {
            }
            prev?.uncaughtException(t, e)
        }
    }

    // Catat error yang tidak sampai bikin app mati
    fun note(ctx: Context, msg: String) {
        try {
            val fmt = java.text.SimpleDateFormat("dd/MM HH:mm:ss", java.util.Locale.US)
            ctx.applicationContext.getSharedPreferences("pity", Context.MODE_PRIVATE).edit()
                .putString("lastErr", fmt.format(java.util.Date()) + " " + msg.take(300)).apply()
        } catch (x: Throwable) {
        }
    }
}
