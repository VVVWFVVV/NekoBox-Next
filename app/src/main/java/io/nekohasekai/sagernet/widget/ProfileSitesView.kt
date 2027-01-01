package io.nekohasekai.sagernet.widget

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.SpannableStringBuilder
import android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.bg.proto.SiteBatch
import io.nekohasekai.sagernet.ktx.getColorAttr
import io.nekohasekai.sagernet.ui.appearance.color
import io.nekohasekai.sagernet.ui.appearance.px
import kotlin.math.roundToInt

/** Fixed column widths keep sites in their own slots while replies arrive.
 * Measure each row independently so even long names and large fonts wrap. */
class ProfileSitesView(context: Context, attrs: AttributeSet?) : ViewGroup(context, attrs) {
    private val gap = px(5)
    private val normal = context.getColorAttr(android.R.attr.textColorSecondary)
    private val cellWidth = maxOf(px(66), TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_SP, 63f, resources.displayMetrics
    ).roundToInt())
    private var running = false
    private var columns = 1
    private var labels: List<String> = emptyList()
    private var results: List<Int?> = emptyList()

    private fun cell() = TextView(context).apply {
        id = R.id.profile_site
        gravity = Gravity.CENTER
        textSize = 12f
        includeFontPadding = false
        setTextColor(normal)
        setPadding(px(3), px(5), px(3), px(5))
        background = GradientDrawable().apply {
            cornerRadius = px(9).toFloat()
            setColor(ColorUtils.setAlphaComponent(normal, 15))
        }
    }

    internal fun show(names: List<String>, values: List<Int?>, pending: Boolean = false) {
        if (names == labels && values == results && pending == running) return
        val single = names.size == 1
        while (childCount < names.size) addView(cell())
        if (childCount > names.size) removeViews(names.size, childCount - names.size)
        for (i in names.indices) {
            val ms = values.getOrNull(i)
            if (running == pending && names.size == labels.size && names[i] == labels.getOrNull(i) &&
                values.isEmpty() == results.isEmpty() &&
                ms == results.getOrNull(i)) continue
            val value = when {
                values.isEmpty() || (ms==null && !pending) -> "—"
                ms == null -> "…"
                ms == SiteBatch.TIMED_OUT -> context.getString(R.string.connection_test_timeout)
                ms < 0 -> context.getString(R.string.site_unavailable)
                else -> context.getString(R.string.available, ms)
            }
            val tint = when {
                ms == null -> normal
                ms < 0 -> color(R.color.site_failure)
                else -> color(R.color.next_active)
            }
            (getChildAt(i) as TextView).apply {
                text = SpannableStringBuilder(names[i]).apply {
                    append(if (single) "   " else "\n")
                    val offset = length
                    append(value)
                    setSpan(StyleSpan(Typeface.BOLD), offset, length, SPAN_EXCLUSIVE_EXCLUSIVE)
                    setSpan(RelativeSizeSpan(1.08f), offset, length, SPAN_EXCLUSIVE_EXCLUSIVE)
                    setSpan(ForegroundColorSpan(tint), offset, length, SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                contentDescription = if (ms == null) names[i] + " " + context.getString(
                    if (!pending) R.string.site_ready else R.string.connection_test_testing
                ) else null
            }
        }
        running = pending
        labels = names
        results = values
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val space = (width - paddingLeft - paddingRight).coerceAtLeast(0)
        columns = ((space + gap) / (cellWidth + gap)).coerceIn(1, childCount.coerceAtLeast(1))
        val slot = (space - (columns - 1) * gap) / columns
        var height = paddingTop + paddingBottom
        for (start in 0 until childCount step columns) {
            var row = 0
            for (i in start until minOf(start + columns, childCount)) {
                val view = getChildAt(i)
                view.measure(MeasureSpec.makeMeasureSpec(slot, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
                row = maxOf(row, view.measuredHeight)
            }
            height += row + if (start == 0) 0 else gap
        }
        setMeasuredDimension(width, resolveSize(height, heightMeasureSpec))
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        var y = paddingTop
        for (start in 0 until childCount step columns) {
            val indices = start until minOf(start + columns, childCount)
            val row = indices.maxOf { getChildAt(it).measuredHeight }
            for (i in indices) {
                val view = getChildAt(i)
                val x = paddingLeft + (i - start) * (view.measuredWidth + gap)
                view.layout(x, y, x + view.measuredWidth, y + row)
            }
            y += row + gap
        }
    }
}
