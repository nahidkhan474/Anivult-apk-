package com.example

import com.example.data.api.ApiClient
import com.example.data.api.AudioMode
import com.example.data.api.StreamSource
import com.example.data.api.buildSlugCandidates
import com.example.data.api.normalizeRenimeUrl
import com.example.data.api.originFromReferer
import com.example.data.api.slugToStableId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AniVaultUnitTest {

    @Test
    fun sanitizeBaseUrl_replacesLegacyHostsWithRenime() {
        assertEquals(
            "https://renime-api-7z3a.onrender.com/",
            ApiClient.sanitizeBaseUrl("https://my-anivault-api.onrender.com/")
        )
        assertEquals(
            "https://renime-api-7z3a.onrender.com/",
            ApiClient.sanitizeBaseUrl("https://anivexa-api-z8np.onrender.com")
        )
        assertEquals(
            "https://renime-api-7z3a.onrender.com/",
            ApiClient.sanitizeBaseUrl("")
        )
        assertEquals(
            "https://renime-api-7z3a.onrender.com/",
            ApiClient.sanitizeBaseUrl("http://insecure.example.com")
        )
    }

    @Test
    fun sanitizeBaseUrl_keepsValidCustomHttpsUrl() {
        assertEquals(
            "https://custom-renime.example.com/",
            ApiClient.sanitizeBaseUrl("https://custom-renime.example.com")
        )
    }

    @Test
    fun streamSource_supportsMultiProviderAndAliases() {
        assertEquals(StreamSource.ANIMESALT, StreamSource.fromKey("animesalt"))
        assertEquals(StreamSource.ANIMESALT, StreamSource.fromKey("salt"))
        assertEquals(StreamSource.WATCHANIMEWORLD, StreamSource.fromKey("watchanimeworld"))
        assertEquals(StreamSource.WATCHANIMEWORLD, StreamSource.fromKey("waw"))
        assertEquals(StreamSource.WATCHANIMEWORLD, StreamSource.ANIMESALT.other)
        assertEquals(StreamSource.ANIMESALT, StreamSource.WATCHANIMEWORLD.other)
    }

    @Test
    fun audioMode_mapsHindiTamilTeluguEngSub() {
        assertEquals(AudioMode.HINDI, AudioMode.fromKey("hindi"))
        assertEquals(AudioMode.TAMIL, AudioMode.fromKey("tamil"))
        assertEquals(AudioMode.TELUGU, AudioMode.fromKey("telugu"))
        assertEquals(AudioMode.DUB, AudioMode.fromKey("dub"))
        assertEquals(AudioMode.SUB, AudioMode.fromKey("sub"))
        assertEquals(AudioMode.HINDI, AudioMode.fromKey("unknown"))
        assertEquals("dub", AudioMode.HINDI.apiType)
        assertEquals("dub", AudioMode.TAMIL.apiType)
        assertEquals("dub", AudioMode.TELUGU.apiType)
        assertEquals("sub", AudioMode.SUB.apiType)
    }

    @Test
    fun slugToStableId_isDeterministicAndPositive() {
        val a = slugToStableId("naruto-shippuden")
        val b = slugToStableId("NARUTO-SHIPPUDEN")
        val c = slugToStableId("thunder-3")
        assertTrue(a > 0)
        assertEquals(a, b)
        assertNotEquals(a, c)
    }

    @Test
    fun normalizeRenimeUrl_handlesRelativeAndProtocolRelative() {
        assertEquals(
            "https://watchanimeworld.one/dub-player/t/8545/",
            normalizeRenimeUrl("/dub-player/t/8545/", StreamSource.WATCHANIMEWORLD)
        )
        assertEquals(
            "https://animesalt.cx/embed/123",
            normalizeRenimeUrl("/embed/123", StreamSource.ANIMESALT)
        )
        assertEquals(
            "https://play.zephyrix.org/video/abc",
            normalizeRenimeUrl("//play.zephyrix.org/video/abc", StreamSource.WATCHANIMEWORLD)
        )
        assertEquals(
            "https://play.zephyrix.org/video/abc",
            normalizeRenimeUrl("http://play.zephyrix.org/video/abc", StreamSource.WATCHANIMEWORLD)
        )
        assertNull(normalizeRenimeUrl("javascript:alert(1)", StreamSource.WATCHANIMEWORLD))
        assertNull(normalizeRenimeUrl("", StreamSource.WATCHANIMEWORLD))
    }

    @Test
    fun originFromReferer_extractsExactOriginForProviders() {
        assertEquals(
            "https://animesalt.cx",
            originFromReferer("https://animesalt.cx/")
        )
        assertEquals(
            "https://watchanimeworld.one",
            originFromReferer("https://watchanimeworld.one/dub-player/t/8545/")
        )
        assertNull(originFromReferer("invalid"))
        assertNull(originFromReferer(null))
    }

    @Test
    fun primaryHindiApiUrl_matchesConfiguredEndpoint() {
        assertEquals("https://hindi-dub-api.vercel.app", ApiClient.VERCEL_HINDI_API_URL)
        assertEquals("https://hindi-dub-api-nk.onrender.com", ApiClient.PRIMARY_HINDI_API_URL)
        assertEquals(6_000, ApiClient.primaryHindiClient.callTimeoutMillis)
        assertEquals(6_000, ApiClient.waterfallClient.callTimeoutMillis)
    }

    @Test
    fun buildSlugCandidates_splitsColonStripsSeasonAndDeduplicates() {
        val demonSlayer = buildSlugCandidates(
            titles = listOf("Demon Slayer: Kimetsu no Yaiba", "Demon Slayer"),
            season = 1,
            episode = 1
        )
        assertTrue(demonSlayer.contains("demon-slayer-kimetsu-no-yaiba-1x1"))
        assertTrue(demonSlayer.contains("demon-slayer-1x1"))
        assertEquals(demonSlayer.size, demonSlayer.distinct().size)

        val jjk = buildSlugCandidates(
            titles = listOf("Jujutsu Kaisen Season 2"),
            season = 2,
            episode = 5,
            explicitSlug = "jujutsu-kaisen-2x5"
        )
        assertEquals("jujutsu-kaisen-2x5", jjk.first())
        assertTrue(jjk.contains("jujutsu-kaisen-1x5"))
        assertEquals(jjk.size, jjk.distinct().size)
    }
}
