package com.brewingbytes.gemmory.photo

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import com.brewingbytes.gemmory.converter.FaceCheck
import com.brewingbytes.gemmory.telemetry.NonFatalReporter
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.skia.Bitmap
import platform.CoreGraphics.CGImageRef
import platform.CoreGraphics.CGImageRelease
import platform.Foundation.NSError
import platform.CoreML.MLCPUComputeDevice
import platform.CoreML.MLComputeDeviceProtocolProtocol
import platform.Foundation.NSProcessInfo
import platform.Vision.VNComputeStageMain
import platform.Vision.VNDetectFaceRectanglesRequest
import platform.Vision.setComputeDevice
import platform.Vision.supportedComputeStageDevicesAndReturnError
import platform.Vision.VNImageRequestHandler
import platform.darwin.DISPATCH_QUEUE_PRIORITY_DEFAULT
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_global_queue
import kotlin.coroutines.resume

/**
 * The face check on iOS (Stage 2, T65): Vision's `VNDetectFaceRectanglesRequest` on the cropped photo, on the phone.
 * As on Android (ML Kit, `FaceDetector`), any face applies the face rule (R3-4), and a failure or a check longer than
 * 1 s counts as no face (design D4); a failure is reported as a non-fatal, never with the photo.
 */
@OptIn(ExperimentalForeignApi::class)
class VisionFaceFinder(private val reporter: () -> NonFatalReporter) : FaceFinder {
    /** Vision loads its model on the first request: one tiny one while the player crops keeps that out of the budget. */
    override fun warmUp() {
        val blank = blankImage() ?: return
        dispatch_async(dispatch_get_global_queue(DISPATCH_QUEUE_PRIORITY_DEFAULT.toLong(), 0u)) {
            try {
                detect(blank, faceRequest()).onFailure { reporter().report(FaceFinderException("warm-up", it)) }
            } finally {
                CGImageRelease(blank)
            }
        }
    }

    override suspend fun check(photo: ImageBitmap): FaceCheck {
        val image = runCatching { cgImageOf(photo) }.getOrNull()
        if (image == null) {
            reporter().report(FaceFinderException("init", IllegalStateException("no CGImage of the ${photo.width}x${photo.height} crop")))
            return FaceCheck.NO_FACE
        }
        // Vision blocks its thread and can't be interrupted, so it runs on a queue of its own and the timeout only
        // stops waiting for it; a late answer is dropped and the request is cancelled.
        val found = withTimeoutOrNull(TIMEOUT_MS) {
            suspendCancellableCoroutine { cont ->
                val request = faceRequest()
                cont.invokeOnCancellation { request.cancel() }
                dispatch_async(dispatch_get_global_queue(DISPATCH_QUEUE_PRIORITY_DEFAULT.toLong(), 0u)) {
                    val result = try {
                        detect(image, request)
                    } finally {
                        CGImageRelease(image)
                    }
                    result.exceptionOrNull()?.let { if (cont.isActive) reporter().report(FaceFinderException("check", it)) }
                    cont.resume(result.getOrDefault(false))
                }
            }
        }
        return if (found == true) FaceCheck.FACE else FaceCheck.NO_FACE
    }

    private companion object {
        const val TIMEOUT_MS = 1_000L

        /**
         * The face request. On the simulator Vision gets no GPU or Neural Engine inside an app ("Could not create
         * inference context", every check a failure), so there it runs on the CPU; a phone lets Vision choose.
         */
        fun faceRequest(): VNDetectFaceRectanglesRequest = VNDetectFaceRectanglesRequest().apply {
            if (!onSimulator) return@apply
            val devices = supportedComputeStageDevicesAndReturnError(null) ?: return@apply
            val cpu = (devices[VNComputeStageMain] as? List<*>)?.firstOrNull { it is MLCPUComputeDevice } ?: return@apply
            setComputeDevice(cpu as MLComputeDeviceProtocolProtocol, VNComputeStageMain)
        }

        private val onSimulator = NSProcessInfo.processInfo.environment["SIMULATOR_DEVICE_NAME"] != null

        /** Whether [request] finds a face in [image]. Blocking. */
        @OptIn(BetaInteropApi::class)
        fun detect(image: CGImageRef, request: VNDetectFaceRectanglesRequest): Result<Boolean> = memScoped {
            val error = alloc<ObjCObjectVar<NSError?>>()
            val handler = VNImageRequestHandler(cGImage = image, options = emptyMap<Any?, Any?>())
            if (!handler.performRequests(listOf(request), error.ptr)) {
                return Result.failure(IllegalStateException(error.value?.localizedDescription ?: "performRequests failed"))
            }
            Result.success(!request.results.isNullOrEmpty())
        }

        /** A 64 px blank image for the warm-up. */
        fun blankImage(): CGImageRef? = cgImageOf(Bitmap().apply { allocN32Pixels(64, 64, opaque = true) }.asComposeImageBitmap())
    }
}

/** Vision's face check failed at [stage] (init, warm-up or check). The photo is never part of it. */
class FaceFinderException(stage: String, cause: Throwable) : Exception("face detection $stage failed", cause)
