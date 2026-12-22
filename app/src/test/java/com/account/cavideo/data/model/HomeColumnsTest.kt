package com.account.cavideo.data.model

import com.account.cavideo.data.model.HomeDataSourceConfig
import com.account.cavideo.data.model.HomeDataSourceMode
import com.account.cavideo.data.model.AppSettings
import com.account.cavideo.data.model.ParseTree
import com.account.cavideo.data.model.SavedWebParserRule
import com.account.cavideo.data.model.defaultRuleColumns
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeColumnsTest {
    @Test
    fun defaultColumnsFollowRuleNameAndManualOverride() {
        assertEquals(1, defaultRuleColumns("whats-video-list"))
        assertEquals(1, defaultRuleColumns("  Whats-Search "))
        assertEquals(2, defaultRuleColumns("vip-video-list"))

        val whats = SavedWebParserRule(id = "w1", name = "whats-video-list", tree = ParseTree())
        val vip = SavedWebParserRule(id = "v1", name = "vip-video-list", tree = ParseTree())
        val rules = listOf(whats, vip)

        val whatsSettings = AppSettings(homeDataSource = HomeDataSourceConfig(mode = HomeDataSourceMode.RULE, ruleId = "w1"))
        assertEquals(1, whatsSettings.homeColumnsFor(rules))
        assertEquals(3, whatsSettings.copy(homeRuleColumns = mapOf("w1" to 3)).homeColumnsFor(rules))

        val vipSettings = AppSettings(homeDataSource = HomeDataSourceConfig(mode = HomeDataSourceMode.RULE, ruleId = "v1"))
        assertEquals(2, vipSettings.homeColumnsFor(rules))
        assertEquals(1, vipSettings.copy(homeRuleColumns = mapOf("v1" to 1)).homeColumnsFor(rules))

        val api = AppSettings(homeDataSource = HomeDataSourceConfig(mode = HomeDataSourceMode.API, apiUrl = "https://example.com"))
        assertEquals(2, api.homeColumnsFor(rules))
        assertEquals(2, api.copy(homeRuleColumns = mapOf("w1" to 1)).homeColumnsFor(rules))
        assertEquals(3, api.copy(homeApiColumns = 3).homeColumnsFor(rules))
    }
}
