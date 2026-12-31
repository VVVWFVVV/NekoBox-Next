package io.nekohasekai.sagernet.ui.appearance

import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.content.res.AppCompatResources
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.core.graphics.drawable.DrawableCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePadding
import com.google.android.material.tabs.TabLayout
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.ui.MainActivity

/** Use the drawer's destinations and labels so both navigation surfaces stay in sync. */
internal class NextNavigation(private val activity: MainActivity) {
    val row = LinearLayout(activity)
    private val compact = row.resources.configuration.screenHeightDp < 500
    private val barHeight = row.px(if (compact) 56 else 66)
    private val destinations = listOf(
        Triple(R.id.nav_configuration, R.id.next_configuration, R.drawable.ic_next_config),
        Triple(R.id.nav_group, R.id.next_group, R.drawable.ic_next_group),
        Triple(R.id.nav_route, R.id.next_route, R.drawable.ic_next_route),
        Triple(R.id.nav_settings, R.id.next_settings, R.drawable.ic_next_settings)
    )
    private val active = row.color(R.color.next_link)
    private val normal = row.color(R.color.next_muted)
    private val background = row.color(R.color.next_subtle)
    private val items = mutableMapOf<Int, TextView>()

    init {
        val binding = activity.binding
        binding.fab.visibility = View.GONE
        binding.fabProgress.visibility = View.GONE
        binding.stats.visibility = View.GONE
        row.background = NextSurface(row, 32)
        row.gravity = Gravity.CENTER
        val vertical = row.px(if (compact) 4 else 5)
        row.setPadding(row.px(6), vertical, row.px(6), vertical)
        binding.coordinator.addView(row, CoordinatorLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, barHeight
        ).apply { gravity = Gravity.BOTTOM })
        for ((destination, navId, icon) in destinations) {
            val item = TextView(activity).apply {
                id = navId
                val name = activity.navigation.menu.findItem(destination).title
                contentDescription = name
                if (!compact) text = name
                gravity = Gravity.CENTER
                textSize = 12f
                includeFontPadding = false
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                compoundDrawablePadding = px(3)
                isFocusable = true
                val drawable = requireNotNull(AppCompatResources.getDrawable(activity, icon)).mutate()
                drawable.setBounds(0, 0, px(23), px(23))
                setCompoundDrawables(null, drawable, null, null)
                setOnClickListener {
                    if (!isSelected) activity.displayFragmentWithId(destination)
                }
            }
            items[destination] = item
            row.addView(item, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        }
        layout(0, 0, 0)
        if (Build.VERSION.SDK_INT >= 35) {
            ViewCompat.setOnApplyWindowInsetsListener(binding.coordinator) { _, insets ->
                val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
                layout(bars.left, bars.right, bars.bottom)
                // Children still receive status bar and IME insets. Navigation space is reserved here.
                WindowInsetsCompat.Builder(insets)
                    .setInsets(WindowInsetsCompat.Type.navigationBars(), androidx.core.graphics.Insets.NONE)
                    .build()
            }
        }
        activity.navigation.apply {
            setBackgroundColor(row.color(R.color.next_surface))
            itemHorizontalPadding = row.px(24)
        }
    }

    private fun layout(left: Int, right: Int, bottom: Int) {
        val gap = row.px(if (compact) 4 else 10)
        row.updateLayoutParams<CoordinatorLayout.LayoutParams> {
            setMargins(left + row.px(16), 0, right + row.px(16), bottom + gap)
        }
        activity.binding.fragmentHolder.updateLayoutParams<CoordinatorLayout.LayoutParams> {
            setMargins(left, 0, right, bottom + barHeight + gap * 2)
        }
    }

    fun select(destination: Int) {
        items.forEach { (id, view) ->
            view.isSelected = id == destination
            val color = if (view.isSelected) active else normal
            view.setTextColor(color)
            DrawableCompat.setTint(view.compoundDrawables[1], color)
            val pill = GradientDrawable().apply {
                cornerRadius = row.px(28).toFloat()
                setColor(if (view.isSelected) background else 0)
            }
            view.background = RippleDrawable(ColorStateList.valueOf(0x24377cff), pill, null)
        }
    }
}

internal fun View.styleTabs() {
    for (id in intArrayOf(R.id.group_tab, R.id.tools_tab)) {
        val tabs = findViewById<TabLayout>(id) ?: continue
        tabs.background = null
        tabs.elevation = 0f
        tabs.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            leftMargin = px(12)
            rightMargin = px(12)
            bottomMargin = px(4)
        }
        tabs.setTabTextColors(color(R.color.next_muted), color(R.color.next_link))
        tabs.setSelectedTabIndicator(GradientDrawable().apply {
            setColor(color(R.color.next_accent))
            cornerRadius = px(4).toFloat()
            setSize(px(24), px(3))
        })
    }
    for (id in intArrayOf(R.id.group_list, R.id.route_list)) {
        findViewById<View>(id)?.updatePadding(left = px(12), right = px(12))
    }
}
