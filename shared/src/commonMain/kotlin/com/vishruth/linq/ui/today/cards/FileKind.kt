package com.vishruth.linq.ui.today.cards

/** The icon family shown on a file card. */
enum class FileKind { PDF, IMAGE, ARCHIVE, DOCUMENT, SHEET, SLIDES, AUDIO, VIDEO, CODE, GENERIC }

private val byExtension: Map<String, FileKind> = buildMap {
    put("pdf", FileKind.PDF)
    listOf("png", "jpg", "jpeg", "webp", "gif", "bmp", "heic", "heif", "avif", "tif", "tiff", "svg", "raw", "dng", "cr2", "nef", "arw")
        .forEach { put(it, FileKind.IMAGE) }
    listOf("zip", "rar", "7z", "tar", "gz", "tgz", "bz2", "xz", "zst", "cab", "iso").forEach { put(it, FileKind.ARCHIVE) }
    listOf("doc", "docx", "odt", "rtf", "txt", "md", "pages", "epub").forEach { put(it, FileKind.DOCUMENT) }
    listOf("xls", "xlsx", "ods", "csv", "tsv", "numbers").forEach { put(it, FileKind.SHEET) }
    listOf("ppt", "pptx", "odp", "key").forEach { put(it, FileKind.SLIDES) }
    listOf("mp3", "wav", "flac", "aac", "m4a", "ogg", "opus", "wma", "mid", "midi").forEach { put(it, FileKind.AUDIO) }
    listOf("mp4", "mkv", "mov", "avi", "webm", "wmv", "m4v", "3gp").forEach { put(it, FileKind.VIDEO) }
    listOf(
        "kt", "kts", "java", "py", "js", "ts", "tsx", "jsx", "c", "h", "cpp", "hpp", "cs", "go", "rs", "rb", "php",
        "swift", "sh", "ps1", "bat", "cmd", "json", "xml", "yaml", "yml", "toml", "html", "htm", "css", "sql", "gradle",
    ).forEach { put(it, FileKind.CODE) }
}

/** Picks the icon family from the extension of [fileName], else from [mimeType], else [FileKind.GENERIC]. */
fun fileKindOf(fileName: String?, mimeType: String?): FileKind {
    val extension = fileName?.substringAfterLast('.', missingDelimiterValue = "")?.lowercase().orEmpty()
    byExtension[extension]?.let { return it }
    val mime = mimeType?.substringBefore(';')?.trim()?.lowercase().orEmpty()
    return when {
        mime == "application/pdf" -> FileKind.PDF
        mime.startsWith("image/") -> FileKind.IMAGE
        mime.startsWith("audio/") -> FileKind.AUDIO
        mime.startsWith("video/") -> FileKind.VIDEO
        mime.startsWith("text/") -> FileKind.DOCUMENT
        "zip" in mime || "compressed" in mime || "x-tar" in mime -> FileKind.ARCHIVE
        "spreadsheet" in mime || "excel" in mime -> FileKind.SHEET
        "presentation" in mime || "powerpoint" in mime -> FileKind.SLIDES
        "wordprocessing" in mime || "msword" in mime || "opendocument.text" in mime -> FileKind.DOCUMENT
        else -> FileKind.GENERIC
    }
}
