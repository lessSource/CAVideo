package com.account.cavideo.data.engine

import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.PartData
import io.ktor.http.content.forEachPart
import io.ktor.http.contentType
import io.ktor.http.withCharset
import io.ktor.server.application.call
import io.ktor.server.cio.CIO
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.embeddedServer
import io.ktor.server.request.contentType
import io.ktor.server.request.receiveChannel
import io.ktor.server.request.receiveMultipart
import io.ktor.server.response.header
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import io.ktor.utils.io.readRemaining
import kotlinx.io.readByteArray
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket

/**
 * 局域网规则上传服务（Ktor CIO）：电脑浏览器打开手机显示的地址，上传 WorkBench 规则 JSON。
 * 只处理上传页面和上传请求，不收集其他信息。
 */
class RuleUploadServer(
    private val onFile: (fileName: String, text: String) -> UploadOutcome,
) {
    data class UploadOutcome(val ok: Boolean, val message: String)

    @Volatile
    private var engine: EmbeddedServer<*, *>? = null

    @Volatile
    private var boundPort: Int = -1

    val port: Int
        get() = boundPort

    val isRunning: Boolean
        get() = engine != null

    fun start(): Int {
        var lastError: Exception? = null
        for (candidate in CANDIDATE_PORTS) {
            if (!isPortFree(candidate)) continue
            val server = embeddedServer(CIO, host = "0.0.0.0", port = candidate) {
                routing {
                    get("/favicon.ico") {
                        call.respondText("", status = HttpStatusCode.NotFound)
                    }
                    get("/{path...}") {
                        respondHtml(call, HttpStatusCode.OK, uploadPage())
                    }
                    post("/{path...}") {
                        handleUpload(call)
                    }
                }
            }
            try {
                server.start(wait = false)
                engine = server
                boundPort = candidate
                return candidate
            } catch (e: Exception) {
                e.printStackTrace()
                lastError = e
                runCatching { server.stop(0, 0) }
            }
        }
        throw lastError ?: IllegalStateException("端口被占用")
    }

    fun stop() {
        val server = engine
        engine = null
        boundPort = -1
        runCatching { server?.stop(200, 500) }
    }

    fun path(): String = "/"

    private fun isPortFree(port: Int): Boolean = try {
        ServerSocket().use { probe ->
            probe.reuseAddress = true
            probe.bind(InetSocketAddress(port))
        }
        true
    } catch (e: Exception) {
        false
    }

    private suspend fun respondHtml(
        call: io.ktor.server.application.ApplicationCall,
        status: HttpStatusCode,
        html: String,
    ) {
        call.response.header("Cache-Control", "no-store")
        call.respondText(html, ContentType.Text.Html.withCharset(Charsets.UTF_8), status)
    }

    private suspend fun handleUpload(call: io.ktor.server.application.ApplicationCall) {
        val contentType = call.request.contentType().toString()
        val file: Pair<String, String>? = try {
            if (contentType.contains("multipart/form-data", ignoreCase = true)) {
                readMultipartFile(call)
            } else {
                val bytes = call.receiveChannel().readRemaining(MAX_BODY_BYTES.toLong() + 1).readByteArray()
                if (bytes.isEmpty() || bytes.size > MAX_BODY_BYTES) null else "upload.json" to bytes.toString(Charsets.UTF_8)
            }
        } catch (e: Exception) {
            null
        }
        if (file == null || file.second.isBlank()) {
            respondHtml(
                call,
                HttpStatusCode.BadRequest,
                page("上传失败", "<p>没有收到文件内容，请选择规则 JSON 文件后重新上传。</p>" + backLink()),
            )
            return
        }
        val outcome = runCatching { onFile(file.first, file.second) }
            .getOrElse { UploadOutcome(false, "处理失败：" + (it.message ?: "")) }
        if (outcome.ok) {
            respondHtml(call, HttpStatusCode.OK, page("上传成功", "<p>" + escape(outcome.message) + "</p>" + backLink()))
        } else {
            respondHtml(
                call,
                HttpStatusCode.BadRequest,
                page("上传失败", "<p>" + escape(outcome.message) + "</p><p>手机上的现有规则没有改变。</p>" + backLink()),
            )
        }
    }

    private suspend fun readMultipartFile(call: io.ktor.server.application.ApplicationCall): Pair<String, String>? {
        var result: Pair<String, String>? = null
        call.receiveMultipart(formFieldLimit = MAX_BODY_BYTES.toLong()).forEachPart { part ->
            if (result == null && part is PartData.FileItem) {
                val bytes = part.provider().readRemaining(MAX_BODY_BYTES.toLong() + 1).readByteArray()
                if (bytes.size <= MAX_BODY_BYTES) {
                    result = (part.originalFileName ?: "") to bytes.toString(Charsets.UTF_8)
                }
            }
            part.dispose()
        }
        return result
    }

    private fun backLink(): String = "<p><a href=\"" + path() + "\">返回上传页</a></p>"

    private fun uploadPage(): String = page(
        "上传 WorkBench 规则",
        "<p>选择电脑上的 WorkBench 规则 JSON 文件，上传到手机上的 CAVideo。</p>" +
            "<form method=\"post\" action=\"" + path() + "\" enctype=\"multipart/form-data\">" +
            "<input type=\"file\" name=\"file\" accept=\".json,application/json\" required>" +
            "<button type=\"submit\">上传</button></form>" +
            "<p class=\"hint\">上传后需要在手机上确认覆盖，确认前手机上的规则不会改变。</p>",
    )

    companion object {
        /** 固定端口，被占用时依次尝试后面的端口，方便在电脑上手动输入地址 */
        val CANDIDATE_PORTS = listOf(8080, 8081, 8082, 8083)

        const val MAX_BODY_BYTES = 20 * 1024 * 1024

        fun escape(text: String): String = text
            .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

        fun page(title: String, content: String): String =
            "<!doctype html><html lang=\"zh-CN\"><head><meta charset=\"utf-8\">" +
                "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">" +
                "<title>" + escape(title) + "</title><style>" +
                "body{font-family:-apple-system,BlinkMacSystemFont,'PingFang SC',sans-serif;background:#f5f6fa;margin:0;padding:40px 16px;color:#1f2330}" +
                ".card{max-width:520px;margin:0 auto;background:#fff;border-radius:16px;padding:28px;box-shadow:0 6px 24px rgba(0,0,0,.06)}" +
                "h1{font-size:22px;margin:0 0 16px}input[type=file]{display:block;margin:16px 0}" +
                "button{background:#4f46e5;color:#fff;border:0;border-radius:10px;padding:10px 22px;font-size:15px;cursor:pointer}" +
                ".hint{color:#6b7280;font-size:13px}a{color:#4f46e5}</style></head><body><div class=\"card\"><h1>" +
                escape(title) + "</h1>" + content + "</div></body></html>"

        /** 手机流量网卡、VPN 等接口，电脑无法通过这些地址访问手机 */
        private val NON_LAN_PREFIXES = listOf("rmnet", "ccmni", "pdp", "tun", "ppp", "ipsec", "clat", "dummy", "v4-")

        fun isLanInterface(name: String): Boolean {
            val lower = name.lowercase()
            return NON_LAN_PREFIXES.none { lower.startsWith(it) }
        }

        private fun interfaceRank(name: String): Int {
            val lower = name.lowercase()
            return when {
                lower.startsWith("wlan") || lower.startsWith("swlan") || lower.startsWith("ap") -> 0
                lower.startsWith("eth") -> 1
                else -> 2
            }
        }

        /** 设备的局域网 IPv4 地址，优先 Wi-Fi，其次以太网；排除手机流量和 VPN 地址 */
        fun lanAddresses(): List<String> {
            val result = mutableListOf<Pair<String, String>>()
            runCatching {
                val interfaces = NetworkInterface.getNetworkInterfaces() ?: return@runCatching
                for (nif in interfaces) {
                    if (!nif.isUp || nif.isLoopback || !isLanInterface(nif.name)) continue
                    for (addr in nif.inetAddresses) {
                        if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
                            result += nif.name to addr.hostAddress.orEmpty()
                        }
                    }
                }
            }
            return result.sortedBy { interfaceRank(it.first) }.map { it.second }.filter { it.isNotBlank() }.distinct()
        }
    }
}
