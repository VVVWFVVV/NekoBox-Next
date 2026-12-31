package io.nekohasekai.sagernet.ui

import android.content.Context
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.aidl.ISagerNetService
import io.nekohasekai.sagernet.bg.proto.SiteBatch
import io.nekohasekai.sagernet.database.DataStore
import io.nekohasekai.sagernet.database.ProfileManager
import io.nekohasekai.sagernet.database.ProfileSiteCache
import io.nekohasekai.sagernet.database.ProfileSites
import io.nekohasekai.sagernet.database.TestSite
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class SiteReport(
    val sites: List<TestSite>,
    val results: List<Int?> = emptyList(),
    val expanded: Boolean = false,
    val profileId: Long = 0L
) {
    val running get() = results.any { it == null }
    val visibleCount get() = if (expanded) sites.size else minOf(3, sites.size)

    fun hint(context: Context): String = when {
        results.isEmpty() -> context.getString(R.string.next_test)
        running -> context.getString(R.string.site_progress, results.count { it != null }, sites.size)
        else -> context.getString(R.string.site_complete, results.count { it != null && it >= 0 }, sites.size)
    }
}

/** Retained across configuration changes. No Activity or View references. */
internal class SiteTestModel : ViewModel() {
    private val currentReport = MutableLiveData<SiteReport?>()
    val report: LiveData<SiteReport?> get() = currentReport
    private var service: ISagerNetService? = null
    private var profileId = 0L
    private var job: Job? = null

    fun attach(current: ISagerNetService?, reset: Boolean = false) {
        val sites = if (current == null) emptyList() else DataStore.testSites()
        val profile = if (current == null) 0L else DataStore.selectedProxy
        if (!reset && current?.asBinder() === service?.asBinder() && profile == profileId &&
            sites == report.value?.sites.orEmpty()) return
        job?.cancel()
        job = null
        service = current
        profileId = profile
        currentReport.value = if (current == null) null else SiteReport(sites, profileId = profile)
    }

    fun clearResults(ids: Collection<Long>) {
        val value = report.value ?: return
        if (value.profileId in ids && !value.running) currentReport.value = value.copy(results = emptyList())
    }

    fun toggle() {
        val value = report.value ?: return
        currentReport.value = value.copy(expanded = !value.expanded)
    }

    fun test() {
        val current = service ?: return
        val profile = profileId
        val value = report.value ?: return
        if (value.running || DataStore.runningTest) return
        currentReport.value = value.copy(results = List(value.sites.size) { null })
        job = viewModelScope.launch {
            val columns = ProfileSites(value.sites)
            val key = withContext(Dispatchers.IO) { ProfileManager.getProfile(profile)?.let(columns::key) }
            SiteBatch.run(value.sites.size, DataStore.connectionTestConcurrent, { index ->
                current.testSite(index, profile)
            }) { index, result ->
                // This callback always executes on Main after a cancellation check.
                val latest = report.value ?: return@run
                if (latest.sites !== value.sites || DataStore.selectedProxy != profile) return@run
                val next = latest.copy(results = latest.results.toMutableList().apply {
                    this[index] = result
                })
                if (!next.running && key != null && DataStore.testSites() == value.sites) {
                    ProfileSiteCache.save(mapOf(profile to columns.encode(key, next.results.requireNoNulls())))
                }
                currentReport.value = next
            }
        }
    }
}
