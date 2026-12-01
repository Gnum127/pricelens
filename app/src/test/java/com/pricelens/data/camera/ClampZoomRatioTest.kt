package com.pricelens.data.camera

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class ClampZoomRatioTest {
    @Test
    fun keepsRequestedZoomInsideDeviceRange() {
        assertThat(clampZoomRatio(2f, minZoomRatio = 1f, maxZoomRatio = 8f))
            .isWithin(TOLERANCE)
            .of(2f)
    }

    @Test
    fun clampsToMaximumWhenDeviceCannotZoomThatFar() {
        assertThat(clampZoomRatio(2f, minZoomRatio = 1f, maxZoomRatio = 1.5f))
            .isWithin(TOLERANCE)
            .of(1.5f)
    }

    @Test
    fun clampsToMinimumWhenDeviceStartsAboveRequested() {
        assertThat(clampZoomRatio(2f, minZoomRatio = 3f, maxZoomRatio = 8f))
            .isWithin(TOLERANCE)
            .of(3f)
    }

    @Test
    fun nonFiniteRequestedZoomFallsBackToMinimum() {
        assertThat(clampZoomRatio(Float.NaN, minZoomRatio = 1f, maxZoomRatio = 8f))
            .isWithin(TOLERANCE)
            .of(1f)
        assertThat(clampZoomRatio(Float.POSITIVE_INFINITY, minZoomRatio = 1f, maxZoomRatio = 8f))
            .isWithin(TOLERANCE)
            .of(1f)
        assertThat(clampZoomRatio(Float.NEGATIVE_INFINITY, minZoomRatio = 1f, maxZoomRatio = 8f))
            .isWithin(TOLERANCE)
            .of(1f)
    }

    @Test
    fun nonPositiveRequestedZoomFallsBackToMinimum() {
        assertThat(clampZoomRatio(0f, minZoomRatio = 1f, maxZoomRatio = 8f))
            .isWithin(TOLERANCE)
            .of(1f)
        assertThat(clampZoomRatio(-1f, minZoomRatio = 1f, maxZoomRatio = 8f))
            .isWithin(TOLERANCE)
            .of(1f)
    }

    @Test
    fun invalidMinimumFallsBackToOne() {
        for (invalidMin in floatArrayOf(
            Float.NaN,
            Float.POSITIVE_INFINITY,
            Float.NEGATIVE_INFINITY,
            0f,
            -1f,
        )) {
            assertThat(clampZoomRatio(2f, minZoomRatio = invalidMin, maxZoomRatio = 8f))
                .isWithin(TOLERANCE)
                .of(2f)
        }
    }

    @Test
    fun invalidMaximumFallsBackToMinimum() {
        for (invalidMax in floatArrayOf(Float.NaN, Float.NEGATIVE_INFINITY, 0f, -1f)) {
            assertThat(clampZoomRatio(2f, minZoomRatio = 1f, maxZoomRatio = invalidMax))
                .isWithin(TOLERANCE)
                .of(1f)
        }
    }

    @Test
    fun infiniteMaximumIsTreatedAsUnbounded() {
        assertThat(clampZoomRatio(2f, minZoomRatio = 1f, maxZoomRatio = Float.POSITIVE_INFINITY))
            .isWithin(TOLERANCE)
            .of(2f)
    }

    @Test
    fun reversedRangeFallsBackToMinimum() {
        assertThat(clampZoomRatio(2f, minZoomRatio = 2f, maxZoomRatio = 1f))
            .isWithin(TOLERANCE)
            .of(2f)
    }

    private companion object {
        const val TOLERANCE = 0.001f
    }
}
