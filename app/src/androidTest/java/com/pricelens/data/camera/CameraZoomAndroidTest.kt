package com.pricelens.data.camera

import androidx.activity.ComponentActivity
import androidx.camera.core.CameraControl
import androidx.camera.core.CameraInfo
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraState
import androidx.camera.core.ExposureState
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.FocusMeteringResult
import androidx.camera.core.ZoomState
import androidx.concurrent.futures.ResolvableFuture
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.util.concurrent.ListenableFuture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CameraZoomAndroidTest {
    @get:Rule
    val activityRule = ActivityScenarioRule(ComponentActivity::class.java)

    @Test
    fun appliesClampedDefaultZoomOnceWhenStateArrives() {
        activityRule.scenario.onActivity { activity ->
            val zoomState = MutableLiveData<ZoomState>()
            val applied = mutableListOf<Float>()
            val controller = CameraXCameraController(activity)

            controller.applyDefaultZoom(
                lifecycleOwner = activity,
                cameraInfo = FakeCameraInfo(zoomState),
                cameraControl = FakeCameraControl(onZoom = { applied += it }),
            )

            assertTrue(zoomState.hasObservers())

            zoomState.value = FakeZoomState(minZoomRatio = 1f, maxZoomRatio = 1.5f)

            assertEquals(1, applied.size)
            assertEquals(1.5f, applied.single(), 0f)
            assertFalse(zoomState.hasObservers())

            zoomState.value = FakeZoomState(minZoomRatio = 3f, maxZoomRatio = 8f)

            assertEquals(1, applied.size)
        }
    }

    @Test
    fun setZoomFailureDoesNotEscapeObserver() {
        activityRule.scenario.onActivity { activity ->
            val zoomState = MutableLiveData<ZoomState>()
            val controller = CameraXCameraController(activity)
            controller.applyDefaultZoom(
                lifecycleOwner = activity,
                cameraInfo = FakeCameraInfo(zoomState),
                cameraControl = FakeCameraControl(onZoom = { error("zoom failed") }),
            )

            zoomState.value = FakeZoomState(minZoomRatio = 1f, maxZoomRatio = 8f)

            assertFalse(zoomState.hasObservers())
        }
    }

    @Test
    fun unbindRemovesPendingObserverAndIgnoresLateState() {
        activityRule.scenario.onActivity { activity ->
            val zoomState = MutableLiveData<ZoomState>()
            val applied = mutableListOf<Float>()
            val controller = CameraXCameraController(activity)
            controller.applyDefaultZoom(
                lifecycleOwner = activity,
                cameraInfo = FakeCameraInfo(zoomState),
                cameraControl = FakeCameraControl(onZoom = { applied += it }),
            )
            assertTrue(zoomState.hasObservers())

            controller.unbind()

            assertFalse(zoomState.hasObservers())
            zoomState.value = FakeZoomState(minZoomRatio = 1f, maxZoomRatio = 8f)
            assertTrue(applied.isEmpty())
        }
    }

    private class FakeZoomState(
        private val minZoomRatio: Float,
        private val maxZoomRatio: Float,
    ) : ZoomState {
        override fun getZoomRatio(): Float = 2f

        override fun getMaxZoomRatio(): Float = maxZoomRatio

        override fun getMinZoomRatio(): Float = minZoomRatio

        override fun getLinearZoom(): Float = 0.5f
    }

    private class FakeCameraInfo(
        private val state: LiveData<ZoomState>,
    ) : CameraInfo {
        override fun getSensorRotationDegrees(): Int = unused()

        override fun getSensorRotationDegrees(relativeRotation: Int): Int = unused()

        override fun hasFlashUnit(): Boolean = unused()

        override fun getTorchState(): LiveData<Int> = unused()

        override fun getZoomState(): LiveData<ZoomState> = state

        override fun getExposureState(): ExposureState = unused()

        override fun getCameraState(): LiveData<CameraState> = unused()

        override fun getImplementationType(): String = unused()

        override fun getCameraSelector(): CameraSelector = unused()
    }

    private class FakeCameraControl(
        private val onZoom: (Float) -> Unit,
    ) : CameraControl {
        override fun enableTorch(torch: Boolean): ListenableFuture<Void> = unused()

        override fun startFocusAndMetering(
            action: FocusMeteringAction,
        ): ListenableFuture<FocusMeteringResult> = unused()

        override fun cancelFocusAndMetering(): ListenableFuture<Void> = unused()

        override fun setZoomRatio(ratio: Float): ListenableFuture<Void> {
            onZoom(ratio)
            return ResolvableFuture.create<Void>().apply { set(null) }
        }

        override fun setLinearZoom(linearZoom: Float): ListenableFuture<Void> = unused()

        override fun setExposureCompensationIndex(value: Int): ListenableFuture<Int> = unused()
    }

    private companion object {
        fun <T> unused(): T = throw UnsupportedOperationException("not used by zoom test")
    }
}
