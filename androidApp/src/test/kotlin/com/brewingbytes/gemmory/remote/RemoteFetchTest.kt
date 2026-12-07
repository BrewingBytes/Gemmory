package com.brewingbytes.gemmory.remote

import com.brewingbytes.gemmory.BuildConfig
import org.junit.Test
import kotlin.test.assertEquals

/** Android and iOS fetch the same folder with the same timeouts (T65): iOS reads [RemoteFetch], Android its build config. */
class RemoteFetchTest {
    @Test
    fun androidFetchesTheFolderIosFetches() {
        // Run without `-Pgemmory.remotePicturesUrl`, which points a debug build at another folder.
        assertEquals(RemoteFetch.PRODUCTION_URL, BuildConfig.REMOTE_PICTURES_URL)
    }

    @Test
    fun androidWaitsAsLongAsIos() {
        assertEquals(RemoteFetch.TIMEOUT_MS, HttpRemoteSource.TIMEOUT_MS)
    }
}
