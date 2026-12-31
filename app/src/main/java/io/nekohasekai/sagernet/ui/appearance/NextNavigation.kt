package io.nekohasekai.sagernet.ui.appearance

import android.animation.ValueAnimator
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.animation.AnimationUtils
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePadding
import androidx.lifecycle.MutableLiveData
import com.google.android.material.tabs.TabLayout
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.ui.MainActivity
import kotlin.math.abs

/** Center the entire icon/label group while retaining the full touch area at all heights. */
private class NavigationItem(activity: MainActivity, icon: Int, name: CharSequence?, compact: Boolean) :
    LinearLayout(activity) {
    private val symbol = ImageView(context).apply {
        setImageResource(icon)
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    private val caption = TextView(context).apply {
        text = name
        textSize = 12f
        includeFontPadding = false
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        gravity = Gravity.CENTER
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER
        isFocusable = true
        contentDescription = name
        addView(symbol, px(21), px(21))
        if (!compact && caption.lineHeight + px(25) <= px(NavigationSize.HEIGHT.first)) {
            addView(caption, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = px(2)
            })
        }
        background = RippleDrawable(ColorStateList.valueOf(0x24377cff), null, GradientDrawable().apply {
            cornerRadius = px(36).toFloat()
            setColor(Color.WHITE)
        })
    }

    fun tint(color: Int) {
        caption.setTextColor(color)
        symbol.imageTintList = ColorStateList.valueOf(color)
    }
}

/** Only this row intercepts swipes. The pager, drag sorting and drawer keep their own gestures. */
private class NavigationRow(activity: MainActivity, val navigate: (Int) -> Unit) : LinearLayout(activity) {
    private val pill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = color(R.color.next_subtle) }
    private val inset = px(3).toFloat()
    private var position = -1f
    private var selectedIndex = -1
    private var movement: ValueAnimator? = null
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private var x0 = 0f
    private var y0 = 0f
    private var single = false
    val rtl get() = layoutDirection == LAYOUT_DIRECTION_RTL

    fun select(index: Int, animate: Boolean) {
        movement?.cancel()
        selectedIndex = index
        if (animate && position >= 0f && index >= 0 && isLaidOut) {
            movement = ValueAnimator.ofFloat(position, index.toFloat()).apply {
                duration = resources.getInteger(R.integer.next_slide_duration).toLong()
                interpolator = AnimationUtils.loadInterpolator(context, android.R.interpolator.fast_out_slow_in)
                addUpdateListener {
                    position = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        } else {
            position = index.toFloat()
            invalidate()
        }
    }

    override fun dispatchDraw(canvas: Canvas) {
        if (position >= 0f && childCount > 0) {
            val slot = (width - paddingLeft - paddingRight).toFloat() / childCount
            val left = paddingLeft + slot * (if (rtl) childCount - 1 - position else position)
            val radius = (height / 2f - inset).coerceAtLeast(0f)
            canvas.drawRoundRect(left, inset, left + slot, height - inset, radius, radius, pill)
        }
        super.dispatchDraw(canvas)
    }

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                x0 = event.x
                y0 = event.y
                single = true
            }
            MotionEvent.ACTION_POINTER_DOWN -> single = false
            MotionEvent.ACTION_MOVE -> if (single) {
                val dx = abs(event.x - x0)
                val dy = abs(event.y - y0)
                if (dx > slop && dx > dy * 1.5f) return true
            }
        }
        return false
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_DOWN -> single = false
            MotionEvent.ACTION_UP -> if (single) {
                val target = NavigationMotion.swipeTarget(selectedIndex, childCount,
                    event.x - x0, event.y - y0, maxOf(px(36), slop * 2), rtl)
                if (target != selectedIndex) navigate(target)
            }
        }
        return true
    }

    override fun onDetachedFromWindow() {
        movement?.cancel()
        super.onDetachedFromWindow()
    }
}

internal class NextNavigation(private val activity: MainActivity) {
    private val destinations = listOf(
        Triple(R.id.nav_configuration, R.id.next_configuration, R.drawable.ic_next_config),
        Triple(R.id.nav_group, R.id.next_group, R.drawable.ic_next_group),
        Triple(R.id.nav_route, R.id.next_route, R.drawable.ic_next_route),
        Triple(R.id.nav_settings, R.id.next_settings, R.drawable.ic_next_settings)
    )
    private val strip = NavigationRow(activity) { activity.displayFragmentWithId(destinations[it].first) }
    val row: View get() = strip
    private val compact = row.resources.configuration.screenHeightDp < 500
    private val active = row.color(R.color.next_link)
    private val normal = row.color(R.color.next_muted)
    private val items = mutableMapOf<Int, NavigationItem>()
    private var bars = Insets.NONE
    val contentInsets = MutableLiveData<Insets>()
    var size = activity.appearance.navigation
        set(value) {
            if (value == field) return
            field = value
            layout()
        }

    init {
        val binding = activity.binding
        // Detach the classic control from StatsBar. Keep its service animations,
        // progress indicator, permission handling and accessibility labels.
        binding.fab.apply {
            isVisible = false
            nextFocusDownId = R.id.next_configuration
            shapeAppearanceModel = shapeAppearanceModel.toBuilder()
                .setAllCornerSizes(px(6).toFloat()).build()
            backgroundTintList = ColorStateList(
                arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                intArrayOf(color(R.color.next_active), color(R.color.next_accent))
            )
            imageTintList = ColorStateList.valueOf(color(R.color.next_surface))
            if (activity.appearance.glass) useGlass()
            updateLayoutParams<CoordinatorLayout.LayoutParams> {
                anchorId = View.NO_ID
                gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            }
        }
        binding.fabProgress.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        binding.fabProgress.alpha = 0f
        binding.stats.visibility = View.GONE
        strip.id = R.id.next_bar
        strip.background = NextSurface(strip, 36)
        strip.elevation = row.px(8).toFloat()
        strip.gravity = Gravity.CENTER
        strip.setPadding(row.px(4), 0, row.px(4), 0)
        binding.coordinator.addView(strip, CoordinatorLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, row.px(size.heightDp(compact))
        ).apply { gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL })
        for ((destination, navId, icon) in destinations) {
            val name = activity.navigation.menu.findItem(destination).title
            val item = NavigationItem(activity, icon, name, compact).apply {
                id = navId
                setOnClickListener {
                    if (!isSelected) activity.displayFragmentWithId(destination)
                }
            }
            items[destination] = item
            strip.addView(item, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        }
        layout()
        val window = activity.window
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT < 35) {
            if (Build.VERSION.SDK_INT >= 23) window.statusBarColor = Color.TRANSPARENT
            if (Build.VERSION.SDK_INT >= 26) window.navigationBarColor = Color.TRANSPARENT
        }
        ViewCompat.setOnApplyWindowInsetsListener(binding.coordinator) { _, insets ->
            bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            layout()
            // Propagate IME insets. Each destination handles navigation space once.
            WindowInsetsCompat.Builder(insets)
                .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.NONE)
                .build()
        }
        binding.coordinator.addOnLayoutChangeListener { _, l, _, r, _, oldL, _, oldR, _ ->
            if (r - l != oldR - oldL) layout()
        }
        activity.navigation.apply {
            setBackgroundColor(row.color(R.color.next_surface))
            itemHorizontalPadding = row.px(24)
        }
    }

    private fun layout() {
        val measured = activity.binding.coordinator.width.takeIf { it > 0 }
            ?: row.px(row.resources.configuration.screenWidthDp)
        val available = measured - bars.left - bars.right
        val minimum = destinations.size * row.px(48) + row.paddingLeft + row.paddingRight
        val target = size.widthPx(available, minimum, row.px(420))
        val barHeight = row.px(size.heightDp(compact))
        val offsets = NavigationOffsets(compact, bars.bottom, barHeight, row::px)
        row.updateLayoutParams<CoordinatorLayout.LayoutParams> {
            width = target
            height = barHeight
            setMargins(bars.left, 0, bars.right, offsets.barBottom)
        }
        val button = activity.binding.fab
        button.customSize = offsets.buttonSize
        button.updateLayoutParams<CoordinatorLayout.LayoutParams> {
            setMargins(bars.left, 0, bars.right, offsets.buttonBottom)
        }
        val safe = Insets.of(bars.left, bars.top, bars.right, offsets.contentBottom(button.isVisible))
        if (safe != contentInsets.value) contentInsets.value = safe
    }

    private fun index(id: Int) = destinations.indexOfFirst { it.first == id }

    fun direction(from: Int, to: Int) = NavigationMotion.direction(index(from), index(to), strip.rtl)

    fun select(destination: Int, animate: Boolean = false) {
        val showButton = destination == R.id.nav_configuration
        if (activity.binding.fab.isVisible != showButton) {
            activity.binding.fab.isVisible = showButton
            // A delayed progress animation can start while another page is visible.
            activity.binding.fabProgress.alpha = if (showButton) 1f else 0f
            layout()
        }
        strip.select(index(destination), animate)
        items.forEach { (id, view) ->
            view.isSelected = id == destination
            view.tint(if (view.isSelected) active else normal)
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
