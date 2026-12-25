package com.account.cavideo.tvbox.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TvboxSiteVisibilityTest {

    private fun site(key: String, type: Int = 3, api: String = "csp_X") =
        TvboxSite(key = key, name = key, type = type, api = api, raw = "{}")

    @Test
    fun hidesAndPicks() {
        val all = listOf(site("a"), site("b"), site("c", type = 1, api = "http"))
        assertEquals(listOf("a", "b", "c"), TvboxSiteVisibility.visibleSites(all, emptySet()).map { it.key })
        assertEquals(listOf("a", "c"), TvboxSiteVisibility.visibleSites(all, setOf("b")).map { it.key })
        assertEquals("b", TvboxSiteVisibility.pickSelected(all, emptySet(), "b")?.key)
        assertEquals("a", TvboxSiteVisibility.pickSelected(all, setOf("b"), "b")?.key)
        assertNull(TvboxSiteVisibility.pickSelected(all, setOf("a", "b"), "a"))
        assertEquals(setOf("a"), TvboxSiteVisibility.toggleHidden(emptySet(), "a", true))
        assertEquals(emptySet<String>(), TvboxSiteVisibility.toggleHidden(setOf("a"), "a", false))
    }
}
