package com.vishruth.linq.data

/** MIME type helpers shared by the server and the apps. */
object MimeTypes {
    const val OCTET_STREAM = "application/octet-stream"
    const val PDF = "application/pdf"

    private const val MAX_LENGTH = 127
    private val token = "[a-z0-9][a-z0-9!#$&^_.+-]*"
    private val pattern = Regex("$token/$token")

    /**
     * `type/subtype` in lower case without parameters, or [OCTET_STREAM] when [mimeType] is missing, blank or not a
     * valid MIME type (for example `"pdf"`, `"text/"`, `"a b/c"`).
     */
    fun normalize(mimeType: String?): String {
        val bare = mimeType?.substringBefore(';')?.trim()?.lowercase().orEmpty()
        return if (bare.length <= MAX_LENGTH && pattern.matches(bare)) bare else OCTET_STREAM
    }
}
