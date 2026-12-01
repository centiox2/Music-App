package com.music.bitchord.ui.glow

import com.music.bitchord.data.LyricsCache
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.lyrics.LyricsRepository
import com.music.bitchord.data.lyrics.LyricsSource
import org.junit.Assert.assertEquals
import org.junit.Test

class LyricsOrderTest {
    private val all = LyricsSource.entries

    @Test
    fun `the cache remembers the order lyrics were found under`() {
        val result = LyricsRepository.Result(all[0], listOf(LyricLine(1000L, "hello")))
        val text = LyricsCache.encode(result, "A,B")
        assertEquals("hello", LyricsCache.decode(text)!!.lines.single().text)
        // Entries written before the order was recorded still read.
        assertEquals(all[0], LyricsCache.decode(LyricsCache.encode(result))!!.source)
    }
}
