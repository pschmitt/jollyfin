package dev.pschmitt.jellyfin.player.local.domain

import androidx.media3.common.MimeTypes
import org.junit.Assert.assertEquals
import org.junit.Test

class SubtitleMimeTypeTest {
    @Test
    fun `both names of SubRip are known`() {
        assertEquals(MimeTypes.APPLICATION_SUBRIP, subtitleMimeType("subrip"))
        assertEquals(MimeTypes.APPLICATION_SUBRIP, subtitleMimeType("srt"))
    }

    @Test
    fun `other formats stay as they were`() {
        assertEquals(MimeTypes.APPLICATION_SUBRIP, subtitleMimeType("webvtt"))
        assertEquals(MimeTypes.TEXT_SSA, subtitleMimeType("ass"))
        assertEquals(MimeTypes.TEXT_UNKNOWN, subtitleMimeType("pgssub"))
    }
}
