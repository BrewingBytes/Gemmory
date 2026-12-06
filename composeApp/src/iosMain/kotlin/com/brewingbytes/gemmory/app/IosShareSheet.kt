package com.brewingbytes.gemmory.app

import com.brewingbytes.gemmory.completion.Finished
import com.brewingbytes.gemmory.share.ShareAnchor
import com.brewingbytes.gemmory.storage.CanvasRef
import com.brewingbytes.gemmory.telemetry.Analytics
import com.brewingbytes.gemmory.telemetry.AnalyticsEvent
import com.brewingbytes.gemmory.timelapse.IosEncodeRequest
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.CoreGraphics.CGRectMake
import platform.Foundation.NSURL
import platform.Foundation.NSFileManager
import platform.UIKit.UIActivityItemSourceProtocol
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIPopoverArrowDirectionAny
import platform.UIKit.UIScreen
import platform.UIKit.UIViewController
import platform.UIKit.popoverPresentationController
import platform.darwin.NSObject

/**
 * The system share sheet for a finished time-lapse or picture (design D5, design system → iOS → Share). On iPad it's
 * a popover on what was tapped ([ShareAnchor]: the Completion Share button, the canvas's share icon, a gallery tile),
 * at the middle of the screen when nothing was. Save Video and Save Image add to Photos under the add-only permission
 * (`NSPhotoLibraryAddUsageDescription`). Dismissed, cancelled or done, the player is back where they started with no
 * message; a share that went through logs `share_completed` ([ShareReport]). No share text and no link until the App Store's (Stage 5): the Play
 * link would be wrong on an iPhone. The file goes under the picture's name ([named]), so the sheet's header and a
 * saved file read "The Starry Night.mp4", not the cache key. The feed cut (T51) goes to TikTok, Instagram and YouTube, the video to the rest.
 */
@OptIn(ExperimentalForeignApi::class)
class IosShareSheet(
    private val cachesDir: String,
    private val analytics: Analytics,
    private val host: () -> UIViewController?,
) {
    fun open(path: String, feedPath: String?, title: String, report: ShareReport) {
        val presenter = generateSequence(host()) { it.presentedViewController }.lastOrNull() ?: return
        val file = NSURL.fileURLWithPath(named(path, title, SHARED))
        val item = ShareItem(file, feedPath?.let { NSURL.fileURLWithPath(named(it, title, FEED)) })
        val sheet = UIActivityViewController(activityItems = listOf(item), applicationActivities = null)
        sheet.completionWithItemsHandler = { activityType, completed, _, _ ->
            report.completed(activityType, completed, feed = feedPath != null)?.let(analytics::log)
        }
        sheet.popoverPresentationController?.let { popover ->
            val view = presenter.view
            popover.sourceView = view
            val anchor = ShareAnchor.last
            if (anchor != null) {
                // Compose's window pixels to the view's points (the Compose view fills the window).
                val scale = UIScreen.mainScreen.scale
                popover.sourceRect = view.convertRect(
                    CGRectMake(anchor.left / scale, anchor.top / scale, anchor.width / scale, anchor.height / scale),
                    fromView = null,
                )
                popover.permittedArrowDirections = UIPopoverArrowDirectionAny
            } else {
                val (w, h) = view.bounds.useContents { size.width to size.height }
                popover.sourceRect = CGRectMake(w / 2, h / 2, 0.0, 0.0)
                popover.permittedArrowDirections = 0uL
            }
        }
        presenter.presentViewController(sheet, animated = true, completion = null)
    }

    /**
     * [path] under [title] in its own folder of Caches, as a hard link (no copy; the cache file stays the encodes'),
     * the folder emptied first so only the latest share is kept. The cache file itself if the link can't be made.
     */
    private fun named(path: String, title: String, folder: String): String {
        val files = NSFileManager.defaultManager
        val dir = "$cachesDir/$folder"
        files.removeItemAtPath(dir, null)
        if (!files.createDirectoryAtPath(dir, withIntermediateDirectories = true, attributes = null, error = null)) return path
        val name = title.map { if (it in "/:\\" || it.code < 32) ' ' else it }.joinToString("").trim().take(80).ifEmpty { "Gemmory" }
        val target = "$dir/$name.${path.substringAfterLast('.')}"
        return if (files.linkItemAtPath(path, toPath = target, error = null)) target else path
    }

    companion object {
        private const val SHARED = "share"
        private const val FEED = "share-feed"

        /** Caches folders of the named links, emptied at launch. */
        val FOLDERS = listOf(SHARED, FEED)
    }
}

/**
 * The file; a video goes as the feed cut to a feed app's share extension (TikTok, Instagram, YouTube; T51) when there
 * is one. iOS names the extension by its bundle identifier, so they're matched on the apps' names in it.
 */
@OptIn(ExperimentalForeignApi::class)
private class ShareItem(private val file: NSURL, private val feed: NSURL?) : NSObject(), UIActivityItemSourceProtocol {
    override fun activityViewControllerPlaceholderItem(activityViewController: UIActivityViewController): Any = file

    override fun activityViewController(activityViewController: UIActivityViewController, itemForActivityType: String?): Any? {
        return if (feed != null && isFeedApp(itemForActivityType)) feed else file
    }
}

/** TikTok's extension is `com.zhiliaoapp.musically.…`, Instagram's `com.burbn.instagram.…`, YouTube's `com.google.ios.youtube.…`. */
private val FEED_APPS = listOf("musically", "tiktok", "instagram", "youtube")

/** The share went to a feed app's extension, which gets the feed cut (T51). */
internal fun isFeedApp(activityType: String?): Boolean {
    val type = activityType?.lowercase() ?: return false
    return FEED_APPS.any { it in type }
}

/**
 * What `share_completed` says of one share, as Android's chooser callback says it (`ShareCompletedReceiver`): the
 * canvas's source and size and the share's kind (#36), and whether a feed app got the feed cut (T51). Which app it
 * went to isn't recorded. Android logs it when an app is picked; iOS can only tell when the activity finished, so a
 * share cancelled inside the app picked isn't one. Show and Tell (#49) waits for Game Center (Stage 4).
 */
class ShareReport(private val source: String, private val size: String, private val kind: String) {
    /** The event for the sheet's completion, or null when the player closed it or cancelled. */
    fun completed(activityType: String?, completed: Boolean, feed: Boolean): AnalyticsEvent? {
        if (!completed) return null
        return AnalyticsEvent.shareCompleted(source, size, kind, AnalyticsEvent.cut(feed && isFeedApp(activityType)))
    }

    companion object {
        fun of(ref: CanvasRef, width: Int, height: Int, progress: Boolean) = ShareReport(
            AnalyticsEvent.source(ref),
            AnalyticsEvent.size(ref, width, height),
            AnalyticsEvent.kind(progress),
        )

        fun of(request: IosEncodeRequest) = of(request.ref, request.pattern.width, request.pattern.height, request.inProgress)

        fun of(finished: Finished) = of(finished.ref, finished.pattern.width, finished.pattern.height, progress = false)
    }
}
