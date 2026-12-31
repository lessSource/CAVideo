package com.account.cavideo.data.model

import org.junit.Assert.assertEquals
import org.junit.Test

class ListTargetSelectionTest {

    private fun source(
        endpoints: List<SiteEndpointType> = emptyList(),
        lists: List<SiteListEndpoint> = emptyList(),
    ) = SiteSource(
        id = "s",
        name = "s",
        endpoints = endpoints.associateWith { SiteEndpoint() },
        lists = lists,
    )

    @Test
    fun categoryOnlySourceFallsBackFromSearch() {
        val s = source(endpoints = listOf(SiteEndpointType.CATEGORY, SiteEndpointType.DETAIL))
        assertEquals("category", s.preferredListTarget("search"))
        assertEquals("category", s.preferredListTarget("list:missing"))
    }

    @Test
    fun listsOnlySourcePicksFirstList() {
        val s = source(lists = listOf(SiteListEndpoint(key = "hot", title = "热门"), SiteListEndpoint(key = "new", title = "最新")))
        assertEquals("list:hot", s.preferredListTarget("search"))
        assertEquals("list:new", s.preferredListTarget("list:new"))
    }

    @Test
    fun validTargetIsKeptAndSearchWinsOtherwise() {
        val s = source(
            endpoints = listOf(SiteEndpointType.SEARCH, SiteEndpointType.CATEGORY),
            lists = listOf(SiteListEndpoint(key = "hot", title = "热门")),
        )
        assertEquals("category", s.preferredListTarget("category"))
        assertEquals("list:hot", s.preferredListTarget("list:hot"))
        assertEquals("search", s.preferredListTarget("list:gone"))
    }

    @Test
    fun listsWinOverCategoryWhenSearchMissing() {
        val s = source(
            endpoints = listOf(SiteEndpointType.HOME, SiteEndpointType.CATEGORY, SiteEndpointType.DETAIL),
            lists = listOf(SiteListEndpoint(key = "2", title = "排行榜")),
        )
        assertEquals("list:2", s.preferredListTarget("search"))
        assertEquals("category", s.preferredListTarget("category"))
    }
}
