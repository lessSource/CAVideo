package com.account.cavideo.data.engine

import com.account.cavideo.data.engine.RuleUploadServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.HttpURLConnection
import java.net.ServerSocket
import java.net.URL

class RuleUploadServerTest {

    /**
     * Mac 上如果存在 adb forward tcp:8080，127.0.0.1:8080 会被 adb 接管，
     * 因此优先通过本机局域网地址访问测试服务。
     */
    private fun testHost(): String =
        RuleUploadServer.lanAddresses().firstOrNull() ?: "127.0.0.1"

    private fun multipart(boundary: String, fileName: String, content: String): ByteArray = (
        "--" + boundary + "\r\n" +
            "Content-Disposition: form-data; name=\"file\"; filename=\"" + fileName + "\"\r\n" +
            "Content-Type: application/json\r\n\r\n" +
            content + "\r\n--" + boundary + "--\r\n"
        ).toByteArray(Charsets.UTF_8)

    @Test
    fun lanAddressesSkipMobileDataAndVpnInterfaces() {
        assertTrue(RuleUploadServer.isLanInterface("wlan0"))
        assertTrue(RuleUploadServer.isLanInterface("eth0"))
        assertTrue(!RuleUploadServer.isLanInterface("rmnet_data3"))
        assertTrue(!RuleUploadServer.isLanInterface("tun0"))
        assertTrue(!RuleUploadServer.isLanInterface("ppp0"))
    }

    @Test
    fun usesFixedPortAndFallsBackWhenBusy() {
        assertEquals(listOf(8080, 8081, 8082, 8083), RuleUploadServer.CANDIDATE_PORTS)
        val blockers = mutableListOf<ServerSocket>()
        val server = RuleUploadServer { _, _ -> RuleUploadServer.UploadOutcome(true, "ok") }
        try {
            val port = server.start()
            assertTrue(port in RuleUploadServer.CANDIDATE_PORTS)
            server.stop()

            // 占用 8080，应改用后面的固定端口
            runCatching { blockers += ServerSocket(8080) }
            val second = RuleUploadServer { _, _ -> RuleUploadServer.UploadOutcome(true, "ok") }
            val port2 = second.start()
            assertTrue(port2 in RuleUploadServer.CANDIDATE_PORTS)
            if (blockers.isNotEmpty()) assertTrue(port2 != 8080)
            second.stop()
        } finally {
            server.stop()
            blockers.forEach { runCatching { it.close() } }
        }
    }

    @Test
    fun rawJsonBodyUploadAndFailurePage() {
        var received: String? = null
        val server = RuleUploadServer { _, text ->
            received = text
            if (text.contains("bad")) RuleUploadServer.UploadOutcome(false, "无法解析")
            else RuleUploadServer.UploadOutcome(true, "已收到")
        }
        val port = server.start()
        try {
            fun post(body: String): Pair<Int, String> {
                val conn = URL("http://" + testHost() + ":" + port + "/").openConnection() as HttpURLConnection
                conn.requestMethod = "POST"
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json")
                conn.outputStream.use { it.write(body.toByteArray()) }
                val code = conn.responseCode
                val stream = if (code < 400) conn.inputStream else conn.errorStream
                return code to stream?.bufferedReader()?.readText().orEmpty()
            }
            val ok = post("""[{"name":"raw"}]""")
            assertEquals(200, ok.first)
            assertEquals("""[{"name":"raw"}]""", received)
            val bad = post("""[{"name":"bad"}]""")
            assertEquals(400, bad.first)
            assertTrue(bad.second.contains("现有规则没有改变"))
        } finally {
            server.stop()
        }
    }

    @Test
    fun rootAddressServesPageAndAcceptsUpload() {
        var received: String? = null
        val server = RuleUploadServer { _, text ->
            received = text
            RuleUploadServer.UploadOutcome(true, "已收到")
        }
        val port = server.start()
        try {
            assertEquals("/", server.path())
            fun get(path: String): Pair<Int, String> {
                val conn = URL("http://" + testHost() + ":" + port + path).openConnection() as HttpURLConnection
                val code = conn.responseCode
                val stream = if (code < 400) conn.inputStream else conn.errorStream
                return code to stream?.bufferedReader()?.readText().orEmpty()
            }
            val page = get("/")
            assertEquals(200, page.first)
            assertTrue(page.second.contains("上传"))
            assertEquals(404, get("/favicon.ico").first)

            val conn = URL("http://" + testHost() + ":" + port + "/").openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=xyz")
            conn.outputStream.use { it.write(multipart("xyz", "r.json", """{"rules":[{"name":"ok"}]}""")) }
            assertEquals(200, conn.responseCode)
            assertEquals("""{"rules":[{"name":"ok"}]}""", received)
        } finally {
            server.stop()
        }
    }
}
