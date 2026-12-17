package com.bochishido.nexus.skydive.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CameraCapturePolicyTest {
    @Test
    fun cameraRequiresPermissionAndAnInactiveSession() {
        assertTrue(CameraCapturePolicy.canStart(permissionGranted = true, alreadyActive = false))
        assertFalse(CameraCapturePolicy.canStart(permissionGranted = false, alreadyActive = false))
        assertFalse(CameraCapturePolicy.canStart(permissionGranted = true, alreadyActive = true))
        assertFalse(CameraCapturePolicy.canStart(permissionGranted = false, alreadyActive = true))
    }

    @Test
    fun sourceAndModelImageFilesHaveSeparateStrictByteBounds() {
        assertTrue(CameraCapturePolicy.isSourceCaptureSizeAllowed(1L))
        assertTrue(CameraCapturePolicy.isSourceCaptureSizeAllowed(CameraCapturePolicy.MAX_SOURCE_JPEG_BYTES))
        assertFalse(CameraCapturePolicy.isSourceCaptureSizeAllowed(0L))
        assertFalse(CameraCapturePolicy.isSourceCaptureSizeAllowed(CameraCapturePolicy.MAX_SOURCE_JPEG_BYTES + 1L))

        assertTrue(CameraCapturePolicy.isModelInputSizeAllowed(1L))
        assertTrue(CameraCapturePolicy.isModelInputSizeAllowed(CameraCapturePolicy.MAX_MODEL_IMAGE_BYTES))
        assertFalse(CameraCapturePolicy.isModelInputSizeAllowed(0L))
        assertFalse(CameraCapturePolicy.isModelInputSizeAllowed(CameraCapturePolicy.MAX_MODEL_IMAGE_BYTES + 1L))
    }

    @Test
    fun boundsDimensionsWithoutUpscalingOrChangingAspectRatio() {
        assertEquals(CameraCapturePolicy.ImageDimensions(1_280, 960), CameraCapturePolicy.boundedDimensions(4_000, 3_000))
        assertEquals(CameraCapturePolicy.ImageDimensions(1_280, 720), CameraCapturePolicy.boundedDimensions(1_280, 720))
        assertEquals(CameraCapturePolicy.ImageDimensions(320, 240), CameraCapturePolicy.boundedDimensions(320, 240))
        assertNull(CameraCapturePolicy.boundedDimensions(0, 240))
        assertNull(CameraCapturePolicy.boundedDimensions(320, -1))
    }

    @Test
    fun decodeSamplingIsPowerOfTwoAndLimitsIntermediateBitmapSize() {
        assertEquals(1, CameraCapturePolicy.decodeSampleSize(1_280, 720))
        assertEquals(2, CameraCapturePolicy.decodeSampleSize(4_000, 3_000))
        assertEquals(4, CameraCapturePolicy.decodeSampleSize(8_000, 6_000))
    }
}
