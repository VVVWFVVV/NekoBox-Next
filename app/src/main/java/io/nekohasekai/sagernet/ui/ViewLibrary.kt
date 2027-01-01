package io.nekohasekai.sagernet.ui

import androidx.annotation.Keep
import androidx.lifecycle.ViewModel
import com.google.gson.Gson
import io.nekohasekai.sagernet.database.*

@Keep
internal data class SavedView(val name: String = "", val parts: ViewParts = ViewParts(),
                              val groups: List<String> = emptyList())
@Keep
internal data class DiagnosticTemplate(val name: String = "", val targets: List<String> = emptyList(),
                                       val checks: List<Int> = emptyList())
@Keep
internal data class ViewLibrary(
    val global: ViewParts = ViewParts(), val groups: Map<String,ViewParts> = emptyMap(),
    val views: List<SavedView> = emptyList(), val buttons: List<Int> = listOf(0,1,2,3),
    val collapsed: Boolean = false, val diagnostics: List<DiagnosticTemplate> = emptyList()
) {
    fun save() {
        DataStore.configurationStore.putString(KEY,Gson().toJson(this))
    }
    companion object {
        private const val KEY = "nodeViews.v1"
        fun load(): ViewLibrary = runCatching {
            val raw = DataStore.configurationStore.getString(KEY) ?: return ViewLibrary()
            Gson().fromJson(raw,ViewLibrary::class.java).also { lib ->
                require(lib.buttons.distinct() == lib.buttons && lib.buttons.all { it in 0..3 })
                lib.diagnostics.forEach { require(it.checks.all { i -> i in 0..3 } && it.targets.isNotEmpty()) }
                (lib.groups.values + lib.global + lib.views.map { it.parts }).forEach { parts ->
                    parts.filter?.let { require(it.validShape()) }
                    parts.order?.let { require(it.mode in 0..6 && it.fold in 0..32 && it.targets.size <= 32) }
                    parts.retest?.let { require(it.scope in 0..2 && it.parallel in 0..4 &&
                        it.states.all { state -> SiteState.entries.any { s -> s.name == state } }) }
                }
            }
        }.getOrElse { ViewLibrary() }
    }
}

internal fun ProxyGroup.bindingKey(): String =
    "${ProfileSiteCache.groupBinding(id)}:$id:$type:$name:${subscription?.link.orEmpty()}".siteDigest()

internal class ViewSession : ViewModel() {
    var library = ViewLibrary.load()
    val temporary = mutableMapOf<String,ViewParts>()
    val previous = mutableMapOf<String,ViewParts>()
    val names = mutableMapOf<String,String>()
    val previousNames = mutableMapOf<String,String>()
    val frozen = mutableMapOf<String,List<Long>>()
    // 配置页共享同一条临时搜索。它只驻留在 ViewModel，永不写入 ViewLibrary。
    var query = ""
        private set
    fun changeSearch(text: String): Boolean {
        if (query == text) return false
        query = text
        locate.clear()
        frozen.clear()
        return true
    }
    val locate = mutableSetOf<Long>()
    var collapsed = library.collapsed
    fun save(next: ViewLibrary) {
        val updated = next.copy(diagnostics=ViewLibrary.load().diagnostics)
        updated.save()
        library = updated
    }
    fun current(group: ProxyGroup): ViewParts {
        val key = group.bindingKey()
        return (library.groups[key] ?: ViewParts()).resolve(group,library.global,temporary[key] ?: ViewParts())
    }
    fun undo(key: String) {
        val prev = previous.remove(key)
        if (prev == null || prev.indices.isEmpty()) temporary.remove(key) else temporary[key] = prev
        names.remove(key)
        previousNames.remove(key)?.let { names[key] = it }
        frozen.remove(key)
    }

    fun temporary(group: ProxyGroup, parts: ViewParts, name: String? = null) {
        val key = group.bindingKey()
        val old = temporary[key] ?: ViewParts()
        previousNames.remove(key)
        names.remove(key)?.let { previousNames[key] = it }
        if (name != null) names[key] = name
        frozen.remove(key)
        previous[key] = old
        temporary[key] = old.overlay(parts)
    }
}
