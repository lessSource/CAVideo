package com.account.cavideo.data.model

import org.junit.Assert.assertEquals
import org.junit.Test

class ListItemKindTest {
    @Test
    fun displaySelectsItemKindAndUnknownFallsBackToVideo() {
        assertEquals(ListItemKind.USER, ListItemKind.fromDisplay("user-list"))
        assertEquals(ListItemKind.MAKER, ListItemKind.fromDisplay("maker-list"))
        assertEquals(ListItemKind.VIDEO, ListItemKind.fromDisplay("video-list"))
        assertEquals(ListItemKind.USER, ListItemKind.fromDisplay(" User-Detail "))
        assertEquals(ListItemKind.MAKER, ListItemKind.fromDisplay("maker-detail"))
        assertEquals(ListItemKind.VIDEO, ListItemKind.fromDisplay("video-list1"))
        assertEquals(ListItemKind.VIDEO, ListItemKind.fromDisplay(null))
        assertEquals(ListItemKind.VIDEO, ListItemKind.fromDisplay(""))
        assertEquals("user_profile", ListItemKind.USER.detailRoute)
        assertEquals("maker_profile", ListItemKind.MAKER.detailRoute)
        assertEquals("detail", ListItemKind.VIDEO.detailRoute)
    }

    @Test
    fun videoItemReadsDisplayFromRawFields() {
        val base = VideoItem(id = "1", name = "x")
        assertEquals(ListItemKind.VIDEO, base.listItemKind)
        assertEquals(ListItemKind.USER, base.copy(rawFields = mapOf("display" to "user-list")).listItemKind)
        assertEquals(ListItemKind.MAKER, base.copy(rawFields = mapOf("display" to "maker-list")).listItemKind)
    }
}
