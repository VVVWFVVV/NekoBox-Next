package io.nekohasekai.sagernet.ui.appearance

import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.text.format.Formatter
import android.view.View
import android.view.ViewStub
import android.widget.LinearLayout
import io.nekohasekai.sagernet.ui.SiteReport
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.bg.BaseService.State
import io.nekohasekai.sagernet.database.DataStore
import io.nekohasekai.sagernet.databinding.NextConnectionBinding
import io.nekohasekai.sagernet.ui.MainActivity

internal class ConnectionPanel(private val activity: MainActivity, view: View) {
    private val binding = NextConnectionBinding.bind(view.findViewById<ViewStub>(R.id.connection_stub).inflate())
    private val compact = view.resources.configuration.screenHeightDp < 500

    init {
        binding.root.background = GradientDrawable().apply {
            cornerRadius = view.px(20).toFloat()
            setColor(view.color(R.color.next_subtle))
        }
        binding.root.updateLayoutParams<android.view.ViewGroup.MarginLayoutParams> {
            setMargins(view.px(8), 0, view.px(8), view.px(if (compact) 4 else 8))
        }
        if (compact) {
            binding.root.setPaddingRelative(view.px(14), 0, view.px(12), 0)
            binding.connectionStatus.textSize = 16f
            binding.connectionSites.updateLayoutParams<LinearLayout.LayoutParams> { topMargin = 0 }
            if (view.resources.configuration.screenWidthDp >= 540) {
                binding.connectionDetails.orientation = LinearLayout.HORIZONTAL
                binding.connectionStatus.updateLayoutParams<LinearLayout.LayoutParams> {
                    width = LinearLayout.LayoutParams.WRAP_CONTENT
                }
                binding.connectionRates.updateLayoutParams<LinearLayout.LayoutParams> {
                    width = 0
                    weight = 1f
                    topMargin = 0
                    marginStart = view.px(16)
                }
                binding.connectionHint.updateLayoutParams<LinearLayout.LayoutParams> {
                    width = LinearLayout.LayoutParams.WRAP_CONTENT
                    topMargin = 0
                    marginStart = view.px(12)
                }
            }
        }
        binding.connectionSwitch.setOnClickListener {
            // The service callback owns checked state, including a denied VPN request.
            binding.connectionSwitch.isChecked = DataStore.serviceState.canStop
            activity.toggleConnection()
        }
        binding.connectionDetails.setOnClickListener {
            activity.testConnection()
        }
        update(DataStore.serviceState)
        speed(0, 0)
        render(activity.siteTests.report.value)
    }

    fun update(state: State) = with(binding) {
        connectionSwitch.isChecked = state.canStop
        connectionSwitch.isEnabled = state.canStop || state == State.Stopped
        connectionSwitch.contentDescription = activity.getString(if (state.canStop) R.string.stop else R.string.connect)
        connectionDetails.isClickable = state.connected
        connectionDetails.isFocusable = state.connected
        connectionStatus.setText(when (state) {
            State.Connecting -> R.string.connecting
            State.Connected -> R.string.next_connected
            State.Stopping -> R.string.stopping
            else -> R.string.not_connected
        })
        connectionHint.setText(if (state.connected) R.string.next_test else R.string.next_hint)
        connectionHint.isVisible = !compact && (state == State.Stopped || state.connected)
        connectionRates.isVisible = state.connected
        connectionIcon.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(root.color(if (state.connected) R.color.next_active_bg else R.color.next_subtle))
        }
        val color = root.color(if (state.connected) R.color.next_active else R.color.next_accent)
        connectionIcon.imageTintList = ColorStateList.valueOf(color)
        connectionStatus.setTextColor(if (state.connected) color else root.color(R.color.next_text))
    }

    fun render(report: SiteReport?) = with(binding) {
        val connected = report.takeIf { DataStore.serviceState.connected }
        connectionSites.show(connected, root.color(R.color.next_text), true)
        if (connected != null) {
            connectionHint.isVisible = !compact || root.resources.configuration.screenWidthDp >= 620
            connectionHint.text = connected.hint(root.context)
        }
    }

    fun speed(tx: Long, rx: Long) {
        if (!DataStore.serviceState.connected) return
        val up = activity.getString(R.string.next_up, Formatter.formatShortFileSize(activity, tx))
        val down = activity.getString(R.string.next_down, Formatter.formatShortFileSize(activity, rx))
        binding.connectionRates.text = listOf(up, down).joinToString("    ")
    }
}
