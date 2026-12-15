package app.layby

import android.app.Activity
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.media.ImageReader
import android.os.Bundle
import android.util.Log

/**
 * Build check only (no screen of its own, nothing saved): builds Layby's car screen on an invisible display
 * and reports "LaybyCarTest: OK", or crashes so the emulator test fails. Added after 3.2.2-beta6…3.2.3-beta2,
 * where the car screen stayed black on every phone and the start-up check didn't notice.
 */
class CarSelfTestActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val reader = ImageReader.newInstance(1280, 720, PixelFormat.RGBA_8888, 2)
        val vd = getSystemService(DisplayManager::class.java).createVirtualDisplay(
            "LaybyCarTest", 1280, 720, 160, reader.surface, DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY)
        val p = CarPresentation(applicationContext, vd.display)
        try { p.show() } catch (e: Throwable) {
            Log.e("LaybyCarTest", "FAIL", e)
            throw RuntimeException("Car screen could not be built", e)
        }
        window.decorView.postDelayed({
            Log.i("LaybyCarTest", if (p.uiOrNull != null) "OK" else "FAIL: no car UI")
            try { p.dismiss() } catch (_: Throwable) {}
            vd.release(); reader.close(); finish()
        }, 4000)
    }
}
