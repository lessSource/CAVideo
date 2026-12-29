package com.account.cavideo.tvbox.spider

import android.content.Context
import android.util.Log
import com.account.cavideo.tvbox.config.TvboxConfigStore
import com.account.cavideo.tvbox.security.SpiderTrustRequiredException
import com.account.cavideo.tvbox.security.TvboxNetGuard
import com.github.catvod.Proxy
import com.github.catvod.crawler.Spider
import dalvik.system.DexClassLoader
import okhttp3.OkHttpClient
import java.io.File
import java.lang.reflect.Method
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * 下载并加载 TVBox spider jar，并提供本地 /proxy。
 * 仅传 Application Context 与站点 ext。
 */
class JarSpiderLoader(private val appContext: Context) {

    private val store = TvboxConfigStore(appContext)
    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val loaders = ConcurrentHashMap<String, DexClassLoader>()
    private val spiders = ConcurrentHashMap<String, Spider>()
    private val proxyMethods = ConcurrentHashMap<String, Method>()
    private val jarDir = File(appContext.cacheDir, "tvbox_jar").also { it.mkdirs() }
    private val dexDir = File(appContext.cacheDir, "tvbox_dex").also { it.mkdirs() }
    private val proxyServer = TvboxLocalProxyServer { params -> proxyInvoke(params) }
    @Volatile private var recentJarKey: String = ""

    init {
        runCatching { proxyServer.start() }
            .onFailure { Log.e(TAG, "start local proxy failed", it) }
    }

    fun getOrCreate(siteKey: String, api: String, ext: String, jarSpec: String): Spider {
        ensureProxy()
        val jarKey = TvboxNetGuard.sha256(jarSpec.toByteArray())
        val cacheKey = jarKey + "|" + siteKey + "|" + api + "|" + ext.hashCode()
        spiders[cacheKey]?.let {
            recentJarKey = jarKey
            return it
        }
        synchronized(this) {
            spiders[cacheKey]?.let {
                recentJarKey = jarKey
                return it
            }
            val spider = createSpider(siteKey, api, ext, jarSpec)
            spiders[cacheKey] = spider
            return spider
        }
    }

    fun trustSpider(jarSpec: String, sha256: String) {
        store.saveTrustedSpiderSha256(TvboxNetGuard.normalizeJarKey(jarSpec), sha256)
    }

    fun release() {
        spiders.values.forEach { runCatching { it.destroy() } }
        spiders.clear()
        loaders.clear()
        proxyMethods.clear()
        proxyServer.stop()
    }

    private fun ensureProxy() {
        Proxy.set(proxyServer.start())
    }

    private fun createSpider(siteKey: String, api: String, ext: String, jarSpec: String): Spider {
        if (!api.startsWith("csp_")) {
            throw IllegalArgumentException("只支持 csp_ 开头的 type 3 爬虫，当前 api=" + api)
        }
        ensureProxy()
        val jaKey = TvboxNetGuard.sha256(jarSpec.toByteArray())
        val loader = loaders.getOrPut(jaKey) { openTrustedJar(jaKey, jarSpec) }
        recentJarKey = jaKey
        injectProxyPort(loader)
        val className = "com.github.catvod.spider." + api.removePrefix("csp_")
        val spider = try {
            loader.loadClass(className).getDeclaredConstructor().newInstance() as Spider
        } catch (e: Throwable) {
            throw IllegalStateException(
                "加载爬虫类失败 " + className + "：" + (e.cause?.message ?: e.message),
                e,
            )
        }
        spider.siteKey = siteKey
        try {
            spider.init(appContext.applicationContext, ext)
        } catch (e: Throwable) {
            Log.e(TAG, "spider init failed api=" + api + " site=" + siteKey, e)
            val detail = e.cause?.message ?: e.message ?: e.javaClass.simpleName
            throw IllegalStateException(
                "爬虫初始化失败（" + api + "）：" + detail +
                    "。若含 APPV7 init，多半是本地代理未就绪或 Guard 壳初始化失败。",
                e,
            )
        }
        return spider
    }

    private fun openTrustedJar(jaKey: String, jarSpec: String): DexClassLoader {
        val file = resolveJarFile(jaKey, jarSpec)
        val loader = openDex(file)
        // 先就绪代理，再执行 Init：部分 jar 在 Init 里就会读取代理端口
        injectProxyPort(loader)
        bindProxyMethod(jaKey, loader)
        recentJarKey = jaKey
        val initMethod = try {
            loader.loadClass("com.github.catvod.spider.Init").getMethod("init", Context::class.java)
        } catch (e: ClassNotFoundException) {
            Log.w(TAG, "no spider.Init in jar")
            null
        } catch (e: NoSuchMethodException) {
            Log.w(TAG, "no Init.init(Context) in jar")
            null
        }
        try {
            initMethod?.invoke(null, appContext.applicationContext)
        } catch (e: Throwable) {
            val cause = e.cause ?: e
            Log.e(TAG, "spider Init failed", cause)
            proxyMethods.remove(jaKey)
            throw IllegalStateException("爬虫 Init 失败：" + (cause.message ?: cause.javaClass.simpleName), cause)
        }
        injectProxyPort(loader)
        return loader
    }

    private fun bindProxyMethod(jaKey: String, loader: DexClassLoader) {
        try {
            val clz = loader.loadClass("com.github.catvod.spider.Proxy")
            proxyMethods[jaKey] = clz.getMethod("proxy", Map::class.java)
        } catch (e: Throwable) {
            Log.w(TAG, "no spider.Proxy in jar: " + e)
        }
    }

    private fun injectProxyPort(loader: DexClassLoader) {
        val port = Proxy.getPort()
        if (port <= 0) return
        Proxy.set(port)
        try {
            val proxy = loader.loadClass("com.github.catvod.Proxy")
            proxy.getMethod("set", Int::class.javaPrimitiveType).invoke(null, port)
        } catch (_: Exception) {
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun proxyInvoke(params: Map<String, String>): Array<Any>? {
        val method = proxyMethods[recentJarKey] ?: proxyMethods.values.firstOrNull() ?: return null
        return try {
            method.invoke(null, params) as? Array<Any>
        } catch (e: Exception) {
            Log.e(TAG, "proxyInvoke failed do=" + params["do"], e.cause ?: e)
            throw e
        }
    }

    private fun resolveJarFile(jaKey: String, jarSpec: String): File {
        val parts = jarSpec.split(";md5;")
        val url = TvboxNetGuard.requireHttpUrl(parts[0].trim(), "spider 地址")
        val expectMd5 = parts.getOrNull(1)?.trim().orEmpty()
        val jarKey = TvboxNetGuard.normalizeJarKey(jarSpec)
        val file = File(jarDir, jaKey + ".jar")
        val trusted = store.loadTrustedSpiderSha256(jarKey)

        if (file.exists() && file.length() > 0) {
            val cachedSha = TvboxNetGuard.sha256(file)
            val cacheOk = trusted.isNotBlank() && cachedSha == trusted &&
                (expectMd5.isEmpty() || TvboxNetGuard.md5(file) == expectMd5.lowercase())
            if (!cacheOk) {
                file.setWritable(true)
                file.delete()
            }
        }
        if (!(file.exists() && file.length() > 0)) {
            downloadJar(url, file)
        }
        if (!file.exists() || file.length() == 0L) throw IllegalStateException("jar 文件不存在")

        val bytes = file.readBytes()
        if (bytes.size.toLong() > TvboxNetGuard.MAX_SPIDER_BYTES) {
            file.setWritable(true)
            file.delete()
            throw IllegalStateException("spider 超过大小限制")
        }
        if (expectMd5.isNotEmpty()) {
            val got = TvboxNetGuard.md5(bytes)
            if (got != expectMd5.lowercase()) {
                file.setWritable(true)
                file.delete()
                throw IllegalStateException("spider md5 不匹配，期望 " + expectMd5 + "，实际 " + got)
            }
        }
        val sha = TvboxNetGuard.sha256(bytes)
        if (trusted.isBlank()) {
            throw SpiderTrustRequiredException(url, sha, null, TvboxNetGuard.isCleartextHttp(url))
        }
        if (trusted != sha) {
            throw SpiderTrustRequiredException(url, sha, trusted, TvboxNetGuard.isCleartextHttp(url))
        }
        file.setReadOnly()
        return file
    }

    private fun downloadJar(url: String, dest: File) {
        try {
            TvboxNetGuard.downloadToFile(http, url, dest, TvboxNetGuard.MAX_SPIDER_BYTES)
        } catch (e: Exception) {
            if (dest.exists()) {
                dest.setWritable(true)
                dest.delete()
            }
            File(dest.absolutePath + ".part").delete()
            throw e
        }
    }

    private fun openDex(file: File): DexClassLoader {
        if (!file.exists() || file.length() == 0L) throw IllegalStateException("jar 文件不存在")
        return DexClassLoader(
            file.absolutePath,
            dexDir.absolutePath,
            jarDir.absolutePath,
            appContext.classLoader,
        )
    }

    companion object {
        private const val TAG = "JarSpiderLoader"
    }
}
