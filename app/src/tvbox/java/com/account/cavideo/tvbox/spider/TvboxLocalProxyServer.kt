package com.account.cavideo.tvbox.spider

import android.util.Log
import com.github.catvod.Proxy
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * 仅监听 127.0.0.1 的 /proxy，转给 jar 内 spider.Proxy.proxy / Init.proxyInvoke。
 * 不依赖 NanoHTTPD；删掉影视仓即可移除。
 */
class TvboxLocalProxyServer(
    private val invokeProxy: (Map<String, String>) -> Array<Any>?,
) {
    private val running = AtomicBoolean(false)
    private val serverRef = AtomicReference<ServerSocket?>(null)
    private val pool = Executors.newCachedThreadPool { r ->
        Thread(r, "tvbox-proxy").apply { isDaemon = true }
    }

    fun start(): Int {
        if (running.get() && Proxy.getPort() > 0) return Proxy.getPort()
        synchronized(this) {
            if (running.get() && Proxy.getPort() > 0) return Proxy.getPort()
            var lastError: Exception? = null
            for (port in PORT_START until PORT_END) {
                try {
                    val server = ServerSocket(port, 50, InetAddress.getByName("127.0.0.1"))
                    serverRef.set(server)
                    running.set(true)
                    Proxy.set(port)
                    pool.execute { acceptLoop(server) }
                    Log.i(TAG, "local proxy on 127.0.0.1:" + port)
                    return port
                } catch (e: Exception) {
                    lastError = e
                }
            }
            throw IllegalStateException(
                "无法启动本地代理（端口 " + PORT_START + "-" + PORT_END + "）：" +
                    (lastError?.message ?: "未知错误"),
            )
        }
    }

    fun stop() {
        running.set(false)
        Proxy.set(-1)
        try { serverRef.getAndSet(null)?.close() } catch (_: Exception) {}
    }

    private fun acceptLoop(server: ServerSocket) {
        while (running.get()) {
            try {
                val socket = server.accept()
                pool.execute { handleClient(socket) }
            } catch (_: SocketException) {
                break
            } catch (e: Exception) {
                if (running.get()) Log.w(TAG, "accept: " + e.message)
            }
        }
    }

    private fun handleClient(socket: Socket) {
        try {
            socket.soTimeout = 60_000
            val input = BufferedInputStream(socket.getInputStream())
            val output = BufferedOutputStream(socket.getOutputStream())
            val req = readRequest(input)
            if (req == null) {
                writeText(output, 400, "text/plain; charset=utf-8", "bad request")
                return
            }
            if (!req.path.startsWith("/proxy")) {
                writeText(output, 404, "text/plain; charset=utf-8", "not found")
                return
            }
            val params = LinkedHashMap<String, String>()
            params.putAll(req.query)
            params.putAll(req.headers)
            if (req.body.isNotEmpty() && req.contentType.contains("application/x-www-form-urlencoded")) {
                params.putAll(parseQuery(String(req.body, Charsets.UTF_8)))
            }
            if (!params.containsKey("do") && !params.containsKey("go")) {
                writeText(output, 400, "text/plain; charset=utf-8", "missing do")
                return
            }
            val result = try {
                invokeProxy(params)
            } catch (e: Exception) {
                Log.e(TAG, "proxy invoke failed", e)
                writeText(output, 500, "text/plain; charset=utf-8", e.message ?: "proxy error")
                return
            }
            writeProxyResult(output, result, req.query)
        } catch (e: Exception) {
            Log.w(TAG, "client: " + e.message)
        } finally {
            try { socket.close() } catch (_: Exception) {}
        }
    }

    private fun writeProxyResult(output: OutputStream, rs: Array<Any>?, query: Map<String, String>) {
        if (rs == null || rs.isEmpty() || rs.size < 3) {
            writeText(output, 500, "text/plain; charset=utf-8", "invalid proxy result")
            return
        }
        val code = (rs[0] as? Number)?.toInt() ?: 500
        val mime = (rs[1] as? String) ?: "application/octet-stream"
        val stream = rs[2] as? InputStream
        val headers = if (rs.size > 3) rs[3] as? Map<*, *> else null
        var body = stream?.use { it.readBytes() } ?: (rs[2] as? ByteArray) ?: ByteArray(0)
        body = rewriteHlsPlaylist(body, query)
        val sb = StringBuilder()
        sb.append("HTTP/1.1 ").append(code).append(' ').append(reason(code)).append("\r\n")
        sb.append("Content-Type: ").append(mime).append("\r\n")
        sb.append("Content-Length: ").append(body.size).append("\r\n")
        sb.append("Connection: close\r\n")
        if (headers != null) {
            for ((k, v) in headers) {
                val name = k?.toString() ?: continue
                val value = v?.toString() ?: continue
                if (name.equals("Content-Length", true) || name.equals("Transfer-Encoding", true)) continue
                sb.append(name).append(": ").append(value).append("\r\n")
            }
        }
        sb.append("\r\n")
        output.write(sb.toString().toByteArray(Charsets.US_ASCII))
        output.write(body)
        output.flush()
    }


    /**
     * 代理返回的 m3u8 里如果是相对分片地址，播放器会按 /proxy 解析成 /output_00000.ts 并丢掉参数。
     * 把相对地址改写成带原参数的 /proxy 地址，分片仍走同一个爬虫代理。
     */
    private fun rewriteHlsPlaylist(body: ByteArray, query: Map<String, String>): ByteArray {
        if (body.size < 7 || !String(body, 0, minOf(body.size, 16), Charsets.UTF_8).trimStart('\uFEFF', ' ', '\n', '\r').startsWith("#EXTM3U")) {
            return body
        }
        val port = Proxy.getPort()
        if (port <= 0) return body
        val basePath = query["path"]?.let { decodeBase64(it) }
        val text = String(body, Charsets.UTF_8)
        val out = StringBuilder(text.length + 256)
        for (raw in text.split('\n')) {
            val line = raw.trimEnd('\r')
            val trimmed = line.trim()
            when {
                trimmed.isEmpty() -> out.append(line)
                trimmed.startsWith("#") -> out.append(rewriteTagUris(line, query, basePath, port))
                else -> out.append(toProxyUri(trimmed, query, basePath, port) ?: line)
            }
            out.append('\n')
        }
        return out.toString().toByteArray(Charsets.UTF_8)
    }

    private fun rewriteTagUris(line: String, query: Map<String, String>, basePath: String?, port: Int): String {
        val key = "URI=\""
        val start = line.indexOf(key)
        if (start < 0) return line
        val from = start + key.length
        val end = line.indexOf('"', from)
        if (end < 0) return line
        val replaced = toProxyUri(line.substring(from, end), query, basePath, port) ?: return line
        return line.substring(0, from) + replaced + line.substring(end)
    }

    private fun toProxyUri(ref: String, query: Map<String, String>, basePath: String?, port: Int): String? {
        if (ref.startsWith("http://") || ref.startsWith("https://") || ref.startsWith("/proxy") || basePath == null) return null
        val target = if (ref.startsWith("/")) ref else basePath.substringBeforeLast('/', "") + "/" + ref
        val params = LinkedHashMap(query)
        params["path"] = encodeBase64(target)
        val q = params.entries.joinToString("&") { (k, v) ->
            URLEncoder.encode(k, "UTF-8") + "=" + URLEncoder.encode(v, "UTF-8")
        }
        return "http://127.0.0.1:" + port + "/proxy?" + q
    }

    private fun decodeBase64(value: String): String? = try {
        String(android.util.Base64.decode(value, android.util.Base64.DEFAULT), Charsets.UTF_8)
    } catch (_: Exception) {
        null
    }

    private fun encodeBase64(value: String): String =
        android.util.Base64.encodeToString(value.toByteArray(Charsets.UTF_8), android.util.Base64.NO_WRAP)

    private fun writeText(output: OutputStream, code: Int, mime: String, text: String) {
        val body = text.toByteArray(Charsets.UTF_8)
        val head = StringBuilder()
        head.append("HTTP/1.1 ").append(code).append(' ').append(reason(code)).append("\r\n")
        head.append("Content-Type: ").append(mime).append("\r\n")
        head.append("Content-Length: ").append(body.size).append("\r\n")
        head.append("Connection: close\r\n\r\n")
        output.write(head.toString().toByteArray(Charsets.US_ASCII))
        output.write(body)
        output.flush()
    }

    private fun reason(code: Int): String = when (code) {
        200 -> "OK"
        400 -> "Bad Request"
        404 -> "Not Found"
        500 -> "Internal Server Error"
        else -> "OK"
    }

    private data class HttpRequest(
        val path: String,
        val query: Map<String, String>,
        val headers: Map<String, String>,
        val contentType: String,
        val body: ByteArray,
    )

    private fun readRequest(input: InputStream): HttpRequest? {
        val headerBytes = ByteArrayOutputStream()
        var prev = -1
        while (true) {
            val b = input.read()
            if (b < 0) return null
            headerBytes.write(b)
            if (prev == '\r'.code && b == '\n'.code) {
                val arr = headerBytes.toByteArray()
                if (arr.size >= 4 &&
                    arr[arr.size - 4] == '\r'.code.toByte() &&
                    arr[arr.size - 3] == '\n'.code.toByte() &&
                    arr[arr.size - 2] == '\r'.code.toByte() &&
                    arr[arr.size - 1] == '\n'.code.toByte()
                ) break
            }
            prev = b
            if (headerBytes.size() > 64 * 1024) return null
        }
        val headerText = String(headerBytes.toByteArray(), Charsets.ISO_8859_1)
        val lines = headerText.split("\r\n")
        if (lines.isEmpty()) return null
        val parts = lines[0].split(' ')
        if (parts.size < 2) return null
        val target = parts[1]
        val qIndex = target.indexOf('?')
        val path = if (qIndex >= 0) target.substring(0, qIndex) else target
        val query = if (qIndex >= 0) parseQuery(target.substring(qIndex + 1)) else emptyMap()
        val headers = LinkedHashMap<String, String>()
        var contentLength = 0
        var contentType = ""
        for (i in 1 until lines.size) {
            val line = lines[i]
            if (line.isEmpty()) break
            val c = line.indexOf(':')
            if (c <= 0) continue
            val name = line.substring(0, c).trim().lowercase(Locale.US)
            val value = line.substring(c + 1).trim()
            headers[name] = value
            if (name == "content-length") contentLength = value.toIntOrNull() ?: 0
            if (name == "content-type") contentType = value.lowercase(Locale.US)
        }
        val body = if (contentLength > 0) {
            val buf = ByteArray(contentLength.coerceAtMost(2 * 1024 * 1024))
            var off = 0
            while (off < buf.size) {
                val n = input.read(buf, off, buf.size - off)
                if (n < 0) break
                off += n
            }
            if (off == buf.size) buf else buf.copyOf(off)
        } else {
            ByteArray(0)
        }
        return HttpRequest(path, query, headers, contentType, body)
    }

    private fun parseQuery(raw: String): Map<String, String> {
        if (raw.isBlank()) return emptyMap()
        val out = LinkedHashMap<String, String>()
        for (pair in raw.split('&')) {
            if (pair.isEmpty()) continue
            val i = pair.indexOf('=')
            val k = if (i >= 0) pair.substring(0, i) else pair
            val v = if (i >= 0) pair.substring(i + 1) else ""
            out[urlDecode(k)] = urlDecode(v)
        }
        return out
    }

    private fun urlDecode(s: String): String =
        try { URLDecoder.decode(s, "UTF-8") } catch (_: Exception) { s }

    companion object {
        private const val TAG = "TvboxProxy"
        const val PORT_START = 9978
        const val PORT_END = 9999
    }
}
