package app.layby

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.drawable.Drawable

/**
 * The still, softly coloured background behind the car home's glass cards: a base colour with three large, blurred
 * patches of colour (pale sky, lilac and mint by day; deep blue, violet and teal at night). Drawn once per size, no
 * animation and no live blur, so it costs nothing while driving; the cards on top are see-through and look frosted.
 */
class GlassBackground(private val night: Boolean) : Drawable() {
    val isNight: Boolean get() = night
    private val base = Paint().apply { color = if (night) 0xFF10131F.toInt() else 0xFFE4ECF6.toInt() }
    private val blob = Paint(Paint.ANTI_ALIAS_FLAG)
    private val colours = if (night) intArrayOf(0xFF2A1F5C.toInt(), 0xFF123A3C.toInt(), 0xFF1B2A55.toInt())
        else intArrayOf(0xFFEADCF6.toInt(), 0xFFD3F0E6.toInt(), 0xFFFBE3D6.toInt())
    // Centre (fraction of width, height) and radius (fraction of the longer side) of each patch.
    private val spots = arrayOf(floatArrayOf(0.85f, 0.12f, 0.55f), floatArrayOf(0.08f, 0.95f, 0.5f), floatArrayOf(0.45f, 0.55f, 0.38f))

    override fun draw(canvas: Canvas) {
        val b = bounds; if (b.isEmpty) return
        canvas.drawRect(b, base)
        val big = maxOf(b.width(), b.height()).toFloat()
        spots.forEachIndexed { i, s ->
            val cx = b.left + s[0] * b.width(); val cy = b.top + s[1] * b.height(); val r = s[2] * big
            val c = colours[i]
            blob.shader = RadialGradient(cx, cy, r, intArrayOf(c, c and 0x00FFFFFF), floatArrayOf(0f, 1f), Shader.TileMode.CLAMP)
            canvas.drawCircle(cx, cy, r, blob)
        }
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Deprecated("Deprecated in Java") override fun getOpacity(): Int = PixelFormat.OPAQUE
}
