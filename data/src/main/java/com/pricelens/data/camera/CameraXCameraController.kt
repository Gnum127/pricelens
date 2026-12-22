package com.pricelens.data.camera

import android.content.Context
import androidx.camera.core.Camera
import androidx.camera.core.CameraControl
import androidx.camera.core.CameraInfo
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.ZoomState
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LiveData
import androidx.lifecycle.Observer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

class CameraXCameraController(private val context: Context) : CameraController {
    private val cameraExecutor = Executors.newSingleThreadExecutor()
    private var cameraProvider: ProcessCameraProvider? = null
    private var imageCapture: ImageCapture? = null
    private var camera: Camera? = null
    private var previewView: PreviewView? = null
    private var zoomLiveData: LiveData<ZoomState>? = null
    private var zoomObserver: Observer<ZoomState>? = null

    override suspend fun bind(
        lifecycleOwner: LifecycleOwner,
        view: PreviewView,
    ) {
        val provider = withContext(Dispatchers.IO) {
            ProcessCameraProvider.getInstance(context).get()
        }
        val preview = Preview.Builder().build().also { it.setSurfaceProvider(view.surfaceProvider) }
        val capture = createImageCapture(view)

        provider.unbindAll()
        camera = provider.bindToLifecycle(
            lifecycleOwner,
            CameraSelector.DEFAULT_BACK_CAMERA,
            preview,
            capture,
        )
        cameraProvider = provider
        imageCapture = capture
        previewView = view
        camera?.let { applyDefaultZoom(lifecycleOwner, it.cameraInfo, it.cameraControl) }
    }

    override suspend fun captureToFile(file: File): Boolean {
        val capture = imageCapture ?: return false
        // Ценник обычно лежит в рамке по центру: фокус по центру снижает число смазанных кадров.
        // PreviewView даёт публичную фабрику точек; создавать MeteringPointFactory вручную нельзя.
        val center = runCatching { previewView?.meteringPointFactory?.createPoint(0.5f, 0.5f) }
            .getOrNull()
        val focus = center?.let { point ->
            camera?.cameraControl?.startFocusAndMetering(
                FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF)
                    .disableAutoCancel()
                    .build(),
            )
        }
        // Фокус не должен задерживать снимок бесконечно; 500 мс достаточно для ценника.
        withContext(Dispatchers.IO) {
            try {
                focus?.get(FOCUS_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            } catch (interrupted: InterruptedException) {
                Thread.currentThread().interrupt()
                null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                null
            }
        }
        return suspendCancellableCoroutine { continuation ->
            val completion = CaptureCompletion(
                file = file,
                isActive = { continuation.isActive },
                resume = { saved -> continuation.resume(saved) },
            )
            val options = ImageCapture.OutputFileOptions.Builder(file).build()
            capture.takePicture(
                options,
                cameraExecutor,
                object : ImageCapture.OnImageSavedCallback {
                    override fun onImageSaved(results: ImageCapture.OutputFileResults) =
                        completion.finish(true)

                    override fun onError(exception: ImageCaptureException) =
                        completion.finish(false)
                },
            )
            continuation.invokeOnCancellation { completion.cancel() }
        }
    }

    override fun unbind() {
        removeZoomObserver()
        cameraProvider?.unbindAll()
        cameraProvider = null
        imageCapture = null
        camera = null
        previewView = null
    }

    // internal ради инструментального теста wiring: observer, кламп и очистка без реальной камеры.
    internal fun applyDefaultZoom(
        lifecycleOwner: LifecycleOwner,
        cameraInfo: CameraInfo,
        cameraControl: CameraControl,
    ) {
        removeZoomObserver()
        // bindToLifecycle открывает камеру асинхронно: сразу после bind zoomState ещё null.
        // Ставим зум один раз, когда CameraX сообщит реальные границы устройства.
        val zoomState = cameraInfo.zoomState
        val observer = Observer<ZoomState> { state ->
            removeZoomObserver()
            // Зум — необязательное улучшение: его сбой не должен ронять открытие камеры.
            runCatching {
                cameraControl.setZoomRatio(
                    clampZoomRatio(DEFAULT_ZOOM_RATIO, state.minZoomRatio, state.maxZoomRatio),
                )
            }
        }
        zoomLiveData = zoomState
        zoomObserver = observer
        zoomState.observe(lifecycleOwner, observer)
    }

    private fun removeZoomObserver() {
        val liveData = zoomLiveData
        val observer = zoomObserver
        zoomLiveData = null
        zoomObserver = null
        if (liveData != null && observer != null) liveData.removeObserver(observer)
    }

    private companion object {
        const val FOCUS_TIMEOUT_MS = 500L
        const val DEFAULT_ZOOM_RATIO = 2f
    }
}

/**
 * Поворот берётся только у PreviewView: у application-контекста `context.display` на Android 11+
 * может бросить UnsupportedOperationException и сорвать открытие камеры.
 * Функция вынесена из bind, чтобы конфигурацию можно было проверить без реальной камеры.
 */
internal fun createImageCapture(view: PreviewView): ImageCapture =
    ImageCapture.Builder()
        .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
        .setTargetRotation(safeDisplayRotation { view.display?.rotation })
        .build()

/** Чтение поворота экрана не должно срывать bind, если view ещё не привязана к дисплею. */
internal fun safeDisplayRotation(read: () -> Int?): Int =
    runCatching(read).getOrNull() ?: 0

/**
 * Приводит желаемый зум к диапазону камеры: `setZoomRatio` бросает исключение при выходе за границы.
 * Некорректные значения от устройства или вызывающего кода сводятся к безопасному диапазону.
 */
internal fun clampZoomRatio(requested: Float, minZoomRatio: Float, maxZoomRatio: Float): Float {
    val min = minZoomRatio.takeIf { it.isFinite() && it > 0f } ?: 1f
    val max = when {
        maxZoomRatio == Float.POSITIVE_INFINITY -> Float.MAX_VALUE
        maxZoomRatio.isFinite() && maxZoomRatio >= min -> maxZoomRatio
        else -> min
    }
    val target = requested.takeIf { it.isFinite() && it > 0f } ?: min
    return target.coerceIn(min, max)
}
