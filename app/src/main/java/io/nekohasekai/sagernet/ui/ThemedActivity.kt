package io.nekohasekai.sagernet.ui

import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.widget.TextView
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.google.android.material.appbar.AppBarLayout
import com.google.android.material.snackbar.Snackbar
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.utils.Theme
import io.nekohasekai.sagernet.ui.appearance.Appearance
import io.nekohasekai.sagernet.ui.appearance.GlassBackdrop
import io.nekohasekai.sagernet.ui.appearance.px
import android.view.View
import androidx.appcompat.widget.Toolbar
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.preference.PreferenceFragmentCompat
import io.nekohasekai.sagernet.ui.appearance.stylePreferences

abstract class ThemedActivity : AppCompatActivity {
    constructor() : super()
    constructor(contentLayoutId: Int) : super(contentLayoutId)

    var themeResId = 0
    var uiMode = 0
    open val isDialog = false
    val appearance by lazy { Appearance.read() }
    internal var backdrop: GlassBackdrop? = null
        private set

    override fun onCreate(savedInstanceState: Bundle?) {
        if (appearance.modern && !isDialog) {
            setTheme(R.style.Theme_SagerNet_Next)
            supportFragmentManager.registerFragmentLifecycleCallbacks(
                object : FragmentManager.FragmentLifecycleCallbacks() {
                    override fun onFragmentViewCreated(fm: FragmentManager, f: Fragment, v: View, state: Bundle?) {
                        if (f is PreferenceFragmentCompat) f.stylePreferences()
                    }
                }, true
            )
        } else if (!isDialog) {
            Theme.apply(this)
        } else {
            Theme.applyDialog(this)
        }
        Theme.applyNightTheme()

        super.onCreate(savedInstanceState)

        uiMode = resources.configuration.uiMode
        if (appearance.glass && !isDialog) {
            val host = findViewById<View>(android.R.id.content)
            backdrop = GlassBackdrop(this, host)
            host.background = backdrop
        }

        if (Build.VERSION.SDK_INT >= 35 && !(this is MainActivity && appearance.modern)) {
            ViewCompat.setOnApplyWindowInsetsListener(findViewById(android.R.id.content)) { _, insets ->
                val top = insets.getInsets(WindowInsetsCompat.Type.systemBars()).top
                findViewById<AppBarLayout>(R.id.appbar)?.apply {
                    updatePadding(top = top)
//                Logs.w("appbar $top")
                }
//            findViewById<NavigationView>(R.id.nav_view)?.apply {
//                updatePadding(top = top)
//            }
                insets
            }
        }
    }

    override fun onContentChanged() {
        super.onContentChanged()
        if (!isDialog && appearance.modern) {
            findViewById<View>(R.id.appbar)?.let { styleAppBar(it, false) }
        }
    }

    internal fun styleAppBar(view: View, large: Boolean) {
        val bar = view.findViewById<AppBarLayout>(R.id.appbar) ?: return
        val toolbar = bar.findViewById<Toolbar>(R.id.toolbar) ?: return
        bar.stateListAnimator = null
        bar.elevation = 0f
        bar.background = null
        toolbar.background = null
        toolbar.elevation = 0f
        if (large && resources.configuration.screenHeightDp >= 500) {
            toolbar.layoutParams = toolbar.layoutParams.apply { height = toolbar.px(68) }
            toolbar.setTitleTextAppearance(this, R.style.NextTitle)
        }
        ViewCompat.requestApplyInsets(bar)
    }

    override fun setTheme(resId: Int) {
        super.setTheme(resId)

        themeResId = resId
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)

        if (newConfig.uiMode != uiMode) {
            uiMode = newConfig.uiMode
            ActivityCompat.recreate(this)
        }
    }

    fun snackbar(@StringRes resId: Int): Snackbar = snackbar("").setText(resId)
    fun snackbar(text: CharSequence): Snackbar = snackbarInternal(text).apply {
        view.findViewById<TextView>(com.google.android.material.R.id.snackbar_text).apply {
            maxLines = 10
        }
    }

    internal open fun snackbarInternal(text: CharSequence): Snackbar = throw NotImplementedError()

}
