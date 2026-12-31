package io.nekohasekai.sagernet.ui.appearance

import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.text.format.Formatter
import android.view.View
import android.view.ViewStub
import androidx.core.view.isVisible
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.bg.BaseService.State
import io.nekohasekai.sagernet.database.DataStore
import io.nekohasekai.sagernet.databinding.NextConnectionBinding
import io.nekohasekai.sagernet.ui.MainActivity

internal class ConnectionPanel(private val activity: MainActivity, view: View) {
    private val binding = NextConnectionBinding.bind(view.findViewById<ViewStub>(R.id.connection_stub).inflate())
    private val compact = view.resources.configuration.screenHeightDp < 500

    init {
        binding.root.background = NextSurface(binding.root, 26)
        if (compact) {
            binding.root.setPaddingRelative(view.px(14), 0, view.px(12), 0)
            binding.connectionStatus.textSize = 16f
        }
        binding.connectionSwitch.setOnClickListener {
            // The service callback owns checked state, including a denied VPN request.
            binding.connectionSwitch.isChecked = DataStore.serviceState.canStop
            activity.toggleConnection()
        }
        binding.connectionDetails.setOnClickListener {
            if (DataStore.serviceState.connected) activity.binding.stats.testConnection()
        }
        update(DataStore.serviceState)
        speed(0, 0)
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

    fun testResult(text: CharSequence) {
        if (DataStore.serviceState.connected) {
            binding.connectionHint.isVisible = true
            binding.connectionHint.text = text
        }
    }

    fun speed(tx: Long, rx: Long) {
        if (!DataStore.serviceState.connected) return
        val up = activity.getString(R.string.next_up, Formatter.formatShortFileSize(activity, tx))
        val down = activity.getString(R.string.next_down, Formatter.formatShortFileSize(activity, rx))
        binding.connectionRates.text = listOf(up, down).joinToString("    ")
    }
}
