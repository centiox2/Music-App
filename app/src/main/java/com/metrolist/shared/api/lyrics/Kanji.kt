package com.metrolist.shared.api.lyrics

/** Whether [text] has CJK ideographs (glyphmind's check, used to spot an unromanized Japanese line). */
internal fun containsJapaneseKanji(text: String): Boolean =
    text.any { Character.UnicodeScript.of(it.code) == Character.UnicodeScript.HAN }
