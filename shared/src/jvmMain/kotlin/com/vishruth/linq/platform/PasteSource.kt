package com.vishruth.linq.platform

import java.awt.Image
import java.io.File

/** What Ctrl+V inside the Linq window would paste, as far as Linq cares. */
sealed interface PasteContent {
    data class Files(val files: List<File>) : PasteContent

    data class Picture(val image: Image) : PasteContent

    /** Text (pasted by the text field itself), nothing, or an unreadable clipboard. */
    data object Other : PasteContent
}

/** Reads the clipboard for Ctrl+V. [kind] only looks at the formats (fast, for the key handler); [read] gets the data. */
interface PasteSource {
    fun kind(): PasteKind

    fun read(): PasteContent
}

enum class PasteKind {
    FILES,
    PICTURE,

    /** Text or nothing: Linq does not handle the key. Text wins over a picture (Excel cells carry both). */
    OTHER,
}
