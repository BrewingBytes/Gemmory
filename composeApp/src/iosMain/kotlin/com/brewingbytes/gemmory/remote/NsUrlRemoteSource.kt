package com.brewingbytes.gemmory.remote

import com.brewingbytes.gemmory.storage.toByteArray
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSError
import platform.Foundation.NSHTTPURLResponse
import platform.Foundation.NSMutableData
import platform.Foundation.NSMutableURLRequest
import platform.Foundation.NSURL
import platform.Foundation.NSURLErrorCallIsActive
import platform.Foundation.NSURLErrorCannotConnectToHost
import platform.Foundation.NSURLErrorCannotFindHost
import platform.Foundation.NSURLErrorDNSLookupFailed
import platform.Foundation.NSURLErrorDataNotAllowed
import platform.Foundation.NSURLErrorDomain
import platform.Foundation.NSURLErrorInternationalRoamingOff
import platform.Foundation.NSURLErrorNotConnectedToInternet
import platform.Foundation.NSURLErrorTimedOut
import platform.Foundation.NSURLRequestReloadIgnoringLocalCacheData
import platform.Foundation.NSURLResponse
import platform.Foundation.NSURLSession
import platform.Foundation.NSURLSessionConfiguration
import platform.Foundation.NSURLSessionDataDelegateProtocol
import platform.Foundation.NSURLSessionDataTask
import platform.Foundation.NSURLSessionResponseAllow
import platform.Foundation.NSURLSessionResponseCancel
import platform.Foundation.NSURLSessionResponseDisposition
import platform.Foundation.NSURLSessionTask
import platform.Foundation.appendData
import platform.Foundation.setHTTPShouldHandleCookies
import platform.Foundation.setValue
import platform.darwin.DISPATCH_TIME_FOREVER
import platform.darwin.NSObject
import platform.darwin.dispatch_semaphore_create
import platform.darwin.dispatch_semaphore_signal
import platform.darwin.dispatch_semaphore_wait

/** A request that didn't complete, from `NSURLSession`: its `NSError` domain and code, never the URL's query (there is none). */
class NsUrlException(val domain: String, val code: Long, message: String) : Exception("$domain $code: $message")

/**
 * [RemoteSource] over `NSURLSession` (iOS Stage 2, T65; gemmory-ios.md 0B: no Ktor), Android's `HttpRemoteSource` on
 * iOS: the same timeouts ([RemoteFetch.TIMEOUT_MS] without progress), no HTTP cache, no cookies, and a body read only up
 * to the caller's limit. One ephemeral session per request, invalidated when it ends: a check makes a few requests a day.
 * Blocking, like Android's: [fetch] waits on a semaphore, so it must run off the main thread (`RemotePictures` uses
 * its own IO dispatcher).
 */
@OptIn(ExperimentalForeignApi::class)
class NsUrlRemoteSource(
    private val baseUrl: String = RemoteFetch.PRODUCTION_URL,
    /** Extra `NSURLProtocol` classes before the system's: tests serve the folder from memory. */
    private val protocolClasses: List<Any> = emptyList(),
) : RemoteSource {
    override fun fetch(path: String, ifNoneMatch: String?, maxBytes: Int): Fetched {
        val url = NSURL.URLWithString(baseUrl + path) ?: return Fetched.Failed(IllegalArgumentException("not a URL: $path"), offline = false)
        val transfer = Transfer(maxBytes)
        val session = NSURLSession.sessionWithConfiguration(configuration(protocolClasses), transfer, delegateQueue = null)
        session.dataTaskWithRequest(request(url, ifNoneMatch)).resume()
        dispatch_semaphore_wait(transfer.done, DISPATCH_TIME_FOREVER)
        // A session keeps its delegate until it's invalidated.
        session.finishTasksAndInvalidate()
        return transfer.result!!
    }

    /** One request's callbacks, on the session's own serial queue; [result] is set once, before [done] is signalled. */
    private class Transfer(private val maxBytes: Int) : NSObject(), NSURLSessionDataDelegateProtocol {
        val done = dispatch_semaphore_create(0)
        var result: Fetched? = null
        private var decided: Fetched? = null
        private val body = NSMutableData()
        private var response: NSHTTPURLResponse? = null

        override fun URLSession(
            session: NSURLSession,
            dataTask: NSURLSessionDataTask,
            didReceiveResponse: NSURLResponse,
            completionHandler: (NSURLSessionResponseDisposition) -> Unit,
        ) {
            val http = didReceiveResponse as? NSHTTPURLResponse
            response = http
            decided = when {
                http == null -> Fetched.Failed(IllegalStateException("not an HTTP response"), offline = false)
                http.statusCode == 304L -> Fetched.NotModified
                http.statusCode != 200L -> Fetched.HttpError(http.statusCode.toInt())
                http.expectedContentLength > maxBytes -> Fetched.TooLarge
                else -> null
            }
            // Anything but a 200 within the limit is decided by its head: its body isn't read.
            completionHandler(if (decided == null) NSURLSessionResponseAllow else NSURLSessionResponseCancel)
        }

        override fun URLSession(session: NSURLSession, dataTask: NSURLSessionDataTask, didReceiveData: platform.Foundation.NSData) {
            if (decided != null) return
            if (body.length.toLong() + didReceiveData.length.toLong() > maxBytes) {
                decided = Fetched.TooLarge
                dataTask.cancel()
                return
            }
            body.appendData(didReceiveData)
        }

        override fun URLSession(session: NSURLSession, task: NSURLSessionTask, didCompleteWithError: NSError?) {
            result = decided ?: if (didCompleteWithError != null) {
                failed(didCompleteWithError)
            } else {
                val http = response!!
                val declared = http.expectedContentLength
                // A body cut short by a dropped connection: refused here, and the hash would refuse it anyway.
                if (declared >= 0 && body.length.toLong() != declared) {
                    Fetched.Failed(IllegalStateException("short body: ${body.length} of $declared"), offline = false)
                } else {
                    Fetched.Body(body.toByteArray(), http.valueForHTTPHeaderField("ETag"))
                }
            }
            dispatch_semaphore_signal(done)
        }
    }

    companion object {
        /**
         * `NSURLErrorDomain` codes that mean the phone couldn't reach the folder: no network, no host, no route, or a
         * timeout. Android's `UnknownHost`, `Connect`, `NoRouteToHost` and `InterruptedIO`; not reported.
         */
        val OFFLINE_CODES: Set<Long> = setOf(
            NSURLErrorNotConnectedToInternet,
            NSURLErrorCannotFindHost,
            NSURLErrorDNSLookupFailed,
            NSURLErrorCannotConnectToHost,
            NSURLErrorTimedOut,
            NSURLErrorDataNotAllowed,
            NSURLErrorInternationalRoamingOff,
            NSURLErrorCallIsActive,
        )

        fun failed(error: NSError): Fetched.Failed = Fetched.Failed(
            NsUrlException(error.domain ?: "?", error.code, error.localizedDescription),
            offline = isOffline(error.domain, error.code),
        )

        fun isOffline(domain: String?, code: Long): Boolean = domain == NSURLErrorDomain && code in OFFLINE_CODES

        /** No HTTP cache, no cookies, [RemoteFetch.TIMEOUT_MS] without progress, and no waiting for a network to appear. */
        fun configuration(protocolClasses: List<Any> = emptyList()): NSURLSessionConfiguration =
            NSURLSessionConfiguration.ephemeralSessionConfiguration.apply {
                timeoutIntervalForRequest = RemoteFetch.TIMEOUT_MS / 1000.0
                requestCachePolicy = NSURLRequestReloadIgnoringLocalCacheData
                setURLCache(null)
                setHTTPCookieStorage(null)
                HTTPShouldSetCookies = false
                waitsForConnectivity = false
                if (protocolClasses.isNotEmpty()) setProtocolClasses(protocolClasses + this.protocolClasses.orEmpty())
            }

        fun request(url: NSURL, ifNoneMatch: String?): NSMutableURLRequest =
            NSMutableURLRequest.requestWithURL(url, NSURLRequestReloadIgnoringLocalCacheData, RemoteFetch.TIMEOUT_MS / 1000.0).apply {
                setHTTPShouldHandleCookies(false)
                if (ifNoneMatch != null) setValue(ifNoneMatch, forHTTPHeaderField = "If-None-Match")
            }
    }
}
