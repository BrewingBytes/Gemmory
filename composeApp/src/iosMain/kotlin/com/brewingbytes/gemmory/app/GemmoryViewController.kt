package com.brewingbytes.gemmory.app

import androidx.compose.ui.window.ComposeUIViewController
import com.brewingbytes.gemmory.storage.StorageLayout
import platform.UIKit.UIViewController

/**
 * The app's entry point on iOS (Stage 2, T65): the Swift shell shows this view controller. The services and the graph
 * are built once per process, as Android's `GemmoryApp` builds them (eng D6). [reset] deletes every canvas first, so a
 * UI test starts from a fresh install's gallery.
 */
fun GemmoryViewController(reset: Boolean): UIViewController {
    val services = IosServices()
    if (reset) services.files.deleteRecursive(StorageLayout.CANVASES)
    val graph = AppGraph(services)
    return ComposeUIViewController { IosApp(services, graph) }
}
