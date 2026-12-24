package com.account.cavideo.data.model

import org.junit.Assert.assertEquals
import org.junit.Test

class HomeColumnsTest {
    @Test
    fun defaultColumnsFollowSourceNameAndManualOverride() {
        assertEquals(1, defaultSourceColumns("whats"))
        assertEquals(1, defaultSourceColumns("  Whats-Browse "))
        assertEquals(2, defaultSourceColumns("vip"))

        val whats = SiteSource(id = "w1", name = "whats", mode = AppRuleMode.BROWSE)
        val vip = SiteSource(id = "v1", name = "vip", mode = AppRuleMode.BROWSE)
        val sources = listOf(whats, vip)

        val whatsSettings = AppSettings(homeSourceId = "w1")
        assertEquals(1, whatsSettings.homeColumnsFor(sources))
        assertEquals(3, whatsSettings.copy(homeSourceColumns = mapOf("w1" to 3)).homeColumnsFor(sources))

        val vipSettings = AppSettings(homeSourceId = "v1")
        assertEquals(2, vipSettings.homeColumnsFor(sources))
        assertEquals(1, vipSettings.copy(homeSourceColumns = mapOf("v1" to 1)).homeColumnsFor(sources))

        val none = AppSettings(homeSourceId = "")
        assertEquals(2, none.homeColumnsFor(sources))
    }
}
