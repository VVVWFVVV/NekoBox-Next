package io.nekohasekai.sagernet.ui

import android.os.Bundle
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.updateLayoutParams
import androidx.recyclerview.widget.RecyclerView
import io.nekohasekai.sagernet.ui.appearance.FloatingPage
import io.nekohasekai.sagernet.ui.appearance.px
import androidx.appcompat.widget.Toolbar
import androidx.core.view.GravityCompat
import androidx.fragment.app.Fragment
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.ui.appearance.styleTabs

open class ToolbarFragment : Fragment {

    private val floatingContentId: Int

    constructor(contentLayoutId: Int, floatingContentId: Int = View.NO_ID) : super(contentLayoutId) {
        this.floatingContentId = floatingContentId
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View? {
        val view = super.onCreateView(inflater, container, state) ?: return null
        if (floatingContentId == View.NO_ID || (activity as? MainActivity)?.appearance?.modern != true) return view
        // The original root can itself become the header. Save its params before reparenting.
        val pageParams = view.layoutParams
        return FloatingPage(view.findViewById(floatingContentId)).apply { layoutParams = pageParams }
    }

    lateinit var toolbar: Toolbar

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        toolbar = view.findViewById(R.id.toolbar)
        toolbar.setNavigationIcon(R.drawable.ic_navigation_menu)
        if (activity is MainActivity) toolbar.setNavigationContentDescription(R.string.next_drawer)
        val host = activity as? ThemedActivity
        if (host?.appearance?.modern == true) {
            host.styleAppBar(view, host is MainActivity)
            view.styleTabs()
            if (host is MainActivity) {
                val navigation = requireNotNull(host.bottomNavigation)
                if (view is FloatingPage) {
                    val compact = resources.configuration.screenHeightDp < 500
                    toolbar.updateLayoutParams<ViewGroup.LayoutParams> {
                        height = view.px(if (compact) 48 else 58)
                    }
                    toolbar.setPaddingRelative(view.px(4), 0, view.px(4), 0)
                    (view.content as? RecyclerView)?.let(view::bind)
                    navigation.contentInsets.observe(viewLifecycleOwner, view::applyInsets)
                } else {
                    // Drawer-only pages include WebView and other fixed controls.
                    navigation.contentInsets.observe(viewLifecycleOwner) { safe ->
                        view.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                            setMargins(safe.left, safe.top, safe.right, safe.bottom)
                        }
                    }
                }
            }
        }
        toolbar.setNavigationOnClickListener { openDrawer() }
    }

    protected fun openDrawer() {
        (activity as MainActivity).binding.drawerLayout.openDrawer(GravityCompat.START)
    }

    open fun onKeyDown(ketCode: Int, event: KeyEvent) = false
    open fun onBackPressed(): Boolean = false
}
