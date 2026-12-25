package app.dailylife.wake

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.ImageFormat
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.util.Size
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.HybridBinarizer
import kotlin.math.abs

internal fun cameraAllowed(context: Context): Boolean =
    runCatching { context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED }.getOrDefault(false)

/** Finds a code in the grey part of a camera picture; every second picture is looked at sideways, for the long barcodes. */
internal class QrFrames {
    private val reader = MultiFormatReader().apply { setHints(mapOf(DecodeHintType.TRY_HARDER to true)) }
    private var turned = false

    fun read(grey: ByteArray, stride: Int, width: Int, height: Int): String? {
        turned = !turned
        val source = if (!turned) PlanarYUVLuminanceSource(grey, stride, height, 0, 0, width, height, false) else {
            val side = ByteArray(width * height)
            for (y in 0 until height) for (x in 0 until width) side[x * height + (height - 1 - y)] = grey[y * stride + x]
            PlanarYUVLuminanceSource(side, height, width, 0, 0, height, width, false)
        }
        return try {
            reader.decodeWithState(BinaryBitmap(HybridBinarizer(source))).text?.takeIf { it.isNotBlank() }
        } catch (e: ReaderException) {
            null
        } finally {
            reader.reset()
        }
    }
}

/**
 * The back camera and what it reads. Straight on the phone's own camera, with no library that needs storage or services
 * that are closed before the first unlock. Whatever goes wrong ends in [onFail], once; no picture is ever kept.
 */
private class QrScanner(private val context: Context, private val onCode: (String) -> Unit, private val onFail: () -> Unit) : TextureView.SurfaceTextureListener {
    private val main = Handler(Looper.getMainLooper())
    private var thread: HandlerThread? = null
    private var device: CameraDevice? = null
    private var session: CameraCaptureSession? = null
    private var images: ImageReader? = null
    private var texture: SurfaceTexture? = null
    private var wanted = false
    /** Each opening has its own number, so a late answer to an old one is thrown away. */
    @Volatile private var turn = 0
    private val slow = Runnable { fail(turn) }

    fun resume() { wanted = true; open() }

    fun pause() { wanted = false; close() }

    private fun fail(of: Int) {
        main.post { if (of == turn && wanted) { wanted = false; close(); onFail() } }
    }

    @SuppressLint("MissingPermission")
    private fun open() {
        val surface = texture ?: return
        if (!wanted || device != null || thread != null) return
        val mine = ++turn
        try {
            if (!cameraAllowed(context)) return fail(mine)
            val cameras = context.getSystemService(CameraManager::class.java)
            val id = cameras.cameraIdList.firstOrNull { cameras.getCameraCharacteristics(it).get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK }
                ?: cameras.cameraIdList.firstOrNull() ?: return fail(mine)
            val about = cameras.getCameraCharacteristics(id)
            val size = size(about.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)!!.getOutputSizes(ImageFormat.YUV_420_888))
            val focus = about.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES)?.contains(CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE) == true
            val worker = HandlerThread("qr").apply { start() }
            thread = worker
            val handler = Handler(worker.looper)
            surface.setDefaultBufferSize(size.width, size.height)
            val frames = QrFrames()
            val reader = ImageReader.newInstance(size.width, size.height, ImageFormat.YUV_420_888, 2)
            images = reader
            reader.setOnImageAvailableListener({ r ->
                try {
                    r.acquireLatestImage()?.use { image ->
                        main.removeCallbacks(slow)
                        val plane = image.planes[0]
                        val grey = ByteArray(plane.buffer.remaining()).also(plane.buffer::get)
                        val text = frames.read(grey, plane.rowStride, image.width, image.height)
                        if (text != null) main.post { if (mine == turn && wanted) onCode(text) }
                    }
                } catch (e: Exception) {
                    fail(mine)
                }
            }, handler)
            main.postDelayed(slow, SLOW_MS)
            cameras.openCamera(id, object : CameraDevice.StateCallback() {
                override fun onOpened(camera: CameraDevice) {
                    if (mine != turn) return camera.close()
                    device = camera
                    try {
                        val show = Surface(surface)
                        @Suppress("DEPRECATION")
                        camera.createCaptureSession(listOf(show, reader.surface), object : CameraCaptureSession.StateCallback() {
                            override fun onConfigured(s: CameraCaptureSession) {
                                if (mine != turn) return
                                session = s
                                try {
                                    val request = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                                        addTarget(show)
                                        addTarget(reader.surface)
                                        if (focus) set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
                                    }
                                    s.setRepeatingRequest(request.build(), null, handler)
                                } catch (e: Exception) {
                                    fail(mine)
                                }
                            }
                            override fun onConfigureFailed(s: CameraCaptureSession) = fail(mine)
                        }, handler)
                    } catch (e: Exception) {
                        fail(mine)
                    }
                }
                override fun onDisconnected(camera: CameraDevice) { camera.close(); fail(mine) }
                override fun onError(camera: CameraDevice, error: Int) { camera.close(); fail(mine) }
            }, main)
        } catch (e: Exception) {
            WakeLog.add(context, "The camera did not open", e)
            fail(mine)
        }
    }

    /** Four to three, like the box it is shown in, and small enough to read quickly. */
    private fun size(all: Array<Size>): Size {
        val fits = all.filter { it.width <= 1280 && it.height <= 1280 && it.width >= 480 }.ifEmpty { all.toList() }
        return fits.sortedWith(compareBy<Size> { abs(it.width * 3 - it.height * 4) > it.width / 10 }.thenByDescending { it.width * it.height }).first()
    }

    private fun close() {
        turn++
        main.removeCallbacks(slow)
        runCatching { session?.close() }
        runCatching { device?.close() }
        runCatching { images?.close() }
        runCatching { thread?.quitSafely() }
        session = null; device = null; images = null; thread = null
    }

    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) { texture = surface; open() }
    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) = Unit
    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean { texture = null; close(); return true }
    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit

    private companion object {
        /** No picture after this long: the camera does not work. */
        const val SLOW_MS = 8_000L
    }
}

@Composable
internal fun QrCamera(modifier: Modifier = Modifier, onCode: (String) -> Unit, onFail: () -> Unit) {
    val context = LocalContext.current
    val code by rememberUpdatedState(onCode)
    val fail by rememberUpdatedState(onFail)
    val scanner = remember { QrScanner(context, { code(it) }, { fail() }) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_RESUME) scanner.resume() else if (e == Lifecycle.Event.ON_PAUSE) scanner.pause()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer); scanner.pause() }
    }
    AndroidView(
        { TextureView(it).apply { surfaceTextureListener = scanner } },
        modifier.aspectRatio(3f / 4f).clip(RoundedCornerShape(24.dp)).testTag("qr_camera"),
    )
}
