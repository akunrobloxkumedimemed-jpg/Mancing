package com.mik.pelacakpancingan

import android.content.Context
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

// Kirim pesan ke bot Telegram milikmu (token + chat ID diisi di halaman utama)
object Notifier {
    fun telegram(ctx: Context, text: String, cb: ((String) -> Unit)? = null) {
        val p = ctx.getSharedPreferences("pity", Context.MODE_PRIVATE)
        val token = (p.getString("tgToken", "") ?: "").trim()
        val chat = (p.getString("tgChat", "") ?: "").trim()
        if (token.isEmpty() || chat.isEmpty()) {
            cb?.invoke("Token atau chat ID belum diisi")
            return
        }
        Thread {
            var res: String
            try {
                val c = URL("https://api.telegram.org/bot$token/sendMessage").openConnection() as HttpURLConnection
                c.requestMethod = "POST"
                c.connectTimeout = 8000
                c.readTimeout = 8000
                c.doOutput = true
                val body = "chat_id=" + URLEncoder.encode(chat, "UTF-8") + "&text=" + URLEncoder.encode(text, "UTF-8")
                c.outputStream.use { it.write(body.toByteArray()) }
                val code = c.responseCode
                res = if (code == 200) "Terkirim ✓" else "Gagal (HTTP $code), cek token dan chat ID"
                c.disconnect()
            } catch (e: Exception) {
                res = "Gagal: " + e.javaClass.simpleName + " (cek internet dan izin INTERNET)"
            }
            cb?.invoke(res)
        }.start()
    }
}
