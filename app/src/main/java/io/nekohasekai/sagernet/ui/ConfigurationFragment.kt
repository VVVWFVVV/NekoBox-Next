package io.nekohasekai.sagernet.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.SystemClock
import android.provider.OpenableColumns
import android.text.SpannableStringBuilder
import android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
import android.text.format.Formatter
import android.text.style.ForegroundColorSpan
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.widget.PopupMenu
import androidx.appcompat.widget.SearchView
import androidx.appcompat.widget.Toolbar
import androidx.core.net.toUri
import androidx.core.view.isGone
import androidx.core.view.isVisible
import androidx.core.view.size
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import io.nekohasekai.sagernet.database.*
import androidx.preference.PreferenceDataStore
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.adapter.FragmentStateAdapter
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.tabs.TabLayout
import com.google.android.material.tabs.TabLayoutMediator
import io.nekohasekai.sagernet.GroupOrder
import io.nekohasekai.sagernet.GroupType
import io.nekohasekai.sagernet.Key
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.SagerNet
import io.nekohasekai.sagernet.aidl.TrafficData
import io.nekohasekai.sagernet.bg.BaseService
import io.nekohasekai.sagernet.bg.proto.UrlTest
import io.nekohasekai.sagernet.database.DataStore
import io.nekohasekai.sagernet.database.GroupManager
import io.nekohasekai.sagernet.database.ProfileManager
import io.nekohasekai.sagernet.database.ProfileSiteCache
import io.nekohasekai.sagernet.database.ProfileSites
import io.nekohasekai.sagernet.database.ProxyEntity
import io.nekohasekai.sagernet.database.ProxyGroup
import io.nekohasekai.sagernet.database.SagerDatabase
import io.nekohasekai.sagernet.database.preference.OnPreferenceDataStoreChangeListener
import io.nekohasekai.sagernet.databinding.LayoutProfileListBinding
import io.nekohasekai.sagernet.databinding.LayoutProgressListBinding
import io.nekohasekai.sagernet.fmt.AbstractBean
import io.nekohasekai.sagernet.fmt.toUniversalLink
import io.nekohasekai.sagernet.group.GroupUpdater
import io.nekohasekai.sagernet.group.RawUpdater
import io.nekohasekai.sagernet.ktx.FixedLinearLayoutManager
import io.nekohasekai.sagernet.ktx.Logs
import io.nekohasekai.sagernet.ktx.SubscriptionFoundException
import io.nekohasekai.sagernet.ktx.alert
import io.nekohasekai.sagernet.ktx.app
import io.nekohasekai.sagernet.ktx.dp2px
import io.nekohasekai.sagernet.ktx.getColorAttr
import io.nekohasekai.sagernet.ktx.getColour
import io.nekohasekai.sagernet.ktx.isIpAddress
import io.nekohasekai.sagernet.ktx.onMainDispatcher
import io.nekohasekai.sagernet.ktx.readableMessage
import io.nekohasekai.sagernet.ktx.runOnDefaultDispatcher
import io.nekohasekai.sagernet.ktx.runOnLifecycleDispatcher
import io.nekohasekai.sagernet.ktx.runOnMainDispatcher
import io.nekohasekai.sagernet.ktx.scrollTo
import io.nekohasekai.sagernet.ktx.showAllowingStateLoss
import io.nekohasekai.sagernet.ktx.snackbar
import io.nekohasekai.sagernet.ktx.startFilesForResult
import io.nekohasekai.sagernet.ktx.tryToShow
import io.nekohasekai.sagernet.ui.profile.ChainSettingsActivity
import io.nekohasekai.sagernet.ui.profile.HttpSettingsActivity
import io.nekohasekai.sagernet.ui.profile.HysteriaSettingsActivity
import io.nekohasekai.sagernet.ui.profile.MieruSettingsActivity
import io.nekohasekai.sagernet.ui.profile.NaiveSettingsActivity
import io.nekohasekai.sagernet.ui.profile.SSHSettingsActivity
import io.nekohasekai.sagernet.ui.profile.ShadowsocksSettingsActivity
import io.nekohasekai.sagernet.ui.profile.SocksSettingsActivity
import io.nekohasekai.sagernet.ui.profile.TrojanGoSettingsActivity
import io.nekohasekai.sagernet.ui.profile.TrojanSettingsActivity
import io.nekohasekai.sagernet.ui.profile.TuicSettingsActivity
import io.nekohasekai.sagernet.ui.profile.VMessSettingsActivity
import io.nekohasekai.sagernet.ui.profile.WireGuardSettingsActivity
import io.nekohasekai.sagernet.widget.ProfileSitesView
import io.nekohasekai.sagernet.widget.QRCodeDialog
import io.nekohasekai.sagernet.widget.UndoSnackbarManager
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import moe.matsuri.nb4a.Protocols
import moe.matsuri.nb4a.Protocols.getProtocolColor
import moe.matsuri.nb4a.proxy.anytls.AnyTLSSettingsActivity
import moe.matsuri.nb4a.proxy.config.ConfigSettingActivity
import moe.matsuri.nb4a.proxy.shadowtls.ShadowTLSSettingsActivity
import moe.matsuri.nb4a.ui.ConnectionTestNotification
import okhttp3.internal.closeQuietly
import java.net.InetSocketAddress
import java.net.Socket
import io.nekohasekai.sagernet.ui.appearance.ConnectionPanel
import io.nekohasekai.sagernet.ui.appearance.FloatingPage
import io.nekohasekai.sagernet.ui.appearance.GlassConfigurationBar
import io.nekohasekai.sagernet.ui.appearance.groupIndex
import io.nekohasekai.sagernet.ui.appearance.px
import io.nekohasekai.sagernet.ui.appearance.color
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.ZipInputStream

class ConfigurationFragment @JvmOverloads constructor(
    val select: Boolean = false, val selectedItem: ProxyEntity? = null, val titleRes: Int = 0
) : ToolbarFragment(R.layout.layout_group_list, R.id.group_pager),
    PopupMenu.OnMenuItemClickListener,
    Toolbar.OnMenuItemClickListener,
    SearchView.OnQueryTextListener,
    OnPreferenceDataStoreChangeListener {

    interface SelectCallback {
        fun returnProfile(profileId: Long)
    }

    lateinit var adapter: GroupPagerAdapter
    lateinit var tabLayout: TabLayout
    lateinit var groupPager: ViewPager2
    internal var connectionPanel: ConnectionPanel? = null
        private set

    internal val editors by viewModels<EditorMemory>()
    internal val views by viewModels<ViewSession>()
    private val retestModel by activityViewModels<RetestModel>()
    internal val manage = NodeManagement(this)
    internal lateinit var panels: NodePanels
    internal lateinit var retest: RetestPanel
    internal fun refreshCards(groupId: Long) {
        adapter.groupFragments[groupId]?.adapter?.refreshCards()
    }
    internal fun reloadGroup(groupId: Long) {
        adapter.groupFragments[groupId]?.adapter?.reloadProfiles()
    }

    val alwaysShowAddress by lazy { DataStore.alwaysShowAddress }

    fun getCurrentGroupFragment(): GroupFragment? {
        return try {
            childFragmentManager.findFragmentByTag("f" + DataStore.selectedGroup) as GroupFragment?
        } catch (e: Exception) {
            Logs.e(e)
            null
        }
    }

    private var glassBar: GlassConfigurationBar? = null
    private var searchBar: SearchView? = null
    private var tabs: TabLayoutMediator? = null
    private val actionMenu: Menu get() = glassBar?.menu ?: toolbar.menu

    private val updateSelectedCallback = object : ViewPager2.OnPageChangeCallback() {
        override fun onPageSelected(position: Int) {
            syncSelection(position)
        }
    }

    private fun syncSelection(position: Int) {
        val groups = adapter.groupList
        val id = groups.getOrNull(position)?.id
        if (!select && id != null && DataStore.selectedGroup != id) DataStore.selectedGroup = id
        glassBar?.render(groups.map { it.displayName() }, position)
        if (!select && ::panels.isInitialized) groupPager.post { if(view!=null) panels.render() }
    }

    internal fun clearSearch() {
        if (glassBar != null) glassBar?.closeSearch() else searchBar?.onActionViewCollapsed()
        onQueryTextChange("")
    }

    internal fun exitSearch(): Boolean {
        if (select || searchBar?.isShown != true || searchBar?.isIconified != false) return false
        clearSearch()
        return true
    }

    internal fun exitLocation(): Boolean {
        if (select || !views.locate.remove(DataStore.selectedGroup)) return false
        getCurrentGroupFragment()?.adapter?.reloadProfiles()
        return true
    }

    override fun onQueryTextChange(query: String): Boolean {
        if (activity?.isChangingConfigurations != true && views.changeSearch(query)) {
            // 预加载的相邻分组也必须更新，避免滑到另一页时仍看到未搜索的列表。
            adapter.groupFragments.values.toList().forEach { it.adapter?.searchChanged() }
        }
        return false
    }

    override fun onQueryTextSubmit(query: String): Boolean = false

    @SuppressLint("DetachAndAttachSameFragment")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (savedInstanceState != null) {
            parentFragmentManager.beginTransaction()
                .setReorderingAllowed(false)
                .detach(this)
                .attach(this)
                .commit()
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        if (!select) {
            val host = requireActivity() as MainActivity
            if (host.appearance.modern) {
                toolbar.setTitle(R.string.menu_configuration)
                connectionPanel = ConnectionPanel(host, view)
            }
            if (host.appearance.glass) {
                glassBar = GlassConfigurationBar(host, toolbar, viewLifecycleOwner, ::openDrawer,
                    ::scrollToSelection, this) { index ->
                    if (index in adapter.groupList.indices) groupPager.setCurrentItem(index, true)
                }
                connectionPanel?.attachMenu(actionMenu)
            } else {
                toolbar.inflateMenu(R.menu.add_profile_menu)
                host.menuInflater.inflate(R.menu.profile_add_actions,
                    requireNotNull(toolbar.menu.findItem(R.id.action_add).subMenu))
                host.menuInflater.inflate(R.menu.profile_misc_actions,
                    requireNotNull(toolbar.menu.findItem(R.id.action_misc).subMenu))
                toolbar.setOnMenuItemClickListener(this)
            }
        } else {
            toolbar.setTitle(titleRes)
            toolbar.setNavigationIcon(R.drawable.ic_navigation_close)
            toolbar.setNavigationOnClickListener {
                requireActivity().finish()
            }
        }

        groupPager = view.findViewById(R.id.group_pager)
        tabLayout = view.findViewById(R.id.group_tab)
        adapter = GroupPagerAdapter()
        if (!select) {
            val search = glassBar?.search ?: toolbar.menu.findItem(R.id.action_search).actionView as SearchView
            searchBar = search
            search.isSaveFromParentEnabled = false
            search.isSaveEnabled = false
            search.maxWidth = Int.MAX_VALUE
            search.queryHint = "搜索节点 · 逗号分词"
            if (views.query.isNotEmpty()) {
                if (glassBar != null) glassBar?.openSearch() else search.isIconified = false
                search.setQuery(views.query, false)
                search.clearFocus()
            }
            // 失去焦点仅收起输入法。切组、弹窗和旋转不能改写临时检索。
            search.setOnQueryTextListener(this)
            panels = NodePanels(this,view.findViewById(R.id.node_tools))
            retest = RetestPanel(this,retestModel)
            retest.attach()
        }
        ProfileManager.addListener(adapter)
        GroupManager.addListener(adapter)

        groupPager.adapter = adapter
        groupPager.offscreenPageLimit = 2

        if (glassBar == null) {
            tabs = TabLayoutMediator(tabLayout, groupPager) { tab, position ->
                tab.text = adapter.groupList.getOrNull(position)?.displayName()
                tab.view.setOnLongClickListener { true }
            }.also { it.attach() }
            toolbar.setOnClickListener { scrollToSelection() }
        }
        if (!select) groupPager.registerOnPageChangeCallback(updateSelectedCallback)
        adapter.reload()
        DataStore.profileCacheStore.registerChangeListener(this)
    }

    private fun scrollToSelection() {
        val fragment = getCurrentGroupFragment() ?: return
        val selectedProxy = selectedItem?.id ?: DataStore.selectedProxy
        val index = fragment.adapter?.configurationIdList?.indexOf(selectedProxy) ?: return
        val manager = fragment.layoutManager
        val visible = manager.findFirstVisibleItemPosition()..manager.findLastVisibleItemPosition()
        if (index >= 0 && index !in visible) {
            fragment.configurationListView.scrollTo(index, true)
        } else {
            fragment.configurationListView.scrollTo(0)
        }
    }

    override fun onPreferenceDataStoreChanged(store: PreferenceDataStore, key: String) {
        runOnMainDispatcher {
            // editingGroup
            if (view != null && key == Key.PROFILE_GROUP) {
                val targetId = DataStore.editingGroup
                if (targetId > 0 && targetId != DataStore.selectedGroup) {
                    DataStore.selectedGroup = targetId
                    val targetIndex = adapter.groupList.indexOfFirst { it.id == targetId }
                    if (targetIndex >= 0) {
                        groupPager.setCurrentItem(targetIndex, false)
                    } else {
                        adapter.reload()
                    }
                }
            }
        }
    }

    override fun onPause() {
        glassBar?.dismissMenus()
        super.onPause()
    }

    override fun onDestroyView() {
        searchBar?.setOnQueryTextListener(null)
        searchBar = null
        DataStore.profileCacheStore.unregisterChangeListener(this)
        GroupManager.removeListener(adapter)
        ProfileManager.removeListener(adapter)
        groupPager.unregisterOnPageChangeCallback(updateSelectedCallback)
        tabs?.detach()
        tabs = null
        glassBar?.dismissMenus()
        glassBar = null
        connectionPanel?.dismiss()
        connectionPanel = null
        super.onDestroyView()
    }

    override fun onKeyDown(ketCode: Int, event: KeyEvent): Boolean {
        val fragment = getCurrentGroupFragment()
        fragment?.configurationListView?.apply {
            if (!hasFocus()) requestFocus()
        }
        return super.onKeyDown(ketCode, event)
    }

    private val importFile =
        registerForActivityResult(ActivityResultContracts.GetContent()) { file ->
            if (file != null) runOnDefaultDispatcher {
                try {
                    val fileName =
                        requireContext().contentResolver.query(file, null, null, null, null)
                            ?.use { cursor ->
                                cursor.moveToFirst()
                                cursor.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME)
                                    .let(cursor::getString)
                            }
                    val proxies = mutableListOf<AbstractBean>()
                    if (fileName != null && fileName.endsWith(".zip")) {
                        // try parse wireguard zip
                        val zip =
                            ZipInputStream(requireContext().contentResolver.openInputStream(file)!!)
                        while (true) {
                            val entry = zip.nextEntry ?: break
                            if (entry.isDirectory) continue
                            val fileText = zip.bufferedReader().readText()
                            RawUpdater.parseRaw(fileText, entry.name)
                                ?.let { pl -> proxies.addAll(pl) }
                            zip.closeEntry()
                        }
                        zip.closeQuietly()
                    } else {
                        val fileText =
                            requireContext().contentResolver.openInputStream(file)!!.use {
                                it.bufferedReader().readText()
                            }
                        RawUpdater.parseRaw(fileText, fileName ?: "")
                            ?.let { pl -> proxies.addAll(pl) }
                    }
                    if (proxies.isEmpty()) onMainDispatcher {
                        snackbar(getString(R.string.no_proxies_found_in_file)).show()
                    } else import(proxies)
                } catch (e: SubscriptionFoundException) {
                    (requireActivity() as MainActivity).importSubscription(e.link.toUri())
                } catch (e: Exception) {
                    Logs.w(e)
                    onMainDispatcher {
                        snackbar(e.readableMessage).show()
                    }
                }
            }
        }

    suspend fun import(proxies: List<AbstractBean>) {
        val targetId = DataStore.selectedGroupForImport()
        for (proxy in proxies) {
            ProfileManager.createProfile(targetId, proxy)
        }
        onMainDispatcher {
            DataStore.editingGroup = targetId
            snackbar(
                requireContext().resources.getQuantityString(
                    R.plurals.added, proxies.size, proxies.size
                )
            ).show()
        }

    }

    override fun onMenuItemClick(item: MenuItem): Boolean {
        when (item.itemId) {
            R.id.action_scan_qr_code -> {
                startActivity(Intent(context, ScannerActivity::class.java))
            }

            R.id.action_import_clipboard -> {
                val text = SagerNet.getClipboardText()
                if (text.isBlank()) {
                    snackbar(getString(R.string.clipboard_empty)).show()
                } else runOnDefaultDispatcher {
                    try {
                        val proxies = RawUpdater.parseRaw(text)
                        if (proxies.isNullOrEmpty()) onMainDispatcher {
                            snackbar(getString(R.string.no_proxies_found_in_clipboard)).show()
                        } else import(proxies)
                    } catch (e: SubscriptionFoundException) {
                        (requireActivity() as MainActivity).importSubscription(e.link.toUri())
                    } catch (e: Exception) {
                        Logs.w(e)

                        onMainDispatcher {
                            snackbar(e.readableMessage).show()
                        }
                    }
                }
            }

            R.id.action_import_file -> {
                startFilesForResult(importFile, "*/*")
            }

            R.id.action_new_socks -> {
                startActivity(Intent(requireActivity(), SocksSettingsActivity::class.java))
            }

            R.id.action_new_http -> {
                startActivity(Intent(requireActivity(), HttpSettingsActivity::class.java))
            }

            R.id.action_new_ss -> {
                startActivity(Intent(requireActivity(), ShadowsocksSettingsActivity::class.java))
            }

            R.id.action_new_vmess -> {
                startActivity(Intent(requireActivity(), VMessSettingsActivity::class.java))
            }

            R.id.action_new_vless -> {
                startActivity(Intent(requireActivity(), VMessSettingsActivity::class.java).apply {
                    putExtra("vless", true)
                })
            }

            R.id.action_new_trojan -> {
                startActivity(Intent(requireActivity(), TrojanSettingsActivity::class.java))
            }

            R.id.action_new_trojan_go -> {
                startActivity(Intent(requireActivity(), TrojanGoSettingsActivity::class.java))
            }

            R.id.action_new_mieru -> {
                startActivity(Intent(requireActivity(), MieruSettingsActivity::class.java))
            }

            R.id.action_new_naive -> {
                startActivity(Intent(requireActivity(), NaiveSettingsActivity::class.java))
            }

            R.id.action_new_hysteria -> {
                startActivity(Intent(requireActivity(), HysteriaSettingsActivity::class.java))
            }

            R.id.action_new_tuic -> {
                startActivity(Intent(requireActivity(), TuicSettingsActivity::class.java))
            }

            R.id.action_new_ssh -> {
                startActivity(Intent(requireActivity(), SSHSettingsActivity::class.java))
            }

            R.id.action_new_wg -> {
                startActivity(Intent(requireActivity(), WireGuardSettingsActivity::class.java))
            }

            R.id.action_new_shadowtls -> {
                startActivity(Intent(requireActivity(), ShadowTLSSettingsActivity::class.java))
            }

            R.id.action_new_anytls -> {
                startActivity(Intent(requireActivity(), AnyTLSSettingsActivity::class.java))
            }

            R.id.action_new_config -> {
                startActivity(Intent(requireActivity(), ConfigSettingActivity::class.java))
            }

            R.id.action_new_chain -> {
                startActivity(Intent(requireActivity(), ChainSettingsActivity::class.java))
            }

            R.id.action_update_subscription -> {
                val group = DataStore.currentGroup()
                if (group.type != GroupType.SUBSCRIPTION) {
                    snackbar(R.string.group_not_subscription).show()
                    Logs.e("onMenuItemClick: Group(${group.displayName()}) is not subscription")
                } else {
                    runOnLifecycleDispatcher {
                        GroupUpdater.startUpdate(group, true)
                    }
                }
            }

            R.id.action_views -> panels.libraryPanel()
            R.id.action_filter_nodes -> panels.editFilter()
            R.id.action_order -> panels.editOrder()
            R.id.action_edit_tools -> panels.toolbar()
            R.id.action_clear_traffic_statistics,
            R.id.action_connection_test_clear_results,
            R.id.action_connection_test_delete_unavailable,
            R.id.action_remove_duplicate -> management(item.itemId)

            R.id.action_connection_tcp_ping -> {
                pingTest(false)
            }

            R.id.action_connection_url_test -> {
                urlTest()
            }
        }
        return true
    }

    inner class TestDialog {
        val binding = LayoutProgressListBinding.inflate(layoutInflater)
        val builder = MaterialAlertDialogBuilder(requireContext()).setView(binding.root)
            .setPositiveButton(R.string.minimize) { _, _ ->
                minimize()
            }
            .setNegativeButton(android.R.string.cancel) { _, _ ->
                cancel()
            }
            .setCancelable(false)

        lateinit var cancel: () -> Unit
        lateinit var minimize: () -> Unit

        val dialogStatus = AtomicInteger(0) // 1: hidden 2: cancelled
        var notification: ConnectionTestNotification? = null

        val results: MutableSet<ProxyEntity> = ConcurrentHashMap.newKeySet()
        var proxyN = 0
        val finishedN = AtomicInteger(0)

        fun update(profile: ProxyEntity) {
            if (dialogStatus.get() != 2) {
                results.add(profile)
            }
            runOnMainDispatcher {
                val context = context ?: return@runOnMainDispatcher
                val progress = finishedN.addAndGet(1)
                val status = dialogStatus.get()
                notification?.updateNotification(
                    progress,
                    proxyN,
                    progress >= proxyN || status == 2
                )
                if (status >= 1) return@runOnMainDispatcher
                if (!isAdded) return@runOnMainDispatcher

                // refresh dialog

                var profileStatusText: String? = null
                var profileStatusColor = 0

                when (profile.status) {
                    -1 -> {
                        profileStatusText = profile.error
                        profileStatusColor = context.getColorAttr(android.R.attr.textColorSecondary)
                    }

                    0 -> {
                        profileStatusText = getString(R.string.connection_test_testing)
                        profileStatusColor = context.getColorAttr(android.R.attr.textColorSecondary)
                    }

                    1 -> {
                        profileStatusText = getString(R.string.available, profile.ping)
                        profileStatusColor = context.getColour(R.color.material_green_500)
                    }

                    2 -> {
                        profileStatusText = profile.error
                        profileStatusColor = context.getColour(R.color.material_red_500)
                    }

                    3 -> {
                        val err = profile.error ?: ""
                        val msg = Protocols.genFriendlyMsg(err)
                        profileStatusText = if (msg != err) msg else getString(R.string.unavailable)
                        profileStatusColor = context.getColour(R.color.material_red_500)
                    }
                }

                val text = SpannableStringBuilder().apply {
                    append("\n" + profile.displayName())
                    append("\n")
                    append(
                        profile.displayType(),
                        ForegroundColorSpan(context.getProtocolColor(profile.type)),
                        SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                    append(" ")
                    append(
                        profileStatusText,
                        ForegroundColorSpan(profileStatusColor),
                        SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                    append("\n")
                }

                binding.nowTesting.text = text
                binding.progress.text = "$progress / $proxyN"
            }
        }

    }

    @OptIn(DelicateCoroutinesApi::class)
    @Suppress("EXPERIMENTAL_API_USAGE")
    fun pingTest(icmpPing: Boolean) {
        if (DataStore.runningTest || (activity as? MainActivity)?.siteTests?.report?.value?.running == true) return else DataStore.runningTest = true
        val test = TestDialog()
        val dialog = test.builder.show()
        val testJobs = mutableListOf<Job>()
        val group = DataStore.currentGroup()

        val mainJob = runOnDefaultDispatcher {
            val profilesList = SagerDatabase.proxyDao.getByGroup(group.id).filter {
                if (icmpPing) {
                    if (it.requireBean().canICMPing()) {
                        return@filter true
                    }
                } else {
                    if (it.requireBean().canTCPing()) {
                        return@filter true
                    }
                }
                return@filter false
            }
            test.proxyN = profilesList.size
            val profiles = ConcurrentLinkedQueue(profilesList)
            repeat(minOf(DataStore.connectionTestConcurrent, profilesList.size)) {
                testJobs.add(launch(Dispatchers.IO) {
                    while (isActive) {
                        val profile = profiles.poll() ?: break

                        profile.status = 0
                        var address = profile.requireBean().serverAddress
                        if (!address.isIpAddress()) {
                            try {
                                SagerNet.underlyingNetwork!!.getAllByName(address).apply {
                                    if (isNotEmpty()) {
                                        address = this[0].hostAddress
                                    }
                                }
                            } catch (ignored: UnknownHostException) {
                            }
                        }
                        if (!isActive) break
                        if (!address.isIpAddress()) {
                            profile.status = 2
                            profile.error = app.getString(R.string.connection_test_domain_not_found)
                            test.update(profile)
                            continue
                        }
                        try {
                            if (icmpPing) {
                                // removed
                            } else {
                                val socket =
                                    SagerNet.underlyingNetwork?.socketFactory?.createSocket()
                                        ?: Socket()
                                try {
                                    socket.soTimeout = 3000
                                    socket.bind(InetSocketAddress(0))
                                    val start = SystemClock.elapsedRealtime()
                                    socket.connect(
                                        InetSocketAddress(
                                            address, profile.requireBean().serverPort
                                        ), 3000
                                    )
                                    if (!isActive) break
                                    profile.status = 1
                                    profile.ping = (SystemClock.elapsedRealtime() - start).toInt()
                                    test.update(profile)
                                } finally {
                                    socket.closeQuietly()
                                }
                            }
                        } catch (e: Exception) {
                            if (!isActive) break
                            val message = e.readableMessage

                            if (icmpPing) {
                                profile.status = 2
                                profile.error = getString(R.string.connection_test_unreachable)
                            } else {
                                profile.status = 2
                                when {
                                    !message.contains("failed:") -> profile.error =
                                        getString(R.string.connection_test_timeout)

                                    else -> when {
                                        message.contains("ECONNREFUSED") -> {
                                            profile.error =
                                                getString(R.string.connection_test_refused)
                                        }

                                        message.contains("ENETUNREACH") -> {
                                            profile.error =
                                                getString(R.string.connection_test_unreachable)
                                        }

                                        else -> {
                                            profile.status = 3
                                            profile.error = message
                                        }
                                    }
                                }
                            }
                            test.update(profile)
                        }
                    }
                })
            }

            testJobs.joinAll()

            runOnMainDispatcher {
                test.cancel()
            }
        }
        test.cancel = {
            test.dialogStatus.set(2)
            dialog.dismiss()
            runOnDefaultDispatcher {
                mainJob.cancel()
                testJobs.forEach { it.cancel() }
                test.results.forEach {
                    try {
                        val latest=SagerDatabase.proxyDao.getById(it.id)
                        if(latest!=null && latest.groupId==it.groupId && latest.type==it.type &&
                            latest.beanDigest()==it.beanDigest()) {
                            SagerDatabase.proxyDao.updateTestResult(it.id,it.status,it.ping,it.error)
                            ProfileSiteCache.scalar(it.id, "TCPing")
                        }
                    } catch (e: Exception) {
                        Logs.w(e)
                    }
                }
                GroupManager.postReload(group.id)
                DataStore.runningTest = false
            }
        }
        test.minimize = {
            test.dialogStatus.set(1)
            test.notification = ConnectionTestNotification(
                dialog.context,
                "[${group.displayName()}] ${getString(R.string.connection_test)}"
            )
            dialog.hide()
        }
    }

    fun urlTest() = showRetest()
    private fun showRetest() = retest.open()
    private fun management(id: Int) = manage.open(id)

    inner class GroupPagerAdapter : FragmentStateAdapter(this),
        ProfileManager.Listener,
        GroupManager.Listener {

        var selectedGroupIndex = 0
        var groupList: ArrayList<ProxyGroup> = ArrayList()
        var groupFragments: HashMap<Long, GroupFragment> = HashMap()

        private val pager = groupPager
        private var generation = 0

        private fun updatePage(position: Int) {
            if (position >= 0) pager.setCurrentItem(position, false)
            syncSelection(position)
            val hideTab = glassBar != null || groupList.size < 2
            tabLayout.isGone = hideTab
            toolbar.elevation = if (hideTab || connectionPanel != null) 0F else dp2px(4).toFloat()
        }

        fun reload() {
            pager.post {
                if (view == null || adapter !== this@GroupPagerAdapter) return@post
                val request = ++generation
                runOnDefaultDispatcher {
                    val groups = ArrayList(SagerDatabase.groupDao.allGroups())
                    if (groups.isEmpty()) {
                        SagerDatabase.groupDao.createGroup(ProxyGroup(ungrouped = true))
                        groups.addAll(SagerDatabase.groupDao.allGroups())
                    }
                    groups.find { it.ungrouped }?.let {
                        if (SagerDatabase.proxyDao.countByGroup(it.id) == 0L) groups.remove(it)
                    }
                    onMainDispatcher {
                        if (view == null || adapter !== this@GroupPagerAdapter || request != generation) return@onMainDispatcher
                        val selected = selectedItem?.groupId ?: DataStore.currentGroupId()
                        selectedGroupIndex = groupIndex(groups.map { it.id }, selected, pager.currentItem)
                        groupList = groups
                        notifyDataSetChanged()
                        updatePage(selectedGroupIndex)
                    }
                }
            }
        }

        override fun getItemCount(): Int {
            return groupList.size
        }

        override fun createFragment(position: Int): Fragment {
            return GroupFragment().apply {
                proxyGroup = groupList[position]
                groupFragments[proxyGroup.id] = this
                if (position == selectedGroupIndex) {
                    selected = true
                }
            }
        }

        override fun getItemId(position: Int): Long {
            return groupList[position].id
        }

        override fun containsItem(itemId: Long): Boolean {
            return groupList.any { it.id == itemId }
        }

        override suspend fun groupAdd(group: ProxyGroup) {
            onMainDispatcher {
                if (view == null || adapter !== this@GroupPagerAdapter) return@onMainDispatcher
                if (!select) DataStore.selectedGroup = group.id
                reload()
            }
        }

        override suspend fun groupRemoved(groupId: Long) {
            pager.post { groupFragments.remove(groupId) }
            reload()
        }

        override suspend fun groupUpdated(group: ProxyGroup) {
            onMainDispatcher {
                if (view == null || adapter !== this@GroupPagerAdapter) return@onMainDispatcher
                val index = groupList.indexOfFirst { it.id == group.id }
                if (index < 0) return@onMainDispatcher
                groupList[index] = group
                tabLayout.getTabAt(index)?.text = group.displayName()
                glassBar?.render(groupList.map { it.displayName() }, pager.currentItem)
            }
        }

        override suspend fun groupUpdated(groupId: Long) {
            SagerDatabase.groupDao.getById(groupId)?.let { groupUpdated(it) }
        }

        override suspend fun onAdd(profile: ProxyEntity) {
            onMainDispatcher {
                if (view == null || adapter !== this@GroupPagerAdapter) return@onMainDispatcher
                if (groupList.none { it.id == profile.groupId }) {
                    if (!select) DataStore.selectedGroup = profile.groupId
                    reload()
                }
            }
        }

        override suspend fun onUpdated(data: TrafficData) = Unit

        override suspend fun onUpdated(profile: ProxyEntity, noTraffic: Boolean) = Unit

        override suspend fun onRemoved(groupId: Long, profileId: Long) {
            val group = groupList.find { it.id == groupId } ?: return
            if (group.ungrouped && SagerDatabase.proxyDao.countByGroup(groupId) == 0L) {
                reload()
            }
        }
    }

    class GroupFragment : Fragment() {

        lateinit var proxyGroup: ProxyGroup
        var selected = false

        override fun onCreateView(
            inflater: LayoutInflater,
            container: ViewGroup?,
            savedInstanceState: Bundle?,
        ): View {
            return LayoutProfileListBinding.inflate(inflater).root
        }

        internal lateinit var undoManager: UndoSnackbarManager<PendingRemoval>
        var adapter: ConfigurationAdapter? = null

        override fun onSaveInstanceState(outState: Bundle) {
            super.onSaveInstanceState(outState)

            if (::proxyGroup.isInitialized) {
                outState.putParcelable("proxyGroup", proxyGroup)
            }
        }

        override fun onViewStateRestored(savedInstanceState: Bundle?) {
            super.onViewStateRestored(savedInstanceState)

            savedInstanceState?.getParcelable<ProxyGroup>("proxyGroup")?.also {
                proxyGroup = it
                onViewCreated(requireView(), null)
            }
        }

        private val isEnabled: Boolean
            get() {
                return DataStore.serviceState.let { it.canStop || it == BaseService.State.Stopped }
            }

        lateinit var layoutManager: LinearLayoutManager
        lateinit var configurationListView: RecyclerView
        private lateinit var columns: ProfileSites
        private val siteTests get() = (activity as? MainActivity)?.siteTests

        val select by lazy {
            try {
                (parentFragment as ConfigurationFragment).select
            } catch (e: Exception) {
                Logs.e(e)
                false
            }
        }
        val selectedItem by lazy {
            try {
                (parentFragment as ConfigurationFragment).selectedItem
            } catch (e: Exception) {
                Logs.e(e)
                null
            }
        }

        override fun onResume() {
            super.onResume()

            if (::configurationListView.isInitialized && configurationListView.size == 0) {
                configurationListView.adapter = adapter
                runOnDefaultDispatcher {
                    adapter?.reloadProfiles()
                }
            } else if (!::configurationListView.isInitialized) {
                onViewCreated(requireView(), null)
            }
            if (!select) (parentFragment as? ConfigurationFragment)?.panels?.let {
                it.render()
                if (::proxyGroup.isInitialized && adapter?.loaded==true) it.restore(proxyGroup)
            }
            configurationListView.requestFocus()
        }

        override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
            if (!::proxyGroup.isInitialized) return

            (parentFragment as? ConfigurationFragment)?.adapter?.groupFragments?.set(proxyGroup.id,this)
            columns = ProfileSites(DataStore.testSites())
            configurationListView = view.findViewById(R.id.configuration_list)
            if ((activity as? ThemedActivity)?.appearance?.modern == true) {
                configurationListView.setPadding(view.px(12), view.px(2), view.px(12), view.px(10))
                (parentFragment?.view as? FloatingPage)?.bind(configurationListView)
            }
            layoutManager = FixedLinearLayoutManager(configurationListView)
            configurationListView.layoutManager = layoutManager
            adapter = ConfigurationAdapter()
            ProfileManager.addListener(adapter!!)
            GroupManager.addListener(adapter!!)
            configurationListView.adapter = adapter
            configurationListView.setItemViewCacheSize(20)
            var previous = 0L
            siteTests?.report?.observe(viewLifecycleOwner) { report ->
                val active = report?.profileId ?: 0L
                for (i in 0 until configurationListView.childCount) {
                    val holder = configurationListView.getChildViewHolder(
                        configurationListView.getChildAt(i)
                    ) as? ConfigurationHolder ?: continue
                    if (holder.itemId == active || holder.itemId == previous) holder.bindSites()
                }
                if(!select && report!=null && !report.running && report.results.isNotEmpty() &&
                    adapter?.orderForCards()?.panel==true) adapter?.refreshCards()
                previous = active
            }

            if (!select) {

                undoManager = UndoSnackbarManager(activity as MainActivity, adapter!!)

                ItemTouchHelper(object : ItemTouchHelper.SimpleCallback(
                    ItemTouchHelper.UP or ItemTouchHelper.DOWN, ItemTouchHelper.START
                ) {
                    override fun getSwipeDirs(
                        recyclerView: RecyclerView,
                        viewHolder: RecyclerView.ViewHolder,
                    ): Int {
                        return 0
                    }

                    override fun getDragDirs(
                        recyclerView: RecyclerView,
                        viewHolder: RecyclerView.ViewHolder,
                    ) = if (isEnabled && adapter?.canMove == true) super.getDragDirs(recyclerView, viewHolder) else 0

                    override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {
                    }

                    override fun onMove(
                        recyclerView: RecyclerView,
                        viewHolder: RecyclerView.ViewHolder, target: RecyclerView.ViewHolder,
                    ): Boolean {
                        adapter?.move(
                            viewHolder.bindingAdapterPosition, target.bindingAdapterPosition
                        )
                        return true
                    }

                    override fun clearView(
                        recyclerView: RecyclerView,
                        viewHolder: RecyclerView.ViewHolder,
                    ) {
                        super.clearView(recyclerView, viewHolder)
                        adapter?.commitMove()
                    }
                }).attachToRecyclerView(configurationListView)

            }

        }

        override fun onDestroy() {
            adapter?.let {
                ProfileManager.removeListener(it)
                GroupManager.removeListener(it)
            }

            super.onDestroy()

            if (!::undoManager.isInitialized) return
            undoManager.flush()
        }

        inner class ConfigurationAdapter : RecyclerView.Adapter<ConfigurationHolder>(),
            ProfileManager.Listener,
            GroupManager.Listener,
            UndoSnackbarManager.Interface<PendingRemoval> {

            init {
                setHasStableIds(true)
            }

            var configurationIdList: MutableList<Long> = mutableListOf()
            val configurationList = HashMap<Long, ProxyEntity>()

            private fun getItem(profileId: Long): ProxyEntity {
                var profile = configurationList[profileId]
                if (profile == null) {
                    profile = ProfileManager.getProfile(profileId)
                    if (profile != null) {
                        configurationList[profileId] = profile
                    }
                }
                return profile!!
            }

            private fun getItemAt(index: Int) = getItem(configurationIdList[index])

            override fun onCreateViewHolder(
                parent: ViewGroup,
                viewType: Int,
            ): ConfigurationHolder {
                return ConfigurationHolder(
                    LayoutInflater.from(parent.context)
                        .inflate(R.layout.layout_profile, parent, false)
                )
            }

            override fun getItemId(position: Int): Long {
                return configurationIdList[position]
            }

            override fun onBindViewHolder(holder: ConfigurationHolder, position: Int) {
                try {
                    holder.bind(getItemAt(position))
                } catch (ignored: NullPointerException) { // when group deleted
                }
            }

            override fun onViewAttachedToWindow(holder: ConfigurationHolder) {
                // Cached holders can return without onBindViewHolder after an off-screen test.
                holder.bindSites()
            }

            override fun getItemCount(): Int {
                return configurationIdList.size
            }

            private val updated = HashSet<ProxyEntity>()

            private val parent get() = parentFragment as? ConfigurationFragment
            private var table: SiteTable? = null
            private var byId: Map<Long,SiteRow> = emptyMap()
            private var order = NodeOrder()
            private var generation = java.util.concurrent.atomic.AtomicInteger()
            var canMove = false
                private set

            val loaded get() = table != null
            fun refreshCards() = reloadProfiles(keepOrder=true)
            private var searchJob: Job? = null
            private var displayedQuery: String? = null
            val searchReady get() = loaded && displayedQuery != null && displayedQuery == parent?.views?.query

            /** 只重筛已排好序的内存快照。连续输入不重复查询 Room，也不重建代理链。 */
            fun searchChanged(first: Boolean = false, fixed: List<Long>? = null) {
                val pf = parent ?: return
                if (select || view == null || !loaded || adapter !== this@ConfigurationAdapter) return
                val g = proxyGroup
                val query = pf.views.query
                val filter = pf.views.current(g).filter!!
                val locating = g.id in pf.views.locate
                val selectedId = DataStore.selectedProxy
                val snapshot = byId
                searchJob?.cancel()
                fun publish(ids: List<Long>) {
                    if (adapter !== this@ConfigurationAdapter || pf.view == null || snapshot !== byId ||
                        query != pf.views.query || (g.id in pf.views.locate) != locating) return
                    displayedQuery = query
                    canMove = !locating && order.mode == 0 && filter == NodeFilter() && query.isBlank()
                    configurationIdList.clear()
                    configurationIdList.addAll(ids)
                    if (fixed == null && !locating) pf.views.frozen.remove(g.bindingKey())
                    notifyDataSetChanged()
                    if (DataStore.selectedGroup == g.id) {
                        pf.panels.render()
                        pf.panels.restore(g)
                    }
                    if (configurationIdList.isNotEmpty() && (first || locating || fixed == null && query.isNotBlank())) {
                        val index = if (first && selected) configurationIdList.indexOf(selectedId).coerceAtLeast(0) else 0
                        configurationListView.scrollTo(index, true)
                    }
                }
                // 刷新已完成的测量只更新卡片，冻结中的可见范围不能短暂变成「搜索中」。
                if (fixed != null && !locating) return publish(fixed.filter { it in snapshot })
                if (locating) return publish(listOfNotNull(selectedId.takeIf { it in snapshot }))
                if (filter == NodeFilter() && query.isBlank()) return publish(snapshot.keys.toList())
                displayedQuery = null
                canMove = false
                searchJob = viewLifecycleOwner.lifecycleScope.launch {
                    val ids = kotlinx.coroutines.withContext(Dispatchers.Default) {
                        val accept = filter.matcher(query, System.currentTimeMillis())
                        snapshot.mapNotNull { (id, row) ->
                            ensureActive()
                            id.takeIf { accept(row) }
                        }
                    }
                    publish(ids)
                }
            }

            internal fun sitesFor(id:Long) = byId[id]
            internal fun orderForCards() = order

            fun move(from: Int, to: Int) {
                val first = getItemAt(from)
                var previousOrder = first.userOrder
                val (step, range) = if (from < to) Pair(1, from until to) else Pair(
                    -1, to + 1 downTo from
                )
                for (i in range) {
                    val next = getItemAt(i + step)
                    val order = next.userOrder
                    next.userOrder = previousOrder
                    previousOrder = order
                    configurationIdList[i] = next.id
                    updated.add(next)
                }
                first.userOrder = previousOrder
                configurationIdList[to] = first.id
                byId = configurationIdList.associateWith { byId.getValue(it) }
                updated.add(first)
                notifyItemMoved(from, to)
            }

            fun commitMove() = runOnDefaultDispatcher {
                updated.forEach { SagerDatabase.proxyDao.updateProxy(it) }
                updated.clear()
            }

            fun remove(pos: Int) {
                if (pos < 0) return
                configurationIdList.removeAt(pos)
                notifyItemRemoved(pos)
            }

            override fun undo(actions: List<Pair<Int, PendingRemoval>>) {
                for ((index, request) in actions.toList()) {
                    val item = request.node
                    configurationListView.post {
                        configurationList[item.id] = item
                        if(item.id !in configurationIdList) configurationIdList.add(index.coerceAtMost(itemCount), item.id) else return@post
                        notifyDataSetChanged()
                    }
                }
            }

            override fun commit(actions: List<Pair<Int, PendingRemoval>>) {
                val controller=parent?.manage ?: return
                val pending=actions.toList()
                runOnDefaultDispatcher {
                    val rejected = pending.count { !controller.commitRemoval(it.second) }
                    GroupManager.postReload(proxyGroup.id)
                    if (rejected > 0) onMainDispatcher {
                        if (isAdded && view != null) parent?.snackbar("对象或引用已变，$rejected 个配置未移除，请重新核对")?.show()
                    }
                }
            }

            override suspend fun onAdd(profile: ProxyEntity) {
                if(profile.groupId == proxyGroup.id) reloadProfiles()
            }

            override suspend fun onUpdated(profile: ProxyEntity, noTraffic: Boolean) {
                if(profile.groupId == proxyGroup.id) reloadProfiles()
            }

            override suspend fun onUpdated(data: TrafficData) {
                try {
                    val index = configurationIdList.indexOf(data.id)
                    if (index != -1) {
                        val holder = layoutManager.findViewByPosition(index)
                            ?.let { configurationListView.getChildViewHolder(it) } as ConfigurationHolder?
                        if (holder != null) {
                            onMainDispatcher {
                                if (holder.itemId == data.id) holder.bind(holder.entity, data)
                            }
                        }
                    }
                } catch (e: Exception) {
                    Logs.w(e)
                }
            }

            override suspend fun onRemoved(groupId: Long, profileId: Long) {
                if(groupId == proxyGroup.id) reloadProfiles()
            }

            override suspend fun groupAdd(group: ProxyGroup) = Unit
            override suspend fun groupRemoved(groupId: Long) = Unit

            override suspend fun groupUpdated(group: ProxyGroup) {
                if (group.id != proxyGroup.id) return
                proxyGroup = group
                reloadProfiles()
            }

            override suspend fun groupUpdated(groupId: Long) {
                if (groupId != proxyGroup.id) return
                proxyGroup = SagerDatabase.groupDao.getById(groupId) ?: return
                reloadProfiles()
            }

            fun reloadProfiles(keepOrder:Boolean=false) {
                val request=generation.incrementAndGet()
                configurationListView.post {
                    val pf=parent ?: return@post
                    if(view==null || pf.view==null || adapter!==this@ConfigurationAdapter || request!=generation.get()) return@post
                    val g=proxyGroup
                    val parts=if (select) ViewParts(NodeFilter(),NodeOrder(g.order),RetestDefaults()) else pf.views.current(g)
                    val groupKey=g.bindingKey()
                    if (!select && keepOrder && searchReady) pf.views.frozen[groupKey]=configurationIdList.toList()
                    val sorting=parts.order!!
                    val selectedId=selectedItem?.id ?: DataStore.selectedProxy
                    runOnDefaultDispatcher {
                        val data=SiteTable.load(g,sorting.source,sorting.policy)
                        val rows=sorting.sorted(data.rows,data.columns.targets)
                        val indexed = rows.associateBy { it.entity.id }
                        onMainDispatcher {
                            if(view==null || pf.view==null || adapter!==this@ConfigurationAdapter || request!=generation.get()) return@onMainDispatcher
                            val first=table==null
                            table=data
                            byId=indexed
                            columns=data.columns
                            order=sorting
                            configurationList.clear()
                            configurationList.putAll(rows.associate { it.entity.id to it.entity })
                            if (select) {
                                configurationIdList.clear()
                                configurationIdList.addAll(indexed.keys)
                                notifyDataSetChanged()
                                if (first && configurationIdList.isNotEmpty()) {
                                    val index = if (selected) configurationIdList.indexOf(selectedId).coerceAtLeast(0) else 0
                                    configurationListView.scrollTo(index, true)
                                }
                            } else {
                                val fixed = if (first || keepOrder) pf.views.frozen[groupKey] else null
                                searchChanged(first && !keepOrder, fixed)
                            }
                            if (!select && sorting.mode>=3 && sorting.ranking(columns.targets)==null && DataStore.selectedGroup==g.id)
                                pf.snackbar("排序网站失效，请重新选择").show()
                        }
                    }
                }
            }
        }

        inner class ConfigurationHolder(val view: View) : RecyclerView.ViewHolder(view),
            PopupMenu.OnMenuItemClickListener {

            lateinit var entity: ProxyEntity

            val profileName: TextView = view.findViewById(R.id.profile_name)
            val profileType: TextView = view.findViewById(R.id.profile_type)
            val profileAddress: TextView = view.findViewById(R.id.profile_address)
            val profileStatus: TextView = view.findViewById(R.id.profile_status)
            private val profileSites: ProfileSitesView = view.findViewById(R.id.profile_sites)

            fun bindSites() {
                if (!::entity.isInitialized) return
                val pf=parentFragment as? ConfigurationFragment ?: return
                val order=adapter?.orderForCards() ?: return
                val row=adapter?.sitesFor(entity.id) ?: return
                val keys=columns.targets
                val visible=order.display.ifEmpty { keys }.filter { it in keys }.take(if(order.fold>0) order.fold else 32)
                val indices=visible.map { keys.indexOf(it) }
                val live=siteTests?.report?.value?.takeIf {
                    order.panel && it.running && it.profileId==entity.id && it.sites==columns.sites
                }
                val names=indices.map { i ->
                    val r=row.readings.getValue(keys[i])
                    columns.labels[i] + when {
                        live!=null -> ""
                        r.legacy!=null -> " · 旧"
                        r.sample!=null && r.delay==null -> " · 失效"
                        else -> ""
                    }
                }
                val values=indices.map { i ->
                    val r=row.readings.getValue(keys[i])
                    if(live!=null) live.results.getOrNull(i) else r.delay ?: r.legacy
                }
                profileSites.show(names,values,live!=null)
                profileSites.contentDescription = indices.mapIndexed { pos,i ->
                    val reading = row.readings.getValue(keys[i])
                    val whenRead = reading.sample?.time?.let { java.text.DateFormat.getDateTimeInstance().format(java.util.Date(it)) }
                    listOfNotNull(columns.labels[i], if (reading.legacy != null) "来源和时间未知" else order.source.label,
                        if(live != null) "测试中" else reading.state.label,
                        values[pos]?.takeIf { it >= 0 }?.let { "$it 毫秒" }, if (live == null) whenRead else null).joinToString("，")
                }.joinToString("。")
                val score=order.ranking(keys)?.score(entity.id,entity.userOrder,row.delays)
                val info=view.findViewById<TextView>(R.id.site_explanation)
                info.isGone=select
                info.text=order.source.label + (score?.let {
                    if (it.pending) " · 待补测 ${it.measured}/${it.total}" else " · 可达 ${it.reachable}/${if(order.mode==5) it.measured else it.total}"
                } ?: "") + if (row.readings.values.any { it.legacy!=null }) " · 旧记录来源和时间未知" else " · 逐站详情"
                if (!select) {
                    info.setOnClickListener { pf.panels.detail(entity.id) }
                    profileSites.setOnClickListener { pf.panels.detail(entity.id) }
                }
            }

            val trafficText: TextView = view.findViewById(R.id.traffic_text)
            val selectedView: LinearLayout = view.findViewById(R.id.selected_view)
            val editButton: ImageView = view.findViewById(R.id.edit)
            val shareLayout: LinearLayout = view.findViewById(R.id.share)
            val shareLayer: LinearLayout = view.findViewById(R.id.share_layer)
            val shareButton: ImageView = view.findViewById(R.id.shareIcon)
            val removeButton: ImageView = view.findViewById(R.id.remove)

            fun bind(proxyEntity: ProxyEntity, trafficData: TrafficData? = null) {
                val pf = parentFragment as? ConfigurationFragment ?: return

                entity = proxyEntity
                if (trafficData == null) bindSites()

                if (select) {
                    view.setOnClickListener {
                        (requireActivity() as SelectCallback).returnProfile(proxyEntity.id)
                    }
                } else {
                    view.setOnClickListener {
                        if (DataStore.selectedProxy != proxyEntity.id) pf.manage.switch(proxyEntity)
                        else if (SagerNet.isTv) {
                            if (DataStore.serviceState.started) SagerNet.stopService() else SagerNet.startService()
                        }
                    }
                }

                profileName.text = proxyEntity.displayName()
                profileType.text = proxyEntity.displayType()
                profileType.setTextColor(if ((activity as? ThemedActivity)?.appearance?.modern == true)
                    view.color(R.color.next_link) else requireContext().getProtocolColor(proxyEntity.type))

                var rx = proxyEntity.rx
                var tx = proxyEntity.tx
                if (trafficData != null) {
                    // use new data
                    tx = trafficData.tx
                    rx = trafficData.rx
                }

                val showTraffic = rx + tx != 0L
                trafficText.isVisible = showTraffic
                if (showTraffic) {
                    trafficText.text = view.context.getString(
                        R.string.traffic,
                        Formatter.formatFileSize(view.context, tx),
                        Formatter.formatFileSize(view.context, rx)
                    )
                }

                var address = proxyEntity.displayAddress()
                if (showTraffic && address.length >= 30) {
                    address = address.substring(0, 27) + "..."
                }

                if (proxyEntity.requireBean().name.isBlank() || !pf.alwaysShowAddress) {
                    address = ""
                }

                profileAddress.text = address
                (trafficText.parent as View).isGone =
                    (!showTraffic || proxyEntity.status <= 0) && address.isBlank()

                if (proxyEntity.status <= 0) {
                    if (showTraffic) {
                        profileStatus.text = trafficText.text
                        profileStatus.setTextColor(requireContext().getColorAttr(android.R.attr.textColorSecondary))
                        trafficText.text = ""
                    } else {
                        profileStatus.text = ""
                    }
                } else if (proxyEntity.status == 1) {
                    profileStatus.text = getString(R.string.profile_batch_status,
                        getString(R.string.available, proxyEntity.ping))
                    profileStatus.setTextColor(requireContext().getColour(R.color.material_green_500))
                } else {
                    profileStatus.setTextColor(requireContext().getColour(R.color.material_red_500))
                    if (proxyEntity.status == 2) {
                        profileStatus.text = getString(R.string.profile_batch_status,
                            proxyEntity.error ?: getString(R.string.unavailable))
                    }
                }

                if (proxyEntity.status == 3) {
                    val err = proxyEntity.error ?: "<?>"
                    val msg = Protocols.genFriendlyMsg(err)
                    profileStatus.text = getString(R.string.profile_batch_status,
                        if (msg != err) msg else getString(R.string.unavailable))
                    profileStatus.setOnClickListener {
                        alert(err).tryToShow()
                    }
                } else {
                    profileStatus.setOnClickListener(null)
                }

                editButton.setOnClickListener {
                    it.context.startActivity(
                        proxyEntity.settingIntent(
                            it.context, proxyGroup.type == GroupType.SUBSCRIPTION
                        )
                    )
                }

                removeButton.setOnClickListener {
                    pf.manage.single(proxyEntity) { request ->
                        val list=adapter ?: return@single
                        val index=list.configurationIdList.indexOf(proxyEntity.id)
                        if (index>=0) {
                            list.remove(index)
                            undoManager.remove(index to request)
                        }
                    }
                }

                val selectOrChain = select || proxyEntity.type == ProxyEntity.TYPE_CHAIN
                shareLayout.isGone = selectOrChain
                editButton.isGone = select
                removeButton.isGone = select

                proxyEntity.nekoBean?.apply {
                    shareLayout.isGone = true
                }

                runOnDefaultDispatcher {
                    val selected = (selectedItem?.id ?: DataStore.selectedProxy) == proxyEntity.id
                    val started =
                        selected && DataStore.serviceState.started && DataStore.currentProfile == proxyEntity.id
                    onMainDispatcher {
                        if (entity.id != proxyEntity.id) return@onMainDispatcher
                        editButton.isEnabled = !started
                        removeButton.isEnabled = !started
                        selectedView.visibility = if (selected) View.VISIBLE else View.INVISIBLE
                    }

                    fun showShare(anchor: View) {
                        val popup = PopupMenu(requireContext(), anchor)
                        popup.menuInflater.inflate(R.menu.profile_share_menu, popup.menu)

                        when {
                            !proxyEntity.haveStandardLink() -> {
                                popup.menu.findItem(R.id.action_group_qr).subMenu?.removeItem(R.id.action_standard_qr)
                                popup.menu.findItem(R.id.action_group_clipboard).subMenu?.removeItem(
                                    R.id.action_standard_clipboard
                                )
                            }

                            !proxyEntity.haveLink() -> {
                                popup.menu.removeItem(R.id.action_group_qr)
                                popup.menu.removeItem(R.id.action_group_clipboard)
                            }
                        }

                        if (proxyEntity.nekoBean != null) {
                            popup.menu.removeItem(R.id.action_group_configuration)
                        }

                        popup.setOnMenuItemClickListener(this@ConfigurationHolder)
                        popup.show()
                    }

                    if (!(select || proxyEntity.type == ProxyEntity.TYPE_CHAIN)) {
                        onMainDispatcher {
                            if (entity.id != proxyEntity.id) return@onMainDispatcher
                            shareLayer.setBackgroundColor(Color.TRANSPARENT)
                            shareButton.setImageResource(R.drawable.ic_social_share)
                            shareButton.setColorFilter(Color.GRAY)
                            shareButton.isVisible = true

                            shareLayout.setOnClickListener {
                                showShare(it)
                            }
                        }
                    }
                }

            }

            var currentName = ""
            fun showCode(link: String) {
                QRCodeDialog(link, currentName).showAllowingStateLoss(parentFragmentManager)
            }

            fun export(link: String) {
                val success = SagerNet.trySetPrimaryClip(link)
                (activity as MainActivity).snackbar(if (success) R.string.action_export_msg else R.string.action_export_err)
                    .show()
            }

            override fun onMenuItemClick(item: MenuItem): Boolean {
                try {
                    currentName = entity.displayName()!!
                    when (item.itemId) {
                        R.id.action_standard_qr -> showCode(entity.toStdLink())
                        R.id.action_standard_clipboard -> export(entity.toStdLink())
                        R.id.action_universal_qr -> showCode(entity.requireBean().toUniversalLink())
                        R.id.action_universal_clipboard -> export(
                            entity.requireBean().toUniversalLink()
                        )

                        R.id.action_config_export_clipboard -> export(entity.exportConfig().first)
                        R.id.action_config_export_file -> {
                            val cfg = entity.exportConfig()
                            DataStore.serverConfig = cfg.first
                            startFilesForResult(
                                (parentFragment as ConfigurationFragment).exportConfig, cfg.second
                            )
                        }
                    }
                } catch (e: Exception) {
                    Logs.w(e)
                    (activity as MainActivity).snackbar(e.readableMessage).show()
                    return true
                }
                return true
            }
        }

    }

    private val exportConfig =
        registerForActivityResult(ActivityResultContracts.CreateDocument()) { data ->
            if (data != null) {
                runOnDefaultDispatcher {
                    try {
                        (requireActivity() as MainActivity).contentResolver.openOutputStream(data)!!
                            .bufferedWriter()
                            .use {
                                it.write(DataStore.serverConfig)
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

}
