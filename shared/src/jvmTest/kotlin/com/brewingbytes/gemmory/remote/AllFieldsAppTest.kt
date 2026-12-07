package com.brewingbytes.gemmory.remote

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** iOS passes [RemoteCatalogs.ALL_FIELDS_APP] for the catalog's `minAppVersion` (T65): it must see what Android sees. */
class AllFieldsAppTest {
    @Test
    fun itIsAtLeastEveryFieldsVersion() {
        val versions = listOf(
            RemoteCatalogs.REMOTE_MIN_APP,
            RemoteCatalogs.MORE_COLORS_MIN_APP,
            RemoteCatalogs.DROPS_MIN_APP,
            RemoteCatalogs.REWARDS_MIN_APP,
            RemoteCatalogs.MYSTERY_MIN_APP,
        )
        assertEquals(versions.max(), RemoteCatalogs.ALL_FIELDS_APP)
    }

    @Test
    fun thePublishedCatalogListsEveryPictureOnIos() {
        val dir = File("../pictures/v1")
        val catalog = File(dir, "catalog.json").readBytes()
        val signature = File(dir, "catalog.json.sig").readBytes()
        fun pictures(app: Int) =
            assertIs<CatalogCheck.Ok>(RemoteCatalogs.check(catalog, signature, RemoteKeys.PRODUCTION, app, null, emptySet())).catalog.pictures
        val everything = pictures(Int.MAX_VALUE)
        assertTrue(everything.isNotEmpty())
        assertEquals(everything.map { it.id }, pictures(RemoteCatalogs.ALL_FIELDS_APP).map { it.id })
    }
}
