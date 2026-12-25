package com.account.cavideo.tvbox.spider

import com.github.catvod.Proxy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TvboxProxyTest {

    @Test
    fun proxyUrlUsesPort() {
        Proxy.set(9978)
        assertEquals(9978, Proxy.getPort())
        assertEquals("http://127.0.0.1:9978/proxy", Proxy.getUrl(true))
        Proxy.set(-1)
        assertEquals("", Proxy.getUrl(true))
    }

    @Test
    fun portRangeMatchesTvbox() {
        assertEquals(9978, TvboxLocalProxyServer.PORT_START)
        assertTrue(TvboxLocalProxyServer.PORT_END > TvboxLocalProxyServer.PORT_START)
    }
}
