package moe.matsuri.nb4a.ui

import android.app.Dialog
import android.content.Context
import android.os.Bundle
import android.text.TextUtils
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.view.isVisible
import androidx.fragment.app.DialogFragment
import androidx.preference.Preference
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import io.nekohasekai.sagernet.Key
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.database.DataStore
import io.nekohasekai.sagernet.database.TestSite
import io.nekohasekai.sagernet.database.TestSites
import io.nekohasekai.sagernet.database.preference.OnPreferenceDataStoreChangeListener
import io.nekohasekai.sagernet.databinding.DialogTestSitesBinding
import io.nekohasekai.sagernet.ui.appearance.px
import androidx.preference.PreferenceDataStore

class UrlTestPreference(context: Context, attrs: AttributeSet) :
    Preference(context, attrs), OnPreferenceDataStoreChangeListener {
    override fun onPreferenceDataStoreChanged(store: PreferenceDataStore, key: String) {
        if (key == Key.CONNECTION_TEST_SITES) refresh()
    }

    private fun refresh() {
        val sites = DataStore.testSites()
        summary = context.getString(R.string.sites_summary, sites.size,
            sites.first().label.ifBlank { context.getString(R.string.site_bad_url) })
    }

    override fun onAttached() {
        super.onAttached()
        refresh()
        DataStore.configurationStore.registerChangeListener(this)
    }

    override fun onDetached() {
        DataStore.configurationStore.unregisterChangeListener(this)
        super.onDetached()
    }
}

/** Only the outer Save commits the draft, including primary URL and concurrency. */
class SiteListDialog : DialogFragment() {
    private lateinit var ui: DialogTestSitesBinding
    private lateinit var draft: MutableList<TestSite>
    private var editing = -1
    private var listPosition = 0

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val names = savedInstanceState?.getStringArrayList("names")
        val urls = savedInstanceState?.getStringArrayList("urls")
        draft = if (names != null && urls != null && names.size == urls.size) {
            names.zip(urls, ::TestSite).toMutableList()
        } else DataStore.testSites().toMutableList()
        editing = savedInstanceState?.getInt("editing", -1) ?: -1
        listPosition = savedInstanceState?.getInt("position") ?: 0
        val builder = MaterialAlertDialogBuilder(requireContext())
        ui = DialogTestSitesBinding.inflate(android.view.LayoutInflater.from(builder.context))
        ui.siteConcurrent.setText(DataStore.connectionTestConcurrent.toString())
        ui.siteAdd.setOnClickListener { edit(draft.size) }
        return builder.setView(ui.root)
            .setTitle(R.string.sites_title)
            .setPositiveButton(R.string.save, null)
            .setNeutralButton(R.string.delete, null)
            .setNegativeButton(android.R.string.cancel, null)
            .create()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putStringArrayList("names", ArrayList(draft.map { it.name }))
        outState.putStringArrayList("urls", ArrayList(draft.map { it.url }))
        outState.putInt("editing", editing)
        outState.putInt("position", listPosition)
    }

    override fun onStart() {
        super.onStart()
        val dialog = requireDialog() as AlertDialog
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            if (editing < 0) save() else accept()
        }
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener {
            if (editing < 0) dismiss() else overview()
        }
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
            if (editing in draft.indices) draft.removeAt(editing)
            overview()
        }
        render()
    }

    private fun hideKeyboard() {
        val manager = requireContext().getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        manager.hideSoftInputFromWindow(ui.root.windowToken, 0)
        ui.root.findFocus()?.clearFocus()
    }

    private fun edit(index: Int) {
        hideKeyboard()
        listPosition = ui.root.scrollY
        editing = index
        val site = draft.getOrNull(index)
        ui.siteName.setText(site?.name)
        ui.siteUrl.setText(site?.url)
        render()
    }

    private fun overview() {
        hideKeyboard()
        editing = -1
        render()
    }

    private fun render() = with(ui) {
        val dialog = requireDialog() as AlertDialog
        val list = editing < 0
        sitesOverview.isVisible = list
        siteEditor.isVisible = !list
        sitesError.isVisible = false
        siteNameLayout.error = null
        siteUrlLayout.error = null
        dialog.setTitle(when {
            list -> R.string.sites_title
            editing == draft.size -> R.string.site_add
            else -> R.string.site_edit
        })
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).isVisible = editing in draft.indices
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).apply {
            setText(if (list) R.string.save else android.R.string.ok)
            isEnabled = !list || draft.isNotEmpty()
        }
        if (list) {
            siteAdd.isEnabled = draft.size < TestSites.MAX_SITES
            siteAdd.text = if (siteAdd.isEnabled) getString(R.string.site_add)
                else getString(R.string.site_limit, TestSites.MAX_SITES)
            sitesList.removeAllViews()
            draft.forEachIndexed { index, site ->
                sitesList.addView(row(index, site))
            }
            if (draft.isEmpty()) errorMessage(R.string.site_required)
        }
        root.post { root.scrollTo(0, if (list) listPosition else 0) }
        Unit
    }

    private fun row(index: Int, site: TestSite) = LinearLayout(ui.root.context).apply {
        id = R.id.site_item
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = px(56)
        setPaddingRelative(px(4), px(6), px(4), px(6))
        setBackgroundResource(TypedValue().also {
            context.theme.resolveAttribute(android.R.attr.selectableItemBackground, it, true)
        }.resourceId)
        isFocusable = true
        setOnClickListener { edit(index) }
        val title = site.label.ifBlank { getString(R.string.site_bad_url) }
        val lines = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(TextView(context).apply {
                id = R.id.site_label
                text = title
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setTextAppearance(context, android.R.style.TextAppearance_Medium)
                textSize = 16f
            })
            val host = if (site.name.isBlank()) "" else site.host
            val detail = if (index == 0) listOf(getString(R.string.site_primary), host)
                .filter { it.isNotEmpty() }.joinToString(" · ") else host
            if (detail.isNotEmpty()) addView(TextView(context).apply {
                text = detail
                textSize = 13f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
        }
        addView(lines, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        addView(TextView(context).apply {
            setText(R.string.edit)
            textSize = 14f
            setPaddingRelative(px(12), 0, 0, 0)
            setTextColor(androidx.core.content.ContextCompat.getColor(context, R.color.next_link))
        })
    }

    private fun errorMessage(res: Int) {
        ui.sitesError.setText(res)
        ui.sitesError.isVisible = true
    }

    private fun accept() = with(ui) {
        val site = TestSite(siteName.text.toString().trim(), siteUrl.text.toString().trim())
        siteNameLayout.error = null
        siteUrlLayout.error = null
        when (TestSites.error(site, draft, editing)) {
            TestSites.Error.NAME -> siteNameLayout.error = getString(R.string.site_bad_name, TestSites.MAX_NAME)
            TestSites.Error.ADDRESS -> siteUrlLayout.error = getString(R.string.site_bad_url)
            TestSites.Error.DUPLICATE -> siteUrlLayout.error = getString(R.string.site_duplicate)
            null -> {
                if (editing == draft.size) draft.add(site) else draft[editing] = site
                overview()
            }
        }
    }

    private fun save() {
        val concurrent = ui.siteConcurrent.text.toString().toIntOrNull()
        if (concurrent == null || concurrent < 1) {
            ui.siteConcurrent.error = getString(R.string.site_concurrency_error)
            ui.siteConcurrent.requestFocus()
            return
        }
        val invalid = draft.indices.firstOrNull { TestSites.error(draft[it], draft, it) != null }
        if (invalid != null) {
            edit(invalid)
            ui.siteUrlLayout.error = getString(R.string.site_bad_url)
            return
        }
        try {
            DataStore.saveTestSites(draft, concurrent)
        } catch (_: android.database.SQLException) {
            errorMessage(R.string.site_save_failed)
            return
        }
        dismiss()
    }
}
