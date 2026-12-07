package com.brewingbytes.gemmory.remote

/** What one GET of the remote catalog folder (#43) gave. */
sealed interface Fetched {
    class Body(val bytes: ByteArray, val etag: String?) : Fetched

    /** 304: the cached copy is still current. */
    data object NotModified : Fetched

    data class HttpError(val code: Int) : Fetched

    /** Bigger than the caller allows: refused unread. */
    data object TooLarge : Fetched

    /**
     * The request didn't complete. [offline]: no network, no route or a timeout, which is normal on a phone and
     * isn't reported; anything else (a cut-off body, say) is.
     */
    data class Failed(val error: Throwable, val offline: Boolean) : Fetched
}

/**
 * The remote catalog folder: `catalog.json`, `catalog.json.sig`, `grids/<id>.gmrg`. Blocking; call off the main thread.
 * Android: `HttpRemoteSource` (`HttpURLConnection`); iOS: `NsUrlRemoteSource` (`NSURLSession`). Both send no cookies,
 * identifiers or user data, use no HTTP cache and give up after [RemoteFetch.TIMEOUT_MS] without progress.
 */
fun interface RemoteSource {
    fun fetch(path: String, ifNoneMatch: String?, maxBytes: Int): Fetched
}

/** What both [RemoteSource]s share (eng review: one set of timeouts for both platforms). */
object RemoteFetch {
    /**
     * Connecting, and then each wait for more of the body: Android's connect and read timeouts, iOS's
     * `timeoutIntervalForRequest`. A timeout counts as offline.
     */
    const val TIMEOUT_MS = 15_000

    /** The published folder (`pictures/v1/`); Android's release `REMOTE_PICTURES_URL` is the same (a test checks it). */
    const val PRODUCTION_URL = "https://raw.githubusercontent.com/BrewingBytes/Gemmory/main/pictures/v1/"
}
