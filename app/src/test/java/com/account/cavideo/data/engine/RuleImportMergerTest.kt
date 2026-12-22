package com.account.cavideo.data.engine

import com.account.cavideo.data.engine.RuleImportMerger
import com.account.cavideo.data.model.ParseTree
import com.account.cavideo.data.model.SavedWebParserRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RuleImportMergerTest {

    private fun rule(id: String, name: String, url: String = "https://a.com") =
        SavedWebParserRule(id = id, name = name, url = url, tree = ParseTree())

    @Test
    fun mergeAddsNewRulesAndKeepsExisting() {
        val existing = listOf(rule("1", "vip-search"))
        val result = RuleImportMerger.merge(existing, listOf(rule("2", "bt-list")))
        assertEquals(listOf("1", "2"), result.rules.map { it.id })
        assertEquals(1, result.added)
        assertEquals(0, result.updated)
    }

    @Test
    fun mergeUpdatesDuplicateById() {
        val existing = listOf(rule("1", "vip-search", "https://old.com"))
        val result = RuleImportMerger.merge(existing, listOf(rule("1", "vip-search", "https://new.com")))
        assertEquals(1, result.rules.size)
        assertEquals("https://new.com", result.rules[0].url)
        assertEquals(1, result.updated)
    }

    @Test
    fun mergeDuplicateByNameAndGroupKeepsExistingId() {
        val existing = listOf(rule("old-id", "vip-search", "https://old.com"))
        val result = RuleImportMerger.merge(existing, listOf(rule("new-id", "VIP-Search", "https://new.com")))
        assertEquals(1, result.rules.size)
        assertEquals("old-id", result.rules[0].id)
        assertEquals("https://new.com", result.rules[0].url)
        assertEquals(1, result.updated)
    }

    @Test
    fun mergeCountsUnchangedDuplicates() {
        val existing = listOf(rule("1", "vip-search"))
        val result = RuleImportMerger.merge(existing, listOf(rule("1", "vip-search")))
        assertEquals(1, result.unchanged)
        assertEquals(0, result.updated)
    }

    @Test
    fun replaceSwapsAllRulesAndMapsIds() {
        val existing = listOf(rule("1", "vip-search"), rule("old-bt", "bt-list"), rule("gone", "removed-rule"))
        val imported = listOf(rule("1", "vip-search"), rule("new-bt", "bt-list"), rule("3", "general-video-list"))
        val result = RuleImportMerger.replace(existing, imported)
        assertEquals(listOf("1", "new-bt", "3"), result.rules.map { it.id })
        assertEquals("1", result.idMapping["1"])
        assertEquals("new-bt", result.idMapping["old-bt"])
        assertTrue("gone" !in result.idMapping)
    }

    @Test
    fun remapKeysMovesSettingsToNewId() {
        val settings = mapOf("old-bt" to 1, "gone" to 3)
        val remapped = RuleImportMerger.remapKeys(settings, mapOf("old-bt" to "new-bt"))
        assertEquals(1, remapped["new-bt"])
        assertEquals(3, remapped["gone"])
    }
}
