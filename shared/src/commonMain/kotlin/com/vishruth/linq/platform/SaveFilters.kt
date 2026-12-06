package com.vishruth.linq.platform

import com.vishruth.linq.data.FileExtensions
import com.vishruth.linq.ui.Strings

/** One entry of a save dialog's type list: the label shown and the patterns, for example "*.jpg;*.jpeg". */
data class DialogFilter(val label: String, val patterns: List<String>) {
    /** The patterns as the Windows dialog expects them ("*.jpg;*.jpeg"). */
    val spec: String get() = patterns.joinToString(";")
}

/** The type list of the save dialog: the file's own type first (when it has an extension), then "All files". */
object SaveFilters {
    private val known = mapOf(
        "png" to DialogFilterTemplate(Strings.FILE_TYPE_PNG, listOf("png")),
        "jpg" to DialogFilterTemplate(Strings.FILE_TYPE_JPEG, listOf("jpg", "jpeg")),
        "jpeg" to DialogFilterTemplate(Strings.FILE_TYPE_JPEG, listOf("jpg", "jpeg")),
        "webp" to DialogFilterTemplate(Strings.FILE_TYPE_WEBP, listOf("webp")),
        "gif" to DialogFilterTemplate(Strings.FILE_TYPE_GIF, listOf("gif")),
        "bmp" to DialogFilterTemplate(Strings.FILE_TYPE_BMP, listOf("bmp")),
        "pdf" to DialogFilterTemplate(Strings.FILE_TYPE_PDF, listOf("pdf")),
    )

    val allFiles = DialogFilter(Strings.fileTypeFilter(Strings.FILE_TYPE_ALL, "*.*"), listOf("*.*"))

    fun forName(fileName: String): List<DialogFilter> {
        val extension = FileExtensions.of(fileName) ?: return listOf(allFiles)
        val template = known[extension] ?: DialogFilterTemplate(Strings.fileTypeGeneric(extension.uppercase()), listOf(extension))
        val patterns = template.extensions.map { "*.$it" }
        return listOf(DialogFilter(Strings.fileTypeFilter(template.label, patterns.joinToString(";")), patterns), allFiles)
    }

    private class DialogFilterTemplate(val label: String, val extensions: List<String>)
}
