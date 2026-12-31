package com.account.cavideo.data.engine

import com.account.cavideo.data.model.SiteSourceBundle
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

class WorkbenchExportImportTest {
    @Test
    fun importWorkbenchExportV3() {
        val file = File("/Users/lj/Desktop/site-sources-v3.json")
        assumeTrue("v3 export file missing", file.exists())
        val sources = SiteSourceBundle.parseImportJson(file.readText())
        assertTrue(sources.isNotEmpty())
        val endpoints = sources.sumOf { it.endpoints.size }
        assertTrue(endpoints > 0)
        sources.forEach { src ->
            src.endpoints.values.forEach { ep ->
                assertTrue(src.name + " endpoint missing parse", ep.ruleKey.isNotBlank() || ep.parse.type.key.isNotBlank())
            }
            src.lists.forEach { list -> assertTrue(list.key.isNotBlank()) }
        }
    }
}
