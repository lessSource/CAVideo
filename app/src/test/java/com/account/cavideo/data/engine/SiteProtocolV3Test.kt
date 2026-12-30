package com.account.cavideo.data.engine

import com.account.cavideo.data.model.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class SiteProtocolV3Test {
    private fun sample(name: String) = checkNotNull(javaClass.getResource("/site-protocol/$name")).readText()
    private val old by lazy { SiteSourceBundle.parseImportJson(sample("site-sources-v2.json")) }
    private val new by lazy { SiteSourceBundle.parseImportJson(sample("site-sources-v3.json")) }
    private val cases by lazy { JSONObject(sample("cases.json")) }
    private fun targets(s: SiteSource) = s.endpoints.values.toList() + s.lists.map { it.asEndpoint() }

    @Test fun everyReferenceAndRequestMatchesAndSurvivesRestart() {
        assertEquals(7, new.size); assertEquals(old, new)
        var refs = 0
        for ((before, after) in old.zip(new)) for ((a,b) in targets(before).zip(targets(after))) {
            val params = mapOf("keyword" to "test", "id" to "17", "vod_id" to "17", "sort" to "popular")
            assertEquals(SiteRequestBuilder.build(before,a,params,page=2), SiteRequestBuilder.build(after,b,params,page=2)); refs++
        }
        assertEquals(35, refs)
        val saved = SiteSourceBundle(version=3, sources=new).toJson().toString()
        assertEquals(new, SiteSourceBundle.parseImportJson(saved))
        val extra = new.first { it.id=="duoduo" }.endpoint(SiteEndpointType.DETAIL)!!.extraRequest!!
        val result = JsonApiParser.parseDetailExtraSources("""{"data":[{"site_name":"补充线路","vod_play_url":"一${'$'}/e1#二${'$'}/e2"}]}""",extra,"https://example.invalid/test")
        assertEquals("补充线路", result.single().name); assertEquals(2,result.single().episodes.size)
    }

    @Test fun identicalNonEmptyOutputsForAll28Rules() {
        val keys = mutableSetOf<String>()
        for ((before,after) in old.zip(new)) for ((a,b) in targets(before).zip(targets(after))) {
            if (!keys.add(a.ruleKey)) continue
            val expectation = cases.getJSONArray(a.ruleKey); val input=sample(expectation.getString(0)); val url="https://example.invalid/test"; val expected=expectation.getString(1)
            if (a.parse.type==SiteParseType.HTML) {
                val prev=WebParserEngine.parseHtml(input,a.parse.rule!!,url); val next=WebParserEngine.parseHtml(input,b.parse.rule!!,url)
                assertNull(a.ruleKey,prev.error); assertNull(b.ruleKey,next.error); assertEquals(a.ruleKey,prev.records,next.records)
                assertTrue("${a.ruleKey} expected $expected; got ${next.records}",next.records.toString().contains(expected))
                if(a.ruleKey=="home-92a96bc0") {
                    val home=VideoHomeParser.parseFromRecords(next.records,url,after)!!
                    assertEquals(listOf("分类甲","分类乙"),home.categories.map { it.name }); assertEquals(listOf("作品甲","作品乙"),home.categories.map { it.works.single().name }); assertTrue(home.hot.first().pic.endsWith("/lazy.jpg"))
                }
                if(a.ruleKey=="player") assertEquals(listOf(1,2),RuleMapper.parsePlaySources(next.records.first(),url).map { it.episodes.size })
                if(a.ruleKey=="detail-049311ba") assertTrue(next.records.first().keys.containsAll(listOf("users","preview","works","resource","source")))
            } else {
                fun parse(ep:SiteEndpoint, site: SiteSource): Any = when(a.ruleKey){
                    "home" -> JsonApiParser.parseCustomHome(input,ep.parse.json!!,site,url)
                    "detail" -> JsonApiParser.parseCustomDetail(input,ep.parse.json!!,site,url)
                    else -> JsonApiParser.parseCustomList(input,ep.parse.json!!,site,url)
                }
                val next=parse(b,after);assertEquals(parse(a,before),next);assertTrue("${a.ruleKey}: $expected",next.toString().contains(expected))
            }
        }
        assertEquals(28,keys.size); assertEquals(cases.keys().asSequence().toSet(),keys)
    }

    @Test fun templatesNewModesAndLosslessExport() {
        val doc=JSONObject("""{"version":3,"defaults":{"field":{"trim":true}},"templates":{"base":{"fields":{"value":{"selectorMode":"all","selectors":[{"selector":"i"}]}}},"child":{"extends":"base"}},"rules":[{"key":"r","parse":{"type":"html","config":{"extends":"child","fields":{"first":{"selectorMode":"firstMatch","selectors":[{"selector":"i"},{"selector":"b"}],"defaultValue":"absent"}}}}}],"sources":[{"id":"demo","baseUrl":"https://example.invalid","endpoints":{"home":{"ruleKey":"r"}}}]}""")
        val sources=SiteSourceBundle.parseImportJson(doc.toString());val tree=sources.single().endpoint(SiteEndpointType.HOME)!!.parse.rule!!
        val r=WebParserEngine.parseHtml("<i></i><i>A</i><i>A</i><b>B</b>",tree).records.single();assertEquals(listOf("A","A"),r["value"]);assertEquals("absent",r["first"])
        assertEquals(sources, SiteSourceBundle.parseImportJson(SiteSourceBundle(version=3,sources=sources).toJson().toString()))
        assertTrue(runCatching { SiteSourceBundle(version=2,sources=sources).toJson() }.isFailure)
        doc.getJSONObject("templates").getJSONObject("base").put("extends","child");val bad=runCatching { SiteSourceBundle.parseImportJson(doc.toString()) }.exceptionOrNull();assertTrue(bad?.message.orEmpty().contains("extends"))
    }
}
