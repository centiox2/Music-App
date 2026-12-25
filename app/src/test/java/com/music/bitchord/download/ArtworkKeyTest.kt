package com.music.bitchord.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtworkKeyTest {
    @Test
    fun youTubeThumbnailsMatchByVideoAtAnySize() {
        assertEquals("vid:abc123", Downloads.artworkKey("https://i.ytimg.com/vi/abc123/hqdefault.jpg"))
        assertEquals("vid:abc123", Downloads.artworkKey("https://i.ytimg.com/vi/abc123/maxresdefault.jpg?sqp=x"))
        assertEquals("vid:abc123", Downloads.artworkKey("https://i9.ytimg.com/vi_webp/abc123/sddefault.webp"))
        assertEquals("vid:abc123", Downloads.artworkKey("https://img.youtube.com/vi/abc123/0.jpg"))
    }

    @Test
    fun googleImagesMatchAtAnySize() {
        val small = Downloads.artworkKey("https://lh3.googleusercontent.com/abcDEF=w120-h120-l90-rj")
        val large = Downloads.artworkKey("https://lh3.googleusercontent.com/abcDEF=w1200-h1200-l90-rj")
        assertEquals(small, large)
        assertEquals(small, Downloads.artworkKey("https://lh3.googleusercontent.com/abcDEF=s544"))
        assertNotEquals(small, Downloads.artworkKey("https://lh3.googleusercontent.com/other=w120-h120"))
    }

    private fun meta(id: String, thumb: String?, remote: String? = null) = SavedSongMetadata(
        videoId = id,
        title = "t",
        artist = "a",
        thumbnailUrl = thumb,
        uri = "file:///music/$id.m4a",
        remoteThumbnailUrl = remote,
    )

    @Test
    fun indexMapsVideoIdAndRecordedAddressToSavedCover() {
        val index = Downloads.buildArtworkIndex(
            listOf(
                meta("v1", "file:///data/download-artwork/a.jpg", "https://lh3.googleusercontent.com/AAA=w544-h544"),
                // Not saved locally: nothing to serve.
                meta("v2", "https://lh3.googleusercontent.com/BBB=w120-h120", "https://lh3.googleusercontent.com/BBB=w120-h120"),
            ),
        )
        assertEquals("file:///data/download-artwork/a.jpg", index["vid:v1"])
        assertEquals("file:///data/download-artwork/a.jpg", index[Downloads.artworkKey("https://lh3.googleusercontent.com/AAA=w60-h60")])
        assertNull(index["vid:v2"])
        assertNull(index[Downloads.artworkKey("https://lh3.googleusercontent.com/BBB=w60-h60")])
    }

    @Test
    fun repairsCoverSongsStillOnlineOrWithAMissingFile() {
        val present = "file:///data/download-artwork/ok.jpg"
        val gone = "file:///data/download-artwork/gone.jpg"
        val repairs = Downloads.artworkRepairs(
            listOf(
                meta("online", "https://lh3.googleusercontent.com/AAA=w544-h544"),
                meta("missing", gone, "https://i.ytimg.com/vi/missing/hqdefault.jpg"),
                meta("fine", present, "https://lh3.googleusercontent.com/CCC=w544"),
                meta("system", "content://media/external/images/1"),
                // Missing and nothing to fetch it from.
                meta("orphan", gone),
            ),
        ) { it == present }
        assertEquals(
            listOf(
                Downloads.ArtworkRepair("online", "https://lh3.googleusercontent.com/AAA=w544-h544"),
                Downloads.ArtworkRepair("missing", "https://i.ytimg.com/vi/missing/hqdefault.jpg"),
            ),
            repairs,
        )
    }

    @Test
    fun repairPointsAliasesAtTheSavedCoverAndKeepsTheOnlineAddress() {
        val source = "https://lh3.googleusercontent.com/AAA=w544-h544"
        val local = "file:///data/download-artwork/new.jpg"
        val current = mapOf(
            "video" to meta("video", source),
            "track" to meta("track", source, "https://lh3.googleusercontent.com/AAA=w120-h120"),
            "other" to meta("other", "https://lh3.googleusercontent.com/ZZZ=w544"),
            "system" to meta("system", "content://media/external/images/1"),
        )
        val out = Downloads.withRepairedArtwork(current, listOf("video", "track", "system", "absent"), source, local)
        assertEquals(local, out.getValue("video").thumbnailUrl)
        assertEquals(source, out.getValue("video").remoteThumbnailUrl)
        assertEquals(local, out.getValue("track").thumbnailUrl)
        assertEquals("https://lh3.googleusercontent.com/AAA=w120-h120", out.getValue("track").remoteThumbnailUrl)
        assertEquals(current["other"], out["other"])
        assertEquals(current["system"], out["system"])
        assertTrue("absent" !in out)
        // Once repaired, the index serves it.
        assertEquals(local, Downloads.buildArtworkIndex(out.values)[Downloads.artworkKey(source)])
    }
}
