package io.nekohasekai.sagernet.group

import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.database.GroupManager
import io.nekohasekai.sagernet.database.ProxyGroup
import io.nekohasekai.sagernet.ktx.onMainDispatcher
import io.nekohasekai.sagernet.ktx.runOnMainDispatcher
import io.nekohasekai.sagernet.ui.ThemedActivity
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.resume

class GroupInterfaceAdapter(private val context: ThemedActivity) : GroupManager.Interface {
    private val dialogs = Mutex()

    override suspend fun confirm(message: String) =
        ask(message, R.string.confirm, R.string.yes, R.string.no)

    override suspend fun confirmChanges(message: String) =
        ask(message, R.string.sub_preview, R.string.apply, android.R.string.cancel)

    private suspend fun ask(message: String, title: Int, yes: Int, no: Int): Boolean =
        dialogs.withLock {
            onMainDispatcher {
                if (context.isDestroyed || context.isFinishing) return@onMainDispatcher false
                suspendCancellableCoroutine { continuation ->
                    var accepted = false
                    val dialog = MaterialAlertDialogBuilder(context)
                        .setTitle(title)
                        .setMessage(message)
                        .setPositiveButton(yes) { _, _ -> accepted = true }
                        .setNegativeButton(no, null)
                        .create()
                    val observer = object : DefaultLifecycleObserver {
                        override fun onDestroy(owner: LifecycleOwner) {
                            accepted = false
                            dialog.dismiss()
                        }
                    }
                    dialog.setOnDismissListener {
                        context.lifecycle.removeObserver(observer)
                        if (continuation.isActive) continuation.resume(accepted)
                    }
                    context.lifecycle.addObserver(observer)
                    continuation.invokeOnCancellation { runOnMainDispatcher { dialog.dismiss() } }
                    dialog.show()
                }
            }
        }

    override suspend fun onUpdateSuccess(
        group: ProxyGroup, changed: Int, reordered: Boolean, duplicates: Int
    ) {
        onMainDispatcher {
            if (context.isDestroyed || context.isFinishing) return@onMainDispatcher
            val message = when {
                changed > 0 -> context.getString(R.string.group_updated, group.displayName(), changed)
                reordered -> context.getString(R.string.sub_sorted)
                else -> context.getString(R.string.group_no_difference, group.displayName())
            }
            val suffix = if (duplicates > 0) context.getString(R.string.sub_duplicates, duplicates) else ""
            context.snackbar(message + suffix).show()
        }
    }

    override suspend fun onUpdateFailure(group: ProxyGroup, message: String) {
        onMainDispatcher {
            if (!context.isDestroyed && !context.isFinishing) context.snackbar(message).show()
        }
    }
}
