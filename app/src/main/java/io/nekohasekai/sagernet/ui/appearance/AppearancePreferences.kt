package io.nekohasekai.sagernet.ui.appearance

import android.content.ActivityNotFoundException
import android.net.Uri
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.ActivityCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import io.nekohasekai.sagernet.Key
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.database.DataStore
import io.nekohasekai.sagernet.database.preference.PublicDatabase
import io.nekohasekai.sagernet.ui.MainActivity
import io.nekohasekai.sagernet.ui.ThemedActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal class AppearancePreferences(private val fragment: PreferenceFragmentCompat) {
    private val picker = fragment.registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) changeWallpaper(uri)
    }
    private val activity get() = fragment.requireActivity() as ThemedActivity
    private val store get() = DataStore.configurationStore
    private fun row(key: String) = requireNotNull(fragment.findPreference<Preference>(key))

    fun bind() {
        val appearance = activity.appearance
        val names = arrayOf(R.string.style_classic, R.string.style_miuix, R.string.style_glass)
            .map { fragment.getString(it) }.toTypedArray()
        row(Key.INTERFACE_STYLE).apply {
            summary = names[appearance.style.ordinal]
            setOnPreferenceClickListener {
                MaterialAlertDialogBuilder(activity)
                    .setTitle(R.string.interface_style)
                    .setSingleChoiceItems(names, appearance.style.ordinal) { dialog, index ->
                        dialog.dismiss()
                        val style = InterfaceStyle.entries[index]
                        if (style != appearance.style) {
                            store.putString(Key.INTERFACE_STYLE, style.id)
                            ActivityCompat.recreate(activity)
                        }
                    }
                    .setNegativeButton(android.R.string.cancel, null)
                    .show()
                true
            }
        }
        row(Key.APP_THEME).isVisible = !appearance.modern
        row(Key.SHOW_BOTTOM_BAR).isVisible = !appearance.modern
        row("navigationSize").apply {
            // Restored children create preferences during super.onCreate, before the bar exists.
            val host = activity as? MainActivity
            isVisible = appearance.modern && host != null
            summary = sizeSummary(host?.bottomNavigation?.size ?: appearance.navigation)
            setOnPreferenceClickListener {
                val bar = host?.bottomNavigation ?: return@setOnPreferenceClickListener false
                adjustNavigation(this, bar)
                true
            }
        }
        row(Key.GLASS_TRANSPARENCY).apply {
            isVisible = appearance.glass
            summary = context.getString(R.string.interface_opacity,
                activity.backdrop?.transparency ?: appearance.transparency)
            setOnPreferenceClickListener {
                adjustTransparency(this)
                true
            }
        }
        row("chooseWallpaper").apply {
            isVisible = appearance.glass
            setSummary(if (Wallpaper.exists(context)) R.string.wallpaper_custom else R.string.wallpaper_default)
            setOnPreferenceClickListener {
                try {
                    picker.launch(arrayOf("image/*"))
                } catch (_: ActivityNotFoundException) {
                    Toast.makeText(context, R.string.file_manager_missing, Toast.LENGTH_LONG).show()
                }
                true
            }
        }
        row("resetWallpaper").apply {
            isVisible = appearance.glass && Wallpaper.exists(context)
            setOnPreferenceClickListener {
                changeWallpaper(null)
                true
            }
        }
    }

    private fun changeWallpaper(uri: Uri?) {
        val context = activity.applicationContext
        val choose = row("chooseWallpaper")
        val reset = row("resetWallpaper")
        val before = choose.summary
        choose.isEnabled = false
        reset.isEnabled = false
        choose.setSummary(R.string.wallpaper_busy)
        fragment.viewLifecycleOwner.lifecycleScope.launch {
            try {
                if (uri == null) check(Wallpaper.remove(context)) else Wallpaper.save(context, uri)
                ActivityCompat.recreate(activity)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                val msg = if (uri == null) R.string.wallpaper_reset_failed else R.string.wallpaper_failed
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            } finally {
                choose.isEnabled = true
                reset.isEnabled = true
                choose.summary = before
            }
        }
    }

    private fun sizeSummary(size: NavigationSize) = fragment.getString(
        R.string.next_navigation_summary, size.widthPercent, size.heightDp
    )

    private fun adjustNavigation(preference: Preference, bar: NextNavigation) {
        val host = activity
        val original = bar.size
        val panel = LinearLayout(host).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(24), px(16), px(24), 0)
        }
        fun slider(idRes: Int, name: Int, format: Int, range: IntRange, initial: Int, change: (Int) -> Unit): SeekBar {
            val caption = LinearLayout(host).apply { gravity = Gravity.CENTER_VERTICAL }
            caption.addView(TextView(host).apply {
                setText(name)
                textSize = 16f
                setTextColor(color(R.color.next_text))
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            val value = TextView(host).apply {
                textSize = 17f
                setTextColor(color(R.color.next_accent))
                text = host.getString(format, initial)
            }
            caption.addView(value)
            panel.addView(caption)
            return SeekBar(host).apply {
                id = idRes
                contentDescription = host.getString(name)
                max = range.last - range.first
                progress = initial - range.first
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onStartTrackingTouch(bar: SeekBar) = Unit
                    override fun onStopTrackingTouch(bar: SeekBar) = Unit
                    override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) {
                        val current = progress + range.first
                        value.text = host.getString(format, current)
                        change(current)
                    }
                })
                panel.addView(this, ViewGroup.LayoutParams.MATCH_PARENT, px(48))
            }
        }
        val width = slider(R.id.next_width, R.string.next_navigation_width, R.string.interface_opacity,
            NavigationSize.WIDTH, original.widthPercent) { bar.size = bar.size.copy(widthPercent = it) }
        val height = slider(R.id.next_height, R.string.next_navigation_height, R.string.next_navigation_dp,
            NavigationSize.HEIGHT, original.heightDp) { bar.size = bar.size.copy(heightDp = it) }
        panel.addView(TextView(host).apply {
            setText(R.string.next_navigation_hint)
            setTextColor(color(R.color.next_muted))
            textSize = 13f
        })

        var saved = false
        val dialog = MaterialAlertDialogBuilder(host)
            .setTitle(R.string.next_navigation_size)
            .setView(ScrollView(host).apply { addView(panel) })
            .setNeutralButton(R.string.next_navigation_reset, null)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.next_navigation_save) { _, _ ->
                val size = bar.size
                PublicDatabase.instance.runInTransaction {
                    store.putInt(Key.NAV_WIDTH, size.widthPercent)
                    store.putInt(Key.NAV_HEIGHT, size.heightDp)
                }
                preference.summary = sizeSummary(size)
                saved = true
            }
            .create()
        val lifecycle = fragment.viewLifecycleOwner.lifecycle
        val observer = object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner) = dialog.dismiss()
        }
        lifecycle.addObserver(observer)
        dialog.setOnDismissListener {
            lifecycle.removeObserver(observer)
            if (!saved) bar.size = original
        }
        dialog.show()
        dialog.getButton(android.content.DialogInterface.BUTTON_NEUTRAL).setOnClickListener {
            width.progress = NavigationSize.DEFAULT_WIDTH - NavigationSize.WIDTH.first
            height.progress = NavigationSize.DEFAULT_HEIGHT - NavigationSize.HEIGHT.first
        }
    }

    private fun adjustTransparency(preference: Preference) {
        val window = activity
        val scene = window.backdrop ?: return
        val old = scene.transparency
        val label = TextView(window).apply {
            gravity = Gravity.CENTER
            textSize = 23f
            setTextColor(color(R.color.next_accent))
            text = window.getString(R.string.interface_opacity, old)
        }
        val slider = SeekBar(window).apply {
            contentDescription = window.getString(R.string.glass_transparency)
            max = 100
            progress = old
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onStartTrackingTouch(bar: SeekBar) = Unit
                override fun onStopTrackingTouch(bar: SeekBar) = Unit
                override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) {
                    label.text = window.getString(R.string.interface_opacity, value)
                    scene.transparency = value
                }
            })
        }
        val panel = LinearLayout(window).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(16), px(12), px(16), 0)
            addView(label)
            addView(slider, ViewGroup.LayoutParams.MATCH_PARENT, px(56))
        }
        var applied = false
        MaterialAlertDialogBuilder(window)
            .setTitle(R.string.glass_transparency)
            .setView(panel)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                store.putInt(Key.GLASS_TRANSPARENCY, slider.progress)
                preference.summary = label.text
                applied = true
            }
            .setOnDismissListener { if (!applied) scene.transparency = old }
            .show()
    }
}
