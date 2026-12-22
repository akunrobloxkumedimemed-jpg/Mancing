package com.mik.pelacakpancingan

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.view.accessibility.AccessibilityEvent

// Cuma dipakai untuk "mengetuk" tombol Mancing. Tidak membaca isi layar lewat aksesibilitas.
class AutoTapService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: AutoTapService? = null
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        CrashLog.install(this)
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    override fun onInterrupt() {}

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    @Suppress("NewApi")
    fun tap(x: Float, y: Float, durMs: Long = 60L): Boolean {
        val p = Path()
        p.moveTo(x, y)
        val g = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(p, 0, durMs))
            .build()
        return dispatchGesture(g, null, null)
    }
}
