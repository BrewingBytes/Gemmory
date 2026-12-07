package com.brewingbytes.gemmory.remote

import com.brewingbytes.gemmory.storage.toNSData
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSCachedURLResponse
import platform.Foundation.NSError
import platform.Foundation.NSHTTPURLResponse
import platform.Foundation.NSURLCacheStoragePolicy
import platform.Foundation.NSURLErrorDomain
import platform.Foundation.NSURLErrorNotConnectedToInternet
import platform.Foundation.NSURLErrorSecureConnectionFailed
import platform.Foundation.NSURLErrorTimedOut
import platform.Foundation.NSURLProtocol
import platform.Foundation.NSURLProtocolClientProtocol
import platform.Foundation.NSURLProtocolMeta
import platform.Foundation.NSURLRequest
import platform.Foundation.NSURLRequestReloadIgnoringLocalCacheData
import platform.Foundation.valueForHTTPHeaderField
import kotlin.concurrent.Volatile
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The `NSURLSession` source (T65) against a stub `NSURLProtocol`: the real session, delegate and limits, no network.
 * Each case mirrors what `HttpRemoteSource` gives on Android for the same answer.
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
class NsUrlRemoteSourceTest {
    private val source = NsUrlRemoteSource("https://pictures.test/v1/", listOf(Stub.`class`()!!))

    @AfterTest
    fun reset() {
        Served.answer = null
        Served.seen = null
    }

    @Test
    fun aBodyComesWithItsEtagAndTheRequestCarriesIfNoneMatch() {
        Served.answer = Answer(200, "{}".encodeToByteArray(), mapOf("ETag" to "\"abc\""))
        val fetched = assertIs<Fetched.Body>(source.fetch("catalog.json", "\"old\"", 1024))
        assertContentEquals("{}".encodeToByteArray(), fetched.bytes)
        assertEquals("\"abc\"", fetched.etag)
        val request = Served.seen!!
        assertEquals("https://pictures.test/v1/catalog.json", request.URL?.absoluteString)
        assertEquals("\"old\"", request.valueForHTTPHeaderField("If-None-Match"))
        assertNull(request.valueForHTTPHeaderField("Cookie"))
    }

    @Test
    fun notModifiedAndHttpErrorsAreDecidedByTheHead() {
        Served.answer = Answer(304, ByteArray(0))
        assertEquals(Fetched.NotModified, source.fetch("catalog.json", "\"abc\"", 1024))
        Served.answer = Answer(404, "missing".encodeToByteArray())
        assertEquals(Fetched.HttpError(404), source.fetch("grids/fox.gmrg", null, 1024))
    }

    @Test
    fun aBodyOverTheLimitIsRefusedDeclaredOrNot() {
        Served.answer = Answer(200, ByteArray(2048))
        assertEquals(Fetched.TooLarge, source.fetch("grids/fox.gmrg", null, 1024))
        Served.answer = Answer(200, ByteArray(2048), declareLength = false)
        assertEquals(Fetched.TooLarge, source.fetch("grids/fox.gmrg", null, 1024))
        Served.answer = Answer(200, ByteArray(1024))
        assertIs<Fetched.Body>(source.fetch("grids/fox.gmrg", null, 1024))
    }

    @Test
    fun aCutOffBodyIsAReportedFailure() {
        Served.answer = Answer(200, ByteArray(10), mapOf("Content-Length" to "20"), declareLength = false)
        val fetched = assertIs<Fetched.Failed>(source.fetch("grids/fox.gmrg", null, 1024))
        assertFalse(fetched.offline)
    }

    @Test
    fun noNetworkAndTimeoutsAreOfflineOtherFailuresAreNot() {
        Served.answer = Answer(error = NSURLErrorNotConnectedToInternet)
        assertTrue(assertIs<Fetched.Failed>(source.fetch("catalog.json", null, 1024)).offline)
        Served.answer = Answer(error = NSURLErrorTimedOut)
        assertTrue(assertIs<Fetched.Failed>(source.fetch("catalog.json", null, 1024)).offline)
        Served.answer = Answer(error = NSURLErrorSecureConnectionFailed)
        val tls = assertIs<Fetched.Failed>(source.fetch("catalog.json", null, 1024))
        assertFalse(tls.offline)
        assertTrue("-1200" in tls.error.message.orEmpty(), tls.error.message)
        assertFalse(NsUrlRemoteSource.isOffline("NSPOSIXErrorDomain", NSURLErrorTimedOut))
    }

    @Test
    fun theSessionWaitsAsLongAsAndroidAndKeepsNothing() {
        val config = NsUrlRemoteSource.configuration()
        assertEquals(RemoteFetch.TIMEOUT_MS / 1000.0, config.timeoutIntervalForRequest)
        assertNull(config.URLCache)
        assertNull(config.HTTPCookieStorage)
        assertFalse(config.HTTPShouldSetCookies)
        assertFalse(config.waitsForConnectivity)
        assertEquals(NSURLRequestReloadIgnoringLocalCacheData, config.requestCachePolicy)
    }

    class Answer(
        val status: Long = 200,
        val body: ByteArray = ByteArray(0),
        val headers: Map<String, String> = emptyMap(),
        val declareLength: Boolean = true,
        val error: Long? = null,
    )

    /** What [Stub] serves: [answer] to every request, keeping the last one in [seen]. */
    object Served {
        @Volatile
        var answer: Answer? = null

        @Volatile
        var seen: NSURLRequest? = null
    }

    /** Serves [Served.answer] to every request. */
    class Stub @OverrideInit constructor(
        request: NSURLRequest,
        cachedResponse: NSCachedURLResponse?,
        client: NSURLProtocolClientProtocol?,
    ) : NSURLProtocol(request, cachedResponse, client) {
        companion object : NSURLProtocolMeta() {
            override fun canInitWithRequest(request: NSURLRequest): Boolean = true

            override fun canonicalRequestForRequest(request: NSURLRequest): NSURLRequest = request
        }

        override fun startLoading() {
            Served.seen = request
            val answer = Served.answer!!
            val client = client!!
            answer.error?.let {
                client.URLProtocol(this, didFailWithError = NSError.errorWithDomain(NSURLErrorDomain, it, null))
                return
            }
            val headers = buildMap<Any?, Any?> {
                putAll(answer.headers)
                if (answer.declareLength) put("Content-Length", answer.body.size.toString())
            }
            val response = NSHTTPURLResponse(request.URL!!, answer.status, "HTTP/1.1", headers)
            client.URLProtocol(this, didReceiveResponse = response, cacheStoragePolicy = NSURLCacheStoragePolicy.NSURLCacheStorageNotAllowed)
            if (answer.body.isNotEmpty()) client.URLProtocol(this, didLoadData = answer.body.toNSData())
            client.URLProtocolDidFinishLoading(this)
        }

        override fun stopLoading() = Unit
    }
}
