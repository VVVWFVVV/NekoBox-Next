package io.nekohasekai.sagernet.ui

import android.app.Dialog
import android.content.DialogInterface
import android.os.Bundle
import androidx.appcompat.app.AlertDialog
import androidx.core.view.isVisible
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import io.nekohasekai.sagernet.BuildConfig
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.ktx.launchCustomTab
import io.nekohasekai.sagernet.update.AppUpdates
import io.nekohasekai.sagernet.update.NextProject
import io.nekohasekai.sagernet.update.Release
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class UpdateDialog : DialogFragment() {
    private var check: Job? = null

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog =
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.next_check_update)
            .setMessage(R.string.next_checking)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.next_releases, null)
            .create()

    override fun onStart() {
        super.onStart()
        if (check != null) return
        val alert = requireDialog() as AlertDialog
        val action = alert.getButton(DialogInterface.BUTTON_POSITIVE)
        action.isVisible = false
        check = lifecycleScope.launch {
            val latest = try {
                AppUpdates().latest()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            if (!isAdded || dialog !== alert) return@launch
            val current = Release.parse(BuildConfig.VERSION_NAME)
            val link = when {
                latest == null -> {
                    alert.setMessage(getString(R.string.next_check_failed))
                    NextProject.RELEASES
                }
                latest > current -> {
                    alert.setTitle(R.string.update_dialog_title)
                    alert.setMessage(getString(R.string.update_dialog_message, current.version, latest.version))
                    action.setText(R.string.next_view_update)
                    latest.page
                }
                else -> {
                    alert.setMessage(getString(R.string.next_up_to_date, current.version, latest.version))
                    NextProject.RELEASES
                }
            }
            alert.getButton(DialogInterface.BUTTON_NEGATIVE).setText(android.R.string.ok)
            action.isVisible = true
            action.setOnClickListener {
                requireContext().launchCustomTab(link)
                dismiss()
            }
        }
    }

    override fun onDismiss(dialog: DialogInterface) {
        check?.cancel()
        super.onDismiss(dialog)
    }

    companion object {
        private const val TAG = "next-update"

        fun open(manager: FragmentManager) {
            if (!manager.isStateSaved && manager.findFragmentByTag(TAG) == null) {
                UpdateDialog().showNow(manager, TAG)
            }
        }
    }
}
