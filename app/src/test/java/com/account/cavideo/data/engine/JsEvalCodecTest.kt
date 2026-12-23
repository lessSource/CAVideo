package com.account.cavideo.data.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class JsEvalCodecTest {
    @Test
    fun decodeJsString_handlesJsonLiteralAndNull() {
        assertEquals("", JsEvalCodec.decodeJsString(null))
        assertEquals("", JsEvalCodec.decodeJsString("null"))
        assertEquals("<html>a</html>", JsEvalCodec.decodeJsString("\"<html>a</html>\""))
        assertEquals("a\"b", JsEvalCodec.decodeJsString("\"a\\\"b\""))
    }
}
