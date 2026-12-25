package com.account.cavideo.tvbox.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class TvboxConfigParserTest {

    private fun sample(): ByteArray =
        javaClass.classLoader!!.getResourceAsStream("tvbox/pbkan_sample.json")!!.readBytes()

    private fun parseError(bytes: ByteArray): String {
        try {
            TvboxConfigParser.parse(bytes)
        } catch (e: TvboxConfigException) {
            return e.message.orEmpty()
        }
        fail("应当解析失败")
        return ""
    }

    @Test
    fun parsesSavedResponse() {
        val config = TvboxConfigParser.parse(sample())
        assertEquals(99, config.sites.size)
        assertTrue(config.sites.all { it.type == 3 })
        assertEquals("Douban", config.sites.first().key)
        assertEquals("csp_NewDouBanGuard", config.sites.first().api)
        assertEquals("Spider", config.sites.first().typeLabel)
        assertTrue(config.spider.startsWith("http"))
        assertEquals(4, config.parses.size)
        assertEquals(mapOf("parses" to 4, "doh" to 5, "rules" to 9, "ads" to 3, "lives" to 2, "headers" to 1), config.sections.toMap())
        assertFalse(config.isDepot)
    }

    @Test
    fun skipsNonJsonPrefix() {
        val prefix = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A) + "IHDR{junk".toByteArray()
        val config = TvboxConfigParser.parse(prefix + sample())
        assertEquals(99, config.sites.size)
    }

    @Test
    fun parsesDepot() {
        val config = TvboxConfigParser.parse("""{"urls":[{"url":"http://a/1.json","name":"一"},{"url":"http://a/2.json"}]}""".toByteArray())
        assertTrue(config.isDepot)
        assertEquals(listOf("一", "http://a/2.json"), config.depots.map { it.name })
    }

    @Test
    fun reportsEncryptedConfig() {
        assertEquals("暂不支持加密的 TVBox 配置", parseError("2423abc0ffee1234".toByteArray()))
        val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0x00, 0x10) + "JFIF".toByteArray()
        assertEquals("暂不支持加密的 TVBox 配置", parseError(jpeg))
    }

    @Test
    fun rejectsOtherJson() {
        assertEquals("JSON 里没有 sites、lives 或 parses，不是 TVBox 配置", parseError("""{"version":2,"sources":[]}""".toByteArray()))
        assertEquals("返回内容不是 TVBox 配置 JSON", parseError("<html>not found</html>".toByteArray()))
    }
}
