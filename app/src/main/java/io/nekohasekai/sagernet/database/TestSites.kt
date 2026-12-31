package io.nekohasekai.sagernet.database

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI

internal data class TestSite(val name: String, val url: String) {
    val host get() = url.toHttpUrlOrNull()?.host.orEmpty()
    val label get() = name.ifBlank { host }
    override fun toString() = "TestSite($host)"
}

internal object TestSites {
    const val MAX_SITES = 32
    const val MAX_NAME = 48
    const val MAX_URL = 4096
    const val DEFAULT_CONCURRENCY = 5

    enum class Error { NAME, ADDRESS, DUPLICATE }

    // Keep the original spelling (including query escapes). Only the comparison
    // key is canonicalized. Fragments are never sent in the HTTP request.
    private fun key(url: String): HttpUrl? {
        if (url.length !in 1..MAX_URL || url.any { it.isWhitespace() || it.isISOControl() }) return null
        val uri = try { URI(url) } catch (_: java.net.URISyntaxException) { return null }
        val authority = uri.rawAuthority ?: return null
        if ('@' in authority || authority.endsWith(':')) return null
        val http = url.toHttpUrlOrNull() ?: return null
        if (http.host.trim('.').isEmpty() || ".." in http.host || http.host.startsWith('.')) return null
        return http.newBuilder().fragment(null).build()
    }

    private fun validName(name: String) =
        name.codePointCount(0, name.length) <= MAX_NAME &&
            name.none { it.isISOControl() || it in '\u2028'..'\u202e' || it in '\u2066'..'\u2069' }

    fun error(site: TestSite, sites: List<TestSite>, editing: Int = -1): Error? {
        if (!validName(site.name)) return Error.NAME
        val target = key(site.url) ?: return Error.ADDRESS
        if (sites.indices.any { it != editing && key(sites[it].url) == target }) return Error.DUPLICATE
        return null
    }

    fun encode(sites: List<TestSite>): String {
        require(sites.size in 1..MAX_SITES)
        val array = JSONArray()
        sites.forEachIndexed { i, site ->
            require(error(site, sites.subList(0, i)) == null)
            array.put(JSONObject().put("name", site.name).put("url", site.url))
        }
        return array.toString()
    }

    // The old scalar is authoritative for batch node tests. An old backup or
    // an inconsistent list must never cause tests against a different site.
    fun read(primary: String, encoded: String?): List<TestSite> {
        val legacy = listOf(TestSite("", primary))
        if (encoded.isNullOrEmpty() || encoded.length > MAX_SITES * (MAX_URL * 3 + 1024)) return legacy
        return try {
            val array = JSONArray(encoded)
            if (array.length() !in 1..MAX_SITES) return legacy
            val sites = mutableListOf<TestSite>()
            val seen = hashSetOf<HttpUrl>()
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val name = obj.get("name") as? String ?: return legacy
                val url = obj.get("url") as? String ?: return legacy
                val site = TestSite(name, url)
                if (!validName(name) || !seen.add(key(url) ?: return legacy)) return legacy
                sites.add(site)
            }
            if (sites.first().url == primary) sites else legacy
        } catch (_: org.json.JSONException) {
            legacy
        }
    }
}
