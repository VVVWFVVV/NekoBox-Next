package io.nekohasekai.sagernet.ui.appearance

import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.RippleDrawable
import android.text.TextUtils
import android.annotation.SuppressLint
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.CheckedTextView
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.ListView
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.content.res.AppCompatResources
import androidx.appcompat.view.ContextThemeWrapper
import androidx.appcompat.widget.ListPopupWindow
import androidx.appcompat.widget.PopupMenu
import androidx.appcompat.widget.SearchView
import androidx.appcompat.widget.Toolbar
import androidx.core.view.isVisible
import androidx.lifecycle.LifecycleOwner
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.ui.MainActivity

/** Only the glass configuration page replaces the standard toolbar contents. */
internal class GlassConfigurationBar(
    activity: MainActivity,
    toolbar: Toolbar,
    owner: LifecycleOwner,
    openDrawer: () -> Unit,
    scrollToSelection: () -> Unit,
    listener: PopupMenu.OnMenuItemClickListener,
    private val select: (Int) -> Unit
) : FrameLayout(activity) {
    private val drawer = icon(R.id.glass_drawer, R.drawable.ic_navigation_menu, R.string.next_drawer)
    private val title = label(R.id.glass_configuration).apply {
        setText(R.string.menu_configuration)
        textSize = 16f
    }
    private val group = label(R.id.glass_group).apply {
        setTextColor(color(R.color.next_link))
        val arrow = AppCompatResources.getDrawable(context, R.drawable.ic_next_chevron)!!.mutate()
        arrow.setTint(currentTextColor)
        setCompoundDrawablesRelativeWithIntrinsicBounds(null, null, arrow, null)
        compoundDrawablePadding = px(2)
        accessibilityLiveRegion = ACCESSIBILITY_LIVE_REGION_POLITE
    }
    private val magnifier = icon(R.id.action_search, androidx.appcompat.R.drawable.abc_ic_search_api_material,
        android.R.string.search_go)
    private val add = icon(R.id.action_add, R.drawable.ic_action_note_add, R.string.add_profile)
    private val more = icon(R.id.action_misc, R.drawable.ic_baseline_more_vert_24, R.string.next_more)
    private val back = icon(R.id.glass_search_back, R.drawable.baseline_arrow_back_24,
        androidx.appcompat.R.string.abc_action_bar_up_description)
    private val actions = listOf(drawer, title, group, magnifier, add, more)
    // Dismiss synchronously on rotation. A framework exit transition can outlive
    // the old activity window even if dismiss() is called during onPause.
    private val popupContext = ContextThemeWrapper(context, R.style.NextPopupTheme)
    private val addPopup = PopupMenu(popupContext, add).apply {
        inflate(R.menu.profile_add_actions)
        setOnMenuItemClickListener(listener)
    }
    private val morePopup = PopupMenu(popupContext, more).apply {
        inflate(R.menu.profile_misc_actions)
        setOnMenuItemClickListener(listener)
    }
    val menu get() = morePopup.menu
    private var groups = emptyList<String>()
    private var selection = -1
    private var dropdown: ListPopupWindow? = null
    private val close = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() = closeSearch()
    }
    val search = SearchView(context).apply {
        id = R.id.glass_search
        setIconifiedByDefault(false)
        maxWidth = Int.MAX_VALUE
        isSaveEnabled = false
        background = NextSurface(this, 13)
        visibility = GONE
    }

    init {
        toolbar.title = null
        toolbar.navigationIcon = null
        toolbar.setPadding(0, 0, 0, 0)
        toolbar.setContentInsetsRelative(0, 0)
        toolbar.addView(this, Toolbar.LayoutParams(LayoutParams.MATCH_PARENT, px(48), Gravity.CENTER_VERTICAL))
        for (child in actions + back) {
            val end = child === more || child === add || child === magnifier
            val gravity = if (end) Gravity.END else if (child === group) Gravity.CENTER_HORIZONTAL else Gravity.START
            addView(child, LayoutParams(LayoutParams.WRAP_CONTENT, px(48), gravity or Gravity.CENTER_VERTICAL))
        }
        addView(search, LayoutParams(LayoutParams.MATCH_PARENT, px(46), Gravity.CENTER_VERTICAL))
        back.isVisible = false
        activity.onBackPressedDispatcher.addCallback(owner, close)
        back.setOnClickListener { closeSearch() }
        drawer.setOnClickListener { openDrawer() }
        title.setOnClickListener { scrollToSelection() }
        more.setOnClickListener { morePopup.show() }
        add.setOnClickListener { addPopup.show() }
        group.setOnClickListener { showGroups() }
        bindGroupSwipe()
        magnifier.setOnClickListener {
            actions.forEach { it.isVisible = false }
            close.isEnabled = true
            back.isVisible = true
            search.isVisible = true
            search.onActionViewExpanded()
        }
        search.setOnQueryTextFocusChangeListener { _, focused -> if (!focused) closeSearch() }
        render(emptyList(), -1)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun bindGroupSwipe() {
        val threshold = maxOf(px(24), ViewConfiguration.get(context).scaledTouchSlop * 2)
        var startX = 0f
        var startY = 0f
        var single = false
        group.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = event.x
                    startY = event.y
                    single = true
                }
                MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_CANCEL -> single = false
                MotionEvent.ACTION_UP -> {
                    val dx = event.x - startX
                    val dy = event.y - startY
                    if (single && kotlin.math.abs(dx) < threshold && kotlin.math.abs(dy) < threshold) {
                        view.performClick()
                    } else if (single) {
                        val target = NavigationMotion.swipeTarget(selection, groups.size, dx, dy,
                            threshold, layoutDirection == LAYOUT_DIRECTION_RTL)
                        if (target != selection) select(target)
                    }
                }
            }
            view.isPressed = single && event.actionMasked != MotionEvent.ACTION_UP
            true
        }
    }

    fun closeSearch() {
        if (!close.isEnabled) return
        close.isEnabled = false
        search.onActionViewCollapsed()
        search.isVisible = false
        back.isVisible = false
        actions.forEach { it.isVisible = true }
    }

    private fun icon(viewId: Int, image: Int, description: Int) = ImageButton(context).apply {
        id = viewId
        setImageResource(image)
        scaleType = ImageView.ScaleType.CENTER_INSIDE
        imageTintList = ColorStateList.valueOf(color(R.color.next_text))
        contentDescription = context.getString(description)
        isFocusable = true
        setPadding(0, 0, 0, 0)
    }

    private fun label(viewId: Int) = TextView(context).apply {
        id = viewId
        textSize = 15f
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        setTextColor(color(R.color.next_text))
        gravity = Gravity.CENTER
        isSingleLine = true
        ellipsize = TextUtils.TruncateAt.END
        isFocusable = true
    }

    private var lastWidth = -1
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        if (width != lastWidth) {
            val widths = GlassBarWidths(width, ::px)
            val size = widths.icon
            val inset = (px(48) - size) / 2 + px(2)
            for (child in actions + back) {
                if (child is ImageButton) child.layoutParams.width = size
                val old = (child.background as? InsetDrawable)?.drawable
                val glass = old ?: run {
                    val mask = GradientDrawable().apply {
                        cornerRadius = px(13).toFloat()
                        setColor(Color.WHITE)
                    }
                    RippleDrawable(ColorStateList.valueOf(0x30377cff), NextSurface(child, 13), mask)
                }
                child.background = InsetDrawable(glass, px(2), inset, px(2), inset)
                child.elevation = px(3).toFloat()
                val padding = if (child is TextView) px(10) else 0
                child.setPadding(padding, 0, padding, 0)
            }
            title.maxWidth = widths.title
            group.maxWidth = widths.group
            // FrameLayout resolves relative margins before onMeasure. Set physical
            // margins here so a fresh measure (including a resize) uses them immediately.
            val rtl = layoutDirection == LAYOUT_DIRECTION_RTL
            fun offset(child: View, start: Int = 0, end: Int = 0) {
                val params = child.layoutParams as LayoutParams
                params.leftMargin = if (rtl) end else start
                params.rightMargin = if (rtl) start else end
            }
            offset(title, start = size)
            offset(add, end = size)
            offset(magnifier, end = size * 2)
            offset(search, start = size)
            lastWidth = width
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    fun render(names: List<String>, index: Int) {
        if (groups != names || selection != index) dropdown?.dismiss()
        groups = names
        selection = index
        val current = names.getOrNull(index)
        group.text = current ?: context.getString(R.string.group_default)
        group.contentDescription = context.getString(R.string.next_select_group, group.text)
        group.isEnabled = current != null
    }

    private fun showGroups() {
        if (groups.isEmpty() || dropdown?.isShowing == true) return
        val names = groups
        val choices = object : ArrayAdapter<String>(context, android.R.layout.simple_list_item_single_choice, names) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                return (super.getView(position, convertView, parent) as CheckedTextView).apply {
                    id = R.id.glass_group_option
                    isSingleLine = false
                    maxLines = Int.MAX_VALUE
                    ellipsize = null
                    minHeight = px(48)
                    layoutParams.height = ViewGroup.LayoutParams.WRAP_CONTENT
                    gravity = Gravity.CENTER_VERTICAL
                    setPaddingRelative(px(16), px(10), px(12), px(10))
                    setTextColor(color(if (position == selection) R.color.next_link else R.color.next_text))
                    textSize = 16f
                }
            }
        }
        val span = minOf(width, px(340))
        dropdown = ListPopupWindow(popupContext).apply {
            anchorView = group
            isModal = true
            width = span
            setDropDownGravity(Gravity.LEFT)
            horizontalOffset = (group.width - span) / 2
            verticalOffset = px(4)
            setBackgroundDrawable(GradientDrawable().apply {
                setColor(color(R.color.next_surface))
                cornerRadius = px(18).toFloat()
                setStroke(px(1), color(R.color.next_outline))
            })
            setAdapter(choices)
            setOnItemClickListener { _, _, position, _ ->
                dismiss()
                if (names == groups) select(position)
            }
            setOnDismissListener { dropdown = null }
            show()
            listView?.apply {
                choiceMode = ListView.CHOICE_MODE_SINGLE
                setItemChecked(selection, true)
                setSelection(selection)
            }
        }
    }

    fun dismissMenus() {
        dropdown?.dismiss()
        addPopup.dismiss()
        morePopup.dismiss()
    }
}
