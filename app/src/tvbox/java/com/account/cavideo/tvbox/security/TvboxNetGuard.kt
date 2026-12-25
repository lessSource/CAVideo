package com.account.cavideo.tvbox.security

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.ResponseBody
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.Locale

/** 影视仓网络与文件防护：协议白名单、流式限大小、哈希。 */
object TvboxNetGuard {

    const val MAX_CONFIG_BYTES = 5L * 1024 * 1024
    const val MAX_SPIDER_BYTES = 20L * 1024 * 1024

    fun requireHttpUrl(raw: String, label: String = "地址"): String {
        val url = raw.trim()
        if (url.isEmpty()) throw IllegalArgumentException(label + "为空")
        val lower = url.lowercase(Locale.US)
        if (!(lower.startsWith("http://") || lower.startsWith("https://"))) {
            throw IllegalArgumentException(label + "只允许 http/https，已拒绝：" + schemeOf(url))
        }
        return url
    }

    fun isCleartextHttp(url: String): Boolean =
        url.trim().lowercase(Locale.US).startsWith("http://")

    fun schemeOf(url: String): String {
        val i = url.indexOf(':')
        return if (i > 0) url.substring(0, i).lowercase(Locale.US) else "(无协议)"
    }

    fun normalizeJarKey(jarSpec: String): String = jarSpec.split(";md5;")[0].trim()

    fun sha256(bytes: ByteArray): String {
        val dig = MessageDigest.getInstance("SHA-256").digest(bytes)
        return dig.joinToString("") { "%02x".format(it) }
    }

    fun sha256(file: File): String = sha256(file.readBytes())

    fun md5(bytes: ByteArray): String {
        val dig = MessageDigest.getInstance("MD5").digest(bytes)
        return dig.joinToString("") { "%02x".format(it) }
    }

    fun md5(file: File): String = md5(file.readBytes())

    /** 流式下载到文件，超过 [maxBytes] 立即中止并删除半截文件。 */
    fun downloadToFile(
        client: OkHttpClient,
        url: String,
        dest: File,
        maxBytes: Long,
        userAgent: String = "okhttp/4.12.0",
    ): Long {
        val safe = requireHttpUrl(url, "下载地址")
        val tmp = File(dest.absolutePath + ".part")
        if (tmp.exists()) tmp.delete()
        val req = Request.Builder().url(safe).header("User-Agent", userAgent).build()
        try {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw IOException("下载失败：HTTP " + resp.code)
                val body = resp.body ?: throw IOException("响应为空")
                val written = copyBodyLimited(body, tmp, maxBytes)
                if (dest.exists()) {
                    dest.setWritable(true)
                    dest.delete()
                }
                if (!tmp.renameTo(dest)) {
                    dest.writeBytes(tmp.readBytes())
                    tmp.delete()
                }
                return written
            }
        } catch (e: Exception) {
            tmp.delete()
            if (dest.exists() && dest.extension == "part") dest.delete()
            throw e
        }
    }

    /** 流式读入内存，超过上限抛错。 */
    fun readBodyLimited(body: ResponseBody, maxBytes: Long): ByteArray {
        body.byteStream().use { input ->
            val out = ArrayList<ByteArray>()
            val buf = ByteArray(8192)
            var total = 0L
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                total += n
                if (total > maxBytes) {
                    throw IOException("响应超过大小限制（" + maxBytes + " 字节）")
                }
                out.add(buf.copyOf(n))
            }
            val result = ByteArray(total.toInt())
            var off = 0
            for (chunk in out) {
                System.arraycopy(chunk, 0, result, off, chunk.size)
                off += chunk.size
            }
            return result
        }
    }

    fun copyBodyLimited(body: ResponseBody, dest: File, maxBytes: Long): Long {
        body.byteStream().use { input ->
            dest.outputStream().use { output ->
                val buf = ByteArray(8192)
                var total = 0L
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    total += n
                    if (total > maxBytes) {
                        throw IOException("文件超过大小限制（" + maxBytes + " 字节）")
                    }
                    output.write(buf, 0, n)
                }
                return total
            }
        }
    }
}

class SpiderTrustRequiredException(
    val jarUrl: String,
    val sha256: String,
    val previousSha256: String?,
    val cleartext: Boolean,
) : Exception(
    if (previousSha256.isNullOrBlank()) "首次加载远程爬虫，需要确认"
    else "远程爬虫内容已变化，需要重新确认",
)
