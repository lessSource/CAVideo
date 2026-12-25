package com.account.cavideo.data.engine

import com.account.cavideo.data.model.SiteEndpoint
import com.account.cavideo.data.model.SiteParse
import com.account.cavideo.data.model.SiteParseType
import com.account.cavideo.data.model.SiteRequest
import com.account.cavideo.data.model.SiteSource
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class RequestAcceptTest {

    private val source = SiteSource(id = "s", name = "s", baseUrl = "https://example.com")

    private fun acceptOf(
        type: SiteParseType,
        accept: String = "",
        headers: Map<String, String> = emptyMap(),
        src: SiteSource = source,
    ): String? = SiteRequestBuilder.build(
        src,
        SiteEndpoint(request = SiteRequest(accept = accept, headers = headers), parse = SiteParse(type = type)),
    ).headers.entries.firstOrNull { it.key.equals("Accept", ignoreCase = true) }?.value

    @Test
    fun htmlDefaultsToWebPageAccept() {
        assertNull(acceptOf(SiteParseType.HTML))
        assertNull(acceptOf(SiteParseType.HTML, accept = "html"))
    }

    @Test
    fun jsonAndMacCmsKeepJsonAccept() {
        assertEquals(SiteRequestBuilder.ACCEPT_JSON, acceptOf(SiteParseType.JSON))
        assertEquals(SiteRequestBuilder.ACCEPT_JSON, acceptOf(SiteParseType.MACCMS))
        assertNull(acceptOf(SiteParseType.MACCMS, accept = "html"))
    }

    @Test
    fun requestAcceptJsonOverridesHtmlParse() {
        assertEquals(SiteRequestBuilder.ACCEPT_JSON, acceptOf(SiteParseType.HTML, accept = "json"))
    }

    @Test
    fun explicitAcceptHeaderWins() {
        assertEquals("application/xml", acceptOf(SiteParseType.HTML, accept = "json", headers = mapOf("accept" to "application/xml")))
        assertEquals("*/*", acceptOf(SiteParseType.JSON, src = source.copy(headers = mapOf("Accept" to "*/*"))))
    }

    @Test
    fun acceptRoundTripsThroughJson() {
        val req = SiteRequest.fromJson(JSONObject("""{"path":"/api","accept":"JSON"}"""))
        assertEquals("json", req.accept)
        assertEquals("json", SiteRequest.fromJson(req.toJson()).accept)
        assertFalse(SiteRequest().toJson().has("accept"))
    }
}
