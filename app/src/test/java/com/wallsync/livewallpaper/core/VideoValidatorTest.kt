package com.wallsync.livewallpaper.core

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class VideoValidatorTest {

    @Test
    fun validMp4UnderLimits_returnsNull() {
        val error = VideoValidator.checkConstraints(
            mimeType = "video/mp4",
            durationMs = 12_000L,
            fileSizeBytes = 10L * 1024L * 1024L
        )
        assertNull(error)
    }

    @Test
    fun validWebmAtExactLimits_returnsNull() {
        val error = VideoValidator.checkConstraints(
            mimeType = "video/webm",
            durationMs = 15_000L,
            fileSizeBytes = 20L * 1024L * 1024L
        )
        assertNull(error)
    }

    @Test
    fun unsupportedMimeType_returnsError() {
        val error = VideoValidator.checkConstraints(
            mimeType = "image/gif",
            durationMs = 5_000L,
            fileSizeBytes = 2L * 1024L * 1024L
        )
        assertNotNull(error)
    }

    @Test
    fun durationOver15Seconds_returnsError() {
        val error = VideoValidator.checkConstraints(
            mimeType = "video/mp4",
            durationMs = 15_500L,
            fileSizeBytes = 4L * 1024L * 1024L
        )
        assertNotNull(error)
    }

    @Test
    fun fileSizeOver20Mb_returnsError() {
        val error = VideoValidator.checkConstraints(
            mimeType = "video/mp4",
            durationMs = 8_000L,
            fileSizeBytes = 21L * 1024L * 1024L
        )
        assertNotNull(error)
    }
}
