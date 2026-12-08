package com.brewingbytes.gemmory.telemetry

/**
 * Keeps file paths and URIs out of what reaches Crashlytics (AGENTS.md: nothing personal leaves the phone). A
 * platform exception's message can name a file (`/data/user/0/…/canvases/photo/…`, `/var/mobile/…/Application
 * Support/canvases/photo/…`) or the picked photo's `content://` or `file://` URI; those become `<path>` and `<uri>`.
 * Common since iOS Stage 2 (T65): Android's `sanitize` copies the cause chain with scrubbed messages, iOS scrubs the
 * reason it sends with the Kotlin stack addresses.
 */
object Redaction {
    private val URI = Regex("""\b(?:content|file)://\S+""")

    /** An absolute path with at least two segments, not glued to a word ("BUNDLED/starter" stays). */
    private val PATH = Regex("""(?<![\w./:])/[^\s/'":,()\[\]]+/[^\s'":,()\[\]]*""")

    fun scrub(message: String): String = PATH.replace(URI.replace(message, "<uri>"), "<path>")
}
