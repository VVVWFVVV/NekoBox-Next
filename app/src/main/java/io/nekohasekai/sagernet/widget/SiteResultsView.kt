package io.nekohasekai.sagernet.widget

import android.content.Context
import android.graphics.Typeface
import android.text.TextUtils
import android.util.AttributeSet
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.view.isVisible
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.bg.proto.SiteBatch
import io.nekohasekai.sagernet.ui.MainActivity
import io.nekohasekai.sagernet.ui.SiteReport
import io.nekohasekai.sagernet.ui.appearance.color
import io.nekohasekai.sagernet.ui.appearance.hostActivity
import io.nekohasekai.sagernet.ui.appearance.px

/** Shared by the classic bottom bar and both floating panels. Traffic ticks
 * never recreate these rows, change their scroll position or write their text. */
class SiteResultsView(context: Context, attrs: AttributeSet?) : LinearLayout(context, attrs) {
    private val compact = resources.configuration.screenHeightDp < 500
    private val wide = compact && resources.configuration.screenWidthDp >= 540
    private val rowHeight = px(if (compact) 19 else 28)
    private val host get() = context.hostActivity() as MainActivity
    private val rows = LinearLayout(context).apply {
        orientation = VERTICAL
        setOnClickListener { host.testConnection() }
    }
    private val viewport = object : ScrollView(context) {
        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            // Keep the edge between rows, including at fractional display densities.
            val cap = rowHeight * if (resources.configuration.screenHeightDp < 640) 3 else 5
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(
                minOf(cap, MeasureSpec.getSize(heightMeasureSpec).takeIf { it > 0 } ?: cap),
                MeasureSpec.AT_MOST
            ))
        }
    }.apply {
        id = R.id.site_scroll
        isSaveEnabled = false
        isVerticalScrollBarEnabled = true
        isNestedScrollingEnabled = false
        overScrollMode = OVER_SCROLL_IF_CONTENT_SCROLLS
        addView(rows, android.widget.FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }
    private val expand = TextView(context).apply {
        id = R.id.site_expand
        gravity = Gravity.CENTER
        textSize = 14f
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        minHeight = px(if (compact && !wide) 36 else 48)
        isFocusable = true
        setPaddingRelative(px(8), 0, px(8), 0)
        setOnClickListener { host.siteTests.toggle() }
        val attrs = context.obtainStyledAttributes(intArrayOf(android.R.attr.selectableItemBackground))
        background = attrs.getDrawable(0)
        attrs.recycle()
    }
    private var last: SiteReport? = null

    init {
        orientation = if (wide) HORIZONTAL else VERTICAL
        gravity = Gravity.CENTER_VERTICAL
        addView(viewport, if (wide) LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
            else LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        addView(expand, LayoutParams(if (wide) LayoutParams.WRAP_CONTENT else LayoutParams.MATCH_PARENT,
            LayoutParams.WRAP_CONTENT))
        visibility = GONE
    }

    private fun cell(idRes: Int): TextView = TextView(context).apply {
        id = idRes
        textSize = if (compact) 12f else 14f
        gravity = Gravity.CENTER_VERTICAL
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        includeFontPadding = false
        minHeight = rowHeight
    }

    private fun row() = LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        addView(cell(R.id.site_result_name), LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        addView(cell(R.id.site_result_value).apply {
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setPaddingRelative(px(8), 0, px(4), 0)
        })
    }

    internal fun show(report: SiteReport?, normal: Int, modern: Boolean) {
        isVisible = report != null
        if (report == null) {
            rows.removeAllViews()
            last = null
            return
        }
        if (last?.sites !== report.sites || last?.expanded != report.expanded) viewport.scrollTo(0, 0)
        last = report
        expand.isVisible = report.sites.size > 3
        expand.setTextColor(if (modern) color(R.color.next_link) else normal)
        expand.text = if (report.expanded) context.getString(R.string.site_collapse)
            else context.getString(R.string.site_expand, report.sites.size)
        val count = report.visibleCount
        while (rows.childCount < count) rows.addView(row())
        if (rows.childCount > count) rows.removeViews(count, rows.childCount - count)
        val labels = report.sites.map { it.label }
        val repetitions = labels.groupingBy { it }.eachCount()
        for (i in 0 until count) {
            val line = rows.getChildAt(i) as ViewGroup
            val label = labels[i].ifEmpty { "#${i + 1}" }
            val ms = report.results.getOrNull(i)
            (line.getChildAt(0) as TextView).apply {
                text = if ((repetitions[label] ?: 0) > 1) "${i + 1}. $label" else label
                setTextColor(normal)
            }
            (line.getChildAt(1) as TextView).apply {
                text = when {
                    report.results.isEmpty() -> context.getString(R.string.site_ready)
                    ms == null -> context.getString(R.string.connection_test_testing)
                    ms == SiteBatch.TIMED_OUT -> context.getString(R.string.connection_test_timeout)
                    ms < 0 -> context.getString(R.string.site_unavailable)
                    else -> context.getString(R.string.site_latency, ms)
                }
                setTextColor(when {
                    !modern || ms == null -> normal
                    ms >= 0 -> color(R.color.next_active)
                    else -> color(R.color.site_failure)
                })
            }
        }
    }
}
