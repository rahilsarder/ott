package com.ott.tv.ui.titledetail

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ResolutionLabelTest {

    @Test
    fun `reads 1080p from a plain catalogue path`() {
        assertEquals(
            "1080p",
            resolutionLabel("ftp2/bollywood/2026/John Doe (2026)/John Doe 2026 NF Dual Audio Hindi (ORG 5.1) 1080p WEB-DL x264 ESubs.mp4"),
        )
    }

    @Test
    fun `reads 1080p from a url-encoded path`() {
        assertEquals(
            "1080p",
            resolutionLabel("ftp2/bollywood/2026/Lenin%20%282026%29/Lenin%202026%20Telugu%20%28ORG%29%201080p%20WEB-DL%20x264%20ESubs.mp4"),
        )
    }

    @Test
    fun `2160p is 4K`() {
        assertEquals(
            "4K",
            resolutionLabel("hollywood/2026/Your Fault: London (2026)/Your.Fault.London.2026.2160p.AMZN.WEB-DL.DDP5.1.Atmos.H.265-FLUX.mp4"),
        )
    }

    @Test
    fun `4K tag is 4K`() {
        assertEquals("4K", resolutionLabel("movies/Some.Film.2019.4K.HDR.mp4"))
    }

    @Test
    fun `UHD tag is 4K`() {
        assertEquals("4K", resolutionLabel("movies/Some Film 2019 UHD.mp4"))
    }

    @Test
    fun `720p is 720p`() {
        assertEquals("720p", resolutionLabel("movies/Some.Film.2012.720p.BluRay.mp4"))
    }

    @Test
    fun `SDTV is SD`() {
        assertEquals(
            "SD",
            resolutionLabel("download/hollywood/1990-99/100%20Days%20Before%20the%20Command%20%281991%29/100%20Days%20Before%20the%20Command%20%281991%29%20SDTV.mp4"),
        )
    }

    @Test
    fun `DVD is SD`() {
        assertEquals(
            "SD",
            resolutionLabel("download/tamil/0-2018/100%20Days%20Of%20Love%20%282015%29/100%20Days%20Of%20Love%20%282015%29%20DVD.mp4"),
        )
    }

    @Test
    fun `480p is SD`() {
        assertEquals("SD", resolutionLabel("movies/Old.Film.480p.mp4"))
    }

    @Test
    fun `the highest tag wins`() {
        assertEquals("1080p", resolutionLabel("movies/Film.720p.from.1080p.source.mp4"))
    }

    @Test
    fun `only the file name counts, not a folder`() {
        assertNull(resolutionLabel("4K Collection/Film (2001).mp4"))
    }

    @Test
    fun `codec and audio tokens are not resolutions`() {
        assertNull(resolutionLabel("movies/Film.2019.x264.DDP5.1.mp4"))
    }

    @Test
    fun `4Kids is not 4K`() {
        assertNull(resolutionLabel("movies/Film.4Kids.mp4"))
    }

    @Test
    fun `a percent-encoded percent sign decodes without error`() {
        assertNull(resolutionLabel("download/indian%20bangla/2012/100%25%20Love%20%282012%29/100%25%20Love%20%282012%29.mp4"))
    }

    @Test
    fun `a malformed escape falls back to the raw text`() {
        assertEquals("1080p", resolutionLabel("movies/Bad%zz 1080p.mp4"))
    }

    @Test
    fun `null path has no label`() {
        assertNull(resolutionLabel(null))
    }

    @Test
    fun `empty path has no label`() {
        assertNull(resolutionLabel(""))
    }
}
