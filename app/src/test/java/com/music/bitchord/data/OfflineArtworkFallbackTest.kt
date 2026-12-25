package com.music.bitchord.data

import com.music.bitchord.ui.glow.coverFetchPx
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineArtworkFallbackTest {
    @Test
    fun googleCoverSiblingsAreEveryAppSizeButTheOneAsked() {
        val url = "https://lh3.googleusercontent.com/abc=w1080-h1080-l90-rj"
        val siblings = OfflineArtworkFallback.cachedSiblings(url)
        assertFalse(url in siblings)
        assertTrue("https://lh3.googleusercontent.com/abc=w160-h160-l90-rj" in siblings)
        assertTrue("https://lh3.googleusercontent.com/abc=w544-h544-l90-rj" in siblings)
        assertEquals(OfflineArtworkFallback.SIZES.size - 1, siblings.size)
        assertEquals(siblings.distinct(), siblings)
    }

    @Test
    fun youTubeSiblingsAreTheOtherRenditionsWithoutTheSignedQuery() {
        val url = "https://i.ytimg.com/vi/abc_123/maxresdefault.jpg"
        assertEquals(
            listOf(
                "https://i.ytimg.com/vi/abc_123/hq720.jpg",
                "https://i.ytimg.com/vi/abc_123/sddefault.jpg",
                "https://i.ytimg.com/vi/abc_123/hqdefault.jpg",
                "https://i.ytimg.com/vi/abc_123/mqdefault.jpg",
            ),
            OfflineArtworkFallback.cachedSiblings(url),
        )
        val signed = OfflineArtworkFallback.cachedSiblings("https://i.ytimg.com/vi/abc_123/hqdefault.jpg?sqp=xyz&rs=tok")
        assertTrue("https://i.ytimg.com/vi/abc_123/hqdefault.jpg" in signed)
        assertTrue(signed.none { '?' in it })
    }

    @Test
    fun otherHostsHaveNoSiblings() {
        assertEquals(emptyList<String>(), OfflineArtworkFallback.cachedSiblings("https://upload.wikimedia.org/a.jpg"))
    }

    @Test
    fun coverFetchSizesShareAFewSteps() {
        assertEquals(160, coverFetchPx(60f))
        assertEquals(240, coverFetchPx(144f))
        assertEquals(240, coverFetchPx(150f))
        assertEquals(360, coverFetchPx(250f))
        assertEquals(544, coverFetchPx(420f))
        assertEquals(544, coverFetchPx(2000f))
    }
}
