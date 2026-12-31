package io.nekohasekai.sagernet.ui.appearance

import android.graphics.*
import android.graphics.drawable.Drawable
import android.view.View
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.ui.ThemedActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToInt

/** One image per window. Panels sample a small filtered copy, never the UI or its text. */
internal class GlassBackdrop(
    private val activity: ThemedActivity,
    private val host: View
) : Drawable() {
    private val light = activity.resources.getBoolean(R.bool.next_light_status)
    private var veil = if (light) 0x46ffffff else 0x4910141b
    private var photoBackground = false
    private val origin = IntArray(2)
    private val transform = Matrix()
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private var image = gradient(light)
    private var soft = minify(image)
    private var sampler = BitmapShader(soft, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
    var generation = 0
        private set
    var transparency = activity.appearance.transparency
        set(value) {
            field = value.coerceIn(0, 100)
            refresh()
        }

    init {
        if (Wallpaper.exists(activity)) activity.lifecycleScope.launch {
            val photo = Wallpaper.load(activity.applicationContext) ?: return@launch
            val filtered = withContext(Dispatchers.Default) { minify(photo) }
            image = photo
            photoBackground = true
            veil = ContextCompat.getColor(activity, R.color.next_tint)
            soft = filtered
            sampler = BitmapShader(soft, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            refresh()
        }
    }

    private fun refresh() {
        generation++
        invalidateSelf()
    }

    override fun onBoundsChange(bounds: Rect) {
        generation++
    }

    private fun align(bitmap: Bitmap, x: Float, y: Float) {
        val zoom = max(bounds.width().toFloat() / bitmap.width, bounds.height().toFloat() / bitmap.height)
        transform.setScale(zoom, zoom)
        transform.postTranslate((bounds.width() - zoom * bitmap.width) / 2 - x,
            (bounds.height() - zoom * bitmap.height) / 2 - y)
    }

    override fun draw(canvas: Canvas) {
        align(image, 0f, 0f)
        paint.shader = null
        canvas.drawBitmap(image, transform, paint)
        canvas.drawColor(veil)
    }

    // Curved rim: the outer samples are magnified more than the smooth centre.
    // This also works on Android 5 without window blur or a platform-specific shader.
    fun lens(canvas: Canvas, panel: RectF, radius: Float, x: Int, y: Int) {
        if (bounds.isEmpty) return
        host.getLocationInWindow(origin)
        val dx = (x - origin[0]).toFloat()
        val dy = (y - origin[1]).toFloat()
        paint.shader = sampler
        paint.alpha = 255
        val step = radius * .065f
        for (band in 0..3) {
            align(soft, dx, dy)
            val bend = (3 - band) * (3 - band) * .007f
            transform.postScale(1.018f + bend, 1.025f + 2 * bend, panel.centerX(), panel.centerY())
            sampler.setLocalMatrix(transform)
            val inset = band * step
            canvas.drawRoundRect(panel.left + inset, panel.top + inset, panel.right - inset,
                panel.bottom - inset, radius - inset, radius - inset, paint)
        }
        paint.shader = null
        // Keep a contrast floor even with a black/white photo and maximum transparency.
        val maxTransmission = when {
            !photoBackground -> if (light) 1.75f else 1.82f
            light -> .87f
            else -> .83f
        }
        val alpha = 255 - (transparency * maxTransmission).roundToInt()
        paint.color = Color.argb(alpha, if (light) 255 else 16, if (light) 255 else 20, if (light) 255 else 28)
        canvas.drawRoundRect(panel, radius, radius, paint)
    }

    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(colorFilter: ColorFilter?) = Unit
    @Deprecated("Deprecated in Android")
    override fun getOpacity() = PixelFormat.OPAQUE

    companion object {
        private fun minify(bitmap: Bitmap): Bitmap {
            val scale = 112f / maxOf(bitmap.width, bitmap.height)
            // Downsample progressively so fine lines don't alias underneath the writing.
            var result = bitmap
            while (maxOf(result.width, result.height) > 224) {
                result = Bitmap.createScaledBitmap(result, max(1, result.width / 2), max(1, result.height / 2), true)
            }
            return Bitmap.createScaledBitmap(result, max(1, (bitmap.width * scale).roundToInt()),
                max(1, (bitmap.height * scale).roundToInt()), true)
        }

        private fun gradient(light: Boolean): Bitmap {
            val bitmap = Bitmap.createBitmap(540, 960, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
            canvas.drawColor(if (light) 0xffc0dbff.toInt() else 0xff0f1b3c.toInt())
            fun glow(x: Float, y: Float, radius: Float, day: Long, night: Long) {
                val color = (if (light) day else night).toInt()
                paint.shader = RadialGradient(x, y, radius, color, color and 0xffffff, Shader.TileMode.CLAMP)
                canvas.drawRect(0f, 0f, 540f, 960f, paint)
            }
            glow(490f, 110f, 420f, 0xffa78bff, 0xff6149ba)
            glow(40f, 390f, 380f, 0xff36d7fd, 0xff017c9b)
            glow(450f, 630f, 435f, 0xff5279fb, 0xff1a53ba)
            glow(90f, 950f, 400f, 0xffe0a5ff, 0xff523596)
            // An asymmetric sweep of light gives a visible reference for refraction.
            paint.shader = LinearGradient(80f, 390f, 370f, 750f,
                if (light) 0xbaffffff.toInt() else 0x6667dfff, 0x007eeaff, Shader.TileMode.CLAMP)
            canvas.drawPath(Path().apply {
                moveTo(-40f, 660f)
                cubicTo(65f, 384f, 388f, 533f, 580f, 152f)
                lineTo(580f, 384f)
                cubicTo(385f, 611f, 90f, 533f, -40f, 960f)
                close()
            }, paint)
            return bitmap
        }
    }
}
