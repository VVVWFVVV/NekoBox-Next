package io.nekohasekai.sagernet.update

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** The former maintenance sequence follows the corresponding three-part version. */
internal class Release private constructor(val tag: String, private val parts: List<Int>) :
    Comparable<Release> {
    val version get() = tag.removePrefix("v")
    val page get() = "${NextProject.RELEASES}/tag/$tag"

    override fun compareTo(other: Release): Int {
        for (index in parts.indices) {
            val diff = parts[index].compareTo(other.parts[index])
            if (diff != 0) return diff
        }
        return 0
    }

    companion object {
        private val pattern = Regex("""v?([0-9]+)\.([0-9]+)\.([0-9]+)(?:-maint\.([0-9]+))?""")

        fun parse(tag: String): Release {
            val match = requireNotNull(pattern.matchEntire(tag))
            val parts = match.groupValues.drop(1).map { it.ifEmpty { "0" }.toInt() }
            return Release(tag, parts)
        }

        fun fromApi(json: String): Release {
            val data = JSONObject(json)
            require(data.get("draft") == false && data.get("prerelease") == false)
            return parse(data.getString("tag_name"))
        }

        fun fromRedirect(location: String): Release {
            val prefix = "${NextProject.RELEASES}/tag/"
            require(location.startsWith(prefix))
            return parse(location.removePrefix(prefix))
        }
    }
}

internal class AppUpdates(private val client: Call.Factory = http) {
    private companion object {
        val http by lazy {
            OkHttpClient.Builder()
                .followRedirects(false)
                .callTimeout(10, TimeUnit.SECONDS)
                .build()
        }
    }

    suspend fun latest(): Release {
        try {
            return fetch(NextProject.API) { response ->
                if (response.code != 200) throw IOException("GitHub API HTTP ${response.code}")
                require(!response.body.source().request(1024L * 1024 + 1))
                Release.fromApi(response.body.string())
            }
        } catch (_: IOException) {
            // The public API quota is shared by IP. Only trust this repository's own tag URL.
            currentCoroutineContext().ensureActive()
            return fetch(NextProject.LATEST) { response ->
                require(response.isRedirect)
                Release.fromRedirect(requireNotNull(response.header("Location")))
            }
        }
    }

    private suspend fun fetch(url: String, parse: (Response) -> Release): Release =
        suspendCancellableCoroutine { continuation ->
            val request = Request.Builder().url(url)
                .header("User-Agent", "NekoBox-Next/Android")
                .header("Accept", if (url == NextProject.API) "application/vnd.github+json" else "text/html")
                .build()
            val call = client.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) = continuation.resumeWithException(e)

                override fun onResponse(call: Call, response: Response) {
                    val release = try {
                        response.use(parse)
                    } catch (e: Exception) {
                        continuation.resumeWithException(e)
                        return
                    }
                    continuation.resume(release)
                }
            })
        }
}
