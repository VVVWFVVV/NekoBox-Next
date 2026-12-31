package io.nekohasekai.sagernet.ui

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.View
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.Button
import android.widget.TextView
import android.view.ViewGroup
import androidx.core.view.children
import androidx.core.view.updateLayoutParams
import io.nekohasekai.sagernet.ui.appearance.NextSurface
import io.nekohasekai.sagernet.ui.appearance.px
import io.nekohasekai.sagernet.ui.appearance.color
import android.widget.ArrayAdapter
import io.nekohasekai.sagernet.group.localTime
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.core.content.FileProvider
import androidx.core.view.isVisible
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import io.nekohasekai.sagernet.BuildConfig
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.database.*
import io.nekohasekai.sagernet.databinding.LayoutBackupBinding
import io.nekohasekai.sagernet.databinding.LayoutImportBinding
import io.nekohasekai.sagernet.databinding.LayoutProgressBinding
import io.nekohasekai.sagernet.ktx.*
import org.json.JSONObject
import java.io.File
import java.util.*

class BackupFragment : NamedFragment(R.layout.layout_backup) {

    override fun name0() = app.getString(R.string.backup)

    var content = ""
    private val exportSettings =
        registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { data ->
            val snapshot = content
            content = ""
            if (data != null && snapshot.isNotEmpty()) {
                runOnDefaultDispatcher {
                    try {
                        app.contentResolver.openOutputStream(
                            data
                        )!!.bufferedWriter().use {
                            it.write(snapshot)
                        }
                        onMainDispatcher {
                            snackbar(getString(R.string.action_export_msg)).show()
                        }
                    } catch (e: Exception) {
                        Logs.w(e)
                        onMainDispatcher {
                            snackbar(e.readableMessage).show()
                        }
                    }
                }
            }
        }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val binding = LayoutBackupBinding.bind(view)
        if ((activity as? ThemedActivity)?.appearance?.modern == true) {
            val card = binding.root.getChildAt(0) as LinearLayout
            card.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                setMargins(view.px(16), view.px(6), view.px(16), view.px(12))
            }
            card.background = NextSurface(card)
            for (item in card.children) {
                if (item is Button && item !is CheckBox) {
                    val primary = item == binding.actionImportFile || item == binding.actionExport
                    item.stateListAnimator = null
                    item.backgroundTintList = null
                    item.background = android.graphics.drawable.RippleDrawable(
                        android.content.res.ColorStateList.valueOf(0x332677ff),
                        android.graphics.drawable.GradientDrawable().apply {
                            cornerRadius = view.px(18).toFloat()
                            setColor(view.color(if (primary) R.color.next_accent else R.color.next_subtle))
                        }, null
                    )
                    item.setTextColor(view.color(if (primary) R.color.next_surface else R.color.next_link))
                    item.updateLayoutParams<ViewGroup.MarginLayoutParams> { bottomMargin = view.px(6) }
                } else if (item is TextView && item !is Button) {
                    item.setTextColor(view.color(R.color.next_muted))
                }
            }
        }

        binding.resetSettings.setOnClickListener {
            MaterialAlertDialogBuilder(requireContext()).setTitle(R.string.confirm)
                .setMessage(R.string.reset_settings_message)
                .setNegativeButton(R.string.no, null)
                .setPositiveButton(R.string.yes) { _, _ ->
                    DataStore.configurationStore.reset()
                    triggerFullRestart(requireContext())
                }
                .show()
        }

        val sections = listOf(binding.backupConfigurations, binding.backupRules, binding.backupSettings)
        sections.forEach { section ->
            section.setOnCheckedChangeListener { _, _ ->
                val selected = sections.any { it.isChecked }
                binding.actionExport.isEnabled = selected
                binding.actionShare.isEnabled = selected
            }
        }

        binding.actionExport.setOnClickListener {
            val (profiles, rules, settings) = sections.map { it.isChecked }
            runOnDefaultDispatcher {
                content = BackupStore.snapshot(profiles, rules, settings).toStringPretty()
                onMainDispatcher {
                    startFilesForResult(
                        exportSettings, "nekobox_backup_${Date().toLocaleString()}.json"
                    )
                }
            }
        }

        binding.actionShare.setOnClickListener {
            val (profiles, rules, settings) = sections.map { it.isChecked }
            runOnDefaultDispatcher {
                val snapshot = BackupStore.snapshot(profiles, rules, settings).toStringPretty()
                app.cacheDir.mkdirs()
                val cacheFile = File(
                    app.cacheDir, "nekobox_backup_${Date().toLocaleString()}.json"
                )
                cacheFile.writeText(snapshot)
                onMainDispatcher {
                    startActivity(
                        Intent.createChooser(
                            Intent(Intent.ACTION_SEND).setType("application/json")
                                .setFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                .putExtra(
                                    Intent.EXTRA_STREAM, FileProvider.getUriForFile(
                                        app, BuildConfig.APPLICATION_ID + ".cache", cacheFile
                                    )
                                ), app.getString(R.string.abc_shareactionprovider_share_with)
                        )
                    )
                }

            }
        }

        binding.actionLocalBackups.setOnClickListener { showLocalBackups() }
        binding.actionImportFile.setOnClickListener {
            startFilesForResult(importFile, "*/*")
        }
    }

    val importFile = registerForActivityResult(ActivityResultContracts.GetContent()) { file ->
        if (file != null) {
            runOnDefaultDispatcher {
                startImport(file)
            }
        }
    }

    suspend fun startImport(file: Uri) {
        val resolver = app.contentResolver
        val fileName = runCatching {
            resolver.query(file, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        }.getOrNull()
        // Some providers only return a document ID. Validate the actual JSON in that case.
        if (!fileName.isNullOrBlank() && !fileName.endsWith(".json", ignoreCase = true)) {
            onMainDispatcher {
                snackbar(getString(R.string.backup_not_file, fileName)).show()
            }
            return
        }

        val (content, preview) = try {
            val stream = requireNotNull(resolver.openInputStream(file))
            val json = JSONObject(stream.bufferedReader().use { it.readText() })
            json to json.validateBackup()
        } catch (_: Exception) {
            onMainDispatcher {
                snackbar(getString(R.string.invalid_backup_file)).show()
            }
            return
        }

        onMainDispatcher {
            if (view != null) showPreview(content, preview)
        }
    }

    private fun showLocalBackups() = runOnLifecycleDispatcher {
        val entries = BackupStore.local.list()
        onMainDispatcher {
            if (view == null) return@onMainDispatcher
            val dialog = MaterialAlertDialogBuilder(requireContext()).setTitle(R.string.backup_local)
                .setNegativeButton(android.R.string.cancel, null)
            if (entries.isEmpty()) {
                dialog.setMessage(R.string.backup_none)
            } else {
                val labels = entries.map {
                    val counts = it.preview
                    getString(R.string.backup_local_item, localTime(it.time), counts.groups, counts.profiles,
                        counts.rules, counts.settings)
                }
                val adapter = ArrayAdapter(requireContext(), R.layout.item_local_backup, labels)
                dialog.setAdapter(adapter) { _, index -> openLocal(entries[index]) }
            }
            dialog.show()
        }
    }

    private fun openLocal(entry: LocalBackups.Entry) = runOnLifecycleDispatcher {
        val content = runCatching { BackupStore.local.read(entry) }.getOrNull()
        onMainDispatcher {
            if (view == null) return@onMainDispatcher
            if (content != null) {
                showPreview(content, entry.preview, entry)
            } else {
                MaterialAlertDialogBuilder(requireContext())
                    .setMessage(R.string.backup_local_corrupt)
                    .setNegativeButton(android.R.string.cancel, null)
                    .setNeutralButton(R.string.delete) { _, _ -> askDelete(entry) }.show()
            }
        }
    }

    private fun askDelete(entry: LocalBackups.Entry) {
        MaterialAlertDialogBuilder(requireContext()).setTitle(localTime(entry.time))
            .setMessage(R.string.backup_local_delete)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.delete) { _, _ ->
                runOnLifecycleDispatcher {
                    val deleted = BackupStore.local.delete(entry)
                    onMainDispatcher {
                        if (view != null) {
                            if (deleted) showLocalBackups() else snackbar(R.string.backup_delete_failed).show()
                        }
                    }
                }
            }.show()
    }

    private fun showPreview(content: JSONObject, preview: BackupPreview, entry: LocalBackups.Entry? = null) {
        val import = LayoutImportBinding.inflate(layoutInflater)
        val action = if (entry == null) R.string.backup_import else R.string.backup_restore
        fun CheckBox.previewRow(label: String?, selected: Boolean) {
            isVisible = label != null
            isChecked = selected
            if (label != null) {
                text = if (selected) label else getString(R.string.backup_preview_empty, label)
            }
        }
        import.backupConfigurations.previewRow(preview.groups?.let {
            getString(R.string.backup_preview_profiles, it, preview.profiles)
        }, preview.selectProfiles)
        import.backupRules.previewRow(preview.rules?.let {
            getString(R.string.backup_preview_rules, it)
        }, preview.selectRules)
        import.backupSettings.previewRow(preview.settings?.let {
            getString(R.string.backup_preview_settings, it)
        }, preview.selectSettings)
        val previewDialog = MaterialAlertDialogBuilder(requireContext()).setTitle(action)
            .setView(import.root)
            .apply {
                if (entry != null) setNeutralButton(R.string.delete) { _, _ -> askDelete(entry) }
            }
            .setPositiveButton(action) { _, _ ->
                val profiles = import.backupConfigurations.isVisible && import.backupConfigurations.isChecked
                val rules = import.backupRules.isVisible && import.backupRules.isChecked
                val settings = import.backupSettings.isVisible && import.backupSettings.isChecked
                if (!profiles && !rules && !settings) return@setPositiveButton

                val saveFirst = import.backupBefore.isChecked
                val binding = LayoutProgressBinding.inflate(layoutInflater)
                binding.content.text = getString(R.string.backup_importing)
                val dialog = AlertDialog.Builder(requireContext())
                    .setView(binding.root)
                    .setCancelable(false)
                    .show()
                runOnDefaultDispatcher {
                    val result = runCatching {
                        BackupStore.restore(content, profiles, rules, settings, saveFirst, entry != null)
                    }
                    onMainDispatcher {
                        dialog.dismiss()
                        if (result.isSuccess) {
                            triggerFullRestart(activity ?: app)
                        } else if (isAdded) {
                            val message = when (result.exceptionOrNull()) {
                                is BackupStore.SaveFailed -> R.string.backup_local_failed
                                is BackupStore.PartialRestore -> R.string.backup_partial_failed
                                else -> R.string.invalid_backup_file
                            }
                            alert(getString(message)).tryToShow()
                        }
                    }
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
        val rows = listOf(import.backupConfigurations, import.backupRules, import.backupSettings)
        fun refreshImportButton() {
            previewDialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled =
                rows.any { it.isVisible && it.isChecked }
        }
        rows.forEach { it.setOnCheckedChangeListener { _, _ -> refreshImportButton() } }
        refreshImportButton()
    }
}
