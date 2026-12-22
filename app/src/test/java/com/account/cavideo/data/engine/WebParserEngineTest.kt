package com.account.cavideo.data.engine

import com.account.cavideo.data.engine.RuleMapper
import com.account.cavideo.data.engine.WebParserEngine
import com.account.cavideo.data.model.SavedWebParserRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WebParserEngineTest {

    @Test
    fun parseWorkBenchRuleAndChildTree() {
        val ruleJson = """
        {
          "version": 1,
          "rules": [
            {
              "id": "11111111-1111-1111-1111-111111111111",
              "name": "demo-video-list",
              "url": "https://example.com/list",
              "method": "GET",
              "queryParams": [],
              "headers": [],
              "tree": {
                "containers": [".grid"],
                "itemSelectors": ["article"],
                "requireds": ["name"],
                "fields": {
                  "name": {
                    "selectors": [{"selector": "h3", "extractType": "text", "attr": ""}],
                    "trim": true
                  },
                  "pic": {
                    "selectors": [{"selector": "img", "extractType": "attr", "attr": "abs:data-src"}],
                    "trim": true
                  },
                  "url": {
                    "selectors": [{"selector": "a", "extractType": "attr", "attr": "href"}],
                    "trim": true
                  },
                  "brand": {
                    "selectors": [{"selector": ".meta", "extractType": "text", "attr": "", "validate": {"mustContain": ["发行商"]}}],
                    "regex": "发行商[:：]\\s*(.+)",
                    "trim": true
                  }
                },
                "childrens": [
                  {
                    "attachKey": "preview",
                    "scope": "current",
                    "matchMode": "nested",
                    "containers": [".thumbs"],
                    "itemSelectors": ["img"],
                    "fields": {
                      "pic": {
                        "selectors": [{"selector": "", "extractType": "attr", "attr": "src"}],
                        "trim": true
                      }
                    }
                  }
                ]
              }
            }
          ]
        }
        """.trimIndent()

        val rules = SavedWebParserRule.parseImportJson(ruleJson)
        assertEquals(1, rules.size)
        val rule = rules.first()
        assertEquals("demo", rule.groupLabel)

        val html = """
        <div class="grid">
          <article>
            <a href="/video/100"><h3>测试影片 A</h3></a>
            <img data-src="/img/a.jpg" />
            <div class="meta">发行商：星辰影业</div>
            <div class="thumbs"><img src="/t1.jpg" /><img src="/t2.jpg" /></div>
          </article>
        </div>
        """.trimIndent()

        val outcome = WebParserEngine.parseHtml(html, rule.tree, "https://example.com/list")
        assertEquals(1, outcome.records.size)
        val rec = outcome.records.first()
        assertEquals("测试影片 A", rec["name"])
        assertEquals("https://example.com/img/a.jpg", rec["pic"])
        assertEquals("星辰影业", rec["brand"])
        val previews = rec["preview"] as? List<*>
        assertEquals(2, previews?.size)

        val item = RuleMapper.mapRecordToVideoItem(rec, rule, "https://example.com/list")
        assertTrue(item != null)
        assertEquals("https://example.com/video/100", item?.url)
    }

    private fun scriptTree(
        selector: String,
        extractType: String,
        validate: String = "",
        regex: String = "",
        postProcessor: String = "",
    ): String {
        val validatePart = if (validate.isEmpty()) "" else ", \"validate\": " + validate
        val regexJson = regex.replace("\\", "\\\\").replace("\"", "\\\"")
        return "{ \"isArr\": false, \"fields\": { \"value\": { \"selectors\": [{\"selector\": \"" + selector +
            "\", \"extractType\": \"" + extractType + "\", \"attr\": \"\"" + validatePart +
            "}], \"regex\": \"" + regexJson + "\", \"postProcessor\": \"" + postProcessor + "\", \"trim\": true } } }"
    }

    private fun parseValue(html: String, treeJson: String): String? {
        val ruleJson = "{ \"version\": 1, \"rules\": [{ \"id\": \"22222222-2222-2222-2222-222222222222\", " +
            "\"name\": \"demo-video-player\", \"url\": \"https://example.com/play\", \"tree\": " + treeJson + " }]}"
        val tree = SavedWebParserRule.parseImportJson(ruleJson).first().tree
        val outcome = WebParserEngine.parseHtml(html, tree, "https://example.com/play")
        return outcome.records.firstOrNull()?.get("value") as? String
    }

    private val scriptHtml = listOf(
        "<html><body>",
        "  <div class=\"player\">",
        "    正文内容",
        "    <script>var other = 0;</script>",
        "  </div>",
        "  <script type=\"text/javascript\">",
        "    var player_data={\"url\":\"https://a.com/1.m3u8\",\"from\":\"hn\"};",
        "  </script>",
        "</body></html>",
    ).joinToString("\n")

    // 取自 https://www.pbkan.com/yun/278588-5-1.html 的真实 script 内容
    private val escapedScriptHtml = listOf(
        "<html><body>",
        "<script type=\"text/javascript\">var player_data={\"flag\":\"play\",\"encrypt\":0,\"trysee\":0,\"points\":0,\"link\":\"\\/yun\\/278588-1-1.html\",\"link_next\":\"\\/yun\\/278588-5-2.html\",\"link_pre\":\"\",\"vod_data\":{\"vod_name\":\"\\u6cd5\\u533b\\u7f6a\\u5f71\",\"vod_actor\":\"\\u738b\\u5b50\\u8fb0,\\u6731\\u65f6\\u8302\",\"vod_director\":\"\\u65b9\\u4ee5\\u7098\",\"vod_class\":\"\\u56fd\\u4ea7\"},\"url\":\"https:\\/\\/hn.bfvvs.com\\/play\\/dNk5842e\\/index.m3u8\",\"from\":\"hnm3u8\",\"id\":\"278588\",\"sid\":5,\"nid\":1}</script>",
        "</body></html>",
    ).joinToString("\n")

    @Test
    fun readsScriptContentWithTextOwnTextAndInnerHtml() {
        val expected = "var player_data={\"url\":\"https://a.com/1.m3u8\",\"from\":\"hn\"};"
        assertEquals(expected, parseValue(scriptHtml, scriptTree("script[type=text/javascript]", "text")))
        assertEquals(expected, parseValue(scriptHtml, scriptTree("script[type=text/javascript]", "ownText")))
        val inner = parseValue(scriptHtml, scriptTree("script[type=text/javascript]", "innerHtml"))
        assertTrue(inner != null && inner.contains("player_data={\"url\":\"https://a.com/1.m3u8\""))
    }

    @Test
    fun extractsPlayerUrlFromScriptWithMustContainAndRegex() {
        val validate = "{\"notEmpty\": true, \"mustContain\": [\"player_data\"]}"
        val regex = "\"url\"\\s*:\\s*\"([^\"]+)\""
        assertEquals("https://a.com/1.m3u8", parseValue(scriptHtml, scriptTree("script", "innerHtml", validate, regex)))
        assertEquals("https://a.com/1.m3u8", parseValue(scriptHtml, scriptTree("script", "text", validate, regex)))
    }

    @Test
    fun nestedScriptContentIsNotMixedIntoContainerText() {
        assertEquals("正文内容", parseValue(scriptHtml, scriptTree(".player", "text")))
        assertEquals("正文内容", parseValue(scriptHtml, scriptTree(".player", "ownText")))
    }

    @Test
    fun keepsScriptEscapesWhenUnescapeIsNotSelected() {
        val raw = parseValue(escapedScriptHtml, scriptTree("script", "innerHtml"))
        assertTrue(raw != null && raw.contains("\\u6cd5\\u533b\\u7f6a\\u5f71"))
        assertTrue(raw != null && raw.contains("\\/yun\\/278588-1-1.html"))
    }

    @Test
    fun unescapesScriptJsonEscapesBeforeRegexWhenPostProcessorIsUnescape() {
        val decoded = parseValue(escapedScriptHtml, scriptTree("script", "innerHtml", postProcessor = "unescape"))
        assertTrue(decoded != null && decoded.contains("\"vod_name\":\"法医罪影\""))
        assertTrue(decoded != null && decoded.contains("\"/yun/278588-1-1.html\""))
        assertTrue(decoded != null && decoded.contains("\"url\":\"https://hn.bfvvs.com/play/dNk5842e/index.m3u8\""))
        assertTrue(decoded != null && !decoded.contains("\\u"))
        assertEquals(
            "法医罪影",
            parseValue(escapedScriptHtml, scriptTree("script", "text", regex = "\"vod_name\"\\s*:\\s*\"([^\"]+)\"", postProcessor = "unescape")),
        )
        assertEquals(
            "/yun/278588-1-1.html",
            parseValue(escapedScriptHtml, scriptTree("script", "innerHtml", regex = "\"link\"\\s*:\\s*\"([^\"]+)\"", postProcessor = "unescape")),
        )
    }

    private fun parseRecord(html: String, treeJson: String): Map<String, Any?>? {
        val ruleJson = "{ \"version\": 1, \"rules\": [{ \"id\": \"33333333-3333-3333-3333-333333333333\", " +
            "\"name\": \"demo-video-player\", \"url\": \"https://example.com/play\", \"tree\": " + treeJson + " }]}"
        val tree = SavedWebParserRule.parseImportJson(ruleJson).first().tree
        return WebParserEngine.parseHtml(html, tree, "https://example.com/play").records.firstOrNull()
    }

    @Test
    fun parsesScriptObjectWithJsonPostProcessor() {
        val rec = parseRecord(scriptHtml, scriptTree("script[type=text/javascript]", "text", postProcessor = "json"))
        val value = rec?.get("value") as? Map<*, *>
        assertTrue("value should be an object, got " + rec?.get("value"), value != null)
        assertEquals("https://a.com/1.m3u8", value?.get("url"))
        assertEquals("hn", value?.get("from"))
    }

    @Test
    fun parsesEscapedScriptObjectAndNestedObjectsWithJsonPostProcessor() {
        val rec = parseRecord(escapedScriptHtml, scriptTree("script", "innerHtml", postProcessor = "json"))
        val value = rec?.get("value") as? Map<*, *>
        assertTrue(value != null)
        assertEquals("/yun/278588-1-1.html", value?.get("link"))
        assertEquals("https://hn.bfvvs.com/play/dNk5842e/index.m3u8", value?.get("url"))
        val vod = value?.get("vod_data") as? Map<*, *>
        assertEquals("法医罪影", vod?.get("vod_name"))
    }

    @Test
    fun jsonPostProcessorAppliesRegexFirstAndKeepsTextWhenParsingFails() {
        val regex = "player_data\\s*=\\s*(\\{[\\s\\S]*\\})"
        val rec = parseRecord(scriptHtml, scriptTree("script[type=text/javascript]", "text", regex = regex, postProcessor = "json"))
        assertTrue(rec?.get("value") is Map<*, *>)

        val quoted = "<html><body><script>var cfg = {\"list\": [{\"a\": \"}{\"}, 2], \"s\": \"x\\\"y\"};</script></body></html>"
        val arr = parseRecord(quoted, scriptTree("script", "text", regex = "\"list\"\\s*:\\s*(\\[[\\s\\S]*?\\])", postProcessor = "json"))
        val list = arr?.get("value") as? List<*>
        assertEquals(2, list?.size)
        assertEquals("}{", (list?.get(0) as? Map<*, *>)?.get("a"))

        val plain = parseRecord("<html><body><div class=\"t\">不是 JSON</div></body></html>", scriptTree(".t", "text", postProcessor = "json"))
        assertEquals("不是 JSON", plain?.get("value"))
    }

    @Test
    fun jsonObjectValuesCountAsEmptyOnlyWhenEmpty() {
        val html = "<html><body><script>var a={\"k\":1};</script><script>var b={};</script></body></html>"
        fun tree(notEmpty: Boolean, required: String): String {
            val validate = if (notEmpty) ", \"validate\": {\"notEmpty\": true}" else ""
            return "{ \"isArr\": false, \"requireds\": [\"" + required + "\"], \"fields\": { " +
                "\"full\": { \"selectors\": [{\"selector\": \"script\", \"extractType\": \"text\", \"index\": 0}], \"postProcessor\": \"json\", \"trim\": true" + validate + " }, " +
                "\"blank\": { \"selectors\": [{\"selector\": \"script\", \"extractType\": \"text\", \"index\": 1}], \"postProcessor\": \"json\", \"trim\": true" + " } } }"
        }
        // notEmpty：非空对象保留
        val kept = parseRecord(html, tree(true, "full").replace("\"requireds\": [\"full\"]", "\"requireds\": []"))
        assertTrue(kept?.get("full") is Map<*, *>)
        assertTrue(kept?.get("blank") is Map<*, *>)
        // notEmpty：空对象算空，整条记录丢弃
        assertEquals(null, parseRecord(html, tree(true, "full").replace("\"requireds\": [\"full\"]", "\"requireds\": []").replace("\"index\": 0", "\"index\": 1")))
        // requireds：非空对象满足必填，空对象视为缺失
        assertTrue(parseRecord(html, tree(false, "full"))?.get("full") is Map<*, *>)
        assertEquals(null, parseRecord(html, tree(false, "blank")))
    }
}
