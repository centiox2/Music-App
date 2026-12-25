package com.music.bitchord.data

import java.io.File

/**
 * Writes [text] beside this file and renames it into place, so a process killed
 * mid-write leaves the previous contents rather than a truncated file that the
 * next read can't parse.
 */
internal fun File.writeTextAtomically(text: String) {
    parentFile?.mkdirs()
    val temporary = File(parentFile, "$name.tmp")
    temporary.writeText(text)
    // renameTo won't replace an existing file on some filesystems.
    if (!temporary.renameTo(this) && !(delete() && temporary.renameTo(this))) {
        temporary.delete()
        error("could not replace $name")
    }
}
