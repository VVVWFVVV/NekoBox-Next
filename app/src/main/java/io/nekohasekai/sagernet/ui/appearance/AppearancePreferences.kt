package io.nekohasekai.sagernet.ui.appearance

import android.content.ActivityNotFoundException
import android.net.Uri
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.ActivityCompat
import androidx.lifecycle.lifecycleScope
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import io.nekohasekai.sagernet.Key
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.database.DataStore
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
