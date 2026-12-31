package io.nekohasekai.sagernet.ui.appearance

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.core.graphics.Insets
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePadding
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import io.nekohasekai.sagernet.R

/**
 * The four main layouts end with their scrollable content. Reuse their existing
 * toolbar, menu, connection stub and tabs as one header above a full-size viewport.
 * Classic mode and the profile picker keep the original layout hierarchy.
 */
internal class FloatingPage(val content: View) : FrameLayout(content.context) {
    private val header = content.parent as LinearLayout
    private val gap = px(if (resources.configuration.screenHeightDp < 500) 4 else 10)
    private val separateButtons = content.id == R.id.group_pager &&
        context.hostActivity()?.appearance?.glass == true
    private val side = px(if (separateButtons) 8 else 12)
    private val lists = mutableMapOf<RecyclerView, Int>()
    private var safe = Insets.NONE
    private val statusWash = Paint()
    private val surface = color(R.color.next_background)
    private val light = resources.getBoolean(R.bool.next_light_status)

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        // Preserve contrast for system icons as rows move underneath the status bar.
        if (safe.top > 0) {
            canvas.drawRect(0f, 0f, width.toFloat(), (safe.top + gap).toFloat(), statusWash)
        }
    }

    init {
        header.removeView(content)
        (header.parent as? ViewGroup)?.removeView(header)
        addView(content, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        header.id = R.id.next_header
        if (!separateButtons) {
            header.background = NextSurface(header, 26)
            header.elevation = px(6).toFloat()
        }
        // Empty space in the floating header must never activate a row behind it.
        header.isClickable = true
        header.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        addView(header, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }

    fun applyInsets(insets: Insets) {
        if (insets.top != safe.top) {
            val tint = (surface and 0x00ffffff) or (if (light) 0xe0000000.toInt() else 0xce000000.toInt())
            statusWash.shader = LinearGradient(0f, 0f, 0f, (insets.top + gap).toFloat(),
                intArrayOf(tint, tint, surface and 0x00ffffff),
                floatArrayOf(0f, .64f, 1f), Shader.TileMode.CLAMP)
        }
        safe = insets
        header.updateLayoutParams<LayoutParams> {
            setMargins(safe.left + side, safe.top + gap, safe.right + side, 0)
        }
    }

    /** Includes lazily attached ViewPager2 pages and the child preference list. */
    fun bind(list: RecyclerView) {
        val horizontal = list.paddingLeft
        list.clipToPadding = false
        list.addOnAttachStateChangeListener(object : OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                lists[list] = horizontal
                pad(list, horizontal)
            }
            override fun onViewDetachedFromWindow(v: View) {
                lists.remove(list)
            }
        })
        if (list.isAttachedToWindow) lists[list] = horizontal
        pad(list, horizontal)
    }

    private fun pad(list: RecyclerView, horizontal: Int) {
        val top = safe.top + header.measuredHeight + gap * 2
        // Follow both expansion and collapse at the top without resetting a scrolled list.
        val pinFirst = list.id == R.id.configuration_list && top != list.paddingTop &&
            list.childCount > 0 && !list.canScrollVertically(-1)
        list.updatePadding(left = safe.left + horizontal, right = safe.right + horizontal,
            top = top, bottom = safe.bottom)
        if (pinFirst) (list.layoutManager as? LinearLayoutManager)?.scrollToPositionWithOffset(0, 0)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        // Resolve the actual height before measuring any list, even when tabs
        // appear asynchronously or the connection panel starts showing rates.
        measureChildWithMargins(header, widthMeasureSpec, 0, heightMeasureSpec, 0)
        for ((list, horizontal) in lists) pad(list, horizontal)
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }
}
