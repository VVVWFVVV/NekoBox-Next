package io.nekohasekai.sagernet.update

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class AppUpdatesTest {
    @Test fun ordersComponentsNumerically() {
        assertTrue(Release.parse("v1.10.0") > Release.parse("1.9.99"))
        assertTrue(Release.parse("2.0.0") > Release.parse("1.99.99"))
        assertTrue(Release.parse("1.4.12") > Release.parse("v1.4.9"))
    }

    @Test fun recognisesSameVersionWithOrWithoutPrefix() {
        assertEquals(0, Release.parse("v1.4.5").compareTo(Release.parse("1.4.5")))
    }

    @Test fun understandsOldMaintenanceSequence() {
        val versions = listOf("1.4.3", "v1.4.3-maint.3", "1.4.3-maint.10", "1.4.4", "v1.4.5")
        versions.zipWithNext().forEach { (a, b) -> assertTrue(Release.parse(a) < Release.parse(b)) }
    }

    @Test fun rejectsUnrecognisedTags() {
        listOf("", "1.2", "v1.2.3-pre", "1.4.5.1", "1.4.5-maint.", "v1.4.5/other", "1.4.2147483648")
            .forEach { assertThrows(IllegalArgumentException::class.java) { Release.parse(it) } }
    }

    @Test fun ignoresUntrustedLinksInJson() {
        val release = Release.fromApi(
            """{"draft":false,"prerelease":false,"tag_name":"v1.4.6","html_url":"https://example.org/"}"""
        )
        assertEquals("1.4.6", release.version)
        assertEquals("https://github.com/VVVWFVVV/NekoBox-Next/releases/tag/v1.4.6", release.page)
    }

    @Test fun rejectsPreviewDraftOrIncompleteMetadata() {
        listOf(
            """{"draft":true,"prerelease":false,"tag_name":"v1.5.0"}""",
            """{"draft":false,"prerelease":true,"tag_name":"v1.5.0"}""",
            """{"tag_name":"v1.5.0"}""", """{"draft":false,"prerelease":false}""", "not JSON"
        ).forEach { assertThrows(Exception::class.java) { Release.fromApi(it) } }
    }

    @Test fun rejectsUnrelatedRedirects() {
        listOf("https://example.org/releases/tag/v1.5.0",
            "https://github.com/other/NekoBox-Next/releases/tag/v1.5.0",
            "${NextProject.RELEASES}/tag/v1.5.0?redirect=other",
            "${NextProject.RELEASES}/tag/v1.5.0/../../other"
        ).forEach { assertThrows(IllegalArgumentException::class.java) { Release.fromRedirect(it) } }
    }

    private val requested = mutableListOf<String>()
    private fun latest(api: Int, redirect: Int = 302): Release = runBlocking {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            requested += request.url.toString()
            val first = requested.size == 1
            if (api == 0 && first) throw IOException("offline")
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                .code(if (first) api else redirect).message("fixture")
                .header("Location", "${NextProject.RELEASES}/tag/v1.4.3-maint.3")
                .body("""{"draft":false,"prerelease":false,"tag_name":"v1.4.5"}""".toResponseBody())
                .build()
        }.build()
        AppUpdates(client).latest()
    }

    @Test fun usesOnlyPublicApiByDefault() {
        assertEquals("1.4.5", latest(200).version)
        assertEquals(listOf("https://api.github.com/repos/VVVWFVVV/NekoBox-Next/releases/latest"), requested)
    }

    @Test fun handlesAnonymousRateLimit() {
        assertEquals("1.4.3-maint.3", latest(403).version)
        assertEquals(listOf(NextProject.API, NextProject.LATEST), requested)
    }

    @Test fun triesSameProjectWhenApiIsUnreachable() {
        assertEquals("1.4.3-maint.3", latest(0).version)
        assertEquals(listOf(NextProject.API, NextProject.LATEST), requested)
    }

    @Test fun doesNotReportSuccessOnTwoErrors() {
        assertThrows(IllegalArgumentException::class.java) { latest(429, 503) }
        assertEquals(2, requested.size)
    }
}
