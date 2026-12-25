package com.account.cavideo.tvbox.security

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class TvboxNetGuardTest {

    @Test
    fun allowsOnlyHttpHttps() {
        assertEquals("https://a/b", TvboxNetGuard.requireHttpUrl("https://a/b"))
        assertEquals("http://a/b", TvboxNetGuard.requireHttpUrl("http://a/b"))
        try {
            TvboxNetGuard.requireHttpUrl("file:///tmp/x")
            fail()
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("file"))
        }
        try {
            TvboxNetGuard.requireHttpUrl("javascript:alert(1)")
            fail()
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("javascript"))
        }
        try {
            TvboxNetGuard.requireHttpUrl("content://media/1")
            fail()
        } catch (_: IllegalArgumentException) {
        }
    }

    @Test
    fun cleartextDetection() {
        assertTrue(TvboxNetGuard.isCleartextHttp("http://example.com"))
        assertFalse(TvboxNetGuard.isCleartextHttp("https://example.com"))
    }

    @Test
    fun readBodyLimitedStops() {
        val big = ByteArray(100) { 1 }.toResponseBody("application/octet-stream".toMediaType())
        try {
            TvboxNetGuard.readBodyLimited(big, 50)
            fail()
        } catch (e: Exception) {
            assertTrue(e.message!!.contains("大小限制"))
        }
        val small = ByteArray(20) { 2 }.toResponseBody("application/octet-stream".toMediaType())
        assertEquals(20, TvboxNetGuard.readBodyLimited(small, 50).size)
    }

    @Test
    fun trustChangeNeedsReconfirm() {
        val url = "http://example.com/spider.jpg"
        val ex = SpiderTrustRequiredException(url, "bbb", "aaa", true)
        assertEquals("aaa", ex.previousSha256)
        assertTrue(ex.cleartext)
        assertTrue(ex.message!!.contains("变化"))
        val firstEx = SpiderTrustRequiredException(url, "bbb", null, false)
        assertTrue(firstEx.message!!.contains("首次"))
    }

    @Test
    fun sha256Stable() {
        assertEquals(
            "9f86d081884c7d659a2feaa0c55ad015a3bf4f1b2b0b822cd15d6c15b0f00a08",
            TvboxNetGuard.sha256("test".toByteArray()),
        )
    }
}
