package io.nekohasekai.sagernet.ui.appearance

import android.graphics.Canvas
import android.graphics.Rect
import android.view.View
import androidx.core.view.updatePadding
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.PreferenceGroupAdapter
import androidx.recyclerview.widget.RecyclerView

/** Group native preferences without replacing their adapters, accessibility semantics or listeners. */
internal fun PreferenceFragmentCompat.stylePreferences() {
    setDivider(null)
    val list = listView
    list.updatePadding(left = list.px(16), right = list.px(16), bottom = list.px(20))
    list.clipToPadding = false
    list.addItemDecoration(PreferencePanels(list))
    (parentFragment?.view as? FloatingPage)?.bind(list)
}

private class PreferencePanels(list: RecyclerView) : RecyclerView.ItemDecoration() {
    private val surface = NextSurface(list)

    private fun heading(view: View, parent: RecyclerView): Boolean {
        val index = parent.getChildAdapterPosition(view)
        val adapter = parent.adapter as? PreferenceGroupAdapter ?: return false
        return index >= 0 && index < adapter.itemCount && adapter.getItem(index) is PreferenceCategory
    }

    override fun getItemOffsets(outRect: Rect, view: View, parent: RecyclerView, state: RecyclerView.State) {
        if (heading(view, parent)) outRect.top = parent.px(6)
    }

    override fun onDraw(canvas: Canvas, parent: RecyclerView, state: RecyclerView.State) {
        var start: Int? = null
        var end = 0
        fun finish() {
            val top = start ?: return
            surface.setBounds(parent.paddingLeft, top, parent.width - parent.paddingRight, end)
            surface.draw(canvas)
            start = null
        }
        for (i in 0 until parent.childCount) {
            val child = parent.getChildAt(i)
            if (heading(child, parent)) {
                finish()
            } else {
                if (start == null) start = child.y.toInt()
                end = child.y.toInt() + child.height
            }
        }
        finish()
    }
}
