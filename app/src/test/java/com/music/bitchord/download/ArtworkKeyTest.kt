package com.music.bitchord.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class ArtworkKeyTest {
    @Test
    fun youTubeThumbnailsMatchByVideoAtAnySize() {
        assertEquals("vid:abc123", Downloads.artworkKey("https://i.ytimg.com/vi/abc123/hqdefault.jpg"))
        assertEquals("vid:abc123", Downloads.artworkKey("https://i.ytimg.com/vi/abc123/maxresdefault.jpg?sqp=x"))
    }

    @Test
    fun googleImagesMatchAtAnySize() {
        val small = Downloads.artworkKey("https://lh3.googleusercontent.com/abcDEF=w120-h120-l90-rj")
        val large = Downloads.artworkKey("https://lh3.googleusercontent.com/abcDEF=w1200-h1200-l90-rj")
        assertEquals(small, large)
        assertNotEquals(small, Downloads.artworkKey("https://lh3.googleusercontent.com/other=w120-h120"))
    }
}
