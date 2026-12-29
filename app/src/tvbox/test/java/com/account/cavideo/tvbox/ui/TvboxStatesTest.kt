package com.account.cavideo.tvbox.ui

import com.account.cavideo.tvbox.spider.SpiderVod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TvboxStatesTest {

    private val loading = BrowseState(siteKey = "k", loading = true)

    @Test
    fun keepsLoadingWhileSiteStillOpens() {
        val next = TvboxStates.afterRefreshFailed(loading, loading, busy = true, willReload = false, message = "失败")
        assertTrue(next.loading)
        assertNull(next.error)
    }

    @Test
    fun emptyResultGetsError() {
        assertEquals("失败", TvboxStates.afterRefreshFailed(loading, loading, false, false, "失败").error)
        val before = BrowseState(siteKey = "k", error = "原错误")
        assertEquals("原错误", TvboxStates.afterRefreshFailed(before, loading, false, false, "失败").error)
        assertTrue(TvboxStates.afterRefreshFailed(before, loading, false, true, "失败").loading)
    }

    @Test
    fun keepsExistingList() {
        val shown = BrowseState(siteKey = "k", list = listOf(SpiderVod("1", "a")), loading = true)
        val next = TvboxStates.afterRefreshFailed(shown, shown, false, false, "失败")
        assertFalse(next.loading)
        assertNull(next.error)
        assertEquals(1, next.list.size)
    }

    @Test
    fun dropsDuplicateItems() {
        assertEquals(2, TvboxStates.dedupe(listOf(SpiderVod("1", "a"), SpiderVod("1", "a"), SpiderVod("2", "a"))).size)
    }
}
