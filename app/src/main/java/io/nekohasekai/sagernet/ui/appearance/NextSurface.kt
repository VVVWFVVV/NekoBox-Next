package io.nekohasekai.sagernet.ui.appearance

import android.content.Context
import android.content.ContextWrapper
import android.graphics.*
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import android.view.View
import android.view.ViewTreeObserver
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.updateLayoutParams
import com.google.android.material.card.MaterialCardView
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.ui.ThemedActivity
import kotlin.math.min
import kotlin.math.roundToInt

internal fun Context.hostActivity(): ThemedActivity? {
    var current = this
    while (current is ContextWrapper) {
        if (current is ThemedActivity) return current
        current = current.baseContext
    }
    return null
}

internal fun View.px(dp: Int) = (dp * resources.displayMetrics.density).roundToInt()
internal fun View.color(id: Int) = ContextCompat.getColor(context, id)

/** Invalidates only moving glass surfaces. No animation loop, per-frame bitmaps or screen captures. */
internal class NextSurface(
    private val owner: View,
    private val radiusDp: Int = 22
) : Drawable(), View.OnAttachStateChangeListener, ViewTreeObserver.OnPreDrawListener {
    private val backdrop = owner.context.hostActivity()?.backdrop
    private val paper = owner.color(R.color.next_surface)
    private val light = owner.resources.getBoolean(R.bool.next_light_status)
    private val position = IntArray(2)
    private val box = RectF()
    private val brush = Paint(Paint.ANTI_ALIAS_FLAG)
    private var generation = -1
    private var shine: Shader? = null
    private var rim: Shader? = null

    init {
        if (backdrop != null) {
            owner.addOnAttachStateChangeListener(this)
            if (owner.isAttachedToWindow) onViewAttachedToWindow(owner)
        }
    }

    override fun onViewAttachedToWindow(v: View) {
        v.viewTreeObserver.addOnPreDrawListener(this)
    }

    override fun onViewDetachedFromWindow(v: View) {
        if (v.viewTreeObserver.isAlive) v.viewTreeObserver.removeOnPreDrawListener(this)
    }

    override fun onPreDraw(): Boolean {
        val x = position[0]
        val y = position[1]
        owner.getLocationInWindow(position)
        if (x != position[0] || y != position[1] || generation != backdrop?.generation) {
            generation = backdrop?.generation ?: -1
            owner.invalidate()
        }
        return true
    }

    override fun onBoundsChange(bounds: Rect) {
        box.set(bounds)
        if (backdrop == null || bounds.isEmpty) return
        shine = LinearGradient(0f, box.top, 0f, box.bottom,
            if (light) 0x44ffffff else 0x16ffffff, 0x00ffffff, Shader.TileMode.CLAMP)
        rim = LinearGradient(box.left, box.top, box.right, box.bottom,
            if (light) intArrayOf(0xfaffffff.toInt(), 0x55ffffff, 0xd8ffffff.toInt())
            else intArrayOf(0x99ffffff.toInt(), 0x15ffffff, 0x55c0dcff), null, Shader.TileMode.CLAMP)
    }

    override fun getOutline(outline: Outline) {
        outline.setRoundRect(bounds, min(owner.px(radiusDp).toFloat(), bounds.height() / 2f))
        outline.alpha = .35f
    }

    override fun draw(canvas: Canvas) {
        val radius = min(owner.px(radiusDp).toFloat(), box.height() / 2f)
        brush.style = Paint.Style.FILL
        if (backdrop == null) {
            brush.color = paper
            canvas.drawRoundRect(box, radius, radius, brush)
            return
        }
        backdrop.lens(canvas, box, radius, position[0], position[1])
        brush.shader = shine
        canvas.drawRoundRect(box, radius, radius, brush)
        brush.shader = rim
        brush.style = Paint.Style.STROKE
        brush.strokeWidth = owner.resources.displayMetrics.density
        val offset = brush.strokeWidth / 2
        canvas.drawRoundRect(box.left + offset, box.top + offset, box.right - offset,
            box.bottom - offset, radius, radius, brush)
    }

    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(colorFilter: ColorFilter?) = Unit
    @Deprecated("Deprecated in Android")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/** Keeps MaterialCardView's hit targets, foreground ripple, accessibility and drag handling. */
class NextCard(context: Context, attrs: AttributeSet?) : MaterialCardView(context, attrs) {
    private var panel: NextSurface? = null

    override fun onFinishInflate() {
        super.onFinishInflate()
        if (context.hostActivity()?.appearance?.modern != true) return
        cardElevation = 0f
        radius = px(22).toFloat()
        strokeWidth = 0
        setCardBackgroundColor(Color.TRANSPARENT)
        panel = NextSurface(this)
        setWillNotDraw(false)
        findViewById<TextView>(R.id.profile_name)?.apply {
            textSize = 17f
        }
        findViewById<LinearLayout>(R.id.selected_view)?.apply {
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(color(R.color.next_blue))
                cornerRadius = px(4).toFloat()
            }
            updateLayoutParams<LinearLayout.LayoutParams> {
                marginStart = px(9)
                topMargin = px(18)
                bottomMargin = px(18)
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        panel?.apply {
            setBounds(0, 0, width, height)
            draw(canvas)
        }
    }
}
