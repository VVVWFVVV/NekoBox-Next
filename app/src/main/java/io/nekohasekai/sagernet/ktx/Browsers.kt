package io.nekohasekai.sagernet.ktx

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import android.net.Uri
import androidx.browser.customtabs.CustomTabColorSchemeParams
import androidx.browser.customtabs.CustomTabsIntent
import io.nekohasekai.sagernet.R

fun Context.launchCustomTab(link: String) {
    CustomTabsIntent.Builder().apply {
        setColorScheme(CustomTabsIntent.COLOR_SCHEME_SYSTEM)
        setColorSchemeParams(
            CustomTabsIntent.COLOR_SCHEME_LIGHT,
            CustomTabColorSchemeParams.Builder().apply {
                setToolbarColor(getColorAttr(R.attr.colorPrimary))
            }.build()
        )
        setColorSchemeParams(
            CustomTabsIntent.COLOR_SCHEME_DARK,
            CustomTabColorSchemeParams.Builder().apply {
                setToolbarColor(getColorAttr(R.attr.colorPrimary))
            }.build()
        )
    }.build().apply {
        // A browser may be available even when Android package visibility hides it.
        try {
            launchUrl(this@launchCustomTab, Uri.parse(link))
        } catch (_: ActivityNotFoundException) {
            MaterialAlertDialogBuilder(this@launchCustomTab)
                .setTitle(R.string.next_no_browser)
                .setMessage(link)
                .setPositiveButton(R.string.action_copy) { _, _ ->
                    val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("URL", link))
                }
                .setNegativeButton(android.R.string.cancel, null)
                .show()
        }
    }
}
