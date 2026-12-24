package com.aritxonly.bdfun.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class FeedGridThumbnailTest {
    private val url = "https://i0.hdslb.com/photo.jpg"

    @Test fun squareCellsKeepEnoughPixelsForCenterCropAndReuseWidths() {
        assertEquals("$url@360w.webp", FeedGridThumbnail(url, 1.0).urlFor(360))
        assertEquals("$url@360w.webp", FeedGridThumbnail(url, 0.5).urlFor(301))
        assertEquals("$url@600w.webp", FeedGridThumbnail(url, 1.5).urlFor(360))
        assertEquals("$url@720w.webp", FeedGridThumbnail(url, 4.0).urlFor(360))
    }

    @Test fun missingDimensionsAndSpecialUrlsPreserveExistingRequests() {
        assertEquals("$url@720w.webp", FeedGridThumbnail(url, null).urlFor(301))
        assertEquals("$url@720w.webp", FeedGridThumbnail(url, 1.0).urlFor(null))
        val gif = "https://i0.hdslb.com/photo.gif?id=1"
        assertEquals(gif, FeedGridThumbnail(gif, 1.0).urlFor(301))
        val sized = "$url@640w.webp"
        assertEquals(sized, FeedGridThumbnail(sized, 1.0).urlFor(301))
    }
}
