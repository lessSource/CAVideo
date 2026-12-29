package com.account.cavideo.tvbox.config

import com.account.cavideo.tvbox.model.TvboxConfigException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException

class TvboxConfigLoadingTest {

    @Test
    fun usesOkhttpFirst() {
        val tried = mutableListOf<String>()
        val result = TvboxConfigClient.loadWithFallback("Mozilla/5.0") { tried.add(it); "ok" }
        assertEquals("ok", result)
        assertEquals(listOf("okhttp/4.12.0"), tried)
    }

    @Test
    fun fallsBackToCustomUa() {
        val tried = mutableListOf<String>()
        val result = TvboxConfigClient.loadWithFallback("Mozilla/5.0") {
            tried.add(it)
            if (it.startsWith("okhttp")) throw TvboxConfigException("bad") else "ok"
        }
        assertEquals("ok", result)
        assertEquals(listOf("okhttp/4.12.0", "Mozilla/5.0"), tried)
    }

    @Test
    fun reportsBothFailures() {
        try {
            TvboxConfigClient.loadWithFallback<String>("Mozilla/5.0") {
                if (it.startsWith("okhttp")) throw IOException("timeout") else throw TvboxConfigException("不是配置")
            }
            fail("应当失败")
        } catch (e: TvboxConfigException) {
            assertTrue(e.message!!.startsWith("timeout"))
            assertTrue(e.message!!.contains("不是配置"))
            assertTrue(e.cause is IOException)
        }
    }

    @Test
    fun sameFailureReportedOnce() {
        var calls = 0
        try {
            TvboxConfigClient.loadWithFallback<String>("Mozilla/5.0") { calls++; throw IOException("timeout") }
            fail("应当失败")
        } catch (e: TvboxConfigException) {
            assertEquals("timeout", e.message)
            assertEquals(2, calls)
        }
    }

    @Test
    fun seedsPresetOnce() {
        val url = "http://www.饭太硬.net/tv"
        val punycode = "http://www.xn--sss604efuw.net/tv"
        assertEquals(punycode, TvboxPresets.key(url))
        assertEquals(listOf(url), TvboxPresets.pending(listOf("http://new.example.top"), emptySet()))
        assertTrue(TvboxPresets.pending(listOf(punycode), emptySet()).isEmpty())
        assertTrue(TvboxPresets.pending(emptyList(), setOf(url)).isEmpty())
        assertEquals(punycode, TvboxPresets.resolve(url, listOf(punycode)))
        assertEquals("饭太硬", TvboxPresets.nameOf(url))
    }
}
