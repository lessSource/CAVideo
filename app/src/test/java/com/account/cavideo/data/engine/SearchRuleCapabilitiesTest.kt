package com.account.cavideo.data.engine

import com.account.cavideo.data.engine.SearchRuleCapabilities
import com.account.cavideo.data.model.ParseTree
import com.account.cavideo.data.model.RequestParam
import com.account.cavideo.data.model.SavedWebParserRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchRuleCapabilitiesTest {

    private fun rule(
        name: String,
        url: String,
        params: List<RequestParam> = emptyList(),
        body: String = "",
    ) = SavedWebParserRule(id = name, name = name, url = url, queryParams = params, body = body, tree = ParseTree())

    @Test
    fun searchFieldDetectedFromParamsUrlAndBody() {
        assertTrue(SearchRuleCapabilities.hasSearchField(rule("a", "https://x.com/s", listOf(RequestParam("keyboard", "k")))))
        assertTrue(SearchRuleCapabilities.hasSearchField(rule("b", "https://x.com/s", listOf(RequestParam("q", "")))))
        assertTrue(SearchRuleCapabilities.hasSearchField(rule("c", "https://x.com/search?keyword=abc")))
        assertTrue(SearchRuleCapabilities.hasSearchField(rule("d", "https://x.com/s/{keyword}")))
        assertTrue(SearchRuleCapabilities.hasSearchField(rule("e", "https://x.com/s", body = "wd=abc&x=1")))
    }

    @Test
    fun rulesWithoutSearchFieldAreDirectLists() {
        assertFalse(SearchRuleCapabilities.hasSearchField(rule("vip-video-list", "https://x.com/time.html")))
        assertFalse(SearchRuleCapabilities.hasSearchField(rule("whats-video-list", "https://x.com/zh/search", listOf(RequestParam("page", "1"), RequestParam("sort", "popular")))))
        assertFalse(SearchRuleCapabilities.hasSearchField(rule("list", "https://x.com/sou/-------------.html", listOf(RequestParam("sort", "1")))))
    }

    @Test
    fun pagingDetectedFromParamsUrlAndPath() {
        assertTrue(SearchRuleCapabilities.supportsPaging(rule("a", "https://x.com/l", listOf(RequestParam("page", "1")))))
        assertTrue(SearchRuleCapabilities.supportsPaging(rule("b", "https://x.com/l?page=1")))
        assertTrue(SearchRuleCapabilities.supportsPaging(rule("c", "https://x.com/l/{page}")))
        assertTrue(SearchRuleCapabilities.supportsPaging(rule("d", "https://x.com/vod/page/2.html")))
        assertTrue(SearchRuleCapabilities.supportsPaging(rule("vip-user-list", "https://x.com/nvyouku/1-0-0-0-0-0.html")))
    }

    @Test
    fun rulesWithoutPagingAreNotPaged() {
        assertFalse(SearchRuleCapabilities.supportsPaging(rule("vip-search", "https://x.com/e/search/index.php", listOf(RequestParam("keyboard", "k")))))
        assertFalse(SearchRuleCapabilities.supportsPaging(rule("whats-search", "https://x.com/zh/search", listOf(RequestParam("q", "k")))))
        assertFalse(SearchRuleCapabilities.supportsPaging(rule("vip-video-list", "https://x.com/time.html")))
    }

    @Test
    fun buildRequestAppliesKeywordAndPage() {
        val search = rule("s", "https://x.com/s", listOf(RequestParam("q", "old"), RequestParam("page", "1")))
        val (url, params) = SearchRuleCapabilities.buildRequest(search, "abc", 3)
        assertEquals("https://x.com/s", url)
        assertEquals("abc", params.first { it.key == "q" }.value)
        assertEquals("3", params.first { it.key == "page" }.value)

        val direct = rule("l", "https://x.com/nvyouku/1-0-0-0-0-0.html")
        assertEquals("https://x.com/nvyouku/2-0-0-0-0-0.html", SearchRuleCapabilities.buildRequest(direct, "ignored", 2).first)
        assertEquals("https://x.com/nvyouku/1-0-0-0-0-0.html", SearchRuleCapabilities.buildRequest(direct, "", 1).first)

        val urlKeyword = rule("u", "https://x.com/search?keyword=old")
        assertEquals("https://x.com/search?keyword=new", SearchRuleCapabilities.buildRequest(urlKeyword, "new", 1).first)
    }

    @Test
    fun unpagedRuleDoesNotChangeRequestForLaterPages() {
        val r = rule("n", "https://x.com/time.html")
        assertEquals(SearchRuleCapabilities.buildRequest(r, "", 1), SearchRuleCapabilities.buildRequest(r, "", 2))
    }
}
