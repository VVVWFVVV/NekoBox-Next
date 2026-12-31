package io.nekohasekai.sagernet.ui.appearance

import android.graphics.drawable.GradientDrawable
import android.view.Menu
import android.view.MenuItem
import android.text.format.Formatter
import android.view.View
import android.view.ViewGroup
import android.view.ViewStub
import android.widget.LinearLayout
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.appcompat.app.AlertDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.bg.BaseService.State
import io.nekohasekai.sagernet.database.DataStore
import io.nekohasekai.sagernet.databinding.NextConnectionBinding
import io.nekohasekai.sagernet.ui.MainActivity
import io.nekohasekai.sagernet.ui.SiteReport

internal class ConnectionPanel(private val activity: MainActivity, view: View) {
    // In glass mode the same live report is available on demand, outside the header.
    private val glass = activity.appearance.glass
    private val binding = if (glass) NextConnectionBinding.inflate(activity.layoutInflater)
        else NextConnectionBinding.bind(view.findViewById<ViewStub>(R.id.connection_stub).inflate())
    private var detailsAction: MenuItem? = null
    private var dialog: AlertDialog? = null

    fun attachMenu(menu: Menu) {
        if (!glass) return
        detailsAction = menu.findItem(R.id.action_connection_details).apply {
            isVisible = DataStore.serviceState.connected
            setOnMenuItemClickListener {
                if (DataStore.serviceState.connected) showDetails()
                true
            }
        }
    }

    private fun showDetails() {
        if (dialog == null) {
            dialog = MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.next_connection_details)
                .setView(binding.root)
                .setPositiveButton(android.R.string.ok, null)
                .create()
        }
        dialog?.show()
    }

    fun dismiss() {
        dialog?.dismiss()
    }

    init {
        val config = view.resources.configuration
        val compact = config.screenHeightDp < 500
        binding.root.background = GradientDrawable().apply {
            cornerRadius = view.px(16).toFloat()
            setColor(view.color(R.color.next_subtle))
        }
        if (!glass) binding.root.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            setMargins(view.px(8), 0, view.px(8), view.px(if (compact) 4 else 8))
        }
        // On short, wide screens keep the site list beside the summary, so
        // the floating controls leave room to reach the last profile.
        if (!glass && compact && config.screenWidthDp >= 540) {
            binding.root.orientation = LinearLayout.HORIZONTAL
            binding.connectionDetails.updateLayoutParams<LinearLayout.LayoutParams> {
                width = 0
                weight = 2f
                marginEnd = view.px(16)
            }
            binding.connectionSites.updateLayoutParams<LinearLayout.LayoutParams> {
                width = 0
                weight = 3f
            }
        }
        binding.connectionDetails.setOnClickListener { activity.testConnection() }
        update(DataStore.serviceState)
        render(activity.siteTests.report.value)
    }

    fun update(state: State) = with(binding) {
        detailsAction?.isVisible = state.connected
        if (!state.connected) dismiss()
        root.isVisible = state.started || state == State.Stopping
        connectionStatus.isVisible = !glass
        connectionDetails.isClickable = state.connected
        connectionDetails.isFocusable = state.connected
        connectionStatus.setText(when (state) {
            State.Connecting -> R.string.connecting
            State.Connected -> R.string.next_connected
            State.Stopping -> R.string.stopping
            else -> R.string.not_connected
        })
        connectionStatus.setTextColor(root.color(if (state.connected) R.color.next_active else R.color.next_text))
        connectionHint.isVisible = state.connected
        connectionRates.isVisible = state.connected
        if (state.connected) speed(0, 0) else render(null)
    }

    fun render(report: SiteReport?) = with(binding) {
        val connected = report.takeIf { DataStore.serviceState.connected }
        connectionSites.show(connected, root.color(R.color.next_text), true)
        connectionHint.text = connected?.hint(root.context) ?: activity.getString(R.string.next_test)
    }

    fun speed(tx: Long, rx: Long) {
        if (!DataStore.serviceState.connected) return
        val up = activity.getString(R.string.next_up, Formatter.formatShortFileSize(activity, tx))
        val down = activity.getString(R.string.next_down, Formatter.formatShortFileSize(activity, rx))
        binding.connectionRates.text = listOf(up, down).joinToString("    ")
    }
}
