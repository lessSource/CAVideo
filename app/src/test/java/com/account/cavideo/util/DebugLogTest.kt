package com.account.cavideo.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DebugLogTest {

    private data class Sub(val x: Int, val note: String)
    private data class Sample(val name: String, val tags: List<String>, val sub: Sub)

    @Test
    fun formatsJsonStringAndKeepsPlainString() {
        assertEquals("{\n  \"a\": 1,\n  \"b\": [2]\n}", DebugLog.format("""{"a":1,"b":[2]}"""))
        assertEquals("普通, 文本 (不拆)", DebugLog.format("普通, 文本 (不拆)"))
        assertEquals("null", DebugLog.format(null))
        assertEquals("42", DebugLog.format(42))
    }

    @Test
    fun formatsNestedMapAndList() {
        val data = linkedMapOf("name" to "电影", "list" to listOf(1, linkedMapOf("k" to "v")), "empty" to emptyList<Int>())
        assertEquals(
            """
            {
              name: 电影,
              list: [
                1,
                {
                  k: v
                }
              ],
              empty: []
            }
            """.trimIndent(),
            DebugLog.format(data),
        )
        assertEquals("{}", DebugLog.format(emptyMap<String, Int>()))
    }

    @Test
    fun formatsDataClassToString() {
        val sample = Sample("影片", listOf("x", "y"), Sub(2, "备注"))
        assertEquals(
            """
            Sample(
              name=影片,
              tags=[
                x,
                y
              ],
              sub=Sub(
                x=2,
                note=备注
              )
            )
            """.trimIndent(),
            DebugLog.format(sample),
        )
    }

    @Test
    fun prettyToStringKeepsQuotedCommasAndBrackets() {
        assertEquals(
            """
            Item(
              name="a, b (c)",
              note="say \", (x) [y]",
              empty=[]
            )
            """.trimIndent(),
            DebugLog.prettyToString("""Item(name="a, b (c)", note="say \", (x) [y]", empty=[])"""),
        )
    }

    @Test
    fun splitsLongTextOnLineBoundaries() {
        val text = (1..50).joinToString("\n") { "line-$it-" + "x".repeat(20) }
        val chunks = DebugLog.splitChunks(text, max = 100)
        assertTrue(chunks.size > 1)
        assertTrue(chunks.all { it.length <= 100 })
        assertEquals(text, chunks.joinToString("\n"))

        val singleLine = "y".repeat(250)
        val hard = DebugLog.splitChunks(singleLine, max = 100)
        assertEquals(listOf(100, 100, 50), hard.map { it.length })
    }
}
