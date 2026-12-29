package com.account.cavideo.tvbox.model

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.Base64

class TvboxConfigDecoderTest {

    private val spider = "https://img.example.com/posters/abc.jpg;md5;0123456789abcdef0123456789abcdef"

    // 与饭太硬配置相同的结构：CRLF、// 注释掉的站点、对象与字符串两种 ext、混合类型的 playerType
    private val sample = listOf(
        "{",
        "\"spider\":\"" + spider + "\",",
        "\"wallpaper\":\"https://壁纸.example.org/\",",
        "",
        "\"sites\":[",
        "{\"key\":\"点我切源\",\"name\":\"片单┃<Fix>\",\"type\": 3, \"api\": \"csp_IndexGuard\",\"indexs\":1,\"searchable\": 0},",
        "{\"key\":\"A\",\"name\":\"👽示例┃4K\",\"type\":3,\"api\":\"csp_AGuard\",\"ext\":{\"json\":\"https://cdn.example.com/a.txt\"}},",
        "//{\"key\":\"Off\",\"name\":\"已停用\",\"type\":3,\"api\":\"csp_OffGuard\"},",
        "{\"key\":\"B\",\"name\":\"示例B\",\"type\":3,\"api\":\"csp_BGuard\",\"playerType\":\"2\",\"ext\":\"ab//cd+ef==\"}",
        "],",
        "\"hosts\":[\"a.example=b.example\"],",
        "\"lives\":[{\"name\":\"L\",\"type\":0,\"url\":\"http://example.com/live.txt\"}]",
        "}",
    ).joinToString("\r\n")

    private fun stego(json: String): ByteArray {
        val header = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0x00, 0x10)
        val noise = "JFIF{x:**aa//\"/*".toByteArray() + byteArrayOf(0xFF.toByte(), 0xD9.toByte())
        return header + noise + ("ncNcarjJ**" + Base64.getEncoder().encodeToString(json.toByteArray())).toByteArray()
    }

    private fun error(bytes: ByteArray): String {
        try {
            TvboxConfigParser.parse(bytes)
        } catch (e: TvboxConfigException) {
            return e.message.orEmpty()
        }
        fail("应当解析失败")
        return ""
    }

    @Test
    fun decodesImageStegoConfig() {
        val decoded = TvboxConfigParser.decode(stego(sample), "http://www.example.com/tv")
        val cfg = decoded.config
        assertEquals(spider, cfg.spider)
        assertEquals(listOf("点我切源", "A", "B"), cfg.sites.map { it.key })
        assertTrue(cfg.sites[0].index)
        assertFalse(cfg.sites[1].index)
        assertEquals("", cfg.sites[0].ext)
        assertEquals("{\"json\":\"https://cdn.example.com/a.txt\"}", cfg.sites[1].ext)
        assertEquals("ab//cd+ef==", cfg.sites[2].ext)
        assertEquals(mapOf("hosts" to 1, "lives" to 1), cfg.sections.toMap())
        // 缓存下来的是解好的 JSON，再读一次结果一致
        assertEquals(3, JSONObject(decoded.json).getJSONArray("sites").length())
        assertEquals(cfg.sites.map { it.api }, TvboxConfigParser.parse(decoded.json.toByteArray()).sites.map { it.api })
    }

    @Test
    fun skipsCssAndJsFragments() {
        val html = "<html><style>body{color:red}</style><script>var a={foo:1}</script></html>"
        assertEquals("返回内容不是 TVBox 配置 JSON", error(html.toByteArray()))
        val embedded = "<style>.a{b:1}</style>" + "{\"sites\":[{\"key\":\"k\"}]}"
        assertEquals("k", TvboxConfigParser.parse(embedded.toByteArray()).sites.single().key)
    }

    @Test
    fun stripsCommentsAndTrailingCommas() {
        val text = "// head\n{/* block { */\"sites\":[{\"key\":\"a,}\",\"api\":\"http://x//y\",},],\"flags\":[\"qq\",],// tail\n}"
        val cfg = TvboxConfigParser.parse(text.toByteArray())
        assertEquals("a,}", cfg.sites.single().key)
        assertEquals("http://x//y", cfg.sites.single().api)
        assertEquals(listOf("qq"), cfg.flags)
    }

    @Test
    fun resolvesRelativePaths() {
        val text = """{"spider":"./jar/a.jar;md5;abc","sites":[{"key":"k","type":3,"api":"csp_X","ext": {"u": "../b.json"}}]}"""
        val cfg = TvboxConfigParser.decode(text.toByteArray(), "http://h.example/dir/sub/c.json").config
        assertEquals("http://h.example/dir/sub/jar/a.jar;md5;abc", cfg.spider)
        assertEquals("http://h.example/dir/b.json", JSONObject(cfg.sites.single().ext).getString("u"))
    }

    @Test
    fun parsesStoreHouse() {
        val cfg = TvboxConfigParser.parse("""{"storeHouse":[{"sourceName":"仓","sourceUrl":"http://a/1"}]}""".toByteArray())
        assertTrue(cfg.isDepot)
        assertEquals("仓", cfg.depots.single().name)
    }

    @Test
    fun unescapesOnlySlashes() {
        assertEquals("\"http://a\\\\x\"", TvboxConfigParser.unescapeSlashes("\"http:\\/\\/a\\\\x\""))
    }
}
